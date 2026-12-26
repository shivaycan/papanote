package com.papanotes.capture;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Test whether the user's widget tap can start the microphone service while locked. */
public class WidgetRecordReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        boolean locked = State.locked(context);
        State.log(context, "Widget tapped; locked=" + locked);
        if (RecorderService.active) return;
        RecordWidget.show(context, RecordWidget.PREPARING);
        try {
            context.startForegroundService(new Intent(context, RecorderService.class).putExtra("lockedAtTrigger", locked));
        } catch (RuntimeException e) {
            State.buzz(context, 2);
            RecordWidget.show(context, RecordWidget.ERROR);
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (!RecorderService.active) RecordWidget.show(context.getApplicationContext(), RecordWidget.IDLE);
            }, 1200);
            State.status(context, "Widget recording blocked: " + e.getClass().getSimpleName() + " " + e.getMessage(), true);
        }
    }
}
