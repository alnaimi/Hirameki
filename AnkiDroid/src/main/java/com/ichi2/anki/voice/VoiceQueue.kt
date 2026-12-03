// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import android.text.Html
import anki.scheduler.CardAnswer
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.libanki.sched.CurrentQueueState
import com.ichi2.anki.provider.pureAnswer
import kotlinx.coroutines.runBlocking

/** Accessed serially by the microphone service's worker, including while the UI is stopped. */
internal class VoiceQueue {
    data class Prompt(val id: Long, val question: String, val answer: String)

    private val presented = mutableSetOf<Long>()
    private var activeDeck = 0L
    private var pending: CurrentQueueState? = null

    fun open() = runBlocking {

        withCol {
            check(config.get<Boolean>("fsrs", false) == true) { "فعّل FSRS من خيارات الحزمة ثم أعد المحاولة." }
            activeDeck = decks.selected()
        }
    }

    private fun spoken(html: String): String {
        val cleaned = html.replace(Regex("(?is)<(style|script)\\b[^>]*>.*?</\\1>"), "")
            .replace(Regex("\\[(?:sound:|anki:play:)[^\\]]*]"), "")
        return Html.fromHtml(cleaned, Html.FROM_HTML_MODE_COMPACT).toString().trim()
    }

    fun next(): Prompt? = runBlocking {
        withCol {
            check(decks.selected() == activeDeck) { "تغيّرت الحزمة أثناء الجلسة." }
            val state = sched.currentQueueState() ?: return@withCol null
            val card = state.topCard
            if (!presented.add(card.id)) return@withCol null
            val question = spoken(card.renderOutput(this).questionText)
            val back = card.pureAnswer(this)
            // Some templates insert FrontSide followed by a bare <hr> instead of #answer.
            val separator = Regex("""(?i)<hr\b[^>]*>""").find(back)
            val answer = if (separator != null && spoken(back.substring(0, separator.range.first)) == question) {
                spoken(back.substring(separator.range.last + 1))
            } else {
                spoken(back)
            }
            check(question.isNotBlank() && answer.isNotBlank()) { "تحتاج هذه البطاقة إلى سؤال وجواب نصيَّين للمراجعة الصوتية." }
            pending = state
            Prompt(card.id, question, answer)
        }
    }

    // Anki's manual bury advances its native queue and expires at the next study day.
    fun skip(prompt: Prompt) = runBlocking {
        val state = checkNotNull(pending)
        withCol {
            check(decks.selected() == activeDeck && sched.currentQueueState()?.topCard?.id == prompt.id &&
                state.topCard.reps == getCard(prompt.id).reps) { "تغيّرت البطاقة أثناء المراجعة." }
            sched.buryCards(listOf(prompt.id))
            pending = null
        }
    }

    fun checkDeck() = runBlocking {
        withCol { check(decks.selected() == activeDeck) { "تغيّرت الحزمة أثناء الجلسة." } }
    }

    fun save(prompt: Prompt, rating: CardAnswer.Rating) = runBlocking {
        val state = checkNotNull(pending)
        pending = null
        withCol {
            check(decks.selected() == activeDeck && state.topCard.id == prompt.id &&
                getCard(prompt.id).reps == state.topCard.reps && sched.currentQueueState()?.topCard?.id == prompt.id
            ) { "تغيّرت حالة البطاقة، فتوقّف التقييم لتجنّب تكراره." }
            sched.answerCard(state, rating)
            Unit
        }
    }
}
