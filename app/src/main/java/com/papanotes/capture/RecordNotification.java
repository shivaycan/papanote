package com.papanotes.capture;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;

/** A normal, user-controlled notification; no idle service or microphone. */
final class RecordNotification {
    private static final String CHANNEL = "quick_capture";
    private static final int ID = 42;
    static void show(Context context) {
        if (!context.getSharedPreferences("test", 0).getBoolean("recordNotification", true)) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                || !manager.areNotificationsEnabled()) {
            State.log(context, "Record notification unavailable: notification permission/settings");
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Lock-screen Record button", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Optional tap-to-record control. No microphone access until you tap.");
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(channel);
        Intent intent = new Intent(context, CaptureActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("source", "lock-notification");
        PendingIntent capture = PendingIntent.getActivity(context, ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Action record = new Notification.Action.Builder(null, "Record note", capture)
                .setAuthenticationRequired(false).build();
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle("Record note · बोलकर नोट लें")
                .setContentText("Tap to record. Speak after one vibration.")
                .setStyle(new Notification.BigTextStyle().bigText("Tap Record note, wait for one short vibration, then speak. Two short vibrations confirm saving."))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(capture).addAction(record)
                .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true)
                .setShowWhen(false).setLocalOnly(true).build();
        manager.notify(ID, notification);
        State.log(context, "Record notification posted; locked=" + State.locked(context));
    }
    static void enable(Context c) {
        c.getSharedPreferences("test", 0).edit().putBoolean("recordNotification", true).apply();
        show(c);
    }
    static void hide(Context c) {
        c.getSharedPreferences("test", 0).edit().putBoolean("recordNotification", false).apply();
        c.getSystemService(NotificationManager.class).cancel(ID);
    }
}
