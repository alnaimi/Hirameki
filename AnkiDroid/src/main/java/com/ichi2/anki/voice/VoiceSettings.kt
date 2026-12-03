// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.preference.PreferenceManager
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object VoiceSettings {
    private const val alias = "hirameki.gemini"
    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    fun store(context: Context, text: String) {
        val edit = context.getSharedPreferences("voice_credentials", Context.MODE_PRIVATE).edit()
        if (text.isBlank()) edit.remove("key").apply()
        else {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret())
            val data = cipher.iv + cipher.doFinal(text.trim().toByteArray())
            edit.putString("key", Base64.encodeToString(data, Base64.NO_WRAP)).apply()
        }
    }
    fun key(context: Context): String {
        val value = context.getSharedPreferences("voice_credentials", Context.MODE_PRIVATE).getString("key", null) ?: return ""
        val data = Base64.decode(value, Base64.NO_WRAP)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, data, 0, 12))
            doFinal(data, 12, data.size - 12).decodeToString()
        }
    }
    fun configured(context: Context) = context.getSharedPreferences("voice_credentials", Context.MODE_PRIVATE).contains("key")
    fun criteria(context: Context, id: Long): AnswerCriteria {
        val prefs = context.getSharedPreferences("ai_card_criteria", Context.MODE_PRIVATE)
        return AnswerCriteria(prefs.getString("ideas_$id", "").orEmpty(), prefs.getString("partial_$id", "").orEmpty())
    }
    fun storeCriteria(context: Context, id: Long, criteria: AnswerCriteria) {
        context.getSharedPreferences("ai_card_criteria", Context.MODE_PRIVATE).edit()
            .putString("ideas_$id", criteria.ideas).putString("partial_$id", criteria.incompleteExamples).apply()
    }
    fun voice(context: Context) = PreferenceManager.getDefaultSharedPreferences(context).getString("gemini_voice", "Kore") ?: "Kore"
    fun guidance(context: Context) = PreferenceManager.getDefaultSharedPreferences(context).getString("gemini_guidance", "").orEmpty().take(1000)
    fun correction(context: Context) = PreferenceManager.getDefaultSharedPreferences(context).getBoolean("gemini_correction", true)
}
