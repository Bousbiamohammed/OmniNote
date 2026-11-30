package com.example.data.backup

import android.content.SharedPreferences
import androidx.room.withTransaction
import com.example.data.AppDatabase
import com.example.data.CanvasDatabase
import com.example.data.CanvasDocEntity
import com.example.data.NoteEntity
import com.example.data.NoteInkEntity
import com.example.data.NoteLinkEntity
import com.example.data.TaskEntity
import com.example.data.TaskPriority
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** The backup text is damaged, incomplete or not one of ours. Nothing was written when this is thrown. */
class BackupFormatException(message: String) : Exception(message)

data class RestoreResult(
    val notesAdded: Int,
    val notesAlreadyPresent: Int,
    val tasksAdded: Int,
    val tasksAlreadyPresent: Int,
    val linksAdded: Int,
    val canvasAdded: Int,
    val canvasAlreadyPresent: Int,
    val settingsApplied: Int,
    val warnings: List<String>
)

/**
 * Complete local backup: notes (all states, original ids kept inside the file), tasks, links, drawings and
 * mind maps, and the UI preferences (styles, defaults). It never contains account data, sign-in tokens,
 * sync consent or the Firestore state. Restore is a merge: it only adds what is missing, never edits or deletes
 * what is already on the phone, and checks the whole file before it writes anything.
 */
object FullBackup {
    const val VERSION = 2
    const val KIND = "omninote-full-backup"

    /**
     * Only these known UI preferences are exported or restored, each with its expected type ("b" boolean, "i" int).
     * An allowlist, not a denylist: a key added later (a token, a consent flag, anything) is never included until
     * someone lists it here on purpose. Restore applies the same list to the file, so a hand-edited backup cannot
     * set other preferences (for example the 30-day trash switch or sync consent). One-shot flags such as
     * typewriter_new_note are not listed. When new UI preferences ship (writing styles, fonts), add them here.
     */
    val ALLOWED_SETTINGS: Map<String, String> = mapOf(
        "typewriter_machine" to "b",
        "typewriter_dark" to "b",
        "typewriter_sound" to "b",
        "typewriter_paper" to "i"
    )

    /** Largest backup text accepted on restore (guards memory); about 64 MB. */
    const val MAX_CHARS = 64 * 1024 * 1024

    /** Fully parses and validates a backup without writing anything. Throws BackupFormatException. */
    fun verify(text: String): Int = parse(text).notes.size

    fun isFullBackup(text: String): Boolean = try {
        val o = JSONObject(text)
        o.optString("kind") == KIND && o.optInt("version") == VERSION
    } catch (_: Exception) { false }

    // ------------------------------------------------------------------ export

    suspend fun export(db: AppDatabase, canvas: CanvasDatabase, prefs: SharedPreferences?): String {
        val notes = db.noteDao().getAllNotesForExport()
        val tasks = db.taskDao().getAllTasksList()
        val links = db.noteDao().getAllLinksForBackup()
        val canvases = canvas.dao().allForBackup()
        // Ink annotations are keyed by the note's sync id (stable across restores), never by its local row id.
        val syncIdByNoteId = notes.associate { it.id to it.syncId }
        val inks = canvas.noteInkDao().allForBackup().filter { it.noteId in syncIdByNoteId }
        val settings = JSONObject()
        prefs?.all?.forEach { (k, v) ->
            val want = ALLOWED_SETTINGS[k] ?: return@forEach
            val e = JSONObject()
            when (v) {
                is Boolean -> { if (want != "b") return@forEach; e.put("t", "b"); e.put("v", v) }
                is Int -> { if (want != "i") return@forEach; e.put("t", "i"); e.put("v", v) }
                else -> return@forEach
            }
            settings.put(k, e)
        }
        val root = JSONObject()
        root.put("vaultName", "OmniNote Vault")
        root.put("kind", KIND)
        root.put("version", VERSION)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("counts", JSONObject().put("notes", notes.size).put("tasks", tasks.size)
            .put("links", links.size).put("canvases", canvases.size).put("settings", settings.length()))
        root.put("notes", JSONArray().also { a -> notes.forEach { a.put(noteJson(it)) } })
        root.put("tasks", JSONArray().also { a -> tasks.forEach { a.put(taskJson(it)) } })
        root.put("links", JSONArray().also { a -> links.forEach { a.put(linkJson(it)) } })
        root.put("canvases", JSONArray().also { a -> canvases.forEach { a.put(canvasJson(it)) } })
        root.put("noteInk", JSONArray().also { a ->
            inks.forEach { a.put(JSONObject().put("noteSyncId", syncIdByNoteId.getValue(it.noteId)).put("content", it.content).put("updatedAt", it.updatedAt)) }
        })
        root.getJSONObject("counts").put("noteInk", inks.size)
        root.put("settings", settings)
        return root.toString(2)
    }

