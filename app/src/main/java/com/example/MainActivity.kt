package com.example

import com.example.tr
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.NoteEntity
import com.example.ui.graph.GraphViewScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.TodoListScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.NotesViewModel
import com.example.ui.viewmodel.Screen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppLang.init(this)
        com.example.ui.AppearancePrefs.init(this)
        setContent {
            // Dark mode choice: System follows the phone, Light/Dark override it for the whole app.
            val sysCfg = androidx.compose.ui.platform.LocalConfiguration.current
            val mode = com.example.ui.AppearancePrefs.themeMode
            val cfg = androidx.compose.runtime.remember(sysCfg, mode) {
                android.content.res.Configuration(sysCfg).also {
                    val night = when (mode) {
                        com.example.ui.AppearancePrefs.THEME_LIGHT -> android.content.res.Configuration.UI_MODE_NIGHT_NO
                        com.example.ui.AppearancePrefs.THEME_DARK -> android.content.res.Configuration.UI_MODE_NIGHT_YES
                        else -> it.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
                    }
                    it.uiMode = (it.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or night
                }
            }
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalConfiguration provides cfg,
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    baseDensity.density,
                    baseDensity.fontScale * com.example.ui.AppearancePrefs.fontFactor
                ),
                androidx.compose.ui.platform.LocalLayoutDirection provides
                    (if (AppLang.isRtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr)
            ) {
                MyApplicationTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        LaunchAnimation { OmniNoteApp() }
                    }
                }
            }
        }
    }

    override fun finish() {
        super.finish()
        // Short fade when the app closes (no extra waiting).
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, android.R.anim.fade_out)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, android.R.anim.fade_out)
        }
    }
}

/**
 * Short launch animation: the app content fades and scales in while the app icon
 * overlay fades out. The app loads underneath, so it does not add a waiting screen.
 */
@Composable
fun LaunchAnimation(content: @Composable () -> Unit) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val alpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "LaunchContentAlpha"
    )
    val scale by animateFloatAsState(
        targetValue = if (started) 1f else 0.96f,
        animationSpec = tween(durationMillis = 350),
        label = "LaunchContentScale"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (started) 0f else 1f,
        animationSpec = tween(durationMillis = 400, delayMillis = 100),
        label = "LaunchOverlayAlpha"
    )
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().graphicsLayer(alpha = alpha, scaleX = scale, scaleY = scale)) {
            content()
        }
        if (overlayAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(alpha = overlayAlpha)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_fg),
                    contentDescription = null,
                    modifier = Modifier.size(160.dp)
                )
            }
        }
    }
}

