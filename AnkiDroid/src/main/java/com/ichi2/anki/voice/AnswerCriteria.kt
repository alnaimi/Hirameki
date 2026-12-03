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
    "UNDERSTANDING: For an open explanation, accept one accurate causal idea in ordinary language even when other supporting links or technical names are missing. Reject a bare restatement; explicit counts, separate questions and requested calculations still matter. Example: concentrating a fixed force where a sharp edge touches is enough to explain cutting."
} else {
    "MASTERY: Silently break the answer into the essential requested claims and causal links. Only accept if the learner explicitly gives every one. For a disciplinary explanation require the standard term for the central mechanism if the reference supplies it, or an accepted technical equivalent. Missing a required link or core term is INCOMPLETE even with a correct gist. For example a smaller contact area alone is incomplete: relate unchanged force and smaller area to increased pressure. Accept valid paraphrases, never demand incidental details."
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
