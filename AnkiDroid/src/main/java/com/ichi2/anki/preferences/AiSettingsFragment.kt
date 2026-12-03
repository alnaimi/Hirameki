// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.preferences

import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import androidx.preference.Preference
import androidx.lifecycle.lifecycleScope
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.voice.AnswerCriteria
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import androidx.preference.EditTextPreference
import com.ichi2.anki.R
import com.ichi2.anki.voice.VoiceSettings

class AiSettingsFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai
    override val analyticsScreenNameConstant = "prefs.ai"
    override fun initSubscreen() {
        requireNotNull(findPreference<Preference>("ai_card_rubric")).setOnPreferenceClickListener {
            selectCard("")
            true
        }
        val field = requireNotNull(findPreference<EditTextPreference>("gemini_key_input"))
        field.setOnBindEditTextListener {
            it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            it.isSingleLine = true
        }
        field.summary = if (VoiceSettings.configured(requireContext())) "Key saved" else "Enter your key"
        field.setOnPreferenceChangeListener { _, value ->
            val text = value.toString()
            VoiceSettings.store(requireContext(), text)
            field.summary = if (text.isBlank()) "Enter your key" else "Key saved"
            false
        }
    }

    private fun selectCard(query: String) {
        lifecycleScope.launch {
            val cards = withCol {
                findCards("deck:current").asSequence().map { id -> id to getCard(id).nid }
                    .map { (id, nid) -> id to android.text.Html.fromHtml(getNote(nid).fields.firstOrNull().orEmpty(), 0).toString() }
                    .filter { it.second.contains(query, ignoreCase = true) }.take(51).toList()
            }
            if (!isAdded) return@launch
            val visible = cards.take(50)
            MaterialAlertDialogBuilder(requireContext()).setTitle("Card Grading Criteria")
                .setItems(visible.map { it.second }.toTypedArray()) { _, index -> editCriteria(visible[index]) }
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Search") { _, _ ->
                    val input = EditText(requireContext()).apply { setText(query) }
                    MaterialAlertDialogBuilder(requireContext()).setTitle("Search card fronts in this deck").setView(input)
                        .setPositiveButton("Search") { _, _ -> selectCard(input.text.toString()) }.setNegativeButton("Cancel", null).show()
                }.apply {
                    if (cards.isEmpty()) setMessage("No matching cards in the selected deck.")
                }.show()
        }
    }

    private fun editCriteria(card: Pair<Long, String>) {
        val ctx = requireContext()
        val current = VoiceSettings.criteria(ctx, card.first)
        val form = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        fun entry(label: String, value: String): EditText {
            form.addView(android.widget.TextView(ctx).apply { text = label })
            return EditText(ctx).apply { setText(value); minLines = 2; form.addView(this) }
        }
        val ideas = entry("Required ideas (one per line)", current.ideas)
        val partial = entry("Incomplete answers (one example per line)", current.incompleteExamples)
        MaterialAlertDialogBuilder(ctx).setTitle(card.second).setView(form)
            .setPositiveButton("Save") { _, _ -> VoiceSettings.storeCriteria(ctx, card.first,
                AnswerCriteria(ideas.text.toString().trim(), partial.text.toString().trim())) }
            .setNegativeButton("Cancel", null).show()
    }
}