    private fun noteJson(n: NoteEntity) = JSONObject()
        .put("id", n.id).put("syncId", n.syncId).put("title", n.title).put("content", n.content)
        .put("emoji", n.emoji).put("colorHex", n.colorHex).put("bannerColor", n.bannerColor ?: JSONObject.NULL)
        .put("isPinned", n.isPinned).put("isArchived", n.isArchived).put("isTrashed", n.isTrashed)
        .put("tags", n.tags).put("folder", n.folder).put("createdAt", n.createdAt).put("updatedAt", n.updatedAt)
        .put("trashedAt", n.trashedAt ?: JSONObject.NULL)

    private fun taskJson(t: TaskEntity) = JSONObject()
        .put("id", t.id).put("title", t.title).put("isCompleted", t.isCompleted).put("priority", t.priority.name)
        .put("dueDateMillis", t.dueDateMillis ?: JSONObject.NULL).put("tag", t.tag)
        .put("parentNoteId", t.parentNoteId ?: JSONObject.NULL).put("parentNoteTitle", t.parentNoteTitle ?: JSONObject.NULL)
        .put("createdAt", t.createdAt).put("completedAt", t.completedAt ?: JSONObject.NULL)

    private fun linkJson(l: NoteLinkEntity) = JSONObject()
        .put("linkId", l.linkId).put("sourceNoteId", l.sourceNoteId).put("targetTitle", l.targetTitle)
        .put("targetNoteId", l.targetNoteId ?: JSONObject.NULL).put("alias", l.alias ?: JSONObject.NULL)
        .put("contextSnippet", l.contextSnippet).put("createdAt", l.createdAt)

    private fun canvasJson(c: CanvasDocEntity) = JSONObject()
        .put("id", c.id).put("kind", c.kind).put("title", c.title).put("content", c.content).put("updatedAt", c.updatedAt)

    // ------------------------------------------------------------------ parse + validate (no writes)

    internal class Parsed(
        val notes: List<NoteEntity>, val tasks: List<TaskEntity>, val links: List<NoteLinkEntity>,
        val canvases: List<CanvasDocEntity>, val settings: Map<String, Pair<String, Any>>,
        /** Optional section (older backups have none): annotation layers as (note sync id, content, updatedAt). */
        val noteInk: List<Triple<String, String, Long>> = emptyList()
    )

    private fun JSONObject.longOrNull(k: String): Long? = if (!has(k) || isNull(k)) null else getLong(k)
    private fun JSONObject.strOrNull(k: String): String? = if (!has(k) || isNull(k)) null else getString(k)

