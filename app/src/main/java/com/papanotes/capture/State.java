package com.papanotes.capture;

import android.app.KeyguardManager;
import android.content.*;
import android.os.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class State {
    static final String UPDATE = "com.papanotes.capture.UPDATE";
    static boolean locked(Context c) { return c.getSystemService(KeyguardManager.class).isDeviceLocked(); }
    static synchronized void log(Context c, String message) {
        String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + " " + message;
        android.util.Log.i("PapaCapture", line);
        SharedPreferences p = c.getSharedPreferences("test", 0);
        String history = p.getString("log", "") + line + "\n";
        if (history.length() > 20000) history = history.substring(history.length()-20000);
        p.edit().putString("log", history).apply();
    }
    static void status(Context c, String message, boolean done) {
        log(c, message);
        c.sendBroadcast(new Intent(UPDATE).setPackage(c.getPackageName()).putExtra("message", message).putExtra("done", done));
    }
    static void buzz(Context c, int kind) {
        Vibrator v = c.getSystemService(Vibrator.class);
        long[] pattern = kind == 0 ? new long[]{0,100} : kind == 1 ? new long[]{0,100,110,100} : new long[]{0,300,100,300,100,300};
        if (v != null) v.vibrate(VibrationEffect.createWaveform(pattern, -1));
    }
    static File directory(Context c) { File f = new File(c.getFilesDir(), "recordings"); f.mkdirs(); return f; }
    static void receive(Context c, BroadcastReceiver receiver) {
        c.registerReceiver(receiver, new IntentFilter(UPDATE), Context.RECEIVER_NOT_EXPORTED);
    }
    static TextView text(Context c, String value, int size) {
        TextView t = new TextView(c); t.setText(value); t.setTextSize(size); t.setTextColor(0xff153e35); t.setPadding(0,12,0,12); return t;
    }
    static void insets(android.view.View v) {
        v.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = insets.getSystemWindowInsetTop(), bottom = insets.getSystemWindowInsetBottom();
            view.setPadding(24, top + 24, 24, bottom + 24); return insets;
        });
        v.requestApplyInsets();
    }
}
