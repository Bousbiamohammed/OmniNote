package com.example.data.backup

import android.content.Context
import android.net.Uri
import java.io.IOException

/** Reads and writes backup files through a content Uri (system file picker). Never touches the notes. */
object BackupFiles {
    /** Human size for the save toast: exact bytes under 1 KB (a small backup is never shown as 0 KB), then one decimal. */
    fun formatSize(bytes: Int): String = when {
        bytes < 1024 -> "$bytes bytes"
        bytes < 1024 * 1024 -> "%.1f KB".format(java.util.Locale.US, bytes / 1024.0)
        else -> "%.1f MB".format(java.util.Locale.US, bytes / (1024.0 * 1024.0))
    }

    /** Writes the backup, reads the file back, compares every byte, and parses it before returning the size. */
    fun writeVerified(context: Context, uri: Uri, json: String): Int {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open the chosen file")
        out.use { it.write(bytes); it.flush() }
        val back = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (back == null || !back.contentEquals(bytes)) throw IOException("Written file does not match the backup")
        FullBackup.verify(back.toString(Charsets.UTF_8))
        return bytes.size
    }

    /** Reads at most MAX_CHARS bytes; larger files are refused before decoding. */
    fun read(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the chosen file")
        input.use { ins ->
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            while (true) {
                val n = ins.read(chunk)
                if (n < 0) break
                buf.write(chunk, 0, n)
                if (buf.size() > FullBackup.MAX_CHARS) throw IOException("File is too large")
            }
            return buf.toByteArray().toString(Charsets.UTF_8)
        }
    }
}
