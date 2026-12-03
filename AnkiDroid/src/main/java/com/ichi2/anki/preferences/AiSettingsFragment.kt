// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.preferences

import android.text.InputType
import androidx.preference.EditTextPreference
import com.ichi2.anki.voice.VoiceCommand
import com.ichi2.anki.voice.commandAliases
import com.ichi2.anki.R
import com.ichi2.anki.voice.VoiceSettings

class AiSettingsFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai
    override val analyticsScreenNameConstant = "prefs.ai"
    override fun initSubscreen() {
        for (command in VoiceCommand.entries) {
            val pref = requireNotNull(findPreference<EditTextPreference>(command.key))
            pref.setOnPreferenceChangeListener { _, input ->
                val aliases = commandAliases(input.toString())
                val valid = aliases.isNotEmpty() && VoiceCommand.entries.filter { it != command }.none {
                    val other = findPreference<EditTextPreference>(it.key)?.text ?: it.defaults
                    aliases.intersect(commandAliases(other)).isNotEmpty()
                }
                if (!valid) android.widget.Toast.makeText(requireContext(), "أدخل عبارة واحدة على الأقل واختر عبارة مختلفة لكل أمر.", android.widget.Toast.LENGTH_LONG).show()
                valid
            }
        }
        val field = requireNotNull(findPreference<EditTextPreference>("gemini_key_input"))
        field.setOnBindEditTextListener {
            it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            it.isSingleLine = true
        }
        field.summary = if (VoiceSettings.configured(requireContext())) "المفتاح محفوظ" else "أدخل مفتاحك"
        field.setOnPreferenceChangeListener { _, value ->
            val text = value.toString()
            VoiceSettings.store(requireContext(), text)
            field.summary = if (text.isBlank()) "أدخل مفتاحك" else "المفتاح محفوظ"
            false
        }
    }
}
