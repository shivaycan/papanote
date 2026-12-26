package com.papanotes.capture;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.*;
import android.widget.*;

public class CaptureActivity extends Activity {
    private boolean requested, registered, navigating;
    private TextView status;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BroadcastReceiver updates = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (navigating) return;
            status.setText(i.getStringExtra("message"));
            if (i.getBooleanExtra("done", false)) handler.postDelayed(() -> finishAndRemoveTask(), 1800);
        }
    };
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true); setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(24,64,24,32);
        content.addView(State.text(this, "Papa Record", 30));
        status = State.text(this, "Preparing microphone…\nWait for one short vibration.", 23); content.addView(status);
        content.addView(State.text(this, "एक कंपन → बोलिए\nदो कंपन → रिकॉर्डिंग सेव\nतीन लंबे कंपन → समस्या\n\nPausing for about 1.2 seconds saves automatically.\nThis test uses a simple volume threshold, not speech recognition.", 18));
        Button stop = new Button(this); stop.setText("Stop and save"); stop.setOnClickListener(v -> { if (RecorderService.active) startService(new Intent(this, RecorderService.class).setAction("STOP")); }); content.addView(stop);
        Button close = new Button(this); close.setText("Close screen (recording continues)"); close.setOnClickListener(v -> finishAndRemoveTask()); content.addView(close);
        Button notebook = new Button(this); notebook.setText("Setup & saved recordings (unlock required)");
        notebook.setOnClickListener(v -> {
            if (State.locked(this)) {
                getSystemService(KeyguardManager.class).requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                    @Override public void onDismissSucceeded() { openNotebook(); }
                });
            } else openNotebook();
        });
        content.addView(notebook);
        setContentView(content); State.insets(content);
        State.receive(this, updates); registered = true;
        State.log(this, "Capture opened; locked=" + State.locked(this) + "; source=" + getIntent().getStringExtra("source"));
    }
    private void openNotebook() {
        if (State.locked(this) || isFinishing()) return;
        navigating = true; requested = true; handler.removeCallbacksAndMessages(null);
        if (RecorderService.active) startService(new Intent(this, RecorderService.class).setAction("STOP"));
        startActivity(new Intent(this, NotebookActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus || requested || navigating) return;
        requested = true;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.setText("Setup needed. Tap Setup & saved recordings, unlock, and allow microphone access first."); State.buzz(this, 2); return;
        }
        try {
            startForegroundService(new Intent(this, RecorderService.class).putExtra("lockedAtTrigger", State.locked(this)));
        } catch (RuntimeException e) {
            State.status(this, "Start blocked: " + e.getClass().getSimpleName() + " " + e.getMessage(), true); State.buzz(this,2);
        }
    }
    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (registered) unregisterReceiver(updates);
        super.onDestroy();
    }
}
