// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import android.content.Context
import android.content.SharedPreferences
import android.text.Html
import anki.scheduler.CardAnswer
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.QueueType
import com.ichi2.anki.libanki.filterToValidCards
import com.ichi2.anki.libanki.sched.CurrentQueueState
import com.ichi2.anki.provider.pureAnswer
import kotlinx.coroutines.runBlocking

/** Accessed serially by the microphone service's worker, including while the UI is stopped. */
internal class VoiceQueue {
    data class Prompt(val id: Long, val question: String, val answer: String, val precision: String)

    private var activeDeck = 0L
    private var pending: CurrentQueueState? = null

    private lateinit var journal: SharedPreferences
    private var reviewedAfterDeferral = false
    private var restoredDuringRound = false
    private fun deferredIds() = journal.getStringSet("deferred", emptySet()).orEmpty()

    fun open(context: Context) {
        journal = context.getSharedPreferences("voice_queue", Context.MODE_PRIVATE)
        close()
        runBlocking {
            withCol {
                check(config.get<Boolean>("fsrs", false) == true) { "فعّل FSRS من خيارات الحزمة ثم أعد المحاولة." }
                activeDeck = decks.selected()
            }
        }
    }

    fun close() {
        if (deferredIds().isEmpty()) return
        runBlocking { withCol { restoreDeferred(this) } }
    }

    private fun restoreDeferred(col: Collection) {
        val ids = deferredIds().mapNotNull(String::toLongOrNull).toLongArray()
        val cards = col.filterToValidCards(ids).filter { col.getCard(it).queue == QueueType.ManuallyBuried }
        if (cards.isNotEmpty()) col.sched.unburyCards(cards)
        check(journal.edit().remove("deferred").commit())
    }

    private fun spoken(html: String): String {
        val cleaned = html.replace(Regex("(?is)<(style|script)\\b[^>]*>.*?</\\1>"), "")
            .replace(Regex("\\[(?:sound:|anki:play:)[^\\]]*]"), "")
        return Html.fromHtml(cleaned, Html.FROM_HTML_MODE_COMPACT).toString().trim()
    }

    fun next(): Prompt? = runBlocking {
        withCol {
            check(decks.selected() == activeDeck) { "تغيّرت الحزمة أثناء الجلسة." }
            var state = sched.currentQueueState()
            if (state == null && reviewedAfterDeferral && !restoredDuringRound) {
                restoreDeferred(this)
                restoredDuringRound = true
                state = sched.currentQueueState()
            }
            if (state == null) return@withCol null
            val card = state.topCard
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

    // Journal the temporary bury before changing the native queue so the next session can recover it.
    fun skip(prompt: Prompt, untilNextStudyDay: Boolean = true) = runBlocking {
        val state = checkNotNull(pending)
        withCol {
            check(decks.selected() == activeDeck && sched.currentQueueState()?.topCard?.id == prompt.id &&
                state.topCard.reps == getCard(prompt.id).reps) { "تغيّرت البطاقة أثناء المراجعة." }
            if (!untilNextStudyDay) {
                val deferred = deferredIds() + prompt.id.toString()
                check(journal.edit().putStringSet("deferred", deferred).commit())
            }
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
            if (deferredIds().isNotEmpty()) reviewedAfterDeferral = true
            Unit
        }
    }
}
