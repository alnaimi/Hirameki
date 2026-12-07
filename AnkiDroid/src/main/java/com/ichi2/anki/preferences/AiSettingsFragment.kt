// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.preferences

import android.text.InputType
import android.widget.Toast
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import com.ichi2.anki.R
import com.ichi2.anki.voice.SpokenFeedback
import com.ichi2.anki.voice.VoiceCommand
import com.ichi2.anki.voice.VoiceSettings
import com.ichi2.anki.voice.commandAliases
import com.ichi2.anki.voice.feedbackVariants
import com.ichi2.anki.voice.precisionMode

class AiSettingsFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai
    override val analyticsScreenNameConstant = "prefs.ai"
    override fun initSubscreen() {}
}

class AiConnectionFragment : SettingsFragment() {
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

class AiVoiceFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_voice
    override val analyticsScreenNameConstant = "prefs.ai.voice"
    override fun initSubscreen() {}
}

class AiFeedbackFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_feedback
    override val analyticsScreenNameConstant = "prefs.ai.feedback"
    override fun initSubscreen() {
        for (feedback in SpokenFeedback.entries) {
            val preference = requireNotNull(findPreference<EditTextPreference>(feedback.key))
            preference.setOnPreferenceChangeListener { _, input ->
                val variants = feedbackVariants(input.toString())
                val valid = variants.isNotEmpty() && variants.all { it.length <= 160 }
                if (!valid) Toast.makeText(requireContext(), R.string.ai_feedback_invalid_variants, Toast.LENGTH_LONG).show()
                valid
            }
        }
    }
}

class AiGradingFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_grading
    override val analyticsScreenNameConstant = "prefs.ai.grading"
    override fun initSubscreen() {
        val level = requireNotNull(findPreference<ListPreference>("ai_precision_policy"))
        level.value = precisionMode(level.value)
    }
}

class AiAudioFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_audio
    override val analyticsScreenNameConstant = "prefs.ai.audio"
    override fun initSubscreen() {}
}

class AiCommandsFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai_commands
    override val analyticsScreenNameConstant = "prefs.ai.commands"
    override fun initSubscreen() {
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
