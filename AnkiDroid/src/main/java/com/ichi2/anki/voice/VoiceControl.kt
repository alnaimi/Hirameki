// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.preference.PreferenceManager
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import com.ichi2.anki.R
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow

internal object VoiceSession {
    val active = MutableStateFlow(false)
    val status = MutableStateFlow("")
    val question = MutableStateFlow("")
    val paused = MutableStateFlow(false)
    val pauseGeneration = java.util.concurrent.atomic.AtomicLong()
    @Synchronized fun setPause(value: Boolean) {
        if (paused.value == value) return
        if (value) pauseGeneration.incrementAndGet()
        paused.value = value
    }
    val revision = MutableStateFlow(0L)
}

@Composable
internal fun VoiceControl() {
    val context = LocalContext.current
    val active by VoiceSession.active.collectAsState()
    val status by VoiceSession.status.collectAsState()
    val service = remember(context) { Intent(context, ReviewService::class.java) }
    val start = { service.putExtra("started_at", android.os.SystemClock.elapsedRealtime()); context.startForegroundService(service); Unit }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else VoiceSession.status.value = "يلزم إذن الميكروفون"
    }
    androidx.compose.foundation.layout.Column {
    val paused by VoiceSession.paused.collectAsState()
    Box(Modifier.fillMaxWidth()) {
    androidx.compose.foundation.layout.Row(Modifier.align(androidx.compose.ui.AbsoluteAlignment.CenterLeft)) {
    if (active) IconButton(onClick = {
        context.startService(Intent(service).setAction(if (paused) "resume" else "pause"))
    }) { Icon(painterResource(if (paused) R.drawable.round_play_arrow_24 else R.drawable.round_pause_24), if (paused) "استئناف المراجعة" else "إيقاف مؤقت") }
    IconButton(onClick = {
        if (active) context.stopService(service)
        else if (!VoiceSettings.configured(context)) context.startActivity(com.ichi2.anki.preferences.PreferencesActivity.getIntent(context, com.ichi2.anki.preferences.AiConnectionFragment::class))
        else {
            val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
            val missing = wanted.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) start() else permission.launch(missing.toTypedArray())
        }
    }) { Icon(painterResource(if (active) R.drawable.ic_stop else R.drawable.round_play_arrow_24), if (active) "إنهاء المراجعة الصوتية" else "بدء المراجعة الصوتية") }
    }
    Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.CenterRight)) { PrecisionMenu(active) }
    }
    if (status.isNotBlank() && (active || !status.contains("يستمع") && !status.startsWith("يقرأ") && !status.startsWith("جارٍ"))) Text(status)
    }
}


@Composable
private fun PrecisionMenu(active: Boolean) {
    val context = LocalContext.current
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context) }
    val labels = stringArrayResource(R.array.ai_precision_labels)
    val values = stringArrayResource(R.array.ai_precision_values)
    var expanded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(precisionMode(prefs.getString("ai_precision_policy", "by_card"))) }
    TextButton(onClick = {
        selected = precisionMode(prefs.getString("ai_precision_policy", "by_card"))
        expanded = true
    }) { Text(labels[values.indexOf(selected)] + " ▾") }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        if (active) DropdownMenuItem(text = { Text("يسري عند قراءة السؤال التالي") }, enabled = false, onClick = {})
        values.forEachIndexed { i, value ->
            DropdownMenuItem(text = { Text((if (selected == value) "✓ " else "") + labels[i]) }, onClick = {
                prefs.edit().putString("ai_precision_policy", value).apply()
                selected = value
                expanded = false
            })
        }
    }
}
