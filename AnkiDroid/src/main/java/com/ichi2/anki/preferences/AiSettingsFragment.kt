// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.preferences

import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatImageButton
import android.widget.Toast
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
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
import com.ichi2.anki.voice.configuredVoiceCommands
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
                        .setMessage(formatHelp(help))
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
        }

    private fun formatHelp(help: String): CharSequence {
        val text = SpannableString(help)
        Regex("""(?m)^([^:\n]+):""").findAll(help).forEach { match ->
            val label = match.groups[1] ?: return@forEach
            text.setSpan(StyleSpan(Typeface.BOLD), label.range.first, label.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
    }

    protected fun bindReplyEditors() {
        for (feedback in SpokenFeedback.entries) {
            val preference = findPreference<EditTextPreference>(feedback.key) ?: continue
            val current = feedback.editorValue(preference.text)
            if (preference.text != current) preference.text = current
            if (feedback == SpokenFeedback.OBJECTION_ACCEPTED) {
                preference.setOnBindEditTextListener {
                    it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    it.isSingleLine = false
                }
            }
            preference.setOnPreferenceChangeListener { _, input ->
                val text = input.toString()
                val valid = if (feedback == SpokenFeedback.OBJECTION_ACCEPTED) {
                    val lines = text.lines()
                    lines.size <= 2 && lines.all { it.length <= 160 }
                } else {
                    val variants = feedbackVariants(text)
                    variants.isNotEmpty() && variants.all { it.length <= 160 }
                }
                if (!valid) Toast.makeText(requireContext(), R.string.ai_feedback_invalid_variants, Toast.LENGTH_LONG).show()
                valid
            }
        }
    }

    private companion object {
        const val HELP_BUTTON_TAG = "ai_preference_help"
        val helpResources = mapOf(
            "ai_help_overview" to R.string.help_ai_help_overview,
            "ai_page_grading" to R.string.help_ai_page_grading,
            "ai_page_feedback" to R.string.help_ai_page_feedback,
            "ai_page_voice" to R.string.help_ai_page_voice,
            "ai_page_audio" to R.string.help_ai_page_audio,
            "ai_page_commands" to R.string.help_ai_page_commands,
            "ai_page_connection" to R.string.help_ai_page_connection,
            "ai_timeout" to R.string.help_ai_timeout,
            "ai_silence" to R.string.help_ai_silence,
            "ai_retries" to R.string.help_ai_retries,
            "ai_help_command_usage" to R.string.help_ai_help_command_usage,
            "ai_unknown_answer_action" to R.string.help_ai_unknown_answer_action,
            "ai_command_object" to R.string.help_ai_command_object,
            "ai_help_reply_usage" to R.string.help_ai_help_reply_usage,
            "ai_help_precision_levels" to R.string.help_ai_help_precision_levels,
            "ai_help_grading_rules" to R.string.help_ai_help_grading_rules,
            "gemini_guidance" to R.string.help_gemini_guidance,
            "ai_wrong_answer_retries" to R.string.help_ai_wrong_answer_retries,
            "ai_clarify" to R.string.help_ai_clarify,
            "gemini_correction" to R.string.help_gemini_correction,
            "ai_revisit" to R.string.help_ai_revisit,
            "ai_practice_rounds" to R.string.help_ai_practice_rounds,
            "ai_help_ratings" to R.string.help_ai_help_ratings,
            "ai_timed_ratings" to R.string.help_ai_timed_ratings,
            "ai_precision_policy" to R.string.help_ai_precision_policy,
            "ai_announce" to R.string.help_ai_announce,
            "ai_objection_enabled" to R.string.help_ai_objection_enabled,
            "ai_objection_action" to R.string.help_ai_objection_action,
            "ai_easy_seconds" to R.string.help_ai_easy_seconds,
            "ai_hard_seconds" to R.string.help_ai_hard_seconds,
            "ai_reply_before_correction" to R.string.help_ai_reply_before_correction,
            "ai_reply_wrong_retry" to R.string.help_ai_reply_wrong_retry,
            "ai_reply_clarification" to R.string.help_ai_reply_clarification,
            "ai_reply_completed" to R.string.help_ai_reply_completed,
            "ai_reply_incomplete" to R.string.help_ai_reply_incomplete,
            "ai_reply_wrong" to R.string.help_ai_reply_wrong,
            "ai_reply_correct" to R.string.help_ai_reply_correct,
            "ai_reply_reasoned" to R.string.help_ai_reply_reasoned,
            "ai_reply_command_collision" to R.string.help_ai_reply_command_collision,
            "ai_reply_reference_incomplete" to R.string.help_ai_reply_reference_incomplete,
            "ai_reply_objection_accepted" to R.string.help_ai_reply_objection_accepted,
            "ai_reply_wait_granted" to R.string.help_ai_reply_wait_granted,
            "ai_reply_wait_used" to R.string.help_ai_reply_wait_used,
            "ai_reply_timeout" to R.string.help_ai_reply_timeout,
            "ai_reply_unclear" to R.string.help_ai_reply_unclear,
            "ai_reply_finished" to R.string.help_ai_reply_finished,
            "ai_extension_seconds" to R.string.help_ai_extension_seconds,
            "ai_extension_requests" to R.string.help_ai_extension_requests,
            "ai_command_reveal" to R.string.help_ai_command_reveal,
            "ai_command_unknown" to R.string.help_ai_command_unknown,
            "ai_command_repeat" to R.string.help_ai_command_repeat,
            "ai_command_skip" to R.string.help_ai_command_skip,
            "ai_command_next" to R.string.help_ai_command_next,
            "ai_command_stop" to R.string.help_ai_command_stop,
            "ai_command_pause" to R.string.help_ai_command_pause,
            "ai_command_wait" to R.string.help_ai_command_wait,
            "gemini_voice" to R.string.help_gemini_voice,
            "ai_question_speed" to R.string.help_ai_question_speed,
            "gemini_key_input" to R.string.help_gemini_key_input,
            "ai_feedback_speed" to R.string.help_ai_feedback_speed,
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
        updateObjectionAvailability()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        super.onSharedPreferenceChanged(sharedPreferences, key)
        if (key == "ai_wrong_answer_retries" || key == "ai_objection_enabled") updateObjectionAvailability()
    }

    private fun updateObjectionAvailability() {
        val prefs = preferenceManager.sharedPreferences ?: return
        val hasRetry = prefs.getInt("ai_wrong_answer_retries", 1) > 0
        findPreference<Preference>("ai_objection_enabled")?.isEnabled = hasRetry
        findPreference<ListPreference>("ai_objection_action")?.isEnabled =
            hasRetry && prefs.getBoolean("ai_objection_enabled", true)
    }
}

class AiAudioFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_audio
    override val analyticsScreenNameConstant = "prefs.ai.audio"
    override fun initSubscreen() {}
}

class AiCommandsFragment : AiHelpSettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_commands
    override val analyticsScreenNameConstant = "prefs.ai.commands"
    override fun initSubscreen() {
        val preferences = requireNotNull(preferenceManager.sharedPreferences)
        val commands = configuredVoiceCommands(preferences)
        for (command in VoiceCommand.entries) {
            val pref = requireNotNull(findPreference<EditTextPreference>(command.key))
            val current = commands.getValue(command)
            if (pref.text != current) pref.text = current
            if (command == VoiceCommand.OBJECT) {
                pref.isEnabled = preferences.getInt("ai_wrong_answer_retries", 1) > 0 &&
                    preferences.getBoolean("ai_objection_enabled", true)
            }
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
