package com.papanotes.capture;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

final class BackupRestore {
    static void merge(Context context,Uri uri)throws Exception{
        File directory=State.directory(context);Map<String,byte[]> recordings=new HashMap<>();JSONObject manifest=null;long total=0;
        try(ZipInputStream zip=new ZipInputStream(context.getContentResolver().openInputStream(uri))){
            ZipEntry entry;while((entry=zip.getNextEntry())!=null){
                String name=entry.getName();if(name.equals("manifest.json")||name.matches("recordings/[A-Za-z0-9._-]+\\.(wav|json)")){
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int count;
                    while((count=zip.read(buffer))!=-1){total+=count;if(total>500_000_000L)throw new IOException("Backup is too large");bytes.write(buffer,0,count);}
                    if(name.equals("manifest.json"))manifest=new JSONObject(bytes.toString("UTF-8"));else recordings.put(name.substring(11),bytes.toByteArray());
                }else throw new IOException("Unexpected file in backup");
                zip.closeEntry();
            }
        }
        if(manifest==null||manifest.optInt("version")!=1)throw new IOException("Unsupported backup file");
        JSONArray notes=manifest.getJSONArray("notes");
        for(String name:recordings.keySet())if(name.endsWith(".wav")&&!recordings.containsKey(name.replace(".wav",".json")))throw new IOException("Recording metadata missing");
        if(RecorderService.active)throw new IOException("Wait for recording to finish");
        synchronized(Transcription.META_LOCK){
            for(Map.Entry<String,byte[]> file:recordings.entrySet()){
                File target=new File(directory,file.getKey());if(!target.exists())Files.write(target.toPath(),file.getValue());
            }
            File dbFile=context.getDatabasePath("notebook.db");
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(dbFile.getPath(),null,SQLiteDatabase.OPEN_READWRITE)){
                db.beginTransaction();try{
                    for(int i=0;i<notes.length();i++){
                        JSONObject n=notes.getJSONObject(i);long created=n.getLong("created");String text=n.getString("text");
                        try(Cursor existing=db.rawQuery("SELECT 1 FROM notes WHERE created=? AND text=? LIMIT 1",new String[]{Long.toString(created),text})){
                            if(existing.moveToFirst())continue;
                        }
                        ContentValues values=new ContentValues();values.put("created",created);values.put("text",text);db.insertOrThrow("notes",null,values);
                    }
                    db.setTransactionSuccessful();
                }finally{db.endTransaction();}
            }
        }
        RecordWidget.refresh(context);
    }
}
