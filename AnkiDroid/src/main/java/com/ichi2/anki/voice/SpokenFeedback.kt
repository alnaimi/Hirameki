// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

internal enum class SpokenFeedback(val key: String, val default: String, val storedDefault: String = default) {
    CORRECT("ai_reply_correct", "صحيح"),
    REASONED("ai_reply_reasoned", "تعليلك صحيح", "تعليلك صحيح، تفسيرك صحيح، شرحك صحيح"),
    COMPLETED("ai_reply_completed", "صحيح، الآن اكتملت إجابتك"),
    CLARIFICATION("ai_reply_clarification", "الإجابة غير مكتملة"),
    INCOMPLETE("ai_reply_incomplete", "الإجابة غير مكتملة"),
    WRONG_RETRY("ai_reply_wrong_retry", "الإجابة خاطئة، أعد الإجابة"),
    WRONG("ai_reply_wrong", "الإجابة خاطئة"),
    BEFORE_CORRECTION("ai_reply_before_correction", "الإجابة الصحيحة هي"),
    COMMAND_COLLISION("ai_reply_command_collision", "هل تقصد جواب السؤال أم الأمر الصوتي؟ قل جواب أو أمر"),
    REFERENCE_INCOMPLETE("ai_reply_reference_incomplete", "إجابة البطاقة غير مكتملة"),
    OBJECTION_ACCEPTED("ai_reply_objection_accepted", "اعتمدت إجابتك والإجابة الصحيحة هي", "اعتمدت إجابتك والإجابة الصحيحة هي\nاعتمدت إجابتك السؤال التالي"),
    UNCLEAR("ai_reply_unclear", "أعد الإجابة من فضلك"),
    TIMEOUT("ai_reply_timeout", "هل تحتاج وقتًا إضافيًا؟ قل انتظر أو تخطّ"),
    WAIT_GRANTED("ai_reply_wait_granted", "حسنًا، خذ وقتك"),
    WAIT_USED("ai_reply_wait_used", "استخدمت المهلة الإضافية لهذه البطاقة"),
    FINISHED("ai_reply_finished", "انتهت المراجعة", "انتهت المراجعة، مبروك خلصنا"),
    ;

    fun editorValue(value: String?): String {
        val isOldDefault = when (this) {
            REASONED, FINISHED -> value == default
            OBJECTION_ACCEPTED -> value?.trim('"') in setOf("اعتُمدت إجابتك. جواب البطاقة", "اعتمدت إجابتك، وإجابة البطاقة هي")
            else -> false
        }
        if (value != null && !isOldDefault) return value
        return if (storedDefault == default && '،' in default) "\"$default\"" else storedDefault
    }
}

private val feedbackVariant = Regex("\"([^\"]*)\"|[^،,\\n\"]+")

internal fun feedbackVariants(value: String): List<String> =
    feedbackVariant.findAll(value).mapNotNull { match ->
        (match.groups[1]?.value ?: match.value).trim().takeIf { it.any(Char::isLetterOrDigit) }
    }.distinct().toList()
