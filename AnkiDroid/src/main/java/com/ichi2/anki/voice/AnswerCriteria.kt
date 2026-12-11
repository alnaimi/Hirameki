// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import java.text.Normalizer
import anki.scheduler.CardAnswer.Rating

internal enum class Assessment {
    CORRECT, REASONED, SELF_CORRECTED, CORRECT_AFTER_HINT, INCOMPLETE, INCORRECT;

    val isComplete get() = this != INCOMPLETE && this != INCORRECT
}

internal fun assessReply(output: String): Assessment? {
    val words = Normalizer.normalize(output, Normalizer.Form.NFD).replace(Regex("""[\p{M}ـ]"""), "")
        .trim { !it.isLetterOrDigit() }
    if (words == "صحيح بعد تلميح") return Assessment.CORRECT_AFTER_HINT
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

private val quantityPattern = Regex("""(-?[0-9]+(?:[.٫][0-9]+)?|مئة|مائه|ماية|مية|مئه) (.+)""")
private val quantityQuestion = Regex("""^(?:كم |ما عدد )""")
private val quantityUnits = mapOf(
    "سنتيمتر" to "cm", "سنتيمترا" to "cm", "سم" to "cm", "cm" to "cm",
    "متر" to "m", "مترا" to "m", "م" to "m", "m" to "m",
    "مليمتر" to "mm", "مليمترا" to "mm", "مم" to "mm", "mm" to "mm",
    "كيلومتر" to "km", "كيلومترا" to "km", "كم" to "km", "km" to "km",
    "غرام" to "g", "غراما" to "g", "جرام" to "g", "جراما" to "g", "g" to "g",
    "كيلوغرام" to "kg", "كيلوغراما" to "kg", "كيلوجرام" to "kg", "كيلوجراما" to "kg", "kg" to "kg",
)

private fun numericAnswer(text: String): Pair<java.math.BigDecimal, String>? {
    val normalized = normalizeCommand(text.trim().trimEnd('.', '،', ',', '!', '؟', '?'))
        .map { char -> char.digitToIntOrNull()?.digitToChar() ?: char }
        .joinToString("")
    // normalizeCommand strips leading punctuation, including a numeric sign.
    val signed = if (text.trimStart().startsWith('-')) "-$normalized" else normalized
    val match = quantityPattern.matchEntire(signed) ?: return null
    val (amount, unit) = match.destructured
    val knownUnit = quantityUnits[unit] ?: return null
    val number = if (amount.first().isLetter()) java.math.BigDecimal(100) else
        amount.replace('٫', '.').toBigDecimalOrNull() ?: return null
    return number.stripTrailingZeros() to knownUnit
}

internal fun isEquivalentQuantity(question: String, reference: String, answer: String, precision: String): Boolean {
    if (precision == "verbatim" || !quantityQuestion.containsMatchIn(normalizeCommand(question))) return false
    val expected = numericAnswer(reference) ?: return false
    return expected == numericAnswer(answer)
}

internal fun reviewRating(result: Assessment, clarified: Boolean, recallMs: Long?, easyMs: Long, hardMs: Long): Rating =
    when {
        !result.isComplete || result == Assessment.CORRECT_AFTER_HINT -> Rating.AGAIN
        clarified || result == Assessment.SELF_CORRECTED -> Rating.HARD
        result == Assessment.REASONED || recallMs == null -> Rating.GOOD
        recallMs <= easyMs -> Rating.EASY
        recallMs >= hardMs -> Rating.HARD
        else -> Rating.GOOD
    }
