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
- [ ] M16 HEVC video (plan only) - H.265 opt-in; H.264 default and fallback; PC side is 1313 M16
  - Order - after open device checks and M13; recheck lists then
  - Method - new behaviour written from 0; each file under Rewrite is replaced whole (new design, old deleted), never patched
  - Scope - no whole-program rewrite; Rewrite covers about 1,500 of 2,600 source lines
  - Invariant - HEVC not chosen = same bytes on the wire as today
  - Wire (both PROTOCOL.md copies)
    - Hello `hevc` - optional bool, absent = false; true = phone wants HEVC and can encode it at this size and fps
    - Accept - empty = H.264; `01` = HEVC, only if `hevc`; else protocol error
    - Video - one access unit per frame; HEVC: VPS, SPS, PPS before every keyframe
    - `proto` 1; old app with new = H.264
  - NAL
    - HEVC type `(b >> 1) & 0x3F`; keyframe 16-21 (includes CRA); VPS, SPS, PPS 32-34; AUD 35
    - Codec passed in, never sniffed (H.264 `41` reads as HEVC VPS, `21` as keyframe)
    - H.264 checks never match HEVC: nothing sent, no error
  - New
    - encode/VideoCodec.kt - H264, HEVC: label, MIME
    - encode/NalUnits.kt - only NAL reader; keyframe and parameter sets per codec
    - encode/HevcEncoderLookup.kt - hardware encoder name for size and fps, or null (MediaCodecList, isHardwareAccelerated, areSizeAndRateSupported, CBR); not in unit-tested code (android.jar stubs throw); cached per size and fps
  - Rewrite, encoding
    - encode/ScreenEncoder.kt - takes codec and encoder name; HEVC by createByCodecName, never by type (software encoder stops at 512x512); 8-bit Main (KEY_PROFILE with KEY_LEVEL); configure error names HEVC; no thread leak on a failed create (today's defect)
      - Keep - codec calls on own thread, CBR, no B-frames, keyframe every 1 s, prepended headers, max-fps-to-encoder, repeated still frames; H.264 keeps createEncoderByType and today's keys
    - encode/AccessUnits.kt - HEVC: keyframe without VPS gets the codec config in front, after AUD if present
      - Keep - pts from the shared zero
    - encode/EncoderInfo.kt - codec
    - encode/StreamSettings.kt, encode/SettingsStore.kt - `videoCodec`, default and unknown = H.264; constant `CODEC` → `AUDIO_CODEC`, stored key unchanged
  - Rewrite, session
    - protocol/HelloMessage.kt - `hevc`, written only when true (`input` is always written: do not copy)
    - App.kt - offers HEVC if chosen and the lookup finds an encoder; keeps its name; one size and fps for both codecs (PC may answer H.264)
    - net/StreamSender.kt - awaitDecision returns the codec, null = declined; Accept empty, or `01` only if offered
      - Keep - audio before video, nothing after Bye, link error closes and is thrown, serialized writes
    - net/VideoQueue.kt - codec set after Accept on the IO thread, before the encoder thread starts; default H.264
      - Keep - starts at a keyframe, drops to the next one, reports the first drop, never blocks
    - session/SessionController.kt - passes the codec from awaitDecision to CaptureSource.start
      - Keep - stale session publishes nothing, input only with TLS and Hello `input`, touch released on end
    - capture/Capture.kt, CaptureTicket.kt, ScreenCaptureService.kt, ScreenMirror.kt - carry codec and encoder name
      - Keep - startForeground before getMediaProjection, built whole or not at all, shared zero, projection onStop ends the session
  - Rewrite, UI
    - ui/MainScreen.kt - video codec menu; HEVC disabled without an encoder; "Will send" and stats name the codec
    - ui/MainActivity.kt, ui/MainViewModel.kt - HEVC availability for the current size and fps
  - Edit - strings.xml; comments that say H.264 or IDR; README ("encodes H.264 and AAC"); CLAUDE.md Pipeline, Decisions, Files, Gotchas
  - Keep - FrameCodec, FrameType, Frame, InputMessage, PairingCode, input/, AudioCodec, AudioConfig, AudioEncoder, Adts, PlaybackRecord, TlsConnector, PlainConnector, PcDiscovery, ReachablePcs, SenderCounters, VideoStats, SessionState, CaptureNotification, ProjectionConsent, Permissions, theme, manifest, Gradle, ci.yml
  - Bitrate - EncoderConfig's 0.15 bit/pixel and 2-12 Mbit/s are H.264 figures; planned: same for HEVC (same traffic, better picture expected); option: lower per codec (then rewrite EncoderConfig; no protocol change)
  - Verify first - a typed size the HEVC encoder refuses means H.264, seen only in the stats; PC decoder maximum 4096x2304
  - Tests - existing H.264 cases stay, as the check on the rewrite
    - HEVC vectors in AccessUnitsTest, StreamSenderTest - VPS `40 01`, SPS `42 01`, PPS `44 01`, IDR `26 01` or `28 01`, CRA `2A 01`, delta `02 01`
    - HelloMessageTest - `hevc`; StreamSenderTest - Accept empty, `01`, invalid; its `decision` helper returns a codec instead of Boolean
  - CI limit - no device or emulator: the HEVC encoder never runs there
  - Device checks - codec in stats; automatic and typed sizes (486x1080, over 2304); edges and taps; colours; 60 fps; audio (lip sync on PC); keyframe request; rotation; still screen; control; PC answering H.264; old app with new, both ways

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
