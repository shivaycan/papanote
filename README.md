# papanotes

papanotes is a voice notebook whihc i built for my father who visits several wholesalers in one day. He taps a lock-screen widget, speaks an order in Hindi or Hinglish, and gets a saved note with the time and original audio. At the end of the day, all notes are grouped on one page. (built .apk is available under /artifacts)

using codex as a coding tool i was able to built this highly personalised for a very simple but a annoying problem which my father face on weekly basis

open sourcing it to everyone for documenting it and also incase any one's father or they themself have something noteworthy
for technicality you have a ai slop discription beloq
Cheers!
## Current app

- Samsung Galaxy A56 5G target.
- Lock-screen widget and Quick Settings recording entry points.
- Six-second fixed recording window, designed for noisy markets.
- One vibration when recording starts and a completion vibration after saving.
- Local daily notes with compact audio playback.
- Long-press selection, Select all, and bulk delete.
- Automatic Hindi transcription retries when the model is temporarily unavailable.
- Daily ZIP backup to a folder chosen with Android’s folder picker; restore merges notes and recordings without replacing current data.
- Dark Samsung-inspired interface with the latest five notes on the widget.

## Speech model

Transcription uses **Google ML Kit GenAI Speech Recognition, Basic mode**, with locale `hi-IN`. Basic mode uses the standard on-device Android speech engine. The original WAV remains attached to every voice note so quantities, prices, and names can be checked by replaying the audio.

## Storage

Written notes are stored in the local SQLite database `notebook.db`. Voice notes are stored as 16 kHz mono WAV files with JSON metadata containing the timestamp, transcript, and transcription state. Nothing is sent to a papanotes server. The app’s Android system backup is disabled; use the in-app daily backup folder.

## Build and install

The project uses Java for the Android app, Kotlin for transcription, and Android XML resources. It requires JDK 17 and Android SDK 36.

```sh
./gradlew :app:assembleDebug :app:lintDebug
sh scripts/test-core.sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. `-r` updates the installed app while keeping its data. This is a test build, not a release-signed Play Store build.

## Project map

- `RecorderService.java` records audio, applies the six-second limit, saves WAV and metadata, and triggers transcription.
- `RecordWidget.java` and `WidgetRecordReceiver.java` define the widget display and tap action.
- `NotebookActivity.java` renders date pages, playback, editing, selection, deletion, settings, and backup actions.
- `Transcription.kt` runs ML Kit transcription through WorkManager and retries temporary model failures.
- `BackupWorker.java` creates daily ZIP backups; `BackupRestore.java` restores them.

The project started as a test of locked-phone recording. Quick Settings and the widget work on the A56. Samsung’s side-button double press still routes through authentication, so the widget is the reliable lock-screen path. The app has progressed from that recording test into a usable local notebook with transcription, playback, bulk management, and recovery through backups.

For real shop use, test a full day of orders in market noise and compare quantities and prices against the original audio. The main remaining product work is release signing, broader device testing, and a longer real-world transcription trial.
