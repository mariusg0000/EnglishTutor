/*
 * Unit tests for the speaking-speed default and the slider step rounding in AppSettings.
 */
package com.flux.englishtutor.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSettingsTest {

    @Test
    fun speakingSpeed_defaultsTo085() {
        assertEquals(0.85f, AppSettings().speakingSpeed, 0f)
    }

    @Test
    fun roundSpeed_snapsToNearestStep() {
        assertEquals(0.85f, AppSettings.roundSpeed(0.8499f), DELTA)
        assertEquals(0.85f, AppSettings.roundSpeed(0.87f), DELTA)
        assertEquals(0.90f, AppSettings.roundSpeed(0.88f), DELTA)
        assertEquals(0.75f, AppSettings.roundSpeed(0.75f), DELTA)
    }

    @Test
    fun roundSpeed_clampsToRange() {
        assertEquals(0.70f, AppSettings.roundSpeed(0.50f), DELTA)
        assertEquals(0.70f, AppSettings.roundSpeed(0.70f), DELTA)
        assertEquals(1.00f, AppSettings.roundSpeed(1.00f), DELTA)
        assertEquals(1.00f, AppSettings.roundSpeed(1.20f), DELTA)
    }

    private companion object {
        const val DELTA = 1e-6f
    }
}
