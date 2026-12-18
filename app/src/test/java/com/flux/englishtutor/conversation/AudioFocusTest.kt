/*
 * WHAT: Tests focus-driven UI transitions independently of Android audio hardware.
 * HOW: Connection/work states survive loss and gain; the normal active state can pause/resume.
 */
package com.flux.englishtutor.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioFocusTest {
    @Test fun activeAudioPausesAndResumes() {
        for (initial in listOf(SessionStatus.Listening, SessionStatus.Speaking)) {
            val paused = statusAfterFocusChange(initial, focused = false)
            assertEquals(SessionStatus.Paused, paused)
            assertEquals(SessionStatus.Listening, statusAfterFocusChange(paused, focused = true))
        }
    }

    @Test fun reconnectAndConnectRemainVisibleAcrossBothFocusChanges() {
        for (initial in listOf(SessionStatus.Connecting, SessionStatus.Reconnecting)) {
            val lost = statusAfterFocusChange(initial, focused = false)
            assertEquals(initial, lost)
            assertEquals(initial, statusAfterFocusChange(lost, focused = true))
        }
    }

    @Test fun preparationAndEvaluationRemainVisible() {
        for (initial in listOf(SessionStatus.Preparing, SessionStatus.Evaluating)) {
            assertEquals(initial, statusAfterFocusChange(initial, focused = false))
            assertEquals(initial, statusAfterFocusChange(initial, focused = true))
        }
    }

    @Test fun terminalStatesAreNotReopenedByFocus() {
        for (initial in listOf(SessionStatus.Idle, SessionStatus.Error, SessionStatus.Evaluated)) {
            assertEquals(initial, statusAfterFocusChange(initial, focused = false))
            assertEquals(initial, statusAfterFocusChange(initial, focused = true))
        }
    }
}
