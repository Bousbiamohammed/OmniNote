package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashPolicyTest {
    private val day = TrashPolicy.DAY_MS
    private val now = 1_800_000_000_000L

    @Test fun nullTimeIsNeverExpired() = assertFalse(TrashPolicy.isExpired(null, now))

    @Test fun futureTimeIsNotExpired() = assertFalse(TrashPolicy.isExpired(now + 5 * day, now))

    @Test fun boundary() {
        assertFalse(TrashPolicy.isExpired(now - 30 * day + 1, now))   // 1 ms short of 30 days
        assertTrue(TrashPolicy.isExpired(now - 30 * day, now))        // exactly 30 days goes
        assertTrue(TrashPolicy.isExpired(now - 400 * day, now))
        assertFalse(TrashPolicy.isExpired(now - 29 * day, now))
    }

    @Test fun daysLeft() {
        assertNull(TrashPolicy.daysLeft(null, now))
        assertEquals(30, TrashPolicy.daysLeft(now, now))
        assertEquals(1, TrashPolicy.daysLeft(now - 30 * day + 1, now))
        assertEquals(0, TrashPolicy.daysLeft(now - 30 * day, now))
        assertEquals(30, TrashPolicy.daysLeft(now + 9 * day, now)) // future time is capped
    }
}
