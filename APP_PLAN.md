# Papa Notes — app plan

Status: proposed implementation plan. No device compatibility claims have been validated yet.

## Purpose

A dedicated Android purchase diary for a garment-shop owner using a Samsung Galaxy A56 5G. He records short Hindi/Hinglish purchase notes while visiting suppliers, without unlocking his phone or navigating an app. The app owns its notebook, recordings, transcripts, and storage; it does not depend on another notes app.

## Success criteria

After initial setup and permissions, the user can trigger capture from a locked phone, wait for a ready vibration, speak, hear or feel completion feedback, and put the phone away. No Stop, Save, notebook selection, or confirmation is required. Each capture is safely stored with a timestamp and appears in the day's page. Local audio saving works without internet.

Screen-off activation, locked-screen activation, and staying locked are separate test cases. The screen may wake or display recording UI; the user must not need to unlock or touch it after triggering. Android's microphone indicators and required recording notification remain visible as appropriate.

## Scope and priorities

P0: reliable locked-device capture, automatic stop, local audio storage, timestamped entries, Hindi/Hinglish transcription, daily notebook, playback, transcript correction, recoverability.

P1 before general release: search, typed entries, export and restore, deletion controls, accessible onboarding and troubleshooting.

P2 after capture works: recent-note lock-screen preview, richer supplier/item organization, optional cloud backup.

Not initially included: stock management, invoicing, supplier messaging, accounting, automatic order placement, AI chat, cross-device sync, or integration with another notes app. Spoken quantities and prices are notes, not verified financial records.

## Capture workflow

1. User invokes the supported trigger.
2. App acquires microphone and starts writing audio locally.
3. Only then does it provide a distinctive ready vibration; an optional short tone is configurable.
4. User speaks naturally in Hindi/Hinglish.
5. Voice activity detection identifies the end of the utterance.
6. App finalizes the recording and commits its entry metadata.
7. App provides a distinct saved vibration only after successful local persistence.
8. Transcription runs afterward and updates the existing entry without creating duplicates.

Proposed tuning defaults, to validate with the father: approximately 2 seconds of silence after detected speech; approximately 8 seconds to begin speaking; 60-second recording cap. These are experiment values, not promises. A visible manual Stop control is available as a fallback. Maximum-duration and interrupted clips are labeled for review. No-speech attempts create no normal note and receive feedback distinct from success. Retain recoverable partial audio after interruption when possible.

Do not automatically start listening again after a recording ends. Ignore/debounce repeated triggers while starting; an intentional trigger during recording may stop and save, if this can be implemented consistently. No listening occurs before explicit activation or after completion.

## Trigger feasibility gate

Keep the current long-press Gemini behavior initially. Test these candidate entry points in order:

1. Samsung side-button double press launching the app's dedicated capture entry point, if available and functional while locked.
2. Explicit lock-screen recording control supported by the installed One UI version.
3. Quick Settings recording tile as an additional candidate; verify access and authentication behavior rather than assuming it works.

Opening the app does not count as success if the device asks for authentication or requires pressing Record. Generic Android widgets do not establish Samsung lock-screen widget compatibility. Do not rely on root, security bypasses, continuous microphone capture, or accessibility automation to manufacture the core interaction.

Record exact Android/One UI versions and permissions on the A56. Build a minimal native capture experiment before committing to the full interface. If no compliant entry point meets the requirement, document the results and revisit the trigger with the user before claiming feasibility.

## Notebook experience

Home opens to Today, one chronological page of independently stored entries. Each entry shows capture time, transcript or transcription status, and playback. Date navigation opens previous pages. A lightweight capture button and typed-note action are available inside the app.

Example entry: 12:40 — “Sharma Garments se chaar dozen jeans, saadhe chaar sau rupaye piece.” Preserve the spoken meaning; do not silently convert uncertain quantities or infer a supplier, unit, or price. No required fields, forms, or follow-up questions during capture.

Daily pages are views over entries, not a single mutable text blob. Users can edit a transcript, add a typed entry, search, replay, and delete entries. Retain original machine transcript separately from user edits. Optional later organization must not overwrite original content.

Use device-local date at capture to assign the daily page; retain timestamp, UTC offset, and captured local date so later timezone changes do not move historical entries. A recording crossing midnight belongs to its start date. Sort by capture time, not transcription completion time.

## Transcription

Evaluate on actual short Hindi/Hinglish garment orders: code-switching, supplier names, dozens/pieces, rupee amounts, sizes, colors, delivery terms, and corrections within speech. Include confusing pairs such as fifteen/fifty and common Hindi number words.

Choose the engine after a measured comparison of on-device availability, recognition quality, latency, battery/storage footprint, privacy, and operating cost. Offline audio capture is mandatory; offline transcription is a desirable capability, not assumed. A cloud option requires clear initial consent, network access, a secure backend, and cost limits. Never embed provider secrets in the APK. No provider has been selected.

States visible in the notebook: pending, transcribing, ready, failed/retry, and interrupted/review. Network failures retry with backoff. Manual retry is available. Transcription failure never removes the recording. Do not use an LLM to invent or silently rewrite commercial details. If confidence information is unavailable, do not fabricate confidence scores.

## Lock-screen preview

