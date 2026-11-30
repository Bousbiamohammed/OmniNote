package com.example.data

/**
 * Rules for the optional "delete trash after 30 days" setting.
 *
 * Deliberate semantics:
 * - A note is expired when its age is at least 30 full days (age >= 30 days). At exactly 30 days it goes.
 * - A note with no trashedAt (unknown time) is never expired. It is stamped when the option is turned on.
 * - A trashedAt in the future (clock changed) gives a negative age, so it is not expired.
 * - Turning the option on stamps every trashed note that has no time with "now", so notes already in
 *   Trash get a full 30 days from that moment and nothing is deleted at once.
 */
object TrashPolicy {
    const val RETENTION_DAYS = 30
    const val DAY_MS = 24L * 60 * 60 * 1000
    const val RETENTION_MS = RETENTION_DAYS * DAY_MS

    fun isExpired(trashedAt: Long?, now: Long): Boolean {
        if (trashedAt == null) return false
        return now - trashedAt >= RETENTION_MS
    }

    /** Whole days left (rounded up), or null when unknown. 0 means it goes on the next cleanup. */
    fun daysLeft(trashedAt: Long?, now: Long): Int? {
        if (trashedAt == null) return null
        val leftMs = trashedAt + RETENTION_MS - now
        if (leftMs <= 0) return 0
        return minOf(RETENTION_DAYS.toLong(), (leftMs + DAY_MS - 1) / DAY_MS).toInt()
    }
}
