# ScreenShare Sender (Android) - CLAUDE.md

Sender half of a local screen share: Android phone → Windows PC over the regular LAN (TCP + TLS). Not Miracast.
Receiver repo: github.com/jamesonbottle/1313. Wire spec: `docs/PROTOCOL.md` (identical in both repos; edit both together).

## Status (update every session)

- State - M1 to M8 done and checked on devices (user check 2026-12-22); M9, M10, M12 and M15 done; M13 (keyboard) and M16 (HEVC) planned only
- Untested - M9, M10 and M15 (Opus) on devices; no Android SDK in the authoring sandbox, CI is the only Android build
- Next - check M9, M10 and M15 on devices
- [x] M1 Protocol - FrameType, Frame, FrameCodec, HelloMessage, PairingCode + tests green (CI run 50695258390: FrameCodecTest 13, HelloMessageTest 14, PairingCodeTest 4, 0 failed; pairing vectors cross-checked in Python and in the Windows repo's tests)
- [x] M2 Session - TlsConnector, StreamSender, SessionController, pairing code on screen; manual host:port for dev (CI run 50792987920)
- [x] M3 Discovery - PcDiscovery, PC list, permission (checked on devices)
- [x] M4 Capture - rewritten 2026-12-22 (ProjectionConsent, ScreenCaptureService, CaptureTicket, ScreenMirror, ScreenEncoder, AccessUnits); CI green (run 50915700536); checked on devices
- [x] M5 Polish - rewritten 2026-12-22 (StreamSender, VideoQueue: keyframe request on drop, Bye, link errors); notification Stop and error states kept; checked on devices
- [x] M6 Input - TouchInjector rewritten 2026-12-22 (GesturePlanner); InputMessage, InputSink, InputService, routing, Allow-control switch kept; checked on devices
- [x] M7 Encryption toggle - TXT `tls`, PlainConnector, ConfirmUnencrypted screen, Encrypted switch written; code review 2026-12-22 found no defect; checked on devices; superseded by M10
- [x] M8 Video stats - written 2026-12-22 (VideoStats, SenderCounters, EncoderInfo, stats lines while streaming); checked on devices; PC side is 1313 M8
- [x] M9 Custom bitrate and resolution, 30 or 60 fps - phone only, fixed for a session, saved (StreamSettings, SettingsStore, EncoderConfig); not checked on devices; PC side is 1313 M9
- [x] M10 Phone owns encryption, control only on the PC, manual address removed - Encryption switch applies to the tapped PC; Allow-control switch replaced by accessibility service status; not checked on devices; PC side is 1313 M10
- M11 - PC only (1313: window takes the video's shape)
- [x] M12 Audio - AudioPlaybackCapture → AAC-LC ADTS, 64-320 kbps field (empty = 128), saved; audio and video ptsUs share one zero; audio written before queued video; no audio if RECORD_AUDIO is refused; CI green (run 51050667278); checked on devices (user check 2026-12-22); PC side is 1313 M12
- [ ] M13 Keyboard input from the PC (plan only) - text and editing keys into the focused field
  - Inject - AccessibilityService input method (flagInputMethodEditor, InputConnection commitText and sendKeyEvent, API 33+) rather than a separate keyboard app; verify on device; PC side is 1313 M13
- M14 Constant frame rate and bitrate switches - dropped (user choice 2026-12-22, current behavior is fine): no native MediaCodec setting holds either on a still screen; frame repeats are limited, CBR does not pad
- [x] M15 Opus audio - codec dropdown (AAC default), saved; MediaCodec Opus encoder, 20 ms packets, Hello `audio.codec`; not checked on devices; PC side is 1313 M15
- [ ] M16 HEVC video (plan only) - video codec dropdown, H.264 default, HEVC opt-in; PC side is 1313 M16
  - Order - last, on top of the working app: after the open device checks and M13
  - Unchanged - with HEVC not chosen, both apps send the same bytes as today
  - Protocol - Hello optional `hevc` (bool, absent = false: phone wants HEVC and can encode it at this size and fps); Accept payload empty = H.264, one byte 01 = HEVC, 01 only if `hevc` was true; any other payload = protocol error; `proto` stays 1; a Video frame stays one access unit, HEVC with VPS, SPS and PPS before every keyframe; change both PROTOCOL.md copies
  - Old and new apps - old PC ignores `hevc` and sends an empty Accept; old phone never sends `hevc`; both pairs stream H.264
  - Setting - StreamSettings.videoCodec, saved by SettingsStore; dropdown like the audio one; HEVC unavailable without a hardware HEVC encoder
  - Offer - `hevc` true only if HEVC is chosen and a hardware encoder takes this size and fps (MediaCodecList, isHardwareAccelerated, areSizeAndRateSupported, CBR supported); otherwise H.264
  - Encoder - HEVC encoding is not on every phone, and the AOSP software encoder stops at 512x512: create the checked one by name (createByCodecName), never by type; same settings and bitrate as H.264; a configure failure ends the session with a message that names HEVC (the existing one names no codec, and the next try would offer HEVC again)
  - Codec path - StreamSender.awaitDecision returns the codec (null = declined) instead of Boolean; SessionController passes it to CaptureSource.start → ScreenCaptureService → CaptureTicket → ScreenMirror → ScreenEncoder
  - NAL - new encode/NalUnits.kt replaces VideoQueue.isIdr and AccessUnits.hasSps; HEVC type = (byte >> 1) & 0x3F, keyframe = 16 to 21, parameter sets = 32 to 34; the H.264 check never matches HEVC, so nothing would be sent, without an error
  - VideoQueue - built before the codec is known: set it after Accept, before the first offer
  - Rewrite list - every part HEVC can touch, from a code read at abfa167; per the Rewrite rule each is redesigned for two codecs, not patched; recheck after M13, which changes the session code first
    - encode/VideoCodec.kt - new, as AudioCodec.kt
    - encode/NalUnits.kt - new; the codec is passed in, never guessed from the bytes: H.264 slice 0x41 reads as HEVC VPS (32) and 0x21 as a HEVC keyframe (16)
    - encode/HevcEncoderLookup.kt - new: the MediaCodecList query, returns the encoder name or null; kept out of unit-tested code (android.jar stubs throw); asked once per size and fps, not on every recomposition
    - protocol/HelloMessage.kt - `hevc` in the constructor, create and parse; toJson writes it only when true (`input` is always written, so do not copy that)
    - App.kt - hello() decides the offer and keeps the encoder name for start; the size is fixed before the codec is known and the PC may answer H.264, so one size and fps must serve both (bitrate is not in Hello)
    - encode/EncoderConfig.kt - 16-pixel automatic alignment and even typed sides were chosen for H.264; a size the HEVC encoder refuses means H.264, visible only in the stats
    - capture/Capture.kt, CaptureTicket.kt, ScreenCaptureService.kt, ScreenMirror.kt - carry codec and encoder name
    - net/StreamSender.kt - keep what Hello offered; awaitDecision ignores the Accept payload today: allow empty, or 01 only if offered; VideoQueue is built in the constructor, so rebuild that: default H.264 (tests send without Accept), set on the IO thread before capture starts the encoder thread
    - net/VideoQueue.kt - isIdr (NAL 5) moves to NalUnits
    - session/SessionController.kt - takes the codec from awaitDecision and hands it to CaptureSource.start
    - encode/ScreenEncoder.kt - MIME is a constant used for create, capabilities and format; the codec is created in a field initializer outside the try, so a throw leaks the encoder thread, likelier with createByCodecName; 8-bit Main only (KEY_PROFILE needs KEY_LEVEL too); H.264 keeps createEncoderByType and today's keys
    - encode/AccessUnits.kt - hasSps looks for NAL 7; HEVC: a keyframe without VPS gets the whole codec config in front, after an access unit delimiter (35) if there is one
    - encode/EncoderInfo.kt - add the codec
    - encode/StreamSettings.kt, SettingsStore.kt - videoCodec, default H.264, unknown stored value = H.264
    - ui/MainScreen.kt - CodecMenu takes only AudioCodec; HEVC entry disabled when unavailable; the "Will send" line says which codec is offered
    - ui/MainActivity.kt, ui/MainViewModel.kt - give MainScreen the availability for the current size and fps
    - res/values/strings.xml - stats_no_encoder and stats_encoder say H.264; new video codec strings
    - docs/PROTOCOL.md (both copies) - frame table (Accept payload, Video), Hello JSON, Session flow step 3, Video format
    - README.md - "encodes H.264 and AAC"
    - CLAUDE.md - Pipeline, Decisions, Files, Gotchas say H.264 or IDR
  - Also hardcoded - found by a whole-repo search for H.264, AVC, NAL types and IDR; adds to the Rewrite list
    - net/VideoQueue.kt - `waitingForIdr` and the comments say "IDR"; use "keyframe" (HEVC keyframes include CRA)
    - encode/ScreenEncoder.kt, AccessUnits.kt, EncoderConfig.kt - comments say H.264, or SPS and PPS without VPS
    - encode/SettingsStore.kt - `CODEC = "audio_codec"` assumes one codec choice: rename to AUDIO_CODEC, keep the stored key, add "video_codec"
    - encode/EncoderConfig.kt - BITS_PER_PIXEL 0.15 and the automatic 2-12 Mbit/s were chosen for H.264; kept, so HEVC sends as much data and should look better (check on device); for less traffic instead, pick the bitrate per codec (no protocol change; EncoderConfigTest and the "Will send" line follow)
    - H.264 test bytes (0x67, 0x65, 0x41) in AccessUnitsTest and StreamSenderTest - stay as the H.264 cases, HEVC cases go beside them
    - Numbers not tied to a codec - long side 1920, sides 144 to 4096, 1 to 50 Mbit/s, queues of 30 video and 16 audio frames, keyframe every 1 s
  - No change found - FrameCodec, FrameType, Frame, InputMessage, PairingCode, input/*, AudioCodec, AudioConfig, AudioEncoder, Adts, PlaybackRecord, CaptureNotification, ProjectionConsent, SenderCounters, VideoStats, SessionState, TlsConnector, PlainConnector, PcDiscovery, ReachablePcs, Permissions, AndroidManifest.xml, Gradle files, ci.yml
  - Size limits - Microsoft lists 48x48 to 4096x2304 for both the H.264 and the HEVC decoder on the PC; a video taller than 2304 (typed size) is unchecked for either
  - Tests - HEVC byte vectors in AccessUnitsTest and StreamSenderTest (VPS 40 01, SPS 42 01, PPS 44 01, IDR 26 01 or 28 01, CRA 2A 01, delta 02 01); `hevc` in HelloMessageTest; Accept empty, 01 and invalid (StreamSenderTest.decision expects a Boolean now)
  - CI limit - no device or emulator in CI, so the HEVC encoder is never run there
  - Device checks - stats show the codec in use; automatic and typed sizes, including one not a multiple of 8 (486x1080) and one taller than 2304; picture edges and taps there; colours against H.264; 60 fps; with audio (lip sync on the PC); keyframe request answered; rotation; still screen; control; PC that answers H.264; old app with new, both ways

## Rules

- Git - commit and push straight to `main`; do not create branches or pull requests; existing branches are `main` and `m1-protocol`; `debug` is created when first needed
- Rewrite - add code only to things clearly unfinished; a part with a defect is rewritten from scratch (new design, delete the old), not patched; no chains of small bugfixes
- Debug branch - every debug or diagnostic feature (recorders, dumps, extra logging, test-only buttons or overlays) goes on a separate `debug` branch, never on `main`; push it there even though other work goes straight to `main`; if `debug` does not exist yet, create it from `main` and have CI publish it as pre-release `debug-N`
- Platform first - before writing any file, check whether Android or Jetpack already ships the thing; log the choice under Decisions
- One file = one thing; small files; no DI framework; no logging framework (use `Log`)
- Docs style - "thing - what does"; no prose
- Any file added, moved, removed or redefined → update Files below in the same commit
- Versions - change only in `gradle/libs.versions.toml`; look them up, never recall from memory
- Wrapper - `gradlew` and the jar come from the Gradle repo tag; update via `./gradlew wrapper --gradle-version X`

## Stack

- Language - Kotlin 2.5.0, JVM target 17 (CI runs JDK 21)
- Build - AGP 9.5.3 with built-in Kotlin (no kotlin-android plugin), Gradle 9.6.1 wrapper, version catalog
- SDK - minSdk 34, targetSdk 37 (Android 17), compileSdk 37.1 (Compose 1.13.1 requires 37.1 or later)
- UI - Jetpack Compose + Material3 (BOM 2026.12.00), single Activity
- Async - kotlinx.coroutines
- App id - `io.github.jamesonbottle.screenshare`; singletons live in `App`

Why minSdk 34 - MediaProjection single-use token and foreground-service type rules then hold on every supported device, and NsdManager.ServiceInfoCallback exists.

## Pipeline

MediaProjection → VirtualDisplay → MediaCodec input Surface (H.264) → StreamSender → SSLSocket (TLS 1.3) → PC

Audio: the same MediaProjection → AudioRecord → AudioEncoder (AAC) → StreamSender

Control (PC → phone): SSLSocket → StreamSender → InputMessage → SessionController → TouchInjector → InputService (dispatchGesture, performGlobalAction)

## Commands

- Build - `./gradlew assembleDebug`
- Test - `./gradlew testDebugUnitTest`
- Lint - `./gradlew lintDebug`

## Decisions (need - used - rejected)

- Capture area - MediaProjectionConfig.createConfigForDefaultDisplay (whole screen only) - user choice of a single app (size and input coordinates would not match)
- Capture - MediaProjection + VirtualDisplay in a foreground service of type mediaProjection - ImageReader (raw frames, needs own encoding); MediaRecorder (writes files, not a stream)
- Encode - MediaCodec H.264 with input Surface (hardware) - software encoders, third-party libs
- Audio capture - AudioPlaybackCapture (media, game, unknown usages) - REMOTE_SUBMIX (system only); microphone (not the phone's sound)
- Audio encode - MediaCodec AAC-LC, ADTS headers added by Adts - MediaMuxer (writes files); raw AAC with a config frame
- Opus - MediaCodec audio/opus encoder (platform) - bundled libopus
- Codec menu - OutlinedButton with DropdownMenu - ExposedDropdownMenuBox (experimental API)
- Audio off switch - none; refusing the microphone permission shares without audio - a separate switch (not asked for)
- Connection - SSLSocket, TLS 1.3 - Miracast (user requires regular connection; Android has no public sender API beyond opening Settings.ACTION_CAST_SETTINGS)
- Discovery - NsdManager discoverServices + ServiceInfoCallback - third-party mDNS; manual IP entry (removed)
- Stale PCs - list only PCs whose port accepts TCP, rechecked every 3 s - trusting DNS-SD records (the system cache keeps dead ones)
- Local network - ACCESS_LOCAL_NETWORK runtime permission (enforced for targetSdk 37; covers raw sockets and NsdManager) - none
- JSON - org.json (platform) - kotlinx.serialization
- JSON in unit tests - org.json:json as testImplementation (version looked up on Maven Central) - Robolectric (heavy); unitTests.isReturnDefaultValues (stubs return null and hide failures)
- Backpressure - coroutines Channel - custom queue
- Notification - NotificationManager channel for the foreground service - none
- Pairing - 6-digit code shown on both screens, nothing persisted - saved pairing (later)
- Input injection - AccessibilityService with canPerformGestures: dispatchGesture for touch, performGlobalAction for Back, Home, Recents - Wi-Fi ADB (needs an adb client on the PC, developer options and wireless debugging on the phone, one shell spawn per event is slow, custom protocol); Instrumentation or INJECT_EVENTS (system-signature permission only)
- Drag - StrokeDescription.continueStroke chained from onCompleted - one separate tap per Move
- Input consent - the Control toggle on the PC, default off; on the phone the accessibility service being on is the permission; Hello `input` = service running and TLS - per-session switch on the phone (removed, user choice)
- Input coordinates - normalized u16 over the video frame - pixel coordinates (would tie the PC to phone resolution)
- Service handle - `InputService.instance` set in onServiceConnected, cleared in onUnbind (system creates the service, the app cannot) - bound service or broadcast
- Encryption mode - owned by the phone: one Encryption switch, on at app start, not persisted; PC detects it from the first byte - PC-side switch advertised as TXT `tls`
- Stream settings - SharedPreferences - DataStore (new dependency for three values)
- Resolution choice - width and height are limits (144-4096, even); the picture keeps the screen's shape inside them, so the video has no black bars; both empty = automatic - exact typed size (the system adds bars); stretching or cropping (needs a GL stage)
- Session settings - on the phone, before a session only - PC-side or mid-stream controls (protocol change)
- Encoder limits - bitrate clamped to VideoCapabilities.bitrateRange; an unsupported size or rate fails at configure with a message - blocking on areSizeAndRateSupported up front
- Plaintext link - plain java.net.Socket in PlainConnector - TLS NULL cipher suite (TLS 1.3 has none)
- Downgrade guard - plaintext only with the switch off, and only after the ConfirmUnencrypted screen - silent fallback
- Plaintext limits - no pairing code, Hello `input` always false - none
- Video stats - MediaCodec.codecInfo (name, isHardwareAccelerated) and the output format, plus own counters in StreamSender - MediaCodec.getMetrics (no frame, drop or bitrate counts)
- Captured fps - not shown; a Surface-input encoder only reports what it encoded - GL stage between VirtualDisplay and encoder just to count
- Unknown frame type - protocol error (java.net.ProtocolException), close socket (v1 has no optional frames) - skip and continue
- Protocol errors - java.net.ProtocolException from FrameCodec; EOFException for a cut-off frame - own exception classes
- Hello limits - fixed in PROTOCOL.md (name 1-64, size 1-8192, fps 1-120, nonce 32 hex); the constructor enforces them - unchecked values

## Files (thing - what does)

### Root

- CLAUDE.md - this file; resume point for any session
- README.md - one-screen intro
- .gitignore - ignores build output, IDE files, local.properties
- .gitattributes - LF for gradlew, CRLF for .bat, jar as binary
- .editorconfig - LF, 4-space Kotlin, 2-space XML and TOML
- settings.gradle.kts - plugin and dependency repositories, includes `:app`
- build.gradle.kts - root plugin aliases, `apply false`
- gradle.properties - JVM args, build cache, configuration cache
- gradle/libs.versions.toml - every dependency and plugin version
- gradle/wrapper/gradle-wrapper.properties - Gradle 9.6.1 with SHA-256 pin
- gradle/wrapper/gradle-wrapper.jar, gradlew, gradlew.bat - Gradle wrapper (checksum-verified)
- docs/PROTOCOL.md - wire spec shared with 1313
- .github/workflows/ci.yml - ubuntu-latest: Test, Test summary (per-class counts from the XML results), Lint, Assemble as separate steps (each runs even if an earlier one failed), upload APK; on push to main also a GitHub release `build-N` with screenshare-sender-debug.apk (public, no account needed)

### app (single module)

- app/build.gradle.kts - SDK levels, Compose, dependencies
- app/src/main/AndroidManifest.xml - permissions (INTERNET, ACCESS_LOCAL_NETWORK, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROJECTION, POST_NOTIFICATIONS, RECORD_AUDIO); MainActivity launcher; ScreenCaptureService with type mediaProjection; InputService bound by BIND_ACCESSIBILITY_SERVICE; both services declared
- app/src/main/res/values/strings.xml - app name, connect screen texts, notification texts, input service label, description and status texts, unencrypted warning texts
- app/src/main/res/xml/input_service_config.xml - accessibility config: canPerformGestures on, window content off

### app/src/main/java/io/github/jamesonbottle/screenshare

- App.kt - Application; creates the SessionController singleton with a TouchInjector; builds a CaptureSource per consent (EncoderConfig, Hello with `input` = TLS and service running, service start)
- session/SessionState.kt - sealed state: Idle, Connecting, ConfirmCode(code), Streaming(encrypted), Error(message). ConfirmUnencrypted(host, port), WaitingForAllow (plaintext)
- session/SessionController.kt - runs one session: TlsConnector, Hello, pairing code, wait Accept or Reject, start capture, send video until Bye, close, capture end or stop; closes sockets on the IO dispatcher; exposes StateFlow<SessionState> and StateFlow<VideoStats?> (once a second while streaming); forwards control frames to InputSink on the main thread, only if Hello `input` was true; releases the touch on stop and end. plaintext sessions use PlainConnector, have no pairing code and never take input
- input/InputSink.kt - handle(InputMessage) and release(); what SessionController feeds
- input/InputService.kt - AccessibilityService; holds `instance` while connected; thin wrapper over dispatchGesture, performGlobalAction and the screen size; no event handling
- input/FrameMapping.kt - control coordinates over the video frame → screen coordinates, black bars removed
- input/GesturePlanner.kt - control events → next gesture step, one at a time; queued taps; scrolls add up while a gesture runs
- input/TouchInjector.kt - InputSink; performs planner steps (20 ms continued strokes, 200 ms swipe); Nav → global action; scales with WindowMetrics; no-op when the service is off
- capture/Capture.kt - CaptureSource, CaptureSink, Capture: the seam between SessionController and screen capture
- capture/ProjectionConsent.kt - asks POST_NOTIFICATIONS and RECORD_AUDIO, then MediaProjection consent for the whole default display, before connecting; fresh every session
- capture/CaptureTicket.kt - one requested capture: consent data for the service, Capture handle for the session
- capture/ScreenCaptureService.kt - foreground service (type mediaProjection), started after Accept: startForeground first, then one ScreenMirror; notification Stop ends the session
- capture/ScreenMirror.kt - MediaProjection → VirtualDisplay → ScreenEncoder, plus AudioEncoder when there is audio; sets the shared timestamp zero; built whole or not at all; projection onStop ends the session
- capture/PlaybackRecord.kt - AudioRecord over AudioPlaybackCapture, 48 kHz stereo 16-bit
- encode/AudioCodec.kt - AAC or Opus: Hello name, label, MIME, samples per packet
- encode/AudioConfig.kt - typed audio bitrate → bit/s (64-320 kbps, empty 128), codec, sample rate, channels
- encode/AudioEncoder.kt - own thread: AudioRecord → MediaCodec → AAC-LC ADTS frames or Opus packets with ptsUs on the video's clock and zero
- encode/Adts.kt - 7-byte ADTS header
- capture/CaptureNotification.kt - notification channel and ongoing notification with Stop action
- encode/EncoderInfo.kt - name, hardware flag, size and target bitrate of the running encoder
- encode/StreamSettings.kt - width, height, bitrate and fps (30 or 60) as the user typed them; empty = automatic
- encode/SettingsStore.kt - StreamSettings in SharedPreferences
- encode/EncoderConfig.kt - settings and display size → size (always the display's shape: fitted into the typed limits, or long side 1920 at most in multiples of 16), fps, bitrate (1-50 Mbit/s, automatic 2-12)
- encode/ScreenEncoder.kt - MediaCodec H.264: input Surface, async callback, CBR, no B-frames, IDR every 1 s, frame rate capped with max-fps-to-encoder, repeats still frames; all codec calls on its own thread; requestKeyframe; reports EncoderInfo on output format change
- encode/AccessUnits.kt - encoder output → access units: SPS and PPS before every IDR, pts counted from the given origin
- net/PcDiscovery.kt - NsdManager discoverServices for `_screenshare._tcp` plus registerServiceInfoCallback; Flow of the current FoundPc list
- net/ReachablePcs.kt - keeps only the found PCs that accept a TCP connection
- net/TlsConnector.kt - SSLSocket TLS 1.3 over a caller-owned Socket; TrustManager skips chain check on purpose; returns the leaf cert SHA-256; the pairing code is the authentication
- net/PlainConnector.kt - plain Socket to the PC with a connect timeout; no cert, so no pairing code; used only behind ConfirmUnencrypted
- net/VideoQueue.kt - bounded video payloads: starts at an IDR, drops until the next one when full, reports the first drop (keyframe request)
- net/SenderCounters.kt - cumulative offered, sent, bytes, dropped, keyframe requests, queued
- net/StreamSender.kt - writes Hello, Video (from VideoQueue), Bye frames, nothing after Bye; a failure either way closes the link and is thrown; reads Accept, Reject, RequestKeyframe, Bye; decodes 07-09 with InputMessage.decode and passes them to onInput (a malformed one is a protocol error); counters()
- stats/VideoStats.kt - two SenderCounters and EncoderInfo → what the screen shows
- protocol/FrameType.kt - frame type constants from PROTOCOL.md
- protocol/Frame.kt - one decoded frame: type and payload
- protocol/FrameCodec.kt - reads and writes frames on streams (DataInputStream, DataOutputStream); enforces 8 MiB cap; read returns null on a clean close, EOFException inside a frame, ProtocolException on unknown type or oversize; blocking
- protocol/HelloMessage.kt - Hello class with org.json (de)serialize; constructor enforces the PROTOCOL.md limits; `parse` checks JSON types itself and takes only ASCII hex for the nonce; `create` makes a random 16-byte nonce; `input` flag
- protocol/InputMessage.kt - sealed Pointer, Scroll, Nav; decode from frame payload (u16 and i16 big-endian); rejects wrong length
- protocol/PairingCode.kt - 6-digit code from certSha256 + nonce; must match the PROTOCOL.md test vector
- ui/MainActivity.kt - single Activity; sets Compose content; hosts permission and consent launchers; re-checks whether InputService runs on every resume; opens Accessibility settings
- ui/MainViewModel.kt - stream settings (loaded and saved), SessionState and the found PCs (discovery runs only after permission and while the screen is visible); start and stop; Encryption switch state (on at app start, not persisted)
- ui/MainScreen.kt - PC list, Encryption switch, width, height, bitrate and fps controls with the resulting values, Stop, pairing code, status, accessibility service on/off and a button to Accessibility settings while off; unencrypted confirm screen, warning and video stats while streaming
- ui/Permissions.kt - runtime request for ACCESS_LOCAL_NETWORK (API 37+ only), asked at launch and on tapping a PC
- ui/theme/Theme.kt - Material3 theme with dynamic color

### app/src/test/java/io/github/jamesonbottle/screenshare

- protocol/FrameCodecTest.kt - round trip, byte layout, oversize, truncated, unknown type
- protocol/PairingCodeTest.kt - PROTOCOL.md test vector, other cert, leading zeros, wrong lengths
- protocol/HelloMessageTest.kt - mirrors the Windows HelloMessageTests: spec shape, round trip, lowercase nonce, input default, limits, every invalid field (string-typed numbers, wrapped Long, full-width nonce digits), non-object JSON, constructor limits
- protocol/InputMessageTest.kt - decode each type, extreme coordinates, signed dy, wrong length, unknown action (TouchInjector is untested: it needs a device)
- net/ReachablePcsTest.kt - silent PC left out, gone PC removed, real port check
- stats/VideoStatsTest.kt - rates, totals, zero interval
- net/StreamSenderTest.kt - counters, drop-until-IDR, write failure, silence after Bye, Accept or Reject, control frames decoded, unexpected frames and bad control payloads
- encode/EncoderConfigTest.kt - scaling, alignment, limits keeping the shape, automatic size and bitrate, fps
- input/FrameMappingTest.kt - same shape, bars at the sides, bars above and below
- input/GesturePlannerTest.kt - one step at a time, double tap, scroll accumulation, release, cancel
- encode/AccessUnitsTest.kt - parameter sets, timestamps, empty output
- encode/AdtsTest.kt - header bytes
- encode/AudioConfigTest.kt - automatic and clamped bitrate

## Gotchas

- Frame rate - KEY_FRAME_RATE is only a hint for Surface input; without max-fps-to-encoder the encoder takes every display frame, the PC queue overflows and video drops to a few blocky fps; the PC stats panel (1313) shows `in` fps

- Audio - the phone keeps playing its own sound too; apps that forbid capture are silent on the PC
- Audio timestamps - rely on the virtual display stamping video with CLOCK_MONOTONIC, the clock AudioRecord uses here; not checked on devices
- Projection token - single-use on Android 14+: new consent per session; one createVirtualDisplay per projection; Callback must be registered first
- Service start - happens at Accept; if the app is in the background then, Android may refuse it and the session ends with an error
- Foreground service - startForeground (mediaProjection) must run before getMediaProjection
- Projection end - screen lock or status-bar chip stop triggers onStop; end the session
- Rotation - fixed encoder size; the system letterboxes into the Surface (Android 12L+); no resize in v1; FrameMapping reads the screen size per message, so taps follow the rotation (not checked on devices)
- Accessibility service - cannot be enabled from code; user turns it on in Settings > Accessibility; sideloaded APKs first need App info > Allow restricted settings (Android 13+)
- dispatchGesture - one gesture at a time, a new one cancels it (swipes too); keep only the latest Move and send the next step from onCompleted; on onCancelled drop the stroke and wait for the next Down
- Stuck touch - on session end or projection stop, finish the open stroke so no finger stays down
- Plaintext - anyone on the LAN can watch the stream or answer as the PC; never auto-connect; ConfirmUnencrypted every time
- Local network - without ACCESS_LOCAL_NETWORK (API 37+) TCP connects time out
- TrustManager - accept-all is deliberate; never ship without the pairing-code check; suppress lint with a comment pointing to PROTOCOL.md
- SPS and PPS - encoder must prepend them to every IDR; the PC has no separate config frame
- Unit tests and org.json - the platform stubs in android.jar throw "not mocked", so unit tests run the org.json:json library; the device runs the platform JSONObject, which coerces types (getInt("1920") works, getString(5) = "5"); HelloMessage.parse checks types itself so both behave alike
- StreamSender.run - `onKeyframeRequest` is required and `onInput` defaults, so a trailing lambda binds to onInput; pass `onKeyframeRequest =` by name
- Frame writes - FrameCodec.write is one write per frame but not thread-safe; StreamSender must serialize its sends
