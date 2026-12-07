// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import java.text.Normalizer
import anki.scheduler.CardAnswer.Rating

internal enum class Assessment { CORRECT, REASONED, SELF_CORRECTED, INCOMPLETE, INCORRECT }

internal fun assessReply(output: String): Assessment? {
    val words = Normalizer.normalize(output, Normalizer.Form.NFD).replace(Regex("""[\p{M}ـ]"""), "")
        .trim { !it.isLetterOrDigit() }
    if (words == "صحيح بتعليل") return Assessment.REASONED
    if (words == "صحيح بعد تصحيح") return Assessment.SELF_CORRECTED
    if (words == "صحيح" || words == "اجابة صحيحة") return Assessment.CORRECT
    if (words.startsWith("اجابة ناقصة") || words.startsWith("ناقص")) return Assessment.INCOMPLETE
    return if (explicitVerdict(output) == false) Assessment.INCORRECT else null
}

internal fun precisionMode(value: String?) = if (value == "meaning") "meaning" else "terminology"

internal fun precisionRule(mode: String) = if (mode == "meaning") {
    "UNDERSTANDING: Accept the essential idea in the student's own words. One accurate causal connection can explain an open question. Require every part explicitly asked for."
} else {
    "MASTERY: Require all essential parts and causal links the question asks for. Accept accurate paraphrases and equivalent technical terms. Extra details on the back are optional."
}

internal fun reviewRating(result: Assessment, clarified: Boolean, recallMs: Long?, easyMs: Long, hardMs: Long): Rating =
    when {
        result == Assessment.INCOMPLETE || result == Assessment.INCORRECT -> Rating.AGAIN
        clarified || result == Assessment.SELF_CORRECTED -> Rating.HARD
        result == Assessment.REASONED || recallMs == null -> Rating.GOOD
        recallMs <= easyMs -> Rating.EASY
        recallMs >= hardMs -> Rating.HARD
        else -> Rating.GOOD
    }
