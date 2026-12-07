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

internal val cardPrecisionModes = listOf("meaning", "terminology", "verbatim")

internal fun precisionMode(value: String?) = value?.takeIf { it in cardPrecisionModes } ?: "by_card"

internal fun precisionPrefix(ordinal: Int?) = "Hirameki::Precision::${ordinal ?: "all"}::"

internal fun cardPrecision(tags: List<String>, ordinal: Int?): String {
    for (prefix in listOf(precisionPrefix(ordinal), precisionPrefix(null))) {
        cardPrecisionModes.firstOrNull { mode -> tags.any { it.equals(prefix + mode, ignoreCase = true) } }?.let { return it }
    }
    return "terminology"
}

internal fun precisionRule(mode: String) = when (mode) {
    "meaning" -> "Accept the central idea in the student's own words or dialect. A contradiction of the core idea is incorrect."
    "verbatim" -> "Require the requested passage's spoken words in reference order. Substitutions, additions and reordered words do not match. A missing ending is incomplete. Ignore pauses and inaudible spelling distinctions. If the audio is unclear, ask for repetition."
    else -> "Require every explicitly requested element. Accept equivalent explanations and terms. When asked to name a term require its actual name. Extra details on the back are optional."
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
