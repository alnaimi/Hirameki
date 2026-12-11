// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import anki.scheduler.CardAnswer.Rating
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VoiceRecallRatingTest {
    @Test
    fun correctAnswerAfterARevealingHintIsARecallFailure() {
        val assessment = assessReply("صحيح بعد تلميح")
        assertEquals(Assessment.CORRECT_AFTER_HINT, assessment)
        assertEquals(Rating.AGAIN, reviewRating(Assessment.CORRECT_AFTER_HINT, true, 500, 2_000, 8_000))
    }

    @Test
    fun completionAfterNeutralClarificationIsHard() {
        assertEquals(Rating.HARD, reviewRating(Assessment.CORRECT, true, null, 2_000, 8_000))
    }

    @Test
    fun tutorQuestionCanRevealAnAnswerThatTheStudentDidNotHearBefore() {
        assertTrue(clarificationRevealsReference(
            "أليس الجواب الواو؟", "ما علامة الرفع؟", "الواو", "",
        ))
        assertFalse(clarificationRevealsReference(
            "وما علامة الرفع؟", "ما علامة الرفع؟", "الواو", "",
        ))
        assertFalse(clarificationRevealsReference(
            "هل الواو هي العلامة؟", "هل الواو هي العلامة؟", "الواو", "",
        ))
        assertFalse(clarificationRevealsReference(
            "ذكرت الواو، وما اسم الباب؟", "اذكر العلامة واسم الباب", "الواو", "الواو",
        ))
    }
}
