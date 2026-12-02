// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.preferences

import android.text.InputType
import androidx.preference.EditTextPreference
import com.ichi2.anki.R
import com.ichi2.anki.voice.VoiceSettings

class AiSettingsFragment : SettingsFragment() {
    override val preferenceResource = R.xml.preferences_ai
    override val analyticsScreenNameConstant = "prefs.ai"
    override fun initSubscreen() {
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
