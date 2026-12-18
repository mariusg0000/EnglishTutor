/*
 * WHAT: Checks pair equivalence, distinct sources and independent saved wording.
 * HOW: Pure JSON and identity tests do not invoke Android or a model.
 */
package com.flux.englishtutor.review

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class SavedMistakeTest {
    @Test fun caseAndUnicodeWhitespaceAreIgnoredButCorrectedFormsAndPunctuationAreNot() {
        assertEquals(mistakeId("I GOED home", "I went home"), mistakeId("  i\tgoed\nhome ", "i\u00a0went\u2003home"))
        assertNotEquals(mistakeId("I goed", "I went"), mistakeId("I goed", "I have gone"))
        assertNotEquals(mistakeId("I goed", "I went"), mistakeId("I goed.", "I went."))
        assertTrue(mistakeId("I goed", "I went").matches(Regex("[a-f0-9]{64}")))
    }

    @Test fun normalizationCoversAsciiAndUnicodeSeparatorsWithoutChangingWords() {
        for (separator in listOf(" ", "\t", "\n", "\r", "\u000b", "\u000c", "\u0085", "\u00a0", "\u1680", "\u2003", "\u2028", "\u2029", "\u202f", "\u205f", "\u3000")) {
            assertEquals("i went home", normalizedMistakeText("${separator}I${separator}${separator}WENT${separator}home${separator}"))
        }
        assertNotEquals(normalizedMistakeText("I went"), normalizedMistakeText("Iwent"))
    }

    @Test fun identityDoesNotDependOnDeviceLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals(mistakeId("I DID", "I went"), mistakeId("i did", "i went"))
        } finally { Locale.setDefault(previous) }
    }

    @Test fun jsonPreservesSelectedWordingAndSourceIdentities() {
        val mistake = SavedMistake("I goed \"home\"", "I went \"home\"", listOf("review-one", "review-two"))
        assertEquals(mistake, MistakeJson.decode(MistakeJson.encode(mistake)))
        assertEquals(2, mistake.recurrence)
    }

    @Test fun malformedOrDuplicateSourcesAndBlankPairsAreRejected() {
        val invalid = listOf("not json", "{}", "[]",
            """{"original":"I goed","corrected":"I went","sourceReviewIds":[]}""",
            """{"original":"I goed","corrected":"I went","sourceReviewIds":["one","one"]}""",
            """{"original":"I goed","corrected":"I went","sourceReviewIds":[4]}""",
            """{"original":" ","corrected":"I went","sourceReviewIds":["one"]}""")
        for (text in invalid) {
            try { MistakeJson.decode(text); fail("Expected invalid mistake") }
            catch (expected: IllegalArgumentException) { }
            catch (expected: NoSuchElementException) { }
        }
    }
}
