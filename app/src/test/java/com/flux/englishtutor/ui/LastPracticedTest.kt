package com.flux.englishtutor.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LastPracticedTest {

    private val now = 10_000_000_000L
    private val hour = 3_600_000L

    @Test
    fun lastPracticed_describesElapsedTime() {
        assertEquals("just now", lastPracticed(now, now))
        assertEquals("just now", lastPracticed(now - 59 * 60_000L, now))
        assertEquals("3 h ago", lastPracticed(now - 3 * hour, now))
        assertEquals("yesterday", lastPracticed(now - 25 * hour, now))
        assertEquals("2 days ago", lastPracticed(now - 49 * hour, now))
    }
}
