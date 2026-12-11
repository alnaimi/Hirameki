// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VoiceCommandTest {
    @Test
    fun distinguishesTemporarySkipFromDeferralUntilNextStudyDay() {
        assertEquals(VoiceCommand.NEXT, voiceCommand("تخط السؤال"))
        assertEquals(VoiceCommand.SKIP, voiceCommand("تخطَّ البطاقة"))
    }

    @Test
    fun recognizesTheStudentCommandsAcrossTranscriptionVariants() {
        assertEquals(VoiceCommand.REPEAT, voiceCommand("ما سمعتش السؤال."))
        assertEquals(VoiceCommand.REVEAL, voiceCommand("أديني الجواب"))
        assertEquals(VoiceCommand.UNKNOWN, voiceCommand("مابعرفش الجواب"))
        assertEquals(VoiceCommand.OBJECT, voiceCommand("إجابتي صحيحة، أعتمدها."))
        assertNull(voiceCommand("أجبته بأنه لم يسمع السؤال"))
    }

    @Test
    fun blankObjectionFeedbackIsPreservedWhileOldDefaultsAreMigrated() {
        val feedback = SpokenFeedback.OBJECTION_ACCEPTED
        assertEquals("", feedback.editorValue(""))
        assertEquals(feedback.storedDefault, feedback.editorValue("\"اعتمدت إجابتك، وإجابة البطاقة هي\""))
        assertEquals(2, feedback.editorValue(null).lines().size)
    }
}
