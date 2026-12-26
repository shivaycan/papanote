package com.papanotes.capture;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONObject;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import android.view.View;
import android.widget.RemoteViews;

public class RecordWidget extends AppWidgetProvider {
    static final int IDLE = 0, PREPARING = 1, RECORDING = 2, SAVED = 3, ERROR = 4;
    private static volatile int currentState = IDLE;

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) manager.updateAppWidget(id, views(context, currentState));
    }

    static void show(Context context, int state) {
        currentState = state;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        manager.updateAppWidget(new ComponentName(context, RecordWidget.class), views(context, state));
    }

    static void refresh(Context context) { show(context, currentState); }

    @Override public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (Intent.ACTION_DATE_CHANGED.equals(intent.getAction()) || Intent.ACTION_TIME_CHANGED.equals(intent.getAction()) || Intent.ACTION_TIMEZONE_CHANGED.equals(intent.getAction())) refresh(context);
    }

    private static final class Preview { final long when; final String text; Preview(long w,String t){when=w;text=t;} }
    private static String todayNotes(Context context) {
        Calendar start = Calendar.getInstance(); start.set(Calendar.HOUR_OF_DAY,0); start.set(Calendar.MINUTE,0); start.set(Calendar.SECOND,0); start.set(Calendar.MILLISECOND,0);
        Calendar end = (Calendar) start.clone(); end.add(Calendar.DAY_OF_YEAR,1);
        long since = start.getTimeInMillis(), until = end.getTimeInMillis();
        ArrayList<Preview> notes = new ArrayList<>();
        File database = context.getDatabasePath("notebook.db");
        if (database.exists()) try (SQLiteDatabase db = SQLiteDatabase.openDatabase(database.getPath(), null, SQLiteDatabase.OPEN_READONLY); Cursor c = db.rawQuery("SELECT created,text FROM notes WHERE created>=? AND created<? ORDER BY created DESC LIMIT 5",new String[]{Long.toString(since),Long.toString(until)})) {
            while (c.moveToNext()) notes.add(new Preview(c.getLong(0),c.getString(1)));
        } catch (Exception e) { State.log(context,"Widget could not read written notes: " + e.getClass().getSimpleName()); }
        File[] files = State.directory(context).listFiles((dir,name)->name.endsWith(".wav"));
        if (files != null) for (File audio : files) try {
            File meta = new File(audio.getParentFile(), audio.getName().replace(".wav", ".json"));
            JSONObject j;
            synchronized (Transcription.META_LOCK) { j = new JSONObject(new String(Files.readAllBytes(meta.toPath()), StandardCharsets.UTF_8)); }
            long when = j.optLong("startedAt",audio.lastModified());
            if (when < since || when >= until) continue;
            String text = j.has("editedText") ? j.optString("editedText","") : j.optString("transcript","");
            if (text.trim().isEmpty()) text = j.optString("transcriptionState","").equals("failed") ? "ऑडियो सेव है" : "लिखा जा रहा है…";
            notes.add(new Preview(when,text));
        } catch (Exception e) { State.log(context,"Widget could not read recording metadata: " + audio.getName()); }
        notes.sort((a,b)->Long.compare(b.when,a.when));
        if (notes.isEmpty()) return "आपकी बातें यहाँ दिखेंगी";
        StringBuilder text = new StringBuilder();
        SimpleDateFormat time = new SimpleDateFormat("h:mm",Locale.getDefault());
        for(int i=0;i<Math.min(5,notes.size());i++) {
            if(i>0) text.append('\n');
            Preview n=notes.get(i); String clean=n.text.replaceAll("\\s+"," ").trim();
            if(clean.length()>42) clean=clean.substring(0,42)+"…";
            text.append(time.format(new Date(n.when))).append("  ").append(clean);
        }
        return text.toString();
    }

    private static RemoteViews views(Context context, int state) {
        Intent launch = new Intent(context, WidgetRecordReceiver.class).setAction("com.papanotes.capture.WIDGET_RECORD");
        PendingIntent pending = PendingIntent.getBroadcast(context, 73, launch, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.widget_record);
        view.setOnClickPendingIntent(R.id.widget_record, pending);
        boolean busy = state == PREPARING || state == RECORDING;
        String label = state == PREPARING ? "तैयार हो रहा है…" : state == RECORDING ? "बोलिए पापा" : state == SAVED ? "हो गया ✓" : state == ERROR ? "फिर कोशिश करें" : "हेलो पापा";
        view.setTextViewText(R.id.widget_label, label);
        view.setTextColor(R.id.widget_label, busy ? Color.rgb(255, 205, 195) : Color.rgb(242, 242, 240));
        view.setViewVisibility(R.id.widget_icon, busy ? View.GONE : View.VISIBLE);
        view.setViewVisibility(R.id.widget_progress, busy ? View.VISIBLE : View.GONE);
        view.setInt(R.id.widget_record, "setBackgroundResource", busy ? R.drawable.widget_recording_background : R.drawable.widget_background);
        view.setTextViewText(R.id.widget_notes, todayNotes(context));
        view.setContentDescription(R.id.widget_record, label);
        return view;
    }
}
