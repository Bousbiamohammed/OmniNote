package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.AuthManager
import com.example.data.AppDatabase
import com.example.data.CanvasDatabase
import com.example.data.CanvasDocEntity
import com.example.ui.canvas.MindMapCodec
import com.example.data.NoteChecklistItem
import com.example.data.NewNoteSession
import com.example.data.NoteEntity
import com.example.data.NoteSaveCoordinator
import com.example.data.NoteRepository
import com.example.data.TaskEntity
import com.example.data.TaskPriority
import com.example.data.TaskRepository
import com.example.data.sync.FirestoreSyncRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class SearchScope(val label: String, val iconEmoji: String) {
    ALL("All", "🔍"),
    TITLE_ONLY("Titles", "🔤"),
    CHECKLISTS("Checklists", "☑️"),
    WIKILINKS("WikiLinks", "🔗"),
    CODE_BLOCKS("Code", "💻")
}

data class SearchSuggestion(
    val noteId: Long,
    val title: String,
    val emoji: String,
    val matchedSnippet: String
)

enum class ViewMode {
    STAGGERED_GRID,
    LIST
}

enum class TaskFilter(val label: String, val iconEmoji: String) {
    ALL("All", "📋"),
    PENDING("Pending", "⏳"),
    COMPLETED("Completed", "✅"),
    HIGH_PRIORITY("High Priority", "🔥"),
    TODAY("Due Today", "📅")
}

sealed class Screen {
    object Home : Screen()
    data class Editor(val noteId: Long? = null, val initialTitle: String? = null) : Screen()
    data class Graph(val focusNoteId: Long? = null) : Screen()
    object TodoList : Screen()
    object Alarms : Screen()
    object Archive : Screen()
    object Trash : Screen()
    data class Drawing(val id: Long) : Screen()
    data class MindMap(val id: Long) : Screen()
}

class NotesViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application, viewModelScope)
    val repository = NoteRepository(database.noteDao())
    val authManager = AuthManager(application)
    val firestoreSyncRepository = FirestoreSyncRepository(application)
    private val syncEngine = com.example.data.sync.SyncEngine(application, database.noteDao(), firestoreSyncRepository)

    private val inkLock = com.example.data.NoteLifecycle.lock
    private val settingsPrefs = application.getSharedPreferences("omninote_ui", android.content.Context.MODE_PRIVATE)
    private val _trashAutoDelete = MutableStateFlow(settingsPrefs.getBoolean("trash_auto_delete_30d", false))
    /** Opt-in. Off by default: nothing is ever deleted automatically unless the user turns this on. */
    val trashAutoDelete: StateFlow<Boolean> = _trashAutoDelete.asStateFlow()

    fun setTrashAutoDelete(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (enabled) repository.stampUnknownTrashTimes(System.currentTimeMillis())
            settingsPrefs.edit().putBoolean("trash_auto_delete_30d", enabled).apply()
            _trashAutoDelete.value = enabled
            if (enabled) purgeExpiredTrashNow()
        }
    }

    /** Deletes trash older than 30 days, only when the option is on. */
    fun purgeExpiredTrashNow() {
        if (!_trashAutoDelete.value) return
        viewModelScope.launch(Dispatchers.IO) {
            val purged = inkLock.withLock {
                repository.purgeExpiredTrash(System.currentTimeMillis()).also { pruneOrphanInk() }
            }
            for (syncId in purged) syncEngine.onPermanentlyDeleted(syncId)
        }
    }

    private val _syncConsentNeeded = MutableStateFlow(false)
    /** True after sign-in until the user answers whether this device's notes may be uploaded to the account. */
    val syncConsentNeeded: StateFlow<Boolean> = _syncConsentNeeded.asStateFlow()

    private val _syncEnabled = MutableStateFlow(false)
    /** True when the user turned two-way sync on for the signed-in account. */
    val syncEnabled: StateFlow<Boolean> = _syncEnabled.asStateFlow()

    private fun refreshConsent() {
        val signedIn = firestoreSyncRepository.isUserSignedIn()
        val c = if (signedIn) syncEngine.uploadConsent(firestoreSyncRepository.requireUserId()) else null
        _syncConsentNeeded.value = signedIn && c == null
        _syncEnabled.value = signedIn && c == true
    }

    /** Turns two-way sync on or off for this account. Off means no transfer in either direction. Can be changed any time. */
    fun answerSyncConsent(enabled: Boolean) {
        if (!firestoreSyncRepository.isUserSignedIn()) return
        syncEngine.setUploadConsent(firestoreSyncRepository.requireUserId(), enabled)
        refreshConsent()
        if (enabled) syncWithCloud()
    }

    /** Explicit one-time action: adds this account's notes that are not on the phone. Uploads nothing, changes no existing note. */
    fun downloadFromCloud(onComplete: (String) -> Unit) {
        if (!firestoreSyncRepository.isUserSignedIn()) { onComplete("Please sign in first"); return }
        viewModelScope.launch(Dispatchers.IO) {
            val r = syncEngine.sync(downloadOnly = true)
            val msg = r.getOrNull()?.let { "Added ${it.downloaded} note(s) from the cloud" + (if (it.errors.isNotEmpty()) ". Problem: ${it.errors.first()}" else "") }
                ?: (r.exceptionOrNull()?.localizedMessage ?: "Download failed")
            launch(Dispatchers.Main) { onComplete(msg) }
        }
    }

    fun signInWithMicrosoft(activity: Activity, onError: (String) -> Unit) {
        authManager.signInWithMicrosoft(activity = activity, scope = viewModelScope, onSuccess = { syncWithCloud() }, onError = onError)
    }

    /** Imports the chosen files. Reads only; the original files are never changed. */
    fun importFiles(files: List<Pair<String, String>>, onDone: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val parsed = files.map { (name, text) -> com.example.data.importer.NoteImport.parse(name, text) }
            val plan = repository.importNotes(parsed.flatMap { it.notes })
            val errors = parsed.filter { it.error != null }
            val msg = buildString {
                append("Imported ${plan.toAdd.size} note(s)")
                if (plan.duplicates > 0) append(", skipped ${plan.duplicates} already here")
                if (plan.renamed > 0) append(", ${plan.renamed} renamed with (imported)")
                if (errors.isNotEmpty()) append(". Not imported: " + errors.joinToString("; ") { "${it.fileName}: ${it.error}" })
            }
            if (firestoreSyncRepository.isUserSignedIn()) syncWithCloud()
            launch(Dispatchers.Main) { onDone(msg) }
        }
    }
    val taskRepository = TaskRepository(database.taskDao(), database.noteDao())

    val currentUser: StateFlow<FirebaseUser?> = authManager.currentUser

    // Drawings and mind maps live in their own database file (notes and tasks are not touched).
    private val canvasDao = CanvasDatabase.get(application).dao()
    private val noteInkDao = CanvasDatabase.get(application).noteInkDao()

    /** Ink annotation layer of a text note ("" when there is none). Stays on this phone and in the backup file, never in cloud sync. */
    suspend fun loadNoteInk(noteId: Long): String =
        kotlinx.coroutines.withContext(Dispatchers.IO) { noteInkDao.get(noteId)?.content ?: "" }

    /**
     * Notes and ink live in two database files, so no single transaction covers both. This lock makes
     * "does the note exist, then write ink" and "delete the note row, then delete its ink" run one after
     * the other, so an ink save can never land after a permanent delete and leave an orphan layer.
     */

    fun saveNoteInk(noteId: Long, json: String) {
        viewModelScope.launch(Dispatchers.IO) {
            inkLock.withLock {
                if (noteId == 0L || repository.getNoteById(noteId) == null) return@withLock // never write ink for a note that no longer exists
                noteInkDao.upsert(com.example.data.NoteInkEntity(noteId, json, System.currentTimeMillis()))
            }
        }
    }

    /** Orphan annotation layers are removed under [inkLock] only. Trashed notes keep theirs. */
    private suspend fun pruneOrphanInk() { com.example.data.NoteLifecycle.pruneOrphanInk(database, CanvasDatabase.get(getApplication())) }
    val canvasDocs: StateFlow<List<CanvasDocEntity>> = canvasDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** False until first-install seeding (if any) has finished, so the UI never shows or edits a half-seeded library. */
    private val _seedSettled = kotlinx.coroutines.flow.MutableStateFlow(false)
    val seedSettled: StateFlow<Boolean> = _seedSettled

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.example.data.DemoSeed.seedIfPending(database, CanvasDatabase.get(application))
            } catch (e: Exception) {
                android.util.Log.w("DemoSeed", "sample content will retry at next start: " + e.javaClass.simpleName)
            } finally {
                _seedSettled.value = true
            }
            // Finish annotation layers of an interrupted restore (journal written with the notes), then heal orphans.
            try {
                inkLock.withLock { com.example.data.NoteLifecycle.applyPendingInk(database, CanvasDatabase.get(application)) }
            } catch (e: Exception) {
                android.util.Log.w("NoteInk", "pending restore ink retry later: " + e.javaClass.simpleName)
            }
            // Heal leftovers of an interrupted delete: annotation layers whose note no longer exists.
            try { inkLock.withLock { pruneOrphanInk() } } catch (e: Exception) {
                android.util.Log.w("NoteInk", "orphan prune skipped: " + e.javaClass.simpleName)
            }
        }
    }

    fun createCanvas(kind: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val mind = kind == CanvasDocEntity.KIND_MINDMAP
            val id = canvasDao.insert(
                CanvasDocEntity(
                    kind = kind,
                    title = if (mind) "Mind map" else "Drawing",
                    content = if (mind) MindMapCodec.encode(MindMapCodec.newMap("")) else "",
                    updatedAt = now
                )
            )
            navigateTo(if (mind) Screen.MindMap(id) else Screen.Drawing(id))
        }
    }

    /**
     * Creates ONE new editable item from a template (only when the user taps a template card).
     * Existing notes, tasks and drawings are never touched.
     */
    fun createFromTemplate(templateId: String) {
        when (templateId) {
            "todo" -> {
                addTask("Plan the week", TaskPriority.HIGH)
                addTask("Reply to messages", TaskPriority.MEDIUM)
                addTask("Buy groceries", TaskPriority.LOW)
                navigateTo(Screen.TodoList)
            }
            "note" -> insertTemplateNote(
                title = "Meeting note",
                emoji = "📝",
                content = "# Meeting note\n\n### Agenda\n- First topic\n- Second topic\n\n### Decisions\n- [ ] Action item\n- [ ] Another action item\n\n### Notes\nWrite here."
            )
            "typewriter" -> {
                getApplication<Application>().getSharedPreferences("omninote_ui", android.content.Context.MODE_PRIVATE).edit()
                    .putBoolean("typewriter_machine", true).apply()
                insertTemplateNote(
                    title = "Letter",
                    emoji = "✉️",
                    content = "<!--omni-style:1,0,0,0,1-->\nDear friend,\n\nThis page is typed on the typewriter paper.\nEvery key you press moves the machine below.\n\nYours,"
                )
            }
            "drawing" -> viewModelScope.launch {
                val strokes = listOf(
                    com.example.ui.canvas.InkStroke(0, 0.008f, listOf(0.2f, 0.62f, 0.2f, 0.4f, 0.4f, 0.26f, 0.6f, 0.4f, 0.6f, 0.62f, 0.2f, 0.62f)),
                    com.example.ui.canvas.InkStroke(0, 0.008f, listOf(0.32f, 0.62f, 0.32f, 0.5f, 0.48f, 0.5f, 0.48f, 0.62f)),
                    com.example.ui.canvas.InkStroke(0xFFF5A623.toInt(), 0.008f, listOf(0.82f, 0.18f, 0.86f, 0.2f, 0.88f, 0.25f, 0.86f, 0.3f, 0.82f, 0.32f, 0.78f, 0.3f, 0.76f, 0.25f, 0.78f, 0.2f, 0.82f, 0.18f)),
                    com.example.ui.canvas.InkStroke(0xFF2E7D32.toInt(), 0.008f, listOf(0.05f, 0.62f, 0.95f, 0.62f))
                )
                val id = canvasDao.insert(
                    CanvasDocEntity(
                        kind = CanvasDocEntity.KIND_DRAWING,
                        title = "Sketch",
                        content = com.example.ui.canvas.DrawingCodec.encode(strokes),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                navigateTo(Screen.Drawing(id))
            }
            "mindmap" -> viewModelScope.launch {
                val m = com.example.ui.canvas.MindMapData(
                    listOf(
                        com.example.ui.canvas.MapNode(0, -1, "Project plan"),
                        com.example.ui.canvas.MapNode(1, 0, "Goals"),
                        com.example.ui.canvas.MapNode(2, 0, "Tasks"),
                        com.example.ui.canvas.MapNode(3, 0, "People"),
                        com.example.ui.canvas.MapNode(4, 0, "Deadlines")
                    ),
                    5
                )
                val id = canvasDao.insert(
                    CanvasDocEntity(
                        kind = CanvasDocEntity.KIND_MINDMAP,
                        title = "Project plan",
                        content = MindMapCodec.encode(m),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                navigateTo(Screen.MindMap(id))
            }
        }
    }

    private fun insertTemplateNote(title: String, emoji: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = repository.insert(NoteEntity(title = title, content = content, emoji = emoji, colorHex = "#202124"))
            if (firestoreSyncRepository.isUserSignedIn()) {
                val saved = repository.getNoteById(id)
                if (saved != null) firestoreSyncRepository.uploadNote(saved)
            }
            viewModelScope.launch(Dispatchers.Main) {
                // Wait until the new note is visible to the editor, otherwise it opens blank.
                kotlinx.coroutines.withTimeoutOrNull(4000L) {
                    allActiveNotes.first { list -> list.any { it.id == id } }
                }
                navigateTo(Screen.Editor(noteId = id))
            }
        }
    }

    fun openCanvas(doc: CanvasDocEntity) {
        navigateTo(if (doc.kind == CanvasDocEntity.KIND_MINDMAP) Screen.MindMap(doc.id) else Screen.Drawing(doc.id))
    }

    fun saveCanvas(id: Long, title: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) { canvasDao.update(id, title, content, System.currentTimeMillis()) }
    }

    fun deleteCanvas(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { canvasDao.delete(id) }
    }

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncTime = MutableStateFlow<Long?>(null)
    val lastSyncTime: StateFlow<Long?> = _lastSyncTime.asStateFlow()

    init {
        // Silent auto-sign-in on startup
        authManager.attemptAutoSignIn(viewModelScope)
        purgeExpiredTrashNow()

        // Observe auth state and trigger auto-sync when user is active
        viewModelScope.launch {
            currentUser.collect { user ->
                refreshConsent()
                if (user != null) {
                    syncWithCloud()
                }
            }
        }
    }

    val allActiveNotes: StateFlow<List<NoteEntity>> = repository.allActiveNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archivedNotes: StateFlow<List<NoteEntity>> = repository.archivedNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedNotes: StateFlow<List<NoteEntity>> = repository.trashedNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- TASK STATE & FLOWS ---
    val allTasks: StateFlow<List<TaskEntity>> = taskRepository.allTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingTasksCount: StateFlow<Int> = taskRepository.pendingTasksCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _taskFilter = MutableStateFlow(TaskFilter.ALL)
    val taskFilter: StateFlow<TaskFilter> = _taskFilter.asStateFlow()

    private val _taskSearchQuery = MutableStateFlow("")
    val taskSearchQuery: StateFlow<String> = _taskSearchQuery.asStateFlow()

    private val _taskSelectedTag = MutableStateFlow<String?>(null)
    val taskSelectedTag: StateFlow<String?> = _taskSelectedTag.asStateFlow()

    val availableTaskTags: StateFlow<List<String>> = allTasks.combine(_taskSearchQuery) { tasks, _ ->
        tasks.mapNotNull { it.tag.takeIf { t -> t.isNotBlank() } }.distinct().sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Aggregated Markdown checklists extracted live from active notes
    val noteChecklists: StateFlow<List<NoteChecklistItem>> = allActiveNotes.combine(_taskSearchQuery) { notes, query ->
        val list = taskRepository.extractChecklistsFromNotes(notes)
        if (query.isBlank()) list
        else list.filter { it.text.contains(query, ignoreCase = true) || it.noteTitle.contains(query, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredTasks: StateFlow<List<TaskEntity>> = combine(
        allTasks,
        _taskFilter,
        _taskSearchQuery,
        _taskSelectedTag
    ) { tasks, filter, query, tag ->
        val trimmed = query.trim()
        val calendar = Calendar.getInstance()
        val startOfToday = calendar.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfToday = startOfToday + 86400000L

        tasks.filter { task ->
            val matchesFilter = when (filter) {
                TaskFilter.ALL -> true
                TaskFilter.PENDING -> !task.isCompleted
                TaskFilter.COMPLETED -> task.isCompleted
                TaskFilter.HIGH_PRIORITY -> task.priority == TaskPriority.HIGH
                TaskFilter.TODAY -> task.dueDateMillis != null && task.dueDateMillis in startOfToday..endOfToday
            }

            val matchesQuery = if (trimmed.isBlank()) true else {
                task.title.contains(trimmed, ignoreCase = true) ||
                task.tag.contains(trimmed, ignoreCase = true) ||
                (task.parentNoteTitle != null && task.parentNoteTitle.contains(trimmed, ignoreCase = true))
            }

            val matchesTag = if (tag == null) true else task.tag.equals(tag, ignoreCase = true)

            matchesFilter && matchesQuery && matchesTag
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI state filters
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _selectedTag = MutableStateFlow<String?>(null)
    val selectedTag = _selectedTag.asStateFlow()

    private val _selectedColor = MutableStateFlow<String?>(null)
    val selectedColor = _selectedColor.asStateFlow()

    private val _searchScope = MutableStateFlow(SearchScope.ALL)
    val searchScope = _searchScope.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.STAGGERED_GRID)
    val viewMode = _viewMode.asStateFlow()

    // Navigation state
    private val _currentScreen = MutableStateFlow<Screen>(Screen.Home)
    val currentScreen = _currentScreen.asStateFlow()

    private val _screenStack = mutableListOf<Screen>()

    // Filtered active notes combining search, tag, color, and searchScope
    val filteredNotes: StateFlow<List<NoteEntity>> = combine(
        allActiveNotes,
        _searchQuery,
        _selectedTag,
        _selectedColor,
        _searchScope
    ) { notes, query, tag, color, scope ->
        val trimmedQuery = query.trim()
        notes.filter { note ->
            val matchesScope = when (scope) {
                SearchScope.ALL -> true
                SearchScope.TITLE_ONLY -> true
                SearchScope.CHECKLISTS -> note.content.contains("- [ ]") || note.content.contains("- [x]") || note.content.contains("- [X]")
                SearchScope.WIKILINKS -> note.extractWikiLinks().isNotEmpty()
                SearchScope.CODE_BLOCKS -> note.content.contains("```")
            }

            val matchesQuery = when {
                trimmedQuery.isBlank() -> true
                scope == SearchScope.TITLE_ONLY -> note.title.contains(trimmedQuery, ignoreCase = true)
                trimmedQuery.startsWith("#") -> {
                    val cleanTag = trimmedQuery.removePrefix("#")
                    note.getTagList().any { it.contains(cleanTag, ignoreCase = true) } ||
                    note.extractInlineTags().any { it.contains(cleanTag, ignoreCase = true) }
                }
                trimmedQuery.startsWith("[[") -> {
                    val cleanLink = trimmedQuery.removePrefix("[[").removeSuffix("]]")
                    note.extractWikiLinks().any { it.contains(cleanLink, ignoreCase = true) }
                }
                trimmedQuery.startsWith("todo:", ignoreCase = true) || trimmedQuery.startsWith("task:", ignoreCase = true) -> {
                    val taskQuery = trimmedQuery.substringAfter(":").trim()
                    (note.content.contains("- [ ]") || note.content.contains("- [x]")) &&
                    (taskQuery.isEmpty() || note.content.contains(taskQuery, ignoreCase = true))
                }
                trimmedQuery.startsWith("code:", ignoreCase = true) -> {
                    val codeQuery = trimmedQuery.substringAfter(":").trim()
                    note.content.contains("```") && (codeQuery.isEmpty() || note.content.contains(codeQuery, ignoreCase = true))
                }
                else -> {
                    note.title.contains(trimmedQuery, ignoreCase = true) ||
                    com.example.ui.components.NoteStyle.strip(note.content).contains(trimmedQuery, ignoreCase = true) ||
                    note.tags.contains(trimmedQuery, ignoreCase = true) ||
                    note.extractWikiLinks().any { it.contains(trimmedQuery, ignoreCase = true) }
                }
            }

            val matchesTag = if (tag == null) true else {
                note.getTagList().any { it.equals(tag, ignoreCase = true) } ||
                note.extractInlineTags().any { it.equals(tag, ignoreCase = true) }
            }

            val matchesColor = if (color == null) true else {
                note.colorHex.equals(color, ignoreCase = true)
            }

            matchesScope && matchesQuery && matchesTag && matchesColor
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Instant search suggestions as user types
    val searchSuggestions: StateFlow<List<SearchSuggestion>> = combine(
        allActiveNotes,
        _searchQuery
    ) { notes, query ->
        val trimmed = query.trim()
        if (trimmed.length < 2) emptyList()
        else {
            notes.filter { note ->
                note.title.contains(trimmed, ignoreCase = true) ||
                com.example.ui.components.NoteStyle.strip(note.content).contains(trimmed, ignoreCase = true)
            }.take(5).map { note ->
                val snippet = if (note.title.contains(trimmed, ignoreCase = true)) {
                    "Title match: ${note.title}"
                } else {
                    val line = com.example.ui.components.NoteStyle.strip(note.content).lines().find { it.contains(trimmed, ignoreCase = true) } ?: ""
                    if (line.length > 60) line.take(57) + "…" else line
                }
                SearchSuggestion(
                    noteId = note.id,
                    title = note.title,
                    emoji = note.emoji,
                    matchedSnippet = snippet
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All available unique tags
    val availableTags: StateFlow<List<String>> = allActiveNotes.combine(_searchQuery) { notes, _ ->
        val tagsSet = mutableSetOf<String>()
        notes.forEach { note ->
            tagsSet.addAll(note.getTagList())
            tagsSet.addAll(note.extractInlineTags())
        }
        tagsSet.filter { it.isNotEmpty() }.sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSearchScope(scope: SearchScope) {
        _searchScope.value = scope
    }

    fun selectTag(tag: String?) {
        _selectedTag.value = if (_selectedTag.value == tag) null else tag
    }

    fun selectColor(color: String?) {
        _selectedColor.value = if (_selectedColor.value == color) null else color
    }

    fun clearAllFilters() {
        _searchQuery.value = ""
        _selectedTag.value = null
        _selectedColor.value = null
        _searchScope.value = SearchScope.ALL
    }

    fun toggleViewMode() {
        _viewMode.value = if (_viewMode.value == ViewMode.STAGGERED_GRID) ViewMode.LIST else ViewMode.STAGGERED_GRID
    }

    fun navigateTo(screen: Screen) {
        if (_currentScreen.value != screen) {
            _screenStack.add(_currentScreen.value)
            _currentScreen.value = screen
        }
    }

    fun navigateBack(): Boolean {
        if (_screenStack.isNotEmpty()) {
            _currentScreen.value = _screenStack.removeAt(_screenStack.size - 1)
            return true
        }
        if (_currentScreen.value !is Screen.Home) {
            _currentScreen.value = Screen.Home
            return true
        }
        return false
    }

    fun signInWithGoogle(activity: Activity, onError: (String) -> Unit) {
        authManager.signInWithGoogle(
            activity = activity,
            scope = viewModelScope,
            onSuccess = {
                syncWithCloud()
            },
            onError = onError
        )
    }

    fun signOutGoogle() {
        authManager.signOut(viewModelScope)
    }

    fun syncWithCloud(onComplete: ((Boolean, String) -> Unit)? = null) {
        if (!firestoreSyncRepository.isUserSignedIn()) {
            onComplete?.invoke(false, "Please sign in first")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            try {
                val result = syncEngine.sync()
                _isSyncing.value = false
                val r = result.getOrNull()
                if (r == null) {
                    onComplete?.invoke(false, result.exceptionOrNull()?.localizedMessage ?: "Sync error")
                } else {
                    _lastSyncTime.value = System.currentTimeMillis()
                    val ok = r.errors.isEmpty()
                    if (!r.uploadAllowed) { onComplete?.invoke(false, "Sync is off for this account. Turn it on in the account dialog."); return@launch }
                    val note = if (!r.crossDeviceDeletes) " Permanent deletes will not reach your other devices yet." else ""
                    onComplete?.invoke(ok, (if (ok) "Synced: ${r.uploaded} up, ${r.downloaded} new, ${r.updatedHere} updated, ${r.keptBoth} kept as copies." else "Sync finished with problems: ${r.errors.first()}.") + note)
                }
            } catch (e: Exception) {
                _isSyncing.value = false
                onComplete?.invoke(false, e.localizedMessage ?: "Sync error")
            }
        }
    }

    fun togglePin(note: NoteEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.togglePin(note)
            if (firestoreSyncRepository.isUserSignedIn()) {
                val updated = repository.getNoteById(note.id)
                if (updated != null) firestoreSyncRepository.uploadNote(updated)
            }
        }
    }

    fun toggleArchive(note: NoteEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleArchive(note)
            if (firestoreSyncRepository.isUserSignedIn()) {
                val updated = repository.getNoteById(note.id)
                if (updated != null) firestoreSyncRepository.uploadNote(updated)
            }
        }
    }

    fun moveToTrash(note: NoteEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.moveToTrash(note)
            if (firestoreSyncRepository.isUserSignedIn()) {
                val updated = repository.getNoteById(note.id)
                if (updated != null) firestoreSyncRepository.uploadNote(updated)
            }
        }
    }

    fun restoreFromTrash(note: NoteEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.restoreFromTrash(note)
            if (firestoreSyncRepository.isUserSignedIn()) {
                val updated = repository.getNoteById(note.id)
                if (updated != null) firestoreSyncRepository.uploadNote(updated)
            }
        }
    }

    fun deletePermanently(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val syncId = repository.getNoteById(id)?.syncId
            inkLock.withLock {
                repository.deletePermanently(id)
                noteInkDao.delete(id)
            }
            if (syncId != null) syncEngine.onPermanentlyDeleted(syncId)
        }
    }

    fun emptyTrash() {
        viewModelScope.launch(Dispatchers.IO) {
            val ids = database.noteDao().getEverything().filter { it.isTrashed }.map { it.syncId }
            inkLock.withLock {
                repository.emptyTrash()
                pruneOrphanInk()
            }
            for (syncId in ids) syncEngine.onPermanentlyDeleted(syncId)
        }
    }

    fun toggleChecklistLine(note: NoteEntity, lineIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleChecklistLine(note, lineIndex)
            if (firestoreSyncRepository.isUserSignedIn()) {
                val updated = repository.getNoteById(note.id)
                if (updated != null) firestoreSyncRepository.uploadNote(updated)
            }
        }
    }

    fun getBacklinksFor(targetTitle: String): List<com.example.data.BacklinkItem> {
        val trimmed = targetTitle.trim().lowercase()
        return allActiveNotes.value.filter { note ->
            if (note.title.trim().lowercase() == trimmed) false
            else note.extractWikiLinks().any { it.trim().lowercase() == trimmed }
        }.map { source ->
            val snippet = source.extractLinksWithMetadata()
                .find { it.targetTitle.trim().lowercase() == trimmed }?.contextSnippet ?: ""
            com.example.data.BacklinkItem(
                sourceNoteId = source.id,
                sourceTitle = source.title,
                sourceEmoji = source.emoji,
                contextSnippet = snippet,
                updatedAt = source.updatedAt
            )
        }
    }

    fun handleWikiLinkClick(title: String) {
        val cleanTitle = title.trim()
        val existing = allActiveNotes.value.find { it.title.equals(cleanTitle, ignoreCase = true) }
        if (existing != null) {
            navigateTo(Screen.Editor(noteId = existing.id))
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                val newNote = NoteEntity(
                    title = cleanTitle,
                    content = "# $cleanTitle\n\nConnected from [[${allActiveNotes.value.firstOrNull()?.title ?: "Vault"}]]\n\n- [ ] Initial task",
                    emoji = "📝",
                    colorHex = "#202124"
                )
                val id = repository.insert(newNote)
                if (firestoreSyncRepository.isUserSignedIn()) {
                    val saved = repository.getNoteById(id)
                    if (saved != null) firestoreSyncRepository.uploadNote(saved)
                }
                viewModelScope.launch(Dispatchers.Main) {
                    navigateTo(Screen.Editor(noteId = id))
                }
            }
        }
    }

    fun openOrCreateDailyNote() {
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date())
        val dailyTitle = "Daily Note - $dateStr"
        val existing = allActiveNotes.value.find { it.title.equals(dailyTitle, ignoreCase = true) }
        if (existing != null) {
            navigateTo(Screen.Editor(noteId = existing.id))
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                val dailyNote = NoteEntity(
                    title = dailyTitle,
                    emoji = "📅",
                    colorHex = "#232938",
                    bannerColor = "#6366F1",
                    tags = "daily,journal",
                    folder = "Journal",
                    content = """
# $dailyTitle 📅

### Daily Priorities
- [ ] Primary milestone
- [ ] Secondary objective
- [ ] 30m reading / study

### Daily Log
> Reflect on key events, insights, and connected pages like [[Welcome to OmniNote]].
                    """.trimIndent()
                )
                val id = repository.insert(dailyNote)
                if (firestoreSyncRepository.isUserSignedIn()) {
                    val saved = repository.getNoteById(id)
                    if (saved != null) firestoreSyncRepository.uploadNote(saved)
                }
                viewModelScope.launch(Dispatchers.Main) {
                    navigateTo(Screen.Editor(noteId = id))
                }
            }
        }
    }

    private class SaveRequest(
        val note: NoteEntity,
        val session: NewNoteSession?,
        val onSaved: ((Long) -> Unit)?
    )

    private val noteSaveCoordinator = NoteSaveCoordinator(repository)

    // Saves run one after another in the order they were requested, so the newest edit is written last.
    private val saveRequests = Channel<SaveRequest>(Channel.UNLIMITED)

    // Not tied to viewModelScope: when the editor/activity closes, onCleared() closes the queue and
    // this loop still writes the saves that were already queued, then ends. Abrupt process death
    // can still lose queued saves.
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        saveScope.launch {
            for (request in saveRequests) {
                val id = noteSaveCoordinator.saveAndTrack(request.note, request.session) ?: continue
                try {
                    if (firestoreSyncRepository.isUserSignedIn()) {
                        val saved = repository.getNoteById(id)
                        if (saved != null) {
                            firestoreSyncRepository.uploadNote(saved)
                        }
                    }
                    request.onSaved?.invoke(id)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("NotesViewModel", "Cloud upload after local save failed", e)
                }
            }
        }
    }

    override fun onCleared() {
        saveRequests.close()
        super.onCleared()
    }

    fun saveNote(
        note: NoteEntity,
        session: NewNoteSession? = null,
        onSaved: ((Long) -> Unit)? = null
    ) {
        session?.markQueued()
        if (saveRequests.trySend(SaveRequest(note, session, onSaved)).isFailure) {
            session?.markFinished(false)
        }
    }

    fun exportVaultJson(): String {
        return runBlocking(Dispatchers.IO) {
            com.example.data.backup.FullBackup.export(database, CanvasDatabase.get(getApplication()), settingsPrefs)
        }
    }

    fun importVaultJson(json: String): Int {
        val count = runBlocking(Dispatchers.IO) {
            if (com.example.data.backup.FullBackup.isFullBackup(json)) {
                com.example.data.backup.FullBackup.restore(database, CanvasDatabase.get(getApplication()), settingsPrefs, json).notesAdded
            } else {
                repository.importVaultFromJson(json)
            }
        }
        // Restore never uploads on its own: the user chooses Sync now.
        return count
    }

    // --- TASK ACTION METHODS ---

    fun setTaskFilter(filter: TaskFilter) {
        _taskFilter.value = filter
    }

    fun setTaskSearchQuery(query: String) {
        _taskSearchQuery.value = query
    }

    fun setTaskSelectedTag(tag: String?) {
        _taskSelectedTag.value = if (_taskSelectedTag.value == tag) null else tag
    }

    fun addTask(
        title: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueDateMillis: Long? = null,
        tag: String = "",
        parentNoteId: Long? = null,
        parentNoteTitle: String? = null
    ) {
        if (title.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            taskRepository.createTask(
                title = title,
                priority = priority,
                dueDateMillis = dueDateMillis,
                tag = tag,
                parentNoteId = parentNoteId,
                parentNoteTitle = parentNoteTitle
            )
        }
    }

    fun toggleTask(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            taskRepository.toggleTask(task)
        }
    }

    fun updateTask(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            taskRepository.updateTask(task)
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            taskRepository.deleteTask(task)
        }
    }

    fun deleteTaskById(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            taskRepository.deleteTaskById(id)
        }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch(Dispatchers.IO) {
            taskRepository.clearCompletedTasks()
        }
    }

    fun importAllNoteChecklists(onComplete: ((Int) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val checklists = taskRepository.extractChecklistsFromNotes(allActiveNotes.value)
            val addedCount = taskRepository.importNoteChecklists(checklists)
            onComplete?.invoke(addedCount)
        }
    }

    fun toggleNoteChecklist(noteId: Long, lineIndex: Int) {
        val note = allActiveNotes.value.find { it.id == noteId } ?: return
        toggleChecklistLine(note, lineIndex)
    }
}
