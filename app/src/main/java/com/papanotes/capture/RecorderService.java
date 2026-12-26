package com.papanotes.capture;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;
import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class RecorderService extends Service {
    static volatile boolean active;
    private volatile boolean stop;
    private final Handler main = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    private static final String CHANNEL="recording";
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i == null) { stopSelf(); return START_NOT_STICKY; }
        if ("STOP".equals(i.getAction())) { stop=true; if(!active) stopSelf(); return START_NOT_STICKY; }
        if (active) { State.log(this,"Duplicate start ignored"); return START_NOT_STICKY; }
        active=true; stop=false;
        try {
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Active audio recording",NotificationManager.IMPORTANCE_LOW);
            channel.enableVibration(false); channel.setSound(null,null);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
            PendingIntent stopIntent=PendingIntent.getService(this,1,new Intent(this,RecorderService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(com.papanotes.capture.R.drawable.ic_mic)
                .setContentTitle("papanotes is recording").setContentText("Stops after a pause · tap Stop to save")
                .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).addAction(new Notification.Action.Builder(null,"Stop and save",stopIntent).build()).build();
            startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"PapaNotes:Capture"); wake.acquire(75000);
            boolean locked=i.getBooleanExtra("lockedAtTrigger",State.locked(this));
            new Thread(() -> record(locked),"PapaAudioCapture").start();
        } catch(Exception e) { failed(e); cleanup(); }
        return START_NOT_STICKY;
    }
    private void record(boolean lockedAtTrigger) {
        AudioRecord recorder=null;
        File partial=null;
        RandomAccessFile out=null;
        long bytes=0, start=System.currentTimeMillis();
        boolean saved=false, heard=false;
        String reason="manual";
        try {
            if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED) throw new SecurityException("Microphone permission missing");
            int minimum=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(minimum<=0) throw new IOException("16 kHz microphone format unavailable");
            recorder=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(minimum*2,6400));
            if(recorder.getState()!=AudioRecord.STATE_INITIALIZED) throw new IOException("Microphone did not initialize");
            String stem=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date(start))+"-"+UUID.randomUUID().toString().substring(0,8);
            partial=new File(State.directory(this),stem+".partial");
            out=new RandomAccessFile(partial,"rw"); Wav.header(out,0);
            recorder.startRecording();
            if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException("Microphone is not recording");
            Endpoint endpoint=new Endpoint(getSharedPreferences("test",0).getInt("threshold",700));
            short[] samples=new short[1600]; byte[] encoded=new byte[3200];
            long began=SystemClock.elapsedRealtime(), lastUpdate=0;
            boolean ready=false;
            while(!stop) {
                int count=recorder.read(samples,0,samples.length,AudioRecord.READ_BLOCKING);
                if(count<=0) throw new IOException("Microphone read failed: "+count);
                if(Build.VERSION.SDK_INT>=29) {
                    AudioRecordingConfiguration configuration=recorder.getActiveRecordingConfiguration();
                    if(configuration!=null && configuration.isClientSilenced()) throw new IOException("Android silenced this microphone; another app may be using it");
                }
                long sum=0;
                for(int k=0;k<count;k++) { sum+=(long)samples[k]*samples[k]; encoded[k*2]=(byte)samples[k]; encoded[k*2+1]=(byte)(samples[k]>>8); }
                out.write(encoded,0,count*2); bytes+=count*2;
                if(!ready) {
                    ready=true; RecordWidget.show(this, RecordWidget.RECORDING); State.buzz(this,0);
                    State.status(this,"Listening — बोलिए\nLocked at trigger: "+lockedAtTrigger+"\nLocked now: "+State.locked(this),false);
                }
                long elapsed=SystemClock.elapsedRealtime()-began;
                int rms=(int)Math.sqrt((double)sum/count);
                String result=endpoint.update(elapsed,rms,count*1000L/16000);
                heard=endpoint.heard();
                if(elapsed-lastUpdate>=1000) { lastUpdate=elapsed; State.status(this,"Listening · "+elapsed/1000+"s · level "+rms+"\nSound detected: "+heard+"\nLocked now: "+State.locked(this),false); }
                if(result!=null) { reason=result; break; }
            }
            recorder.stop(); recorder.release(); recorder=null;
            if(bytes==0 || (!heard && !"manual".equals(reason))) {
                out.close(); out=null;
                if(!partial.delete()) State.log(this,"Could not remove empty attempt");
                RecordWidget.show(this, RecordWidget.ERROR); State.buzz(this,2); State.status(this,"No speech-level sound detected. Nothing saved. Try speaking closer or lowering the threshold in setup.",true);
                return;
            }
            Wav.header(out,bytes); out.getFD().sync(); out.close(); out=null;
            File audio=new File(State.directory(this),stem+".wav");
            Files.move(partial.toPath(),audio.toPath(),StandardCopyOption.ATOMIC_MOVE);
            JSONObject metadata=new JSONObject();
            metadata.put("transcriptionState","pending"); metadata.put("startedAt",start); metadata.put("durationMs",bytes*1000/32000); metadata.put("reason",reason);
            metadata.put("lockedAtTrigger",lockedAtTrigger); metadata.put("lockedAtSave",State.locked(this)); metadata.put("soundDetected",heard);
            metadata.put("model",Build.MANUFACTURER+" "+Build.MODEL); metadata.put("android",Build.VERSION.RELEASE);
            AtomicFile atomic=new AtomicFile(new File(State.directory(this),stem+".json"));
            FileOutputStream stream=null;
            try { stream=atomic.startWrite(); stream.write(metadata.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8)); atomic.finishWrite(stream); }
            catch(Exception e) { if(stream!=null) atomic.failWrite(stream); throw e; }
            saved=true; RecordWidget.show(this, RecordWidget.SAVED); State.buzz(this,1);
            try { Transcription.enqueue(this,audio); } catch (RuntimeException e) { State.log(this,"Transcription could not be queued: " + e.getMessage()); }
            State.status(this,"Saved · "+bytes*1000/32000+" ms\nLocked at trigger: "+lockedAtTrigger+"\nLocked at save: "+State.locked(this)+"\nReason: "+reason,true);
        } catch(Exception e) { failed(e); }
        finally {
            if(recorder!=null) { try{recorder.stop();}catch(Exception ignored){} recorder.release(); }
            if(out!=null) { try{Wav.header(out,bytes);out.getFD().sync();out.close();}catch(Exception ignored){} }
            if(!saved && partial!=null && partial.exists()) State.log(this,"Partial recording retained for recovery: "+partial.getName());
            main.post(this::cleanup);
        }
    }
    private void failed(Exception e) { RecordWidget.show(this, RecordWidget.ERROR); State.buzz(this,2); State.status(this,"Recording failed: "+e.getClass().getSimpleName()+" · "+e.getMessage(),true); }
    private void cleanup() { active=false; if(wake!=null && wake.isHeld())wake.release(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); Context app = getApplicationContext(); main.postDelayed(() -> { if (!active) RecordWidget.show(app, RecordWidget.IDLE); }, 1200); }
    @Override public void onDestroy() { stop=true; super.onDestroy(); }
}
