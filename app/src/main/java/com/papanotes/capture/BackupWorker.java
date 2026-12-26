package com.papanotes.capture;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import androidx.annotation.NonNull;
import androidx.work.*;
import org.json.*;
import java.io.*;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;

public final class BackupWorker extends Worker {
    public BackupWorker(@NonNull Context context,@NonNull WorkerParameters params){super(context,params);}
    static void schedule(Context c){
        PeriodicWorkRequest daily=new PeriodicWorkRequest.Builder(BackupWorker.class,1,TimeUnit.DAYS).setInitialDelay(1,TimeUnit.DAYS).build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("daily-backup",ExistingPeriodicWorkPolicy.UPDATE,daily);
        backupNow(c);
    }
    static void backupNow(Context c){
        WorkManager.getInstance(c).enqueue(new OneTimeWorkRequest.Builder(BackupWorker.class).build());
    }
    @NonNull @Override public Result doWork(){
        Context c=getApplicationContext();String saved=c.getSharedPreferences("backup",0).getString("tree","");
        if(saved.isEmpty())return Result.success();
        Uri tree=Uri.parse(saved);Uri document=null;
        try{
            Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            String name="papanotes-"+new SimpleDateFormat("yyyy-MM-dd-HHmmss",Locale.US).format(new Date())+".zip";
            document=DocumentsContract.createDocument(c.getContentResolver(),parent,"application/zip",name);
            if(document==null)throw new IOException("Backup folder rejected new file");
            try(OutputStream raw=c.getContentResolver().openOutputStream(document,"w");ZipOutputStream zip=new ZipOutputStream(raw)){
                JSONObject manifest=new JSONObject();manifest.put("version",1);JSONArray notes=new JSONArray();
                File database=c.getDatabasePath("notebook.db");
                if(database.exists())try(SQLiteDatabase db=SQLiteDatabase.openDatabase(database.getPath(),null,SQLiteDatabase.OPEN_READONLY);Cursor rows=db.rawQuery("SELECT created,text FROM notes",null)){
                    while(rows.moveToNext()){JSONObject n=new JSONObject();n.put("created",rows.getLong(0));n.put("text",rows.getString(1));notes.put(n);}
                }
                manifest.put("notes",notes);put(zip,"manifest.json",manifest.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                File[] recordings=State.directory(c).listFiles((d,n)->n.endsWith(".wav")||n.endsWith(".json"));
                if(recordings!=null)for(File f:recordings)if(f.isFile())put(zip,"recordings/"+f.getName(),Files.readAllBytes(f.toPath()));
            }
            c.getSharedPreferences("backup",0).edit().putLong("lastSuccess",System.currentTimeMillis()).remove("lastError").apply();
            return Result.success();
        }catch(Exception e){
            if(document!=null)try{DocumentsContract.deleteDocument(c.getContentResolver(),document);}catch(Exception ignored){}
            c.getSharedPreferences("backup",0).edit().putString("lastError",e.getMessage()).apply();
            return Result.retry();
        }
    }
    private static void put(ZipOutputStream zip,String path,byte[] bytes)throws IOException{zip.putNextEntry(new ZipEntry(path));zip.write(bytes);zip.closeEntry();}
}
