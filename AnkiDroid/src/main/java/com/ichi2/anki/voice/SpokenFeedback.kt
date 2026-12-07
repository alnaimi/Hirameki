// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

internal enum class SpokenFeedback(val key: String, val default: String) {
    CORRECT("ai_reply_correct", "صحيح"),
    REASONED("ai_reply_reasoned", "تعليلك صحيح"),
    COMPLETED("ai_reply_completed", "صحيح، الآن اكتملت إجابتك"),
    CLARIFICATION("ai_reply_clarification", "الإجابة غير مكتملة"),
    INCOMPLETE("ai_reply_incomplete", "الإجابة غير مكتملة"),
    WRONG_RETRY("ai_reply_wrong_retry", "الإجابة خاطئة، أعد الإجابة"),
    WRONG("ai_reply_wrong", "الإجابة خاطئة"),
    BEFORE_CORRECTION("ai_reply_before_correction", "الإجابة الصحيحة هي"),
    UNKNOWN("ai_reply_unknown", "السؤال التالي أم تسمع الإجابة؟"),
    WAIT_COLLISION("ai_reply_wait_collision", "هل تقصد جواب السؤال أم تريد وقتًا إضافيًا؟ قل جواب أو وقت إضافي"),
    COMMAND_COLLISION("ai_reply_command_collision", "هل تقصد جواب السؤال أم الأمر الصوتي؟ قل جواب أو أمر"),
    REFERENCE_INCOMPLETE("ai_reply_reference_incomplete", "إجابة البطاقة غير مكتملة"),
    OBJECTION_ACCEPTED("ai_reply_objection_accepted", "اعتُمدت إجابتك. جواب البطاقة"),
    OBJECTION_UNAVAILABLE("ai_reply_objection_unavailable", "تعذّر تعديل التقييم السابق"),
    UNCLEAR("ai_reply_unclear", "أعد الإجابة من فضلك"),
    TIMEOUT("ai_reply_timeout", "هل تحتاج وقتًا إضافيًا؟ قل انتظر أو تخطّ"),
    WAIT_GRANTED("ai_reply_wait_granted", "حسنًا، خذ وقتك"),
    WAIT_USED("ai_reply_wait_used", "استخدمت المهلة الإضافية لهذه البطاقة"),
    SKIP("ai_reply_skip", "حسنًا، السؤال التالي"),
    PAUSE("ai_reply_pause", "حسنًا، أوقفت المراجعة مؤقتًا"),
    FINISHED("ai_reply_finished", "انتهت المراجعة"),
    STOP("ai_reply_stop", "حسنًا، أنهيتُ المراجعة"),
}

private val feedbackVariant = Regex("\"([^\"]*)\"|[^،,\\n\"]+")

internal fun feedbackVariants(value: String): List<String> =
    feedbackVariant.findAll(value).mapNotNull { match ->
        (match.groups[1]?.value ?: match.value).trim().takeIf { it.any(Char::isLetterOrDigit) }
    }.distinct().toList()
