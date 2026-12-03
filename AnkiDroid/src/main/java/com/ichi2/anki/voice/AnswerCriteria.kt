// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import java.text.Normalizer

internal data class AnswerCriteria(val ideas: String, val incompleteExamples: String) {
    fun matchesIncompleteExample(answer: String): Boolean {
        val normalized = normalize(answer)
        return normalized.isNotEmpty() && incompleteExamples.lineSequence().any { normalize(it) == normalized }
    }

    private fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("""[\p{M}ـ]"""), "").lowercase()
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
}

internal enum class Assessment { CORRECT, INCOMPLETE, INCORRECT }

internal fun assessReply(output: String, answer: String, criteria: AnswerCriteria): Assessment? {
    if (criteria.matchesIncompleteExample(answer)) return Assessment.INCOMPLETE
    val words = Normalizer.normalize(output, Normalizer.Form.NFD).replace(Regex("""[\p{M}ـ]"""), "")
        .trim { !it.isLetterOrDigit() }
    if (words == "صحيح" || words == "اجابة صحيحة") return Assessment.CORRECT
    if (words.startsWith("اجابة ناقصة") || words.startsWith("ناقص")) return Assessment.INCOMPLETE
    return if (explicitVerdict(output) == false) Assessment.INCORRECT else null
}

internal fun precisionRule(mode: String) = when (mode) {
    "meaning" -> "Accept the central idea in equivalent words; a contradiction is incorrect."
    "terminology" -> "Require all essential ideas and any specified technical terms, numbers, and units. Accept accurate dialect or synonyms elsewhere."
    else -> "Require ALL essential ideas in the reference, allowing equivalent terms and dialect. Partial coverage is incomplete."
}
