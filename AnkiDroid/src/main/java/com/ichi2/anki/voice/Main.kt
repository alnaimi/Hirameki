// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.unit.dp
import com.ichi2.anki.AnkiActivity
import com.ichi2.anki.ui.compose.theme.AnkiDroidTheme

@OptIn(ExperimentalMaterial3Api::class)
class Main : AnkiActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("review", Context.MODE_PRIVATE)
        setContent {
            AnkiDroidTheme {
                val key = remember { TextFieldState() }
                var correction by remember { mutableStateOf(true) }
                var status by remember { mutableStateOf("جاهز") }
                DisposableEffect(prefs) {
                    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, field ->
                        if (field == "status") status = prefs.getString("status", "جاهز") ?: "جاهز"
                    }
                    prefs.registerOnSharedPreferenceChangeListener(listener)
                    onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
                }
                val begin = {
                    startForegroundService(Intent(this, ReviewService::class.java)
                        .putExtra("deck", intent.getLongExtra("deck", 0))
                        .putExtra("key", key.text.toString().trim()).putExtra("correction", correction))
                    Unit
                }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
                    else status = "يلزم إذن الميكروفون."
                }
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("المراجعة الصوتية", style = MaterialTheme.typography.headlineMedium)
                        Text(intent.getStringExtra("deckName").orEmpty(), style = MaterialTheme.typography.titleMedium)
                        OutlinedSecureTextField(state = key,
                            modifier = Modifier.fillMaxWidth(), label = { Text("مفتاح Gemini Live") },
                            visualTransformation = PasswordVisualTransformation())
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Checkbox(checked = correction, onCheckedChange = { correction = it })
                            Text("اقرأ التصحيح عند الخطأ")
                        }
                        Button(enabled = key.text.isNotBlank(), onClick = {
                            val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.BLUETOOTH_CONNECT)
                            if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                            val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                            if (missing.isEmpty()) begin() else permission.launch(missing.toTypedArray())
                        }) { Text("ابدأ المراجعة المباشرة") }
                        OutlinedButton(onClick = { stopService(Intent(this@Main, ReviewService::class.java)); status = "توقفت الجلسة" }) {
                            Text("أوقف الجلسة")
                        }
                        Text(status)
                    }
                }
            }
        }
    }
}