    internal fun parse(text: String): Parsed {
        if (text.length > MAX_CHARS) throw BackupFormatException("Backup file is too large")
        try {
            val root = JSONObject(text)
            if (root.optString("kind") != KIND || root.optInt("version") != VERSION) throw BackupFormatException("Not an OmniNote full backup")
            val notesA = root.getJSONArray("notes"); val tasksA = root.getJSONArray("tasks")
            val linksA = root.getJSONArray("links"); val canvasA = root.getJSONArray("canvases")
            val settingsO = root.getJSONObject("settings")
            val counts = root.getJSONObject("counts")
            fun need(name: String, got: Int) { if (counts.getInt(name) != got) throw BackupFormatException("Backup is incomplete: $name says ${counts.getInt(name)} but has $got") }
            need("notes", notesA.length()); need("tasks", tasksA.length()); need("links", linksA.length())
            need("canvases", canvasA.length()); need("settings", settingsO.length())

            val notes = (0 until notesA.length()).map { i ->
                val o = notesA.getJSONObject(i)
                val sync = o.getString("syncId")
                if (sync.isBlank()) throw BackupFormatException("A note has no sync id")
                NoteEntity(
                    id = o.getLong("id"), title = o.getString("title"), content = o.getString("content"),
                    emoji = o.getString("emoji"), colorHex = o.getString("colorHex"), bannerColor = o.strOrNull("bannerColor"),
                    isPinned = o.getBoolean("isPinned"), isArchived = o.getBoolean("isArchived"), isTrashed = o.getBoolean("isTrashed"),
                    tags = o.getString("tags"), folder = o.getString("folder"),
                    createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"),
                    trashedAt = o.longOrNull("trashedAt"), syncId = sync
                )
            }
            if (notes.map { it.id }.toSet().size != notes.size) throw BackupFormatException("Duplicate note ids in backup")
            if (notes.map { it.syncId }.toSet().size != notes.size) throw BackupFormatException("Duplicate note sync ids in backup")
            val noteIds = notes.map { it.id }.toSet()

            val tasks = (0 until tasksA.length()).map { i ->
                val o = tasksA.getJSONObject(i)
                val pr = try { TaskPriority.valueOf(o.getString("priority")) } catch (_: Exception) { throw BackupFormatException("A task has an unknown priority") }
                TaskEntity(
                    id = o.getLong("id"), title = o.getString("title"), isCompleted = o.getBoolean("isCompleted"), priority = pr,
                    dueDateMillis = o.longOrNull("dueDateMillis"), tag = o.getString("tag"),
                    parentNoteId = o.longOrNull("parentNoteId"), parentNoteTitle = o.strOrNull("parentNoteTitle"),
                    createdAt = o.getLong("createdAt"), completedAt = o.longOrNull("completedAt")
                )
            }
            val links = (0 until linksA.length()).map { i ->
                val o = linksA.getJSONObject(i)
                val src = o.getLong("sourceNoteId")
                if (src !in noteIds) throw BackupFormatException("A link points to a note that is not in the backup")
                NoteLinkEntity(
                    linkId = o.getLong("linkId"), sourceNoteId = src, targetTitle = o.getString("targetTitle"),
                    targetNoteId = o.longOrNull("targetNoteId"), alias = o.strOrNull("alias"),
                    contextSnippet = o.getString("contextSnippet"), createdAt = o.getLong("createdAt")
                )
            }
            val canvases = (0 until canvasA.length()).map { i ->
                val o = canvasA.getJSONObject(i)
                val kind = o.getString("kind")
                if (kind != CanvasDocEntity.KIND_DRAWING && kind != CanvasDocEntity.KIND_MINDMAP) throw BackupFormatException("A drawing has an unknown kind")
                val content = o.getString("content")
                try { JSONObject(content) } catch (_: Exception) { throw BackupFormatException("A drawing or mind map is damaged") }
                CanvasDocEntity(id = o.getLong("id"), kind = kind, title = o.getString("title"), content = content, updatedAt = o.getLong("updatedAt"))
            }
            val settings = LinkedHashMap<String, Pair<String, Any>>()
            for (k in settingsO.keys()) {
                val e = settingsO.getJSONObject(k)
                val v: Any = when (val t = e.getString("t")) {
                    "b" -> e.getBoolean("v"); "i" -> e.getInt("v"); "l" -> e.getLong("v")
                    "f" -> e.getDouble("v").toFloat(); "s" -> e.getString("v")
                    else -> throw BackupFormatException("Unknown setting type $t")
                }
                settings[k] = e.getString("t") to v
            }
            // Optional "noteInk" section: absent in older backups. When present it must be complete and well formed.
            val syncIds = notes.map { it.syncId }.toSet()
            val noteInk = if (root.has("noteInk")) {
                val inkA = root.getJSONArray("noteInk")
                if (counts.has("noteInk")) need("noteInk", inkA.length())
                (0 until inkA.length()).map { i ->
                    val o = inkA.getJSONObject(i)
                    val sync = o.getString("noteSyncId")
                    if (sync !in syncIds) throw BackupFormatException("An annotation points to a note that is not in the backup")
                    val content = o.getString("content")
                    try { JSONObject(content) } catch (_: Exception) { throw BackupFormatException("An annotation layer is damaged") }
                    Triple(sync, content, o.getLong("updatedAt"))
                }.also { l -> if (l.map { it.first }.toSet().size != l.size) throw BackupFormatException("Duplicate annotation layers in backup") }
            } else emptyList()
            return Parsed(notes, tasks, links, canvases, settings, noteInk)
        } catch (e: BackupFormatException) {
            throw e
        } catch (e: Exception) {
            throw BackupFormatException("Backup could not be read: ${e.javaClass.simpleName}")
        }
    }

