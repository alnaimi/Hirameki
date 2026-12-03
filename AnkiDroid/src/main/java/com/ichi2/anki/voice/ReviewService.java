// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.concurrent.*;

public class ReviewService extends Service {
    private final VoiceQueue queue = new VoiceQueue();
    private static final String CHANNEL = "spoken-review";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean stopped;
    private boolean started;
    private PowerManager.WakeLock wake;
    private AudioManager audio;
    private boolean routed;
    private int oldMode;
    private AudioFocusRequest focus;
    private final Handler main = new Handler(Looper.getMainLooper());
    public IBinder onBind(Intent ignored) { return null; }
    private Notification notification(String message) {
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, ReviewService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        boolean paused = VoiceSession.INSTANCE.getPaused().getValue();
        PendingIntent toggle = PendingIntent.getService(this, 1, new Intent(this, ReviewService.class).setAction(paused ? "resume" : "pause"), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("مراجعة Hirameki الصوتية").setContentText(message).setOngoing(true)
                .addAction(new Notification.Action.Builder(null,paused ? "استئناف" : "إيقاف مؤقت",toggle).build())
                .addAction(new Notification.Action.Builder(null,"إنهاء",stop).build()).build();
    }
    private final String sessionId = java.util.UUID.randomUUID().toString();
    private void traceCard(String event, long cardId) {
        if (event.startsWith("live_saved") || event.startsWith("card_skipped")) VoiceSession.INSTANCE.getRevision().setValue(System.currentTimeMillis());
        String entry = System.currentTimeMillis() + " session=" + sessionId + " " + event + " card=" + cardId + " locked=" + getSystemService(KeyguardManager.class).isKeyguardLocked() + " interactive=" + getSystemService(PowerManager.class).isInteractive();
        try (java.io.PrintWriter log = new java.io.PrintWriter(openFileOutput("voice-session.log", MODE_APPEND))) { log.println(entry); } catch (java.io.IOException ignored) {}
        android.util.Log.i("HiramekiVoice", event + " card=" + cardId
                + " interactive=" + getSystemService(PowerManager.class).isInteractive()
                + " locked=" + getSystemService(KeyguardManager.class).isKeyguardLocked());
    }
    private void status(String message) {
        if (stopped) return;
        VoiceSession.INSTANCE.getStatus().setValue(message);
        getSharedPreferences("review",MODE_PRIVATE).edit().putString("status",message).apply();
        if (!stopped) getSystemService(NotificationManager.class).notify(17, notification(message));
    }
    public int onStartCommand(Intent intent,int flags,int startId) {
        if (intent == null || "stop".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if ("pause".equals(intent.getAction()) || "resume".equals(intent.getAction())) {
            if (!started) { stopSelf(); return START_NOT_STICKY; }
            boolean pause = "pause".equals(intent.getAction());
            VoiceSession.INSTANCE.setPause(pause);
            status(pause ? "المراجعة متوقفة مؤقتًا" : "جارٍ استئناف المراجعة");
            return START_NOT_STICKY;
        }
        if (started) return START_NOT_STICKY;
        started = true;
        VoiceSession.INSTANCE.getActive().setValue(true);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"جلسة صوتية",NotificationManager.IMPORTANCE_LOW));
        startForeground(17,notification("بدء الجلسة"));
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"HiramekiVoice:review");
        wake.acquire(45*60*1000L);
        audio = getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener(change -> {
                    if (change < 0 && !stopped) { status("توقفت الجلسة عند مقاطعة الصوت."); stopSelf(); }
                }).build();
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            status("مسار الصوت مشغول."); stopSelf(); return START_NOT_STICKY;
        }
        if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            for (AudioDeviceInfo device : audio.getAvailableCommunicationDevices()) {
                if (device.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO || device.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET) {
                    oldMode = audio.getMode();
                    audio.setMode(AudioManager.MODE_IN_COMMUNICATION);
                    routed = audio.setCommunicationDevice(device);
                    if (!routed) audio.setMode(oldMode);
                    break;
                }
            }
        }
        worker.submit(() -> {
            try {
                AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(routed ? AudioAttributes.USAGE_VOICE_COMMUNICATION : AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
                new LiveReview(queue, getApplicationContext(), intent.getLongExtra("started_at", SystemClock.elapsedRealtime()), attributes,
                    message -> { status(message); return kotlin.Unit.INSTANCE; },
                    (event, card) -> { traceCard(event, card); return kotlin.Unit.INSTANCE; })
                    .run(VoiceSettings.INSTANCE.key(this), VoiceSettings.INSTANCE.voice(this), VoiceSettings.INSTANCE.correction(this), VoiceSettings.INSTANCE.guidance(this));
            }
            catch (Exception e) { if (!stopped) status(e.getMessage()==null ? "توقفت الجلسة. حاول مجددًا." : e.getMessage()); }
            finally { main.post(this::stopSelf); }
        });
        return START_NOT_STICKY;
    }
    public void onDestroy() {
        stopped=true;
        VoiceSession.INSTANCE.getActive().setValue(false);
        VoiceSession.INSTANCE.getQuestion().setValue("");
        VoiceSession.INSTANCE.setPause(false);
        worker.shutdownNow();
        stopForeground(STOP_FOREGROUND_REMOVE);
        if(routed) { audio.clearCommunicationDevice(); audio.setMode(oldMode); }
        if(audio!=null && focus!=null) audio.abandonAudioFocusRequest(focus);
        if(wake!=null && wake.isHeld()) wake.release();
        super.onDestroy();
    }
}

