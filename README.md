# Papa Notes — locked-phone capture test

A small native Android feasibility APK for the Samsung Galaxy A56 5G. This is milestone M1 from [APP_PLAN.md](APP_PLAN.md), not the full notebook app. The spike uses Java and platform Android UI with no third-party runtime dependencies. The final application architecture remains open.

## Included

- **Papa Notes Test** launcher: recording-first entry point for Samsung’s package-level side-button picker. Its Setup & saved recordings button opens the notebook only after unlocking.
- Internal **Papa Record** activity: also used by Quick Settings. Recording never requests dismissal of the keyguard; only explicit notebook access requests authentication.
- **Papa Record** Quick Settings tile: alternative launch path to test, not a claim that Samsung allows it while locked.
- Foreground microphone service; mono 16 kHz PCM WAV recordings saved in app-private storage; timestamped JSON metadata.
- One short vibration after the first microphone buffer is written, two after audio/metadata saving, three long vibrations on failure or no detected sound. System vibration settings still apply.
- Rough sound-level endpointing: 300 ms accumulated above threshold, 1.2-second pause, 8-second no-sound timeout, 60-second cap. This does not identify speakers and is not production voice activity detection. Silence-only/manual-stop clips can still be saved; level detection does not establish that speech was recognized.
- Locked-at-trigger/locked-at-save diagnostics from Android `isDeviceLocked()`. A secure PIN/pattern/password is needed for a meaningful locked-device test. Smart Lock/Extend Unlock may report the device unlocked even when the lock screen is showing.

No transcription, internet permission, external notes integration, account, general lock-screen preview, or cloud access. Android system backup is disabled for this test. Uninstalling or clearing app storage deletes recordings. Valid WAV files without metadata and incomplete `.partial` files remain visible as recovery candidates. Partial-file repair after process death is not implemented in this spike.

## Build

Requires JDK 17 and Android SDK platform 36/build tools 36.0.0. Gradle 8.14.2 and Android Gradle Plugin 8.10.1 are pinned. Set `sdk.dir` in ignored `local.properties` or provide `ANDROID_HOME`.

