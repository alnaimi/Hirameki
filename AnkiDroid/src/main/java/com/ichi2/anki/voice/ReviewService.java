// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.voice;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class ReviewService extends Service {
    private final VoiceQueue queue = new VoiceQueue();
    private static final String CHANNEL = "spoken-review";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final CompletableFuture<Integer> initialized = new CompletableFuture<>();
    private final Map<String, CompletableFuture<Void>> speaking = new ConcurrentHashMap<>();
    private volatile boolean stopped;
    private boolean started;
    private TextToSpeech tts;
    private PowerManager.WakeLock wake;
    private AudioManager audio;
    private boolean routed;
    private int oldMode;
    private AudioFocusRequest focus;
    private final Handler main = new Handler(Looper.getMainLooper());
    public IBinder onBind(Intent ignored) { return null; }
    private Notification notification(String message) {
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, ReviewService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("مراجعة Hirameki الصوتية").setContentText(message).setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"إيقاف",stop).build()).build();
    }
    private void traceCard(String event, long cardId) {
        android.util.Log.i("HiramekiVoice", event + " card=" + cardId
                + " interactive=" + getSystemService(PowerManager.class).isInteractive()
                + " locked=" + getSystemService(KeyguardManager.class).isKeyguardLocked());
    }
    private void status(String message) {
        getSharedPreferences("review",MODE_PRIVATE).edit().putString("status",message).apply();
        if (!stopped) getSystemService(NotificationManager.class).notify(17, notification(message));
    }
    public int onStartCommand(Intent intent,int flags,int startId) {
        if (intent == null || "stop".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (started) return START_NOT_STICKY;
        started = true;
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
        tts = new TextToSpeech(this, initialized::complete);
        worker.submit(() -> {
            try { session(intent.getBooleanExtra("correction",true), intent.getStringExtra("key"),intent.getLongExtra("deck",0)); }
            catch (Exception e) { if (!stopped) status(e.getMessage()==null ? "توقفت الجلسة. حاول مجددًا." : e.getMessage()); }
            finally { main.post(this::stopSelf); }
        });
        return START_NOT_STICKY;
    }
    private String asset(String file) throws IOException {
        try (InputStream in=getAssets().open(file)) { return new String(in.readAllBytes(),StandardCharsets.UTF_8); }
    }
    private void check() throws InterruptedException { if(stopped || Thread.currentThread().isInterrupted()) throw new InterruptedException(); }
    private void say(String text) throws Exception {
        check();
        String id=UUID.randomUUID().toString();
        CompletableFuture<Void> done=new CompletableFuture<>();
        speaking.put(id,done);
        try {
            if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,id)==TextToSpeech.ERROR) throw new IllegalStateException("تعذّر نطق النص العربي.");
            done.get(35,TimeUnit.SECONDS);
        } finally { speaking.remove(id); }
    }
    private void session(boolean correction,String key,long deck) throws Exception {
        if(initialized.get(12,TimeUnit.SECONDS)!=TextToSpeech.SUCCESS || tts.setLanguage(Locale.forLanguageTag("ar"))<0)
            throw new IllegalStateException("فعّل صوت العربية في إعدادات تحويل النص إلى كلام.");
        tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(routed?AudioAttributes.USAGE_VOICE_COMMUNICATION:AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            public void onStart(String id) {}
            public void onDone(String id) { CompletableFuture<Void> f=speaking.get(id); if(f!=null) f.complete(null); }
            public void onError(String id) { CompletableFuture<Void> f=speaking.get(id); if(f!=null) f.completeExceptionally(new IOException("تعذّر نطق النص.")); }
        });
        queue.open(deck);
        JSONArray fixture=new JSONArray(asset("voice/cards.json"));
        JSONObject pronunciation=new JSONObject(asset("voice/pronunciation.json"));
        Set<Long> seen=new HashSet<>();
        while(true) {
            check();
            VoiceQueue.Prompt item=queue.next();
            if(item==null) break;
            String question=item.getQuestion();
            String fixtureId=null;
            for(int i=0;i<fixture.length();i++) {
                JSONObject entry=fixture.getJSONObject(i);
                if(question.equals(entry.getString("front")) && item.getAnswer().equals(entry.getString("back"))) {
                    fixtureId=entry.getString("id");
                    question="pond".equals(fixtureId)?"كَيْفَ يَتَبَخَّرُ مَاءُ الْبِرْكَةِ دُونَ الْوُصُولِ إِلَى الْغَلَيَانِ؟":pronunciation.optString(fixtureId,question);
                    break;
                }
            }
            if(fixtureId==null && (key==null || key.isEmpty())) throw new IllegalStateException("أدخل مفتاح Gemini لمراجعة هذه البطاقة.");


            status("قراءة السؤال"); say(question);
            traceCard("question_spoken", item.getId());
            String verdict="retry";
            for(int attempt=0; attempt<3 && verdict.equals("retry"); attempt++) {
                status("أستمع إلى إجابتك"); byte[] pcm=listen(); check();
                if(pcm.length>0) { status("تقييم الإجابة"); verdict=Grader.grade(fixtureId,question,item.getAnswer(),pcm,key); }
                if(verdict.equals("retry") && attempt<2) say("لم تتضح الإجابة. حاول مرة أخرى.");
            }
            if(verdict.equals("retry")) throw new IllegalStateException("توقفت الجلسة دون تقييم هذه الإجابة.");
            boolean correct=verdict.equals("correct");
            check();
            queue.save(item,correct);
            traceCard("review_saved", item.getId());
            seen.add(item.getId());
            status("أرسِل التقييم إلى Hirameki"); say(correct?"إجابة صحيحة.":correction?"إجابة غير صحيحة. "+item.getAnswer():"إجابة غير صحيحة.");
        }
        String end=seen.isEmpty()?"لا توجد بطاقات مستحقة في هذه الحزمة.":"انتهت الجلسة.";
        status(end); say(end);
    }
    private byte[] listen() throws Exception {
        int size=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord recorder=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(size,4096));
        try {
            recorder.startRecording();
            if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException("تعذّر بدء الميكروفون.");
            ByteArrayOutputStream pcm=new ByteArrayOutputStream();
            short[] frame=new short[320]; int silent=0, voiced=0;
            long until=SystemClock.elapsedRealtime()+12000;
            ArrayDeque<byte[]> preroll=new ArrayDeque<>();
            while(SystemClock.elapsedRealtime()<until) {
                check();
                int n=recorder.read(frame,0,frame.length);
                if(n<=0) throw new IOException("انقطع الميكروفون.");
                long sum=0; byte[] bytes=new byte[n*2];
                for(int i=0;i<n;i++) { int v=frame[i]; sum+=(long)v*v; bytes[i*2]=(byte)v; bytes[i*2+1]=(byte)(v>>8); }
                boolean loud=sum/n>320L*320;
                if(voiced==0 && !loud) { preroll.add(bytes); if(preroll.size()>8) preroll.remove(); continue; }
                if(voiced==0) { until=SystemClock.elapsedRealtime()+18000; for(byte[] part:preroll) pcm.write(part); }
                pcm.write(bytes);
                if(loud) { voiced+=n; silent=0; } else silent+=n;
                if(silent>=22400) break;
            }
            return voiced>=1280?pcm.toByteArray():new byte[0];
        } finally { recorder.release(); }
    }
    public void onDestroy() {
        stopped=true;
        worker.shutdownNow();
        if(tts!=null) { tts.stop(); tts.shutdown(); }
        if(routed) { audio.clearCommunicationDevice(); audio.setMode(oldMode); }
        if(audio!=null && focus!=null) audio.abandonAudioFocusRequest(focus);
        if(wake!=null && wake.isHeld()) wake.release();
        super.onDestroy();
    }
}
