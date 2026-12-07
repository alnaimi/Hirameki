// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.preferences

import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatImageButton
import android.widget.Toast
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceViewHolder
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ichi2.anki.R
import com.ichi2.anki.voice.SpokenFeedback
import com.ichi2.anki.voice.VoiceCommand
import com.ichi2.anki.voice.VoiceSettings
import com.ichi2.anki.voice.commandAliases
import com.ichi2.anki.voice.feedbackVariants
import com.ichi2.anki.voice.precisionMode

abstract class AiHelpSettingsFragment : SettingsFragment() {
    override fun onCreateAdapter(preferenceScreen: PreferenceScreen) =
        object : PreferenceGroupAdapter(preferenceScreen) {
            override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                val preference = getItem(position) ?: return
                val host = holder.findViewById(android.R.id.widget_frame) as? LinearLayout
                    ?: holder.findViewById(androidx.preference.R.id.seekbar)?.parent as? LinearLayout
                    ?: return
                val existing = host.findViewWithTag<AppCompatImageButton>(HELP_BUTTON_TAG)
                val help = helpResources[preference.key]?.let(::getString)
                    ?: preference.summary?.takeIf { !preference.isSelectable && !preference.title.isNullOrBlank() }
                if (help.isNullOrBlank()) {
                    existing?.visibility = View.GONE
                    return
                }
                val context = host.context
                val button = existing ?: AppCompatImageButton(context).apply {
                    val size = (48 * resources.displayMetrics.density).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size)
                    tag = HELP_BUTTON_TAG
                    setImageResource(R.drawable.ic_outline_info_24)
                    imageTintList = ColorStateList.valueOf(
                        MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.GRAY),
                    )
                    val background = TypedValue()
                    if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, background, true)) {
                        setBackgroundResource(background.resourceId)
                    }
                    host.addView(this)
                }
                host.visibility = View.VISIBLE
                button.visibility = View.VISIBLE
                button.isEnabled = true
                button.contentDescription = getString(R.string.ai_preference_help_title, preference.title)
                button.setOnClickListener {
                    MaterialAlertDialogBuilder(context)
                        .setTitle(preference.title)
                        .setMessage(help)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
        }

    protected fun bindReplyEditors() {
        for (feedback in SpokenFeedback.entries) {
            val preference = findPreference<EditTextPreference>(feedback.key) ?: continue
            preference.setOnPreferenceChangeListener { _, input ->
                val variants = feedbackVariants(input.toString())
                val valid = variants.isNotEmpty() && variants.all { it.length <= 160 }
                if (!valid) Toast.makeText(requireContext(), R.string.ai_feedback_invalid_variants, Toast.LENGTH_LONG).show()
                valid
            }
        }
    }

    private companion object {
        const val HELP_BUTTON_TAG = "ai_preference_help"
        val helpResources = mapOf(
            "ai_page_grading" to R.string.help_ai_page_grading,
            "ai_page_feedback" to R.string.help_ai_page_feedback,
            "ai_page_voice" to R.string.help_ai_page_voice,
            "ai_page_audio" to R.string.help_ai_page_audio,
            "ai_page_commands" to R.string.help_ai_page_commands,
            "ai_page_connection" to R.string.help_ai_page_connection,
            "gemini_key_input" to R.string.help_gemini_key_input,
            "gemini_voice" to R.string.help_gemini_voice,
            "ai_question_speed" to R.string.help_ai_question_speed,
            "ai_feedback_speed" to R.string.help_ai_feedback_speed,
            "ai_precision_policy" to R.string.help_ai_precision_policy,
            "gemini_guidance" to R.string.help_gemini_guidance,
            "ai_wrong_answer_retries" to R.string.help_ai_wrong_answer_retries,
            "ai_clarify" to R.string.help_ai_clarify,
            "gemini_correction" to R.string.help_gemini_correction,
            "ai_announce" to R.string.help_ai_announce,
            "ai_revisit" to R.string.help_ai_revisit,
            "ai_practice_rounds" to R.string.help_ai_practice_rounds,
            "ai_timed_ratings" to R.string.help_ai_timed_ratings,
            "ai_easy_seconds" to R.string.help_ai_easy_seconds,
            "ai_hard_seconds" to R.string.help_ai_hard_seconds,
            "ai_timeout" to R.string.help_ai_timeout,
            "ai_silence" to R.string.help_ai_silence,
            "ai_retries" to R.string.help_ai_retries,
            "ai_command_reveal" to R.string.help_ai_command_reveal,
            "ai_command_repeat" to R.string.help_ai_command_repeat,
            "ai_command_skip" to R.string.help_ai_command_skip,
            "ai_command_stop" to R.string.help_ai_command_stop,
            "ai_command_pause" to R.string.help_ai_command_pause,
            "ai_command_object" to R.string.help_ai_command_object,
            "ai_command_wait" to R.string.help_ai_command_wait,
            "ai_reply_wrong_retry" to R.string.help_ai_reply_wrong_retry,
            "ai_reply_completed" to R.string.help_ai_reply_completed,
            "ai_reply_wrong" to R.string.help_ai_reply_wrong,
            "ai_reply_before_correction" to R.string.help_ai_reply_before_correction,
            "ai_reply_incomplete" to R.string.help_ai_reply_incomplete,
            "ai_reply_clarification" to R.string.help_ai_reply_clarification,
            "ai_reply_correct" to R.string.help_ai_reply_correct,
            "ai_reply_reasoned" to R.string.help_ai_reply_reasoned,
            "ai_reply_skip" to R.string.help_ai_reply_skip,
            "ai_reply_stop" to R.string.help_ai_reply_stop,
            "ai_reply_pause" to R.string.help_ai_reply_pause,
            "ai_reply_objection_accepted" to R.string.help_ai_reply_objection_accepted,
            "ai_reply_objection_unavailable" to R.string.help_ai_reply_objection_unavailable,
            "ai_reply_wait_granted" to R.string.help_ai_reply_wait_granted,
            "ai_reply_wait_used" to R.string.help_ai_reply_wait_used,
            "ai_reply_wait_collision" to R.string.help_ai_reply_wait_collision,
            "ai_reply_timeout" to R.string.help_ai_reply_timeout,
            "ai_reply_unclear" to R.string.help_ai_reply_unclear,
            "ai_reply_unknown" to R.string.help_ai_reply_unknown,
            "ai_reply_command_collision" to R.string.help_ai_reply_command_collision,
            "ai_reply_reference_incomplete" to R.string.help_ai_reply_reference_incomplete,
            "ai_reply_finished" to R.string.help_ai_reply_finished,
        )
    }
}

class AiSettingsFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai
    override val analyticsScreenNameConstant = "prefs.ai"
    override fun initSubscreen() {}
}

class AiConnectionFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_connection
    override val analyticsScreenNameConstant = "prefs.ai.connection"
    override fun initSubscreen() {
        val field = requireNotNull(findPreference<EditTextPreference>("gemini_key_input"))
        field.setOnBindEditTextListener {
            it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            it.isSingleLine = true
        }
        field.summary = if (VoiceSettings.configured(requireContext())) getString(R.string.ai_connection_key_saved) else getString(R.string.ai_connection_key_missing)
        field.setOnPreferenceChangeListener { _, value ->
            val text = value.toString()
            VoiceSettings.store(requireContext(), text)
            field.summary = if (text.isBlank()) getString(R.string.ai_connection_key_missing) else getString(R.string.ai_connection_key_saved)
            false
        }
    }
}

class AiVoiceFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_voice
    override val analyticsScreenNameConstant = "prefs.ai.voice"
    override fun initSubscreen() {}
}

class AiFeedbackFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_feedback
    override val analyticsScreenNameConstant = "prefs.ai.feedback"
    override fun initSubscreen() = bindReplyEditors()
}

class AiGradingFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_grading
    override val analyticsScreenNameConstant = "prefs.ai.grading"
    override fun initSubscreen() {
        val level = requireNotNull(findPreference<ListPreference>("ai_precision_policy"))
        level.value = precisionMode(level.value)
        bindReplyEditors()
        updateReplyAvailability()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        super.onSharedPreferenceChanged(sharedPreferences, key)
        updateReplyAvailability()
    }

    private fun updateReplyAvailability() {
        val prefs = preferenceManager.sharedPreferences ?: return
        findPreference<EditTextPreference>(SpokenFeedback.WRONG_RETRY.key)?.isEnabled =
            prefs.getInt("ai_wrong_answer_retries", 1) > 0
        findPreference<EditTextPreference>(SpokenFeedback.WRONG.key)?.isEnabled =
            !prefs.getBoolean("gemini_correction", false)
        findPreference<EditTextPreference>(SpokenFeedback.COMPLETED.key)?.isEnabled =
            prefs.getBoolean("ai_announce", true)
    }
}

class AiAudioFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_audio
    override val analyticsScreenNameConstant = "prefs.ai.audio"
    override fun initSubscreen() {
        bindReplyEditors()
        updateUnclearReplyAvailability()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        super.onSharedPreferenceChanged(sharedPreferences, key)
        if (key == "ai_retries") updateUnclearReplyAvailability()
    }

    private fun updateUnclearReplyAvailability() {
        val retries = preferenceManager.sharedPreferences?.getInt("ai_retries", 2) ?: 2
        findPreference<EditTextPreference>(SpokenFeedback.UNCLEAR.key)?.isEnabled = retries > 0
    }
}

class AiCommandsFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_commands
    override val analyticsScreenNameConstant = "prefs.ai.commands"
    override fun initSubscreen() {
        bindReplyEditors()
        for (command in VoiceCommand.entries) {
            val pref = requireNotNull(findPreference<EditTextPreference>(command.key))
            pref.setOnPreferenceChangeListener { _, input ->
                val aliases = commandAliases(input.toString())
                val valid = aliases.isNotEmpty() && VoiceCommand.entries.filter { it != command }.none {
                    val other = findPreference<EditTextPreference>(it.key)?.text ?: it.defaults
                    aliases.intersect(commandAliases(other)).isNotEmpty()
                }
                if (!valid) Toast.makeText(requireContext(), "أدخل عبارة واحدة على الأقل واختر عبارة مختلفة لكل أمر.", Toast.LENGTH_LONG).show()
                valid
            }
        }
    }
}