```sh
./gradlew :app:assembleDebug :app:lintDebug
sh scripts/test-core.sh
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. This is a debug-signed, debuggable test build. Do not use it for long-term sensitive notes. It installs on Android 14+; behavior on the A56 is unverified until tested physically.

If USB debugging is enabled and the phone authorizes this computer:

```sh
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -s PapaCapture
```

## Phone setup

1. Transfer/install the APK using your normal file-transfer method. Allow installation from that source when Android asks.
2. Open **Papa Notes Test** while unlocked, then tap **Setup & saved recordings**. Grant microphone access **while using the app** and notification permission. Use normal sensitivity initially.
3. Tap **Test recording now**. Wait for one short vibration, speak a short order, pause, and wait for two short vibrations. Open the test app, tap **Setup & saved recordings**, and play the recording.
4. On the phone, try **Settings → Advanced features → Side button → Double press → Open app → Papa Notes Test**. Names and available choices depend on installed One UI. Keep long-press Gemini. Version 0.3 keeps the existing MainActivity component but makes it inherit the capture screen so the Samsung shortcut targets recording.
5. Alternatively, edit Quick Settings and add **Papa Record**. Test it separately; Android/Samsung may require authentication.

## A56 acceptance checklist

Disable Extend Unlock for this test, set a secure screen lock, and make sure it locks immediately when the screen turns off. Do not use fingerprint/face authentication during a locked capture. Record the One UI version from Settings → About phone → Software information.

| Test | What to record |
|---|---|
| Unlocked baseline | Ready/saved vibrations, clear playback, automatic stop |
| Securely locked, screen awake | Does double-press invoke Papa Record without authentication? |
| Securely locked, screen off | Does double-press wake capture and record without another tap? |
| Quick Settings alternative | Can the tile launch capture without asking to unlock? |
| After at least 10 minutes idle | Does the same trigger still work? |
| Turn screen off during capture | Is speech still saved without reopening the app? |
| Five consecutive notes | Five distinct playable WAVs; no missing/duplicate entry |
| Quiet and noisy surroundings | Premature stops, endless listening, sensitivity needed |
| Incoming call / microphone busy | Clear failure or recoverable recording; no false success |
| App reopened after capture | Audio playable; diagnostics show locked at trigger and save |

Success means no PIN, fingerprint, extra Record/Stop/Save tap, clear original audio, and `locked=true` at trigger and save. Waking the screen is allowed. A permission dialog during routine capture is a failure until setup is fixed. An unlock prompt is a failed trigger, not a recording-engine success.

Copy diagnostics from **Setup & saved recordings** and report: One UI version, trigger used, whether it asked to unlock, vibrations received, playback result, and lock flags. Diagnostics contain technical state/errors, not audio or transcripts. Do not share recordings unless you intend to.

## What has and has not been validated

Host checks cover Java endpoint/WAV logic, Android compilation, APK signature/manifest, and Android lint. These cannot prove microphone availability, haptics, Samsung side-button behavior, phone calls, or locked-device interaction. Those require the physical A56. No connected device or emulator was available at build start.

## Sources for platform constraints

- [Android foreground-service restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Activity lock-screen visibility](https://developer.android.com/reference/android/app/Activity#setShowWhenLocked(boolean))

## Physical-device findings (25 December 2026)

A56 SM-A566E connected over USB reports Android 17 and One UI property 90000. Version 0.1 diagnostics confirm two Quick Settings captures began and saved with `isDeviceLocked=true`. Playback was confirmed by the user. Samsung’s side-button policy dump showed its double-press target was `com.papanotes.capture/.MainActivity`, which in v0.1 was the notebook rather than the capture activity. The user reported Samsung’s picker only exposed Papa Notes Test.

Version 0.3 preserves that component name, changes it into the recording entry point, adds manifest show-when-locked/turn-screen-on flags, and moves the notebook into a separate non-exported activity. Full notebook access requires unlocking. Physical retest of v0.3 still showed the password prompt. System logs at 23:17:18 show `SideKeyDoublePress` targeting MainActivity, followed by `KeyguardService: setPendingIntentAfterUnlock` and `afterKeyguardGone=true`; there was no new capture activity log. This is evidence that Samsung queues this Open app shortcut until authentication, before the app can execute. The manifest visibility change did not solve the side-button route. This build also includes the v0.2 reduction of the pause threshold to 1.2 seconds.

## Version 0.4: lock-screen notification experiment

Adds an optional ordinary notification with a **Record note** action. Both the card and action target the show-when-locked CaptureActivity directly. The action does not request authentication (`setAuthenticationRequired(false)`), but this does not override Samsung lock-screen policies. No idle foreground service or microphone is started to keep the notification visible. Android may collapse/dismiss the notification or hide it according to user settings; it is not a native lock-screen widget and is not guaranteed to remain pinned.

An in-place update posts it automatically when notifications are allowed. In Setup & saved recordings, use **Show lock-screen Record button** or **Hide lock-screen Record button**. The notification exposes generic instructions only, never saved note contents. It does not restore after reboot in this spike; reopen the app to repost it.

Test: lock the phone, wake it without authentication, tap the card or its Record note action, and speak after the ready vibration. Confirm no password prompt, playable audio, source `lock-notification`, and true lock flags at capture/save. Test card and action separately if their behavior differs. If Samsung displays notification icons only, user notification appearance settings may need adjustment; the app does not change those settings automatically.

### Verified notification result

On the connected A56, 25 December 2026 at 23:22:06, logs show `source=lock-notification` with `locked=true`. Microphone capture started, detected sound, and automatically saved a 5.5-second recording at 23:22:14 with `lockedAtTrigger=true`, `lockedAtSave=true`, and `reason=silence`. This confirms one successful locked capture through the notification route. Playback quality, repeated use, idle/reboot persistence, and market-noise behavior still need testing. It does not establish native widget support or side-button compatibility.
