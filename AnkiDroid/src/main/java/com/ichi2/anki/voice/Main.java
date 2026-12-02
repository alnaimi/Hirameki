// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
    private TextView status;
    private CheckBox correction;
    private EditText key;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        public void run() {
            status.setText(getSharedPreferences("review", MODE_PRIVATE).getString("status", "جاهز"));
            handler.postDelayed(this, 600);
        }
    };
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        panel.setPadding(40, 90, 40, 40);
        setContentView(panel);
        TextView title = new TextView(this);
        title.setText("المراجعة الصوتية");
        title.setTextSize(24);
        panel.addView(title);
        correction = new CheckBox(this);
        correction.setText("اقرأ التصحيح عند الخطأ");
        correction.setChecked(true);
        panel.addView(correction);
        key = new EditText(this);
        key.setHint("مفتاح Gemini للعمل بعيدًا عن الكمبيوتر (اختياري)");
        key.setInputType(129);
        key.setSingleLine(true);
        key.setSaveEnabled(false);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        panel.addView(key);
        Button start = new Button(this);
        start.setText("ابدأ المراجعة");
        panel.addView(start);
        start.setOnClickListener(v -> {
            List<String> missing = new ArrayList<>();
            for (String permission : new String[]{android.Manifest.permission.RECORD_AUDIO,
                    android.Manifest.permission.BLUETOOTH_CONNECT, android.Manifest.permission.POST_NOTIFICATIONS}) {
                if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) missing.add(permission);
            }
            if (missing.isEmpty()) begin();
            else requestPermissions(missing.toArray(new String[0]), 11);
        });
        Button stop = new Button(this);
        stop.setText("أوقف الجلسة");
        panel.addView(stop);
        stop.setOnClickListener(v -> stopService(new Intent(this, ReviewService.class)));
        status = new TextView(this);
        status.setTextSize(18);
        panel.addView(status);
    }
    public void onRequestPermissionsResult(int id, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(id, permissions, grants);
        if (id == 11) begin();
    }
    private void begin() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            getSharedPreferences("review", MODE_PRIVATE).edit().putString("status","يلزم إذن الميكروفون لبدء الجلسة.").apply();
            return;
        }
        startForegroundService(new Intent(this, ReviewService.class).putExtra("correction", correction.isChecked())
                .putExtra("deck",getIntent().getLongExtra("deck",0)).putExtra("key",key.getText().toString().trim()));
    }
    protected void onResume() { super.onResume(); handler.post(refresh); }
    protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
}
