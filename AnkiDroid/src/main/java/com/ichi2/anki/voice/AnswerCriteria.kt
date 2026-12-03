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
    "meaning" -> "Accept a correct central idea in everyday words. For an open explanation, one correct causal idea suffices; a result without a requested reason does not. A contradiction is incorrect."
    "terminology" -> "Require all essential ideas. For a scientific explanation, require the standard term naming the central mechanism when identified in the reference; accept recognized technical equivalents. An everyday description alone is incomplete. Require any specified numbers and units. Never demand incidental terms."
    else -> "Require every part requested by the question and supported by the reference. For a scientific explanation, require the essential causal links, accepting a complete everyday description without technical labels. Accept equivalent terms, reasoning and dialect. Partial coverage is incomplete."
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
