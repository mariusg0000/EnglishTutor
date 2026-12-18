package com.flux.englishtutor.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatElapsedTest {

    @Test
    fun formatsMinutesAndHours() {
        assertEquals("00:00", formatElapsed(0))
        assertEquals("01:05", formatElapsed(65))
        assertEquals("59:59", formatElapsed(3599))
        assertEquals("1:02:05", formatElapsed(3725))
    }
}