    // ------------------------------------------------------------------ restore (merge, validate first)

    /** Test hook: runs after the notes were written and before annotations are restored, while the lifecycle lock is held. */
    internal var afterNotesWrittenForTest: (suspend () -> Unit)? = null

    /** The whole restore holds the note lifecycle lock, so no note delete or ink save can interleave with it. */
    suspend fun restore(
        db: AppDatabase, canvas: CanvasDatabase, prefs: SharedPreferences?, text: String,
        failAfterCanvasForTest: Boolean = false
    ): RestoreResult = com.example.data.NoteLifecycle.lock.withLock {
        restoreLocked(db, canvas, prefs, text, failAfterCanvasForTest)
    }

    private suspend fun restoreLocked(
        db: AppDatabase, canvas: CanvasDatabase, prefs: SharedPreferences?, text: String,
        failAfterCanvasForTest: Boolean
    ): RestoreResult {
        val p = parse(text) // throws before any write
        val warnings = mutableListOf<String>()
        // Finish annotation layers left over from an earlier interrupted restore before this one starts.
        try { com.example.data.NoteLifecycle.applyPendingInk(db, canvas) } catch (_: Exception) { }

        // Canvas first (separate database file). If the notes part fails afterwards, these rows are removed again.
        val cdao = canvas.dao()
        val existingCanvas = cdao.allForBackup().map { Triple(it.kind, it.title, it.content) }.toHashSet()
        val newCanvasIds = mutableListOf<Long>()
        var canvasPresent = 0
        canvas.withTransaction {
            for (c in p.canvases) {
                if (Triple(c.kind, c.title, c.content) in existingCanvas) { canvasPresent++; continue }
                newCanvasIds += cdao.insert(c.copy(id = 0))
            }
        }
        try {
            if (failAfterCanvasForTest) throw IllegalStateException("test failure")
            val inkBySync = p.noteInk.associateBy { it.first }
            val r = db.withTransaction {
                val nd = db.noteDao(); val td = db.taskDao()
                val idMap = HashMap<Long, Long>()
                val newlyAdded = HashSet<Long>()
                val pendingInk = mutableListOf<com.example.data.RestoreInkPendingEntity>()
                val nowMs = System.currentTimeMillis()
                var added = 0; var present = 0
                for (n in p.notes) {
                    val existing = nd.getBySyncId(n.syncId)
                    if (existing != null) { idMap[n.id] = existing.id; present++; continue }
                    val newId = nd.insertNoteIgnore(n.copy(id = 0))
                    if (newId < 0) throw BackupFormatException("A note could not be added (id collision)")
                    idMap[n.id] = newId; newlyAdded += n.id; added++
                    // Provenance for the annotation layer: same transaction as the insert, real generated id.
                    inkBySync[n.syncId]?.let { ink ->
                        pendingInk += com.example.data.RestoreInkPendingEntity(
                            noteId = newId, syncId = n.syncId, fp = com.example.data.NoteLifecycle.contentFingerprint(n.content),
                            inkContent = ink.second, inkUpdatedAt = ink.third, createdAt = nowMs
                        )
                    }
                }
                val haveTasks = td.getAllTasksList().map { Triple(it.title, it.createdAt, it.parentNoteTitle) }.toHashSet()
                var tAdded = 0; var tPresent = 0
                for (t in p.tasks) {
                    if (Triple(t.title, t.createdAt, t.parentNoteTitle) in haveTasks) { tPresent++; continue }
                    val parent = t.parentNoteId?.let { idMap[it] }
                    if (t.parentNoteId != null && parent == null) warnings += "A task lost its note link (note not in backup)"
                    td.insertTask(t.copy(id = 0, parentNoteId = parent)); tAdded++
                }
                var lAdded = 0
                val newLinks = p.links.filter { it.sourceNoteId in newlyAdded }.map {
                    NoteLinkEntity(
                        linkId = 0, sourceNoteId = idMap.getValue(it.sourceNoteId), targetTitle = it.targetTitle,
                        targetNoteId = it.targetNoteId?.let { id -> idMap[id] }, alias = it.alias,
                        contextSnippet = it.contextSnippet, createdAt = it.createdAt
                    )
                }
                if (newLinks.isNotEmpty()) { nd.insertLinks(newLinks); lAdded = newLinks.size }
                if (pendingInk.isNotEmpty()) db.restoreInkPendingDao().insertAll(pendingInk)
                listOf(added, present, tAdded, tPresent, lAdded)
            }
            // Annotation layers: attached from the journal written with the notes (only notes this restore inserted).
            afterNotesWrittenForTest?.invoke()
            try {
                val rep = com.example.data.NoteLifecycle.applyPendingInk(db, canvas)
                if (rep.failedKept > 0) warnings += "${rep.failedKept} annotation layer(s) could not be attached yet; they will be retried when the app starts"
                if (rep.notAttached > 0) warnings += "${rep.notAttached} annotation layer(s) were not attached (note changed or already annotated)"
            } catch (e: Exception) {
                warnings += "Annotations could not be restored yet (${e.javaClass.simpleName}); they will be retried when the app starts"
            }
            var applied = 0
            var skippedSettings = 0
            if (prefs != null) {
                val ed = prefs.edit()
                for ((k, tv) in p.settings) {
                    if (ALLOWED_SETTINGS[k] != tv.first) { skippedSettings++; continue } // unknown key or wrong type: ignored
                    if (prefs.contains(k)) continue // never overwrite what the user already set on this phone
                    when (tv.first) {
                        "b" -> ed.putBoolean(k, tv.second as Boolean); "i" -> ed.putInt(k, tv.second as Int)
                        else -> continue
                    }
                    applied++
                }
                ed.apply()
                if (skippedSettings > 0) warnings += "$skippedSettings setting(s) in the file were ignored (not on the allowed list)"
            }
            return RestoreResult(r[0], r[1], r[2], r[3], r[4], newCanvasIds.size, canvasPresent, applied, warnings)
        } catch (e: Throwable) {
            // Undo only what this restore added to the drawings database.
            if (newCanvasIds.isNotEmpty()) canvas.withTransaction { newCanvasIds.forEach { cdao.delete(it) } }
            throw e
        }
    }
}