@Composable
fun OmniNoteApp(viewModel: NotesViewModel = viewModel()) {
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    LaunchedEffect(currentScreen) { if (currentScreen !is Screen.Editor) com.example.data.EditorSessionStore.clear() }
    val allActiveNotes by viewModel.allActiveNotes.collectAsStateWithLifecycle()
    val filteredNotes by viewModel.filteredNotes.collectAsStateWithLifecycle()
    val archivedNotes by viewModel.archivedNotes.collectAsStateWithLifecycle()
    val trashedNotes by viewModel.trashedNotes.collectAsStateWithLifecycle()
    val availableTags by viewModel.availableTags.collectAsStateWithLifecycle()
    val selectedTag by viewModel.selectedTag.collectAsStateWithLifecycle()
    val selectedColor by viewModel.selectedColor.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchScope by viewModel.searchScope.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastSyncTime by viewModel.lastSyncTime.collectAsStateWithLifecycle()
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val pendingTasksCount by viewModel.pendingTasksCount.collectAsStateWithLifecycle()
    val filteredTasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val taskFilter by viewModel.taskFilter.collectAsStateWithLifecycle()
    val taskSearchQuery by viewModel.taskSearchQuery.collectAsStateWithLifecycle()
    val taskSelectedTag by viewModel.taskSelectedTag.collectAsStateWithLifecycle()
    val availableTaskTags by viewModel.availableTaskTags.collectAsStateWithLifecycle()
    val noteChecklists by viewModel.noteChecklists.collectAsStateWithLifecycle()
    val canvasDocs by viewModel.canvasDocs.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    BackHandler(enabled = currentScreen !is Screen.Home) {
        viewModel.navigateBack()
    }

    val seedSettled by viewModel.seedSettled.collectAsStateWithLifecycle()
    if (!seedSettled) {
        Box(modifier = androidx.compose.ui.Modifier.fillMaxSize())
        return
    }

    Box(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
    Crossfade(targetState = currentScreen, label = "ScreenTransition") { screen ->
        when (screen) {
            is Screen.Home, is Screen.Archive, is Screen.Trash -> {
                val displayNotes = when (screen) {
                    is Screen.Archive -> archivedNotes
                    is Screen.Trash -> trashedNotes
                    else -> filteredNotes
                }

                HomeScreen(
                    canvasDocs = canvasDocs,
                    onOpenCanvas = { viewModel.openCanvas(it) },
                    onCreateCanvas = { viewModel.createCanvas(it) },
                    onCreateFromTemplate = { viewModel.createFromTemplate(it) },
                    notes = displayNotes,
                    allActiveNotesCount = allActiveNotes.size,
                    archivedNotesCount = archivedNotes.size,
                    trashedNotesCount = trashedNotes.size,
                    pendingTasksCount = pendingTasksCount,
                    availableTags = availableTags,
                    selectedTag = selectedTag,
                    selectedColor = selectedColor,
                    searchQuery = searchQuery,
                    viewMode = viewMode,
                    currentScreen = screen,
                    onSelectNote = { noteId ->
                        viewModel.navigateTo(Screen.Editor(noteId = noteId))
                    },
                    onCreateNote = {
                        viewModel.navigateTo(Screen.Editor(noteId = null))
                    },
                    onCreateDailyNote = {
                        viewModel.openOrCreateDailyNote()
                    },
                    onTogglePin = { note ->
                        viewModel.togglePin(note)
                    },
                    onToggleArchive = { note ->
                        viewModel.toggleArchive(note)
                    },
                    onDeleteNote = { note ->
                        if (screen is Screen.Trash) {
                            viewModel.deletePermanently(note.id)
                        } else {
                            viewModel.moveToTrash(note)
                        }
                    },
                    onSearchChange = { query ->
                        viewModel.setSearchQuery(query)
                    },
                    searchScope = searchScope,
                    suggestions = searchSuggestions,
                    onScopeChange = { scope ->
                        viewModel.setSearchScope(scope)
                    },
                    onClearAllFilters = {
                        viewModel.clearAllFilters()
                    },
                    onSelectTag = { tag ->
                        viewModel.selectTag(tag)
                    },
                    onSelectColor = { color ->
                        viewModel.selectColor(color)
                    },
                    onToggleViewMode = {
                        viewModel.toggleViewMode()
                    },
                    onOpenGraph = {
                        viewModel.navigateTo(Screen.Graph())
                    },
                    onNavigateScreen = { targetScreen ->
                        viewModel.navigateTo(targetScreen)
                    },
                    onExportVault = {
                        viewModel.exportVaultJson()
                    },
                    onImportVault = { json ->
                        viewModel.importVaultJson(json)
                    },
                    currentUser = currentUser,
                    isSyncing = isSyncing,
                    lastSyncTime = lastSyncTime,
                    onSignInWithGoogle = { activity ->
                        viewModel.signInWithGoogle(activity) { errorMsg ->
                            android.widget.Toast.makeText(context, tr(errorMsg), android.widget.Toast.LENGTH_LONG).show()
                        }
                    },
                    onSignOutGoogle = {
                        viewModel.signOutGoogle()
                    },
                    onSyncNow = {
                        viewModel.syncWithCloud { success, msg ->
                            android.widget.Toast.makeText(context, tr(msg), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            is Screen.Editor -> {
                // A new note keeps its save session across an activity recreate, so the editor reopens the row it saved.
                val newNoteSession = remember(screen) { com.example.data.EditorSessionStore.sessionFor(screen, currentUser?.uid) }
                val restoredRowId = remember(screen) { if (screen.noteId == null) newNoteSession.rowId else 0L }
                val note = remember(screen.noteId, restoredRowId, allActiveNotes, archivedNotes, trashedNotes) {
                    val wanted = screen.noteId ?: restoredRowId.takeIf { it != 0L }
                    if (wanted != null) {
                        allActiveNotes.find { it.id == wanted }
                            ?: archivedNotes.find { it.id == wanted }
                            ?: trashedNotes.find { it.id == wanted }
                    } else null
                }

                val backlinks = remember(note?.title, allActiveNotes) {
                    if (note != null && note.title.isNotBlank()) {
                        viewModel.getBacklinksFor(note.title)
                    } else emptyList()
                }

                // A saved new note must not show an editable empty editor while its row loads after a recreate
                // (it would autosave empty content over the row). Show a loading state with Back instead.
                var slow by remember(screen) { mutableStateOf(false) }
                LaunchedEffect(screen) { kotlinx.coroutines.delay(3000); slow = true }
                val gate = com.example.data.editorGate(screen.noteId, restoredRowId, note != null)
                if (gate == com.example.data.EditorGate.Loading) {
                    androidx.compose.foundation.layout.Column(
                        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                    ) {
                        androidx.compose.material3.CircularProgressIndicator()
                        if (slow) {
                            androidx.compose.material3.Text(tr("Still opening your note."))
                            androidx.compose.material3.Button(onClick = { viewModel.navigateBack() }) { androidx.compose.material3.Text("Back") }
                        }
                    }
                } else {
                    // Ink annotation layer of this note: null until loaded, "" when it has none.
                    val inkJson by androidx.compose.runtime.produceState<String?>(null, note?.id) {
                        value = null
                        val id = note?.id ?: 0L
                        value = if (id == 0L) "" else viewModel.loadNoteInk(id)
                    }
                    NoteEditorScreen(
                        noteInkJson = inkJson,
                        onSaveNoteInk = { id, json -> viewModel.saveNoteInk(id, json) },
                        initialNote = note,
                        allNotes = allActiveNotes,
                        backlinks = backlinks,
                        onSaveNote = { noteToSave ->
                            viewModel.saveNote(noteToSave, newNoteSession)
                        },
                        saveStatus = newNoteSession.status.collectAsState().value,
                        onDeleteNote = { noteToDelete ->
                            viewModel.moveToTrash(noteToDelete)
                        },
                        onTogglePin = { noteToToggle ->
                            viewModel.togglePin(noteToToggle)
                        },
                        onToggleArchive = { noteToToggle ->
                            viewModel.toggleArchive(noteToToggle)
                        },
                        onWikiLinkClick = { title ->
                            viewModel.handleWikiLinkClick(title)
                        },
                        onBack = {
                            viewModel.navigateBack()
                        },
                        onOpenInGraph = { noteId ->
                            viewModel.navigateTo(Screen.Graph(focusNoteId = noteId))
                        }
                    )
                }
            }

            is Screen.Graph -> {
                GraphViewScreen(
                    notes = allActiveNotes,
                    initialFocusNoteId = screen.focusNoteId,
                    onSelectNote = { noteId ->
                        viewModel.navigateTo(Screen.Editor(noteId = noteId))
                    },
                    onBack = {
                        viewModel.navigateBack()
                    },
                    canvasDocs = canvasDocs,
                    onOpenCanvas = { id, kind ->
                        viewModel.navigateTo(
                            if (kind == com.example.data.CanvasDocEntity.KIND_MINDMAP) Screen.MindMap(id) else Screen.Drawing(id)
                        )
                    }
                )
            }

            is Screen.Drawing -> {
                val doc = canvasDocs.find { it.id == screen.id }
                if (doc != null) {
                    androidx.compose.runtime.key(screen.id) {
                        com.example.ui.canvas.DrawingScreen(
                            initialJson = doc.content,
                            onSave = { json -> viewModel.saveCanvas(doc.id, doc.title, json) },
                            onClose = { isEmpty ->
                                if (isEmpty) viewModel.deleteCanvas(doc.id)
                                viewModel.navigateBack()
                            },
                            onDelete = {
                                viewModel.deleteCanvas(doc.id)
                                viewModel.navigateBack()
                            }
                        )
                    }
                }
            }

            is Screen.MindMap -> {
                val doc = canvasDocs.find { it.id == screen.id }
                if (doc != null) {
                    androidx.compose.runtime.key(screen.id) {
                        com.example.ui.canvas.MindMapScreen(
                            initialJson = doc.content,
                            onSave = { title, json -> viewModel.saveCanvas(doc.id, title, json) },
                            onClose = { viewModel.navigateBack() },
                            onDelete = {
                                viewModel.deleteCanvas(doc.id)
                                viewModel.navigateBack()
                            }
                        )
                    }
                }
            }

            is Screen.Alarms -> {
                com.example.alarms.AlarmsScreen(onBack = { viewModel.navigateBack() })
            }

            is Screen.TodoList -> {
                TodoListScreen(
                    tasks = filteredTasks,
                    allTasksCount = allTasks.size,
                    pendingTasksCount = pendingTasksCount,
                    currentFilter = taskFilter,
                    searchQuery = taskSearchQuery,
                    selectedTag = taskSelectedTag,
                    availableTags = availableTaskTags,
                    noteChecklists = noteChecklists,
                    allNotes = allActiveNotes,
                    onToggleTask = { task ->
                        viewModel.toggleTask(task)
                    },
                    onDeleteTask = { task ->
                        viewModel.deleteTask(task)
                    },
                    onClearCompleted = {
                        viewModel.clearCompletedTasks()
                    },
                    onAddTask = { title, priority, dueDate, tag, parentNoteId, parentNoteTitle ->
                        viewModel.addTask(title, priority, dueDate, tag, parentNoteId, parentNoteTitle)
                    },
                    onSetFilter = { filter ->
                        viewModel.setTaskFilter(filter)
                    },
                    onSearchChange = { query ->
                        viewModel.setTaskSearchQuery(query)
                    },
                    onSelectTag = { tag ->
                        viewModel.setTaskSelectedTag(tag)
                    },
                    onToggleNoteChecklist = { noteId, lineIndex ->
                        viewModel.toggleNoteChecklist(noteId, lineIndex)
                    },
                    onImportAllChecklists = {
                        viewModel.importAllNoteChecklists { count ->
                            android.widget.Toast.makeText(context, tr("Imported $count task(s) from notes"), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onOpenNote = { noteId ->
                        viewModel.navigateTo(Screen.Editor(noteId = noteId))
                    },
                    onOpenDrawer = {
                        viewModel.navigateTo(Screen.Home)
                    },
                    onBack = {
                        viewModel.navigateBack()
                    }
                )
            }
        }
    }
    if (com.example.ui.AppearancePrefs.settingsOpen) {
        BackHandler { com.example.ui.AppearancePrefs.closeSettings() }
        Surface(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
            com.example.ui.screens.SettingsScreen(
                currentUser = currentUser,
                isSyncing = isSyncing,
                lastSyncTime = lastSyncTime,
                onOpenBackupAndSync = { com.example.ui.AppearancePrefs.requestSync() },
                onBack = { com.example.ui.AppearancePrefs.closeSettings() }
            )
        }
    }
    }
}
