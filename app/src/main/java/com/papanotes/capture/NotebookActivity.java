package com.papanotes.capture;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.*;
import java.util.*;

public class NotebookActivity extends Activity {
    private final int ink=0xfff2f2f0, muted=0xffa8ada9, accent=0xffb8d6c1, paper=0xff111312;
    private final int surface=0xff202321, surfaceAlt=0xff2b302d, divider=0xff363b38;
    private Long selectedDay;
    private final Set<String> selectedNotes=new HashSet<>();
    private LinearLayout list; private ScrollView notesScroll; private View latestToday; private MediaPlayer player; private File playingFile; private TextView playingButton; private Db db; private String query=""; private boolean registered;
    private final BroadcastReceiver updates=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){if(i.getBooleanExtra("done",false)) refresh();}};
    private static final int PICK_BACKUP_FOLDER=41, PICK_BACKUP_FILE=42;
    private static class Db extends SQLiteOpenHelper {
        Db(Context c){super(c,"notebook.db",null,1);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, created INTEGER NOT NULL, text TEXT NOT NULL)");}
        public void onUpgrade(SQLiteDatabase d,int a,int b){}
    }
    private static class Entry { long when, id; String text="", name="", status="", transcript="", error=""; File audio, meta; boolean partial; }
    @Override public void onCreate(Bundle b){super.onCreate(b); db=new Db(this); if(b!=null && b.containsKey("day"))selectedDay=b.getLong("day");}
    @Override public void onStart(){super.onStart();if(State.locked(this)){finish();return;}State.receive(this,updates);registered=true;recoverPending();render();}
    @Override public void onStop(){if(registered){unregisterReceiver(updates);registered=false;}stopPlayback();super.onStop();}
    @Override public void onDestroy(){db.close();super.onDestroy();}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private TextView action(String text,Runnable run){TextView t=label(text,14,ink);t.setTypeface(null,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setPadding(dp(16),dp(12),dp(16),dp(12));t.setBackground(bg(surfaceAlt,22));t.setOnClickListener(v->run.run());return t;}
    private TextView link(String text,Runnable run){TextView t=label(text,13,accent);t.setPadding(dp(5),dp(10),dp(5),dp(10));t.setOnClickListener(v->run.run());return t;}
    private void addFooter(LinearLayout root){
        LinearLayout footer=column();footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(8),0,dp(2));
        TextView credit=label("made by shivaygarg",11,muted);credit.setGravity(Gravity.CENTER);footer.addView(credit);
        TextView model=label("Transcription · Google ML Kit Basic · Hindi",10,muted);model.setGravity(Gravity.CENTER);footer.addView(model);
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
    }
    private void render(){
        LinearLayout root=column();root.setBackgroundColor(paper);State.insets(root);setContentView(root);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        if(!selectedNotes.isEmpty()){TextView cancel=link("Cancel",()->{selectedNotes.clear();render();});header.addView(cancel);TextView count=label(selectedNotes.size()+" selected",18,ink);count.setTypeface(null,Typeface.BOLD);header.addView(count,new LinearLayout.LayoutParams(0,-2,1));header.addView(link("Select all",this::selectAll));header.addView(link("Delete",this::deleteSelected));root.addView(header);gap(root,18);ScrollView scroll=new ScrollView(this);notesScroll=scroll;scroll.setFillViewport(true);list=column();scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));addFooter(root);refresh();return;}
        if(selectedDay!=null){TextView back=label("‹",32,ink);back.setGravity(Gravity.CENTER);back.setContentDescription("Back to dates");back.setOnClickListener(v->{selectedDay=null;query="";render();});header.addView(back,new LinearLayout.LayoutParams(dp(40),dp(48)));}
        LinearLayout titleGroup=column();
        TextView title=label(selectedDay==null?"papanotes":day(selectedDay),selectedDay==null?30:26,ink);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));titleGroup.addView(title);
        if(selectedDay!=null){TextView subtitle=label(new SimpleDateFormat("EEEE, d MMMM yyyy",Locale.getDefault()).format(new Date(selectedDay)),13,muted);titleGroup.addView(subtitle);}
        header.addView(titleGroup,new LinearLayout.LayoutParams(0,-2,1));
        if(selectedDay==null){TextView add=action("+",this::newNote);add.setContentDescription("Add a note");header.addView(add);View spacer=new View(this);header.addView(spacer,new LinearLayout.LayoutParams(dp(8),1));}
        TextView settings=action("Settings",this::settings);header.addView(settings);root.addView(header);gap(root,18);
        if(selectedDay==null){
            TextView eyebrow=label("YOUR DAYS",11,muted);eyebrow.setTypeface(null,Typeface.BOLD);eyebrow.setLetterSpacing(.12f);root.addView(eyebrow);gap(root,10);
            EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(ink);search.setHintTextColor(muted);search.setHint("Search notes");search.setPadding(dp(16),0,dp(16),0);search.setBackground(bg(surface,16));search.setText(query);root.addView(search,new LinearLayout.LayoutParams(-1,dp(48)));
            search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();refresh();}public void afterTextChanged(Editable e){}});gap(root,14);
        } else if(dayStart(System.currentTimeMillis())==selectedDay) {
            LinearLayout buttons=new LinearLayout(this);TextView record=action("●   Record",()->{stopPlayback();startActivity(new Intent(this,CaptureActivity.class).putExtra("source","notebook"));});
            buttons.addView(record,new LinearLayout.LayoutParams(0,-2,1));
            if(dayStart(System.currentTimeMillis())==selectedDay){TextView add=action("+   Write a note",()->edit(null));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.leftMargin=dp(8);buttons.addView(add,bp);}
            root.addView(buttons);gap(root,16);
        }
        ScrollView scroll=new ScrollView(this);notesScroll=scroll;scroll.setFillViewport(true);scroll.setClipToPadding(false);list=column();scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));addFooter(root);refresh();
    }
    private void newNote(){new AlertDialog.Builder(this).setTitle("New note").setItems(new String[]{"Record a note","Write a note"},(dialog,index)->{if(index==0){stopPlayback();startActivity(new Intent(this,CaptureActivity.class).putExtra("source","notebook"));}else edit(null);}).setNegativeButton("Cancel",null).show();}
    @Override public void onSaveInstanceState(Bundle b){if(selectedDay!=null)b.putLong("day",selectedDay);super.onSaveInstanceState(b);}
    @Override public void onBackPressed(){if(!selectedNotes.isEmpty()){selectedNotes.clear();render();}else if(selectedDay!=null){selectedDay=null;query="";render();}else super.onBackPressed();}
    private void recoverPending(){
        File[] files=State.directory(this).listFiles((d,n)->n.endsWith(".wav"));
        if(files==null)return;
        for(File f:files)try{
            File meta=new File(f.getParentFile(),f.getName().replace(".wav",".json"));
            JSONObject j=new JSONObject(new String(Files.readAllBytes(meta.toPath()),StandardCharsets.UTF_8));
            String state=j.optString("transcriptionState","");
            if(state.equals("pending")||state.equals("transcribing")||state.equals("downloading")||state.equals("waiting"))Transcription.enqueue(this,f);
        }catch(Exception ex){State.log(this,"Could not inspect recording for transcription: "+f.getName());}
    }
    private static long dayStart(long ms){Calendar c=Calendar.getInstance();c.setTimeInMillis(ms);c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);return c.getTimeInMillis();}
    private ArrayList<Entry> entries(){
        ArrayList<Entry> all=new ArrayList<>();
        try(Cursor c=db.getReadableDatabase().rawQuery("SELECT id, created, text FROM notes",null)){while(c.moveToNext()){Entry e=new Entry();e.id=c.getLong(0);e.when=c.getLong(1);e.text=c.getString(2);all.add(e);}}
        File[] files=State.directory(this).listFiles((d,n)->n.endsWith(".wav")||n.endsWith(".partial"));
        if(files!=null)for(File f:files){Entry e=new Entry();e.audio=f;e.partial=f.getName().endsWith(".partial");e.name=f.getName();e.when=f.lastModified();e.meta=new File(f.getParentFile(),f.getName().replace(".wav",".json"));
            if(!e.partial)try{JSONObject j=new JSONObject(new String(Files.readAllBytes(e.meta.toPath()),StandardCharsets.UTF_8));e.when=j.optLong("startedAt",e.when);e.transcript=j.optString("transcript","");e.text=j.has("editedText")?j.optString("editedText",""):e.transcript;e.status=j.optString("transcriptionState","");e.error=j.optString("transcriptionError","");}catch(Exception ignored){} all.add(e);}
        Collections.sort(all,(a,b)->{int d=Long.compare(dayStart(b.when),dayStart(a.when));return d!=0?d:Long.compare(a.when,b.when);});return all;
    }
    private String day(long ms){Calendar c=Calendar.getInstance();c.setTimeInMillis(ms);Calendar now=Calendar.getInstance();if(c.get(Calendar.YEAR)==now.get(Calendar.YEAR)&&c.get(Calendar.DAY_OF_YEAR)==now.get(Calendar.DAY_OF_YEAR))return "Today";now.add(Calendar.DAY_OF_YEAR,-1);if(c.get(Calendar.YEAR)==now.get(Calendar.YEAR)&&c.get(Calendar.DAY_OF_YEAR)==now.get(Calendar.DAY_OF_YEAR))return "Yesterday";return new SimpleDateFormat("EEEE, d MMMM yyyy",Locale.getDefault()).format(new Date(ms));}
    private String displayText(Entry e){
        if(!e.text.isEmpty())return e.text;
        if(e.partial)return "Incomplete recording · needs recovery";
        if(e.status.equals("downloading"))return "Downloading Hindi model…";
        if(e.status.equals("waiting"))return "Waiting for Hindi model…";
        if(e.status.equals("transcribing")||e.status.equals("pending"))return "Transcribing…";
        if(e.status.equals("failed"))return e.error.isEmpty()?"Transcription unavailable":e.error;
        return "Voice recording";
    }
    private String entryKey(Entry e){return e.audio==null?"text:"+e.id:"audio:"+e.audio.getAbsolutePath();}
    private void toggleSelection(Entry e){String key=entryKey(e);if(!selectedNotes.add(key))selectedNotes.remove(key);render();}
    private void selectAll(){for(Entry e:entries())if(dayStart(e.when)==selectedDay&&!e.partial)selectedNotes.add(entryKey(e));render();}
    private void deleteSelected(){
        final ArrayList<Entry> chosen=new ArrayList<>();for(Entry e:entries())if(dayStart(e.when)==selectedDay&&selectedNotes.contains(entryKey(e))&&!e.partial)chosen.add(e);
        if(chosen.isEmpty()){selectedNotes.clear();render();return;}
        new AlertDialog.Builder(this).setTitle("Delete "+chosen.size()+(chosen.size()==1?" note?":" notes?"))
            .setMessage("Selected notes and their recordings will be permanently deleted.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{stopPlayback();int failed=0;for(Entry e:chosen){if(deleteEntry(e))selectedNotes.remove(entryKey(e));else failed++;}if(failed>0)Toast.makeText(this,"Could not delete "+failed+" note(s)",Toast.LENGTH_LONG).show();else selectedNotes.clear();render();}).show();
    }
    private boolean deleteEntry(Entry e){if(e.audio==null)return db.getWritableDatabase().delete("notes","id=?",new String[]{Long.toString(e.id)})>0; synchronized(Transcription.META_LOCK){if(!e.audio.delete())return false;if(e.meta.exists()&&!e.meta.delete())State.log(this,"Could not delete recording metadata");return true;}}
    private void refresh(){
        RecordWidget.refresh(this);if(list==null)return;list.removeAllViews();ArrayList<Entry> all=entries();
        if(selectedDay==null){
            LinkedHashMap<Long,ArrayList<Entry>> days=new LinkedHashMap<>();
            for(Entry e:all){long key=dayStart(e.when);if(!days.containsKey(key))days.put(key,new ArrayList<>());days.get(key).add(e);}
            String term=query.trim().toLowerCase(Locale.ROOT);int visible=0;
            for(Map.Entry<Long,ArrayList<Entry>> group:days.entrySet()){
                long date=group.getKey();ArrayList<Entry> entries=group.getValue();Entry latest=entries.get(entries.size()-1);
                boolean matches=term.isEmpty()||day(date).toLowerCase(Locale.ROOT).contains(term)||new SimpleDateFormat("d MMMM yyyy",Locale.getDefault()).format(new Date(date)).toLowerCase(Locale.ROOT).contains(term);
                if(!matches)for(Entry e:entries)if(e.text.toLowerCase(Locale.ROOT).contains(term)){matches=true;break;}
                if(!matches)continue;visible++;
                LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.HORIZONTAL);tile.setGravity(Gravity.CENTER_VERTICAL);tile.setPadding(dp(18),dp(16),dp(18),dp(16));tile.setBackground(bg(surface,20));tile.setOnClickListener(v->{selectedDay=date;stopPlayback();render();});
                tile.setContentDescription(day(date)+", "+entries.size()+" notes. "+displayText(latest));
                LinearLayout dates=column();TextView dayName=label(day(date),16,ink);dayName.setTypeface(null,Typeface.BOLD);dates.addView(dayName);TextView dateText=label(new SimpleDateFormat("d MMM yyyy",Locale.getDefault()).format(new Date(date)),12,muted);dates.addView(dateText);tile.addView(dates,new LinearLayout.LayoutParams(dp(108),-2));
                TextView snippet=label(displayText(latest).replaceAll("\\s+"," ").trim(),14,muted);snippet.setMaxLines(2);snippet.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,-2,1);sp.leftMargin=dp(8);sp.rightMargin=dp(8);tile.addView(snippet,sp);
                LinearLayout count=column();count.setGravity(Gravity.END);TextView n=label(Integer.toString(entries.size()),19,ink);n.setTypeface(null,Typeface.BOLD);count.addView(n);TextView nlabel=label(entries.size()==1?"note":"notes",11,muted);count.addView(nlabel);tile.addView(count);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);list.addView(tile,lp);
            }
            if(visible==0){TextView empty=label(term.isEmpty()?"Your days will appear here.\nRecord a note to get started.":"No matching notes.",16,muted);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(20),dp(64),dp(20),dp(20));list.addView(empty);if(term.isEmpty()){TextView start=action("+   Write a note",()->edit(null));list.addView(start);}}
        } else {
            int number=0;for(Entry e:all){if(dayStart(e.when)!=selectedDay)continue;number++;
                LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(56));row.setPadding(dp(2),dp(3),0,dp(3));
                boolean selecting=!selectedNotes.isEmpty(), checked=selectedNotes.contains(entryKey(e));
                if(checked)row.setBackground(bg(surfaceAlt,12));
                if(!e.partial){row.setOnLongClickListener(v->{toggleSelection(e);return true;});if(selecting)row.setOnClickListener(v->toggleSelection(e));}
                if(selecting){TextView check=label(checked?"●":"○",20,checked?accent:muted);check.setGravity(Gravity.CENTER);row.addView(check,new LinearLayout.LayoutParams(dp(36),dp(48)));}
                LinearLayout when=column();TextView num=label(number+".",12,muted);when.addView(num);
                TextView time=label(new SimpleDateFormat("h:mm a",Locale.getDefault()).format(new Date(e.when)),11,muted);when.addView(time);row.addView(when,new LinearLayout.LayoutParams(dp(60),-2));
                TextView content=label(displayText(e),15,ink);content.setLineSpacing(dp(2),1f);LinearLayout.LayoutParams textParams=new LinearLayout.LayoutParams(0,-2,1);textParams.rightMargin=dp(4);row.addView(content,textParams);
                if(!selecting&&e.audio!=null&&!e.partial){TextView play=label("▶",18,accent);play.setGravity(Gravity.CENTER);play.setMinWidth(dp(44));play.setMinHeight(dp(48));play.setContentDescription("Play audio for note "+number);play.setOnClickListener(v->play(e.audio,play));row.addView(play,new LinearLayout.LayoutParams(dp(44),dp(48)));}
                if(!selecting){TextView more=label("⋮",23,muted);more.setGravity(Gravity.CENTER);more.setMinWidth(dp(44));more.setMinHeight(dp(48));more.setContentDescription("More options for note "+number);more.setOnClickListener(v->entryMenu(more,e));row.addView(more,new LinearLayout.LayoutParams(dp(44),dp(48)));}list.addView(row);
                View line=new View(this);line.setBackgroundColor(divider);list.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
            }
            if(number==0){TextView empty=label("No notes for this day.",16,muted);empty.setPadding(dp(4),dp(24),0,0);list.addView(empty);}
        }
    }
    private void edit(Entry e){EditText input=new EditText(this);input.setMinLines(3);input.setGravity(Gravity.TOP);input.setHint("Write your note");if(e!=null)input.setText(e.text);
        new AlertDialog.Builder(this).setTitle(e==null?"New note":"Edit note").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{String value=input.getText().toString().trim();try{if(e==null){if(value.isEmpty())return;ContentValues v=new ContentValues();v.put("created",System.currentTimeMillis());v.put("text",value);db.getWritableDatabase().insertOrThrow("notes",null,v);}else if(e.audio==null){ContentValues v=new ContentValues();v.put("text",value);db.getWritableDatabase().update("notes",v,"id=?",new String[]{Long.toString(e.id)});}else {synchronized(Transcription.META_LOCK){JSONObject j=e.meta.exists()?new JSONObject(new String(Files.readAllBytes(e.meta.toPath()),StandardCharsets.UTF_8)):new JSONObject();j.put("startedAt",e.when);j.put("editedText",value);AtomicFile a=new AtomicFile(e.meta);FileOutputStream out=null;try{out=a.startWrite();out.write(j.toString(2).getBytes(StandardCharsets.UTF_8));a.finishWrite(out);}catch(Exception ex){if(out!=null)a.failWrite(out);throw ex;}}}refresh();}catch(Exception ex){Toast.makeText(this,"Could not save note",Toast.LENGTH_LONG).show();}}).show();}
    private void remove(Entry e){new AlertDialog.Builder(this).setTitle("Delete note?").setMessage(e.audio==null?"This written note will be deleted.":"This recording and its text will be deleted.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{stopPlayback();if(!deleteEntry(e)){Toast.makeText(this,"Could not delete note",Toast.LENGTH_LONG).show();return;}refresh();}).show();}
    private void entryMenu(View anchor,Entry e){
        PopupMenu menu=new PopupMenu(this,anchor);
        if(!e.partial)menu.getMenu().add(0,1,0,e.text.isEmpty()?"Add text":"Edit note");
        if(e.audio!=null&&!e.partial&&(e.status.equals("failed")||e.status.isEmpty()))menu.getMenu().add(0,2,1,"Transcribe");
        menu.getMenu().add(0,3,2,"Delete note");
        menu.setOnMenuItemClickListener(item->{switch(item.getItemId()){case 1:edit(e);return true;case 2:Transcription.enqueue(this,e.audio);Toast.makeText(this,"Transcription queued",Toast.LENGTH_SHORT).show();return true;case 3:remove(e);return true;default:return false;}});menu.show();
    }
    private void stopPlayback(){if(player!=null){player.release();player=null;}if(playingButton!=null){playingButton.setText("▶");playingButton.setContentDescription("Play audio");}playingButton=null;playingFile=null;}
    private void play(File f,TextView button){
        if(player!=null && f.equals(playingFile)){stopPlayback();return;}
        stopPlayback();if(RecorderService.active){Toast.makeText(this,"Wait for recording to finish",Toast.LENGTH_SHORT).show();return;}
        try{player=new MediaPlayer();player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());player.setDataSource(f.getAbsolutePath());player.setOnCompletionListener(p->stopPlayback());player.prepare();player.start();playingFile=f;playingButton=button;button.setText("■");button.setContentDescription("Stop audio");}catch(Exception ex){stopPlayback();Toast.makeText(this,"Could not play recording",Toast.LENGTH_LONG).show();}
    }
    private void settings(){String[] choices={"Choose daily backup folder","Back up now","Restore from backup","Backup status","Allow microphone & notifications","Sound sensitivity","Stop playback","Copy diagnostics","Allow Hindi model download"};new AlertDialog.Builder(this).setTitle("Settings").setItems(choices,(d,n)->{switch(n){case 0:Intent folder=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);folder.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(folder,PICK_BACKUP_FOLDER);break;case 1:BackupWorker.backupNow(this);Toast.makeText(this,"Backup queued",Toast.LENGTH_SHORT).show();break;case 2:Intent file=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(file,PICK_BACKUP_FILE);break;case 3:android.content.SharedPreferences b=getSharedPreferences("backup",0);long last=b.getLong("lastSuccess",0);new AlertDialog.Builder(this).setTitle("Backup status").setMessage((last==0?"No successful backup yet":"Last backup: "+new Date(last))+"\n"+b.getString("lastError","")).setPositiveButton("OK",null).show();break;case 4:ArrayList<String> p=new ArrayList<>();if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.RECORD_AUDIO);if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.POST_NOTIFICATIONS);if(p.isEmpty())Toast.makeText(this,"Permissions already allowed",Toast.LENGTH_SHORT).show();else requestPermissions(p.toArray(new String[0]),1);break;case 5:sensitivity();break;case 6:stopPlayback();break;case 7:getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Papa Notes diagnostics",getSharedPreferences("test",0).getString("log","")));Toast.makeText(this,"Diagnostics copied",Toast.LENGTH_SHORT).show();break;case 8:new AlertDialog.Builder(this).setTitle("Download Hindi speech model?").setMessage("Google’s on-device model may require a one-time download. Audio stays on your phone. After enabling, tap Transcribe on a recording.").setNegativeButton("Cancel",null).setPositiveButton("Allow",(dialog,which)->getSharedPreferences("test",0).edit().putBoolean("modelDownloadAllowed",true).apply()).show();break;}}).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();if(request==PICK_BACKUP_FOLDER){try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);getSharedPreferences("backup",0).edit().putString("tree",uri.toString()).apply();BackupWorker.schedule(this);Toast.makeText(this,"Daily backups enabled; first backup queued",Toast.LENGTH_LONG).show();}catch(Exception e){Toast.makeText(this,"Could not use backup folder",Toast.LENGTH_LONG).show();}}else if(request==PICK_BACKUP_FILE){new AlertDialog.Builder(this).setTitle("Restore notes?").setMessage("Notes and recordings in this backup will be added. Existing notes will be kept.").setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,w)->new Thread(()->{try{BackupRestore.merge(this,uri);runOnUiThread(()->{refresh();Toast.makeText(this,"Backup restored",Toast.LENGTH_LONG).show();});}catch(Exception e){runOnUiThread(()->Toast.makeText(this,"Restore failed: "+e.getMessage(),Toast.LENGTH_LONG).show());}},"PapaRestore").start()).show();}}
    private void sensitivity(){String[] options={"Sensitive","Normal","Less sensitive"};int[] levels={300,700,1500};int current=getSharedPreferences("test",0).getInt("threshold",700);int selected=current==300?0:current==1500?2:1;new AlertDialog.Builder(this).setTitle("Sound sensitivity").setSingleChoiceItems(options,selected,(d,n)->{getSharedPreferences("test",0).edit().putInt("threshold",levels[n]).apply();d.dismiss();}).setNegativeButton("Cancel",null).show();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);}
}
