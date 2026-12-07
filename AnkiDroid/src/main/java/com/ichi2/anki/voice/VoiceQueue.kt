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
    data class Prompt(val id: Long, val question: String, val answer: String, val precision: String)

    private data class LastRating(
        val prompt: Prompt,
        val state: CurrentQueueState,
        val rating: CardAnswer.Rating,
        val undoStep: Int,
    )

    private var lastRating: LastRating? = null
    private val presented = mutableSetOf<Long>()
    private var activeDeck = 0L
    private var pending: CurrentQueueState? = null

    private lateinit var journal: android.content.SharedPreferences
    private fun deferred() = journal.getStringSet("deferred", emptySet()).orEmpty().map(String::toLong)
    fun close() = runBlocking {
        withCol {
            val cards = deferred().filter { getCard(it).queue == com.ichi2.anki.libanki.QueueType.ManuallyBuried }
            if (cards.isNotEmpty()) sched.unburyCards(cards)
            check(journal.edit().remove("deferred").commit())
        }
    }

    fun open(context: android.content.Context) {
        journal = context.getSharedPreferences("voice_queue", android.content.Context.MODE_PRIVATE)
        close()
        runBlocking {

        withCol {
            check(config.get<Boolean>("fsrs", false) == true) { "فعّل FSRS من خيارات الحزمة ثم أعد المحاولة." }
            activeDeck = decks.selected()
        }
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
            var state = sched.currentQueueState() ?: return@withCol null
            while (state.topCard.id in presented) {
                val id = state.topCard.id
                check(id !in deferred()) { "تعذّر ترتيب بطاقات الجولة." }
                check(journal.edit().putStringSet("deferred", (deferred() + id).map(Long::toString).toSet()).commit())
                sched.buryCards(listOf(id))
                state = sched.currentQueueState() ?: return@withCol null
            }
            val card = state.topCard
            presented.add(card.id)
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
            Prompt(card.id, question, answer, cardPrecision(card.note(this).tags, card.ord))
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

    // Replace only this session's latest answer, never an intervening collection operation.
    fun acceptLastAnswer(): Prompt? = runBlocking {
        withCol {
            val last = lastRating ?: return@withCol null
            if (last.rating != CardAnswer.Rating.AGAIN) return@withCol last.prompt
            val undo = undoStatus()
            if (decks.selected() != activeDeck || undo.undo == null || undo.lastStep != last.undoStep) return@withCol null
            undo()
            try {
                sched.answerCard(last.state, CardAnswer.Rating.GOOD)
            } catch (error: Exception) {
                redo()
                throw error
            }
            lastRating = last.copy(rating = CardAnswer.Rating.GOOD, undoStep = undoStatus().lastStep)
            pending = sched.currentQueueState()
            last.prompt
        }
    }

    fun resume(prompt: Prompt): Prompt? {
        if (pending?.topCard?.id == prompt.id) return prompt
        presented.remove(prompt.id)
        return next()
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
            lastRating = LastRating(prompt, state, rating, undoStatus().lastStep)
            Unit
        }
    }
}