Treat preview as separate from capture. First candidate is a compact lock-screen-visible notification with count, last-saved time, and optionally a recent excerpt. It is not guaranteed to stay pinned or expose all entries. Explore a native widget only if the A56's software supports the required host and interactions.

Let the user choose count-only or transcript excerpts because people nearby can read the lock screen. Viewing the full notebook and editing remain behind normal device authentication. Preview failure must not prevent recording or saving. Verify notification permission and lock-screen privacy settings during setup.

## Storage and architecture

Use a native Kotlin Android app with Jetpack Compose UI, Room metadata, app-private audio files, and persistent queued transcription work. Use a microphone foreground service for active recording where required, launched only through a permitted user-initiated route. Validate platform behavior before finalizing entry-point implementation. Avoid always-running services when idle.

Core objects: Entry (ID, type, capture timestamps/date, duration, audio path, original transcript, edited transcript, processing/review state), transcription job (entry ID, state, attempts), and app preferences. Daily pages are derived queries. Separate capture persistence from transcription and presentation.

Write to a recoverable temporary audio file, finalize it, and commit metadata with recovery handling for failures between file and database operations. On startup reconcile unfinished recordings and orphaned temporary files. Use stable entry IDs and idempotent job completion. Recover pending jobs after process death; never resume microphone capture automatically.

Store notes locally without requiring an account. Handle insufficient storage explicitly with failure feedback. Do not delete original audio automatically to save space. Decide and document Android system-backup behavior rather than unintentionally including or excluding recordings.

Export selected days as readable text; provide a full backup containing metadata and audio with a versioned manifest. Implement restore and test round-trip recovery before calling backup complete. Sharing is an explicit user action. Consider PDF export later.

## First-run setup

Explain the capture gesture and vibrations in Hindi or English. Request microphone and notification permissions in context. Configure the chosen trigger through available system settings. Offer a guided practice recording while unlocked and another while locked. Explain pending transcription and privacy choices. Request battery-setting changes only if device tests show they are needed. Permissions and setup can require unlocking; routine capture must not.

## Failure handling

- Microphone busy or permission revoked: never issue ready/saved success feedback; provide distinct failure feedback and actionable status when opened.
- No internet: save audio, show pending transcription, process later.
- App process killed: recover saved entries and pending jobs; flag partial recordings when recoverable.
- Incoming call/audio interruption: retain partial capture if possible and mark interrupted; do not silently resume listening.
- Constant market speech: use voice activity detection plus maximum duration; test carefully because voice activity detection does not reliably identify the owner's voice.
- Accidental pocket trigger: explicit gesture and no-speech timeout; avoid recording until the system accepts a valid trigger.
- Storage failure: distinct error feedback and no false saved indication.

## Milestones and acceptance gates

M0 — inspect local development tools and the A56 software version. Document build/install steps and trigger candidates. No full UI build yet.

M1 — capture feasibility APK. Real A56 tests must demonstrate permitted initiation while locked, ready feedback after microphone acquisition, auto-stop, durable local save, completion feedback, and remaining locked. Test screen off, long idle, repeated use, noisy surroundings, and interruption. If no trigger passes, stop and revisit the requirement.

M2 — daily notebook APK. Add audio entries, Today/history, playback, typed entries, edit/delete, and durable restart behavior. Validate midnight assignment, duplicate prevention, and recovery from process death/storage errors.

M3 — Hindi/Hinglish transcription APK. Evaluate at least 30 representative spoken orders, including a noisy subset. Report quantity, price, and shop-name errors separately; review with the father and select the engine based on results. Retain source audio and verify retry behavior offline/online.

M4 — release candidate. Add search, export/restore, onboarding, privacy settings, and optional lock-screen summary. Test backup round trip and device permissions. Provide a signed installable APK with a stable signing-key plan for future updates; keep keys out of source control.

M5 — real buying-trip pilot. Record attempted captures, successful local saves, trigger failures, premature stops, transcription corrections, battery impact, and usability feedback. Any silent loss or false saved feedback blocks release. Agree on transcription tolerances after the representative speech test rather than setting an arbitrary accuracy claim.

Use emulator tests for notebook behavior and lifecycle experiments; use the physical A56 for side buttons, locked microphone launch, haptics, Samsung power management, and actual market audio. Add focused automated tests for date grouping, persistence/recovery, and idempotent job updates. Do not treat emulator success as device acceptance.

## Decisions still to validate

- Exact One UI/Android version and supported locked-device trigger.
- Whether auto-stop is dependable enough in the father's real shops.
- Preferred Hindi/English interface and transcription script (Devanagari, Latin Hinglish, or original engine output).
- On-device versus cloud transcription after evaluation.
- Whether recent transcript excerpts should be visible while locked.

## Reference constraints

These references informed planning; they do not prove A56 compatibility:

- Samsung lock-screen recording: https://www.samsung.com/ae/support/mobile-devices/how-to-record-a-voice-note-from-the-lock-screen/
- Samsung side-button settings: https://www.samsung.com/ae/support/mobile-devices/customizing-the-side-button-on-my-samsung-phone/
- Android microphone foreground-service restrictions: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Android lock-screen widget guidance: https://android-developers.googleblog.com/2025/03/widgets-on-lock-screen-faq.html
