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

internal fun precisionRule(mode: String) = when (mode) {
    "meaning" -> "Accept the central idea in equivalent words; a contradiction is incorrect."
    "terminology" -> "Require all essential ideas and any specified technical terms, numbers, and units. Accept accurate dialect or synonyms elsewhere."
    else -> "Require every part requested by the question and supported by the reference. Accept equivalent terms, reasoning and dialect. Partial coverage is incomplete."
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
