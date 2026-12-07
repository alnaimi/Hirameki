// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuantityAnswerTest {
    private val question = "كم سنتيمترًا في المتر؟"
    private val reference = "مئة سنتيمتر."

    @Test
    fun acceptsWrittenAndSpokenFormsOfTheSameQuantity() {
        for (answer in listOf("100 سنتيمتر", "١٠٠ سنتيمترًا", "مائة سنتيمتر", "۱۰۰ سم", "100.0 cm")) {
            assertTrue(isEquivalentQuantity(question, reference, answer, "terminology"), answer)
        }
    }

    @Test
    fun requiresTheSameQuantityAndPreservesVerbatimGrading() {
        for (answer in listOf("10 سنتيمتر", "100 متر", "-100 سنتيمتر", "100", "100 سنتيمتر أو متر")) {
            assertFalse(isEquivalentQuantity(question, reference, answer, "terminology"), answer)
        }
        assertFalse(isEquivalentQuantity(question, reference, "100 سم", "verbatim"))
        assertFalse(isEquivalentQuantity("اشرح سبب التحويل.", reference, "100 سم", "meaning"))
    }
}
