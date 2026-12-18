/*
 * WHAT: Tests settings-save feedback and navigation eligibility without Android DataStore.
 * HOW: Fake persistence injects IO/Keystore failures, cancellation and an overlapping request.
 */
package com.flux.englishtutor.settings

import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SettingsSaverTest {
    @Test fun onlySuccessfulPersistencePermitsNavigation() {
        runBlocking {
            var saved: AppSettings? = null
            val saver = SettingsSaver { saved = it }
            val settings = AppSettings(level = "C1")
            assertTrue(saver.save(settings))
            assertEquals(settings, saved)
            assertFalse(saver.state.value.saving)
            assertNull(saver.state.value.errorMessage)
        }
    }

    @Test fun ioFailureIsVisibleAndDoesNotPermitNavigation() {
        runBlocking {
            val saver = SettingsSaver { throw IOException("disk full") }
            assertFalse(saver.save(AppSettings()))
            assertFalse(saver.state.value.saving)
            assertTrue(saver.state.value.errorMessage!!.contains("disk full"))
        }
    }

    @Test fun keystoreFailureIsVisibleAndDoesNotPermitNavigation() {
        runBlocking {
            val saver = SettingsSaver { throw GeneralSecurityException("key unavailable") }
            assertFalse(saver.save(AppSettings()))
            assertTrue(saver.state.value.errorMessage!!.contains("key unavailable"))
        }
    }

    @Test fun successfulRetryClearsTheError() {
        runBlocking {
            var attempts = 0
            val saver = SettingsSaver { attempts++; if (attempts == 1) throw IOException("disk full") }
            assertFalse(saver.save(AppSettings()))
            assertTrue(saver.save(AppSettings()))
            assertEquals(2, attempts)
            assertNull(saver.state.value.errorMessage)
        }
    }

    @Test fun cancellationPropagatesWithoutAnErrorOrNavigation() {
        runBlocking {
            val saver = SettingsSaver { awaitCancellation() }
            val pending = async(start = CoroutineStart.UNDISPATCHED) { saver.save(AppSettings()) }
            pending.cancelAndJoin()
            assertTrue(pending.isCancelled)
            assertFalse(saver.state.value.saving)
            assertNull(saver.state.value.errorMessage)
        }
    }

    @Test fun concurrentSubmissionDoesNotPersistAgain() {
        runBlocking {
            val gate = CompletableDeferred<Unit>()
            var calls = 0
            val saver = SettingsSaver { calls++; gate.await() }
            val first = async(start = CoroutineStart.UNDISPATCHED) { saver.save(AppSettings()) }
            assertFalse(saver.save(AppSettings(level = "C1")))
            assertEquals(1, calls)
            gate.complete(Unit)
            assertTrue(first.await())
        }
    }
}
