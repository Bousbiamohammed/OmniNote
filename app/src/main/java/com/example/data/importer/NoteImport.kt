package com.example.data.importer

import com.example.data.NoteEntity
import com.example.ui.components.NoteStyle
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone

/** One note read from a file, before it is saved. */
data class ImportedNote(
    val title: String,
    val content: String,
    val tags: List<String> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false
)

/** The formats we really parse. Anything else is reported as unsupported, never guessed. */
enum class ImportFormat(val label: String) {
    OMNINOTE_JSON("OmniNote backup (.json)"),
    KEEP_JSON("Google Keep Takeout note (.json)"),
    EVERNOTE_ENEX("Evernote export (.enex)"),
    MARKDOWN("Markdown or text (.md, .markdown, .txt)")
}

data class FileImportResult(val fileName: String, val notes: List<ImportedNote>, val error: String? = null)

object NoteImport {
    const val MAX_FILE_CHARS = 5_000_000

    fun formatFor(fileName: String, text: String): ImportFormat? {
        val lower = fileName.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".enex") -> ImportFormat.EVERNOTE_ENEX
            lower.endsWith(".json") -> {
                val t = text.trimStart()
                when {
                    t.startsWith("{") && t.contains("\"notes\"") && t.contains("\"vaultName\"") -> ImportFormat.OMNINOTE_JSON
                    t.startsWith("{") && (t.contains("textContent") || t.contains("listContent") || t.contains("userEditedTimestampUsec")) -> ImportFormat.KEEP_JSON
                    else -> null
                }
            }
            lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".txt") -> ImportFormat.MARKDOWN
            else -> null
        }
    }

    /** Reads one file. Never throws: a bad file becomes a result with an error and no notes. */
    fun parse(fileName: String, text: String): FileImportResult {
        if (text.length > MAX_FILE_CHARS) return FileImportResult(fileName, emptyList(), "File is too large to import")
        val format = formatFor(fileName, text)
            ?: return FileImportResult(fileName, emptyList(), "Unsupported file type. Supported: OmniNote JSON, Google Keep JSON, Evernote ENEX, Markdown and text.")
        return try {
            val notes = when (format) {
                ImportFormat.OMNINOTE_JSON -> parseOmniNote(text)
                ImportFormat.KEEP_JSON -> listOf(parseKeep(text))
                ImportFormat.EVERNOTE_ENEX -> parseEnex(text)
                ImportFormat.MARKDOWN -> listOf(parseMarkdown(fileName, text))
            }
            if (notes.isEmpty()) FileImportResult(fileName, emptyList(), "No notes found in this file")
            else FileImportResult(fileName, notes)
        } catch (e: Exception) {
            FileImportResult(fileName, emptyList(), "Could not read this file: ${e.message ?: "invalid format"}")
        }
    }

    fun parseOmniNote(text: String): List<ImportedNote> {
        val array = JSONObject(text).getJSONArray("notes")
        val out = ArrayList<ImportedNote>()
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            out.add(
                ImportedNote(
                    title = o.optString("title", "Untitled"),
                    content = o.optString("content", ""),
                    tags = splitTags(o.optString("tags", "")),
                    createdAt = o.optLong("createdAt", 0L).takeIf { it > 0 },
                    isPinned = o.optBoolean("isPinned", false),
                    isArchived = o.optBoolean("isArchived", false),
                    isTrashed = o.optBoolean("isTrashed", false)
                )
            )
        }
        return out
    }

    fun parseKeep(text: String): ImportedNote {
        val o = JSONObject(text)
        val body = StringBuilder(o.optString("textContent", ""))
        val list: JSONArray? = o.optJSONArray("listContent")
        if (list != null) {
            for (i in 0 until list.length()) {
                val item = list.getJSONObject(i)
                val t = item.optString("text", "")
                if (t.isBlank()) continue
                if (body.isNotEmpty()) body.append('\n')
                body.append(if (item.optBoolean("isChecked", false)) "- [x] " else "- [ ] ").append(t)
            }
        }
        val tags = ArrayList<String>()
        val labels = o.optJSONArray("labels")
        if (labels != null) for (i in 0 until labels.length()) {
            val n = labels.getJSONObject(i).optString("name", "")
            if (n.isNotBlank()) tags.add(cleanTag(n))
        }
        val title = o.optString("title", "").ifBlank { body.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "Untitled" }
        return ImportedNote(
            title = title.trim(),
            content = body.toString(),
            tags = tags.filter { it.isNotEmpty() },
            createdAt = o.optLong("createdTimestampUsec", 0L).takeIf { it > 0 }?.div(1000),
            updatedAt = o.optLong("userEditedTimestampUsec", 0L).takeIf { it > 0 }?.div(1000),
            isPinned = o.optBoolean("isPinned", false),
            isArchived = o.optBoolean("isArchived", false),
            isTrashed = o.optBoolean("isTrashed", false)
        )
    }

    fun parseMarkdown(fileName: String, text: String): ImportedNote {
        var body = text.replace("\r\n", "\n")
        var fmTitle: String? = null
        val tags = ArrayList<String>()
        if (body.startsWith("---\n")) {
            val end = body.indexOf("\n---", 4)
            if (end > 0) {
                val fm = body.substring(4, end)
                var inTags = false
                for (line in fm.lines()) {
                    val l = line.trim()
                    if (l.startsWith("title:")) { fmTitle = l.removePrefix("title:").trim().trim('"', '\''); inTags = false }
                    else if (l.startsWith("tags:")) {
                        val rest = l.removePrefix("tags:").trim()
                        inTags = rest.isEmpty()
                        if (rest.isNotEmpty()) tags.addAll(splitTags(rest.trim('[', ']').replace(',', ' ')))
                    } else if (inTags && l.startsWith("- ")) tags.add(cleanTag(l.removePrefix("- ")))
                    else if (l.isNotEmpty() && !l.startsWith("-")) inTags = false
                }
                // Front matter is kept as part of the note text: nothing from the original is dropped.
            }
        }
        val base = fileName.substringAfterLast('/').substringBeforeLast('.', fileName.substringAfterLast('/'))
        val firstHeading = body.lineSequence().firstOrNull { it.startsWith("# ") }?.removePrefix("# ")?.trim()
        val title = (fmTitle?.takeIf { it.isNotBlank() } ?: firstHeading?.takeIf { it.isNotBlank() } ?: base).take(200)
        return ImportedNote(title = title, content = body, tags = tags.filter { it.isNotEmpty() })
    }

    fun parseEnex(text: String): List<ImportedNote> {
        val noteRegex = Regex("<note>(.*?)</note>", RegexOption.DOT_MATCHES_ALL)
        val out = ArrayList<ImportedNote>()
        for (m in noteRegex.findAll(text)) {
            val block = m.groupValues[1]
            val title = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)?.let { unescape(stripCdata(it)) }?.trim().orEmpty()
            val enml = Regex("<content>(.*?)</content>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)?.let { stripCdata(it) }.orEmpty()
            val tags = Regex("<tag>(.*?)</tag>", RegexOption.DOT_MATCHES_ALL).findAll(block).map { cleanTag(unescape(it.groupValues[1])) }.filter { it.isNotEmpty() }.toList()
            val created = Regex("<created>(.*?)</created>").find(block)?.groupValues?.get(1)?.let { parseEnexDate(it) }
            val updated = Regex("<updated>(.*?)</updated>").find(block)?.groupValues?.get(1)?.let { parseEnexDate(it) }
            val body = enmlToText(enml)
            out.add(ImportedNote(title = title.ifBlank { body.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "Untitled" }, content = body, tags = tags, createdAt = created, updatedAt = updated))
        }
        return out
    }

    internal fun enmlToText(enml: String): String {
        var s = enml
        s = s.replace(Regex("<\\?xml.*?\\?>|<!DOCTYPE.*?>", RegexOption.DOT_MATCHES_ALL), "")
        s = s.replace(Regex("<en-todo[^>]*checked=\"true\"[^>]*/?>"), "- [x] ")
        s = s.replace(Regex("<en-todo[^>]*/?>"), "- [ ] ")
        s = s.replace(Regex("<li[^>]*>"), "- ")
        s = s.replace(Regex("<br\\s*/?>|</div>|</p>|</li>|</h[1-6]>|</tr>"), "\n")
        s = s.replace(Regex("<en-media[^>]*/?>"), "[attachment not imported]")
        s = s.replace(Regex("<[^>]+>"), "")
        s = unescape(s)
        return s.lines().joinToString("\n") { it.trimEnd() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun stripCdata(s: String): String = s.trim().removePrefix("<![CDATA[").removeSuffix("]]>")

    private fun unescape(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
        .replace("&nbsp;", " ").replace("&amp;", "&")

    internal fun parseEnexDate(s: String): Long? = try {
        val f = java.text.SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        f.isLenient = false
        f.parse(s.trim())?.time
    } catch (e: Exception) { null }

    private fun cleanTag(t: String): String = t.trim().removePrefix("#").replace(Regex("[\\s,]+"), "-")
    private fun splitTags(s: String): List<String> = s.split(',', ' ').map { cleanTag(it) }.filter { it.isNotEmpty() }
}

/** What would happen on import, shown to the user before anything is saved. */
data class ImportPlan(
    val toAdd: List<NoteEntity>,
    val duplicates: Int,
    val renamed: Int
)

object ImportPlanner {
    /** Same title and same visible text (ignoring the hidden style marker) means the same note. */
    fun contentKey(title: String, content: String): String {
        val norm = title.trim().lowercase(Locale.ROOT) + "\u0000" + NoteStyle.strip(content).replace("\r\n", "\n").trim()
        val d = MessageDigest.getInstance("SHA-256").digest(norm.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }

    /**
     * Builds the notes to insert. Existing notes are never changed or replaced:
     * - exact duplicates (of existing notes, including Trash, or earlier in this import) are skipped;
     * - same title but different text is added as "Title (imported)" (numbered if needed);
     * - every new note gets its own new syncId.
     */
    fun plan(incoming: List<ImportedNote>, existing: List<NoteEntity>, now: Long, newSyncId: () -> String = { java.util.UUID.randomUUID().toString() }): ImportPlan {
        val seenKeys = HashSet<String>()
        val usedTitles = HashSet<String>()
        val importedSuffix = Regex("\\s\\(imported(?: \\d+)?\\)$")
        for (n in existing) {
            seenKeys.add(contentKey(n.title, n.content))
            // A note we renamed on an earlier import still counts as the same note, so importing the file again adds nothing.
            seenKeys.add(contentKey(n.title.replace(importedSuffix, ""), n.content))
            usedTitles.add(n.title.trim().lowercase(Locale.ROOT))
        }
        val add = ArrayList<NoteEntity>()
        var dup = 0
        var renamed = 0
        for (n in incoming) {
            val key = contentKey(n.title, n.content)
            if (!seenKeys.add(key)) { dup++; continue }
            var title = n.title.trim().ifEmpty { "Untitled" }
            if (usedTitles.contains(title.lowercase(Locale.ROOT))) {
                var candidate = "$title (imported)"
                var i = 2
                while (usedTitles.contains(candidate.lowercase(Locale.ROOT))) { candidate = "$title (imported $i)"; i++ }
                title = candidate
                renamed++
            }
            usedTitles.add(title.lowercase(Locale.ROOT))
            val created = n.createdAt ?: now
            add.add(
                NoteEntity(
                    title = title,
                    content = n.content,
                    tags = n.tags.joinToString(","),
                    isPinned = n.isPinned,
                    isArchived = n.isArchived && !n.isTrashed,
                    isTrashed = n.isTrashed,
                    trashedAt = if (n.isTrashed) now else null,
                    createdAt = created,
                    updatedAt = n.updatedAt ?: now,
                    syncId = newSyncId()
                )
            )
        }
        return ImportPlan(add, dup, renamed)
    }
}
