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
- [ ] M16 HEVC video (plan only) - video codec dropdown (H.264 default), saved; HEVC chosen = HEVC is sent or an error says why; never H.264 instead; PC side is 1313 M16
  - Rewrite - start from current main, do not restore the reverted M16 code; rewrite each touched part whole around one codec type; no default codec arguments, no old-peer paths; update both apps together
  - Step 0, tiling (1313 M16) - recording of 2026-12-23 (SM8150, c2.qti.hevc.encoder, 864x1920 60 fps): 587 whole pictures, decodes clean
    - Stream - 2 tile columns, one slice per tile, one buffer per picture, no partial flags; VPS + SPS + PPS in every IDR
    - Tiles - kept; no documented Android switch turns them off; the PC must play them (1313 M16 step 0)
    - Level - `debug-59` set no KEY_LEVEL and the encoder wrote level 1; Windows Media Player still plays it whole, so it is not the cause of the cut picture on that path
    - Framing - one buffer = one picture; no joining of buffers, no timer; BUFFER_FLAG_PARTIAL_FRAME = error
    - Level check - show the level the encoder wrote (general_level_idc) in the stats
    - Keyframes - recording has an IDR every 0.3 to 0.6 s, not every 1 s; cause unknown, check on device
  - Wire - PROTOCOL.md v2 (1313 M16): Hello `proto` 2, `videoCodec` `h264` or `h265`; Reject and Bye carry a reason, shown on screen
  - Size - the session size is what the settings give; an encoder or PC that cannot take it = error naming the size; never resized
  - Encoder pick (before Hello, off the main thread) - MediaCodecList REGULAR_CODECS: encoder, `video/hevc`, hardware, not an alias, Surface input, Main profile, CBR, isSizeSupported and areSizeAndRateSupported for the session size and fps; then a trial configure (the session's own format, level included) + createInputSurface + release; use that codec by name (createByCodecName); any check fails = error naming it, no connection
  - Level (new HevcLevels.kt, pure, unit-tested) - lowest (tier, level) that fits size, sample rate and bitrate, and that the encoder advertises for Main profile
    - coded width and height = session size rounded up to 16
    - fits = w*h <= MaxLumaPs, max(w,h) <= sqrt(8*MaxLumaPs), w*h*fps <= MaxLumaSr, bitrate <= MaxBR*1000
    - order = all Main tier levels upward, then High tier from level 4 (High does not exist below 4)
    - advertised = some profileLevels entry with profile Main, level >= the wanted constant, and High tier if a High tier level is wanted (constants are ordered Main L, High L, Main L+1)
    - nothing fits = error that says which of size, rate or bitrate is over and the largest allowed value
  - Table (H.265 Annex A; matches AOSP MediaCodecInfo) - level: MaxLumaPs, MaxLumaSr, MaxBR kbit/s Main / High
    - 1: 36864, 552960, 128 / -
    - 2: 122880, 3686400, 1500 / -
    - 2.1: 245760, 7372800, 3000 / -
    - 3: 552960, 16588800, 6000 / -
    - 3.1: 983040, 33177600, 10000 / -
    - 4: 2228224, 66846720, 12000 / 30000
    - 4.1: 2228224, 133693440, 20000 / 50000
    - 5: 8912896, 267386880, 25000 / 100000
    - 5.1: 8912896, 534773760, 40000 / 160000
    - 5.2: 8912896, 1069547520, 60000 / 240000
    - 6: 35651584, 1069547520, 60000 / 240000
    - 6.1: 35651584, 2139095040, 120000 / 480000
    - 6.2: 35651584, 4278190080, 240000 / 800000
  - Test vectors (size, fps, bit/s → tier level) - 864x1920 30 7464960 → Main 4; 864x1920 60 12000000 → Main 4.1; 1080x2400 30 12000000 → Main 5; 1440x3200 60 12000000 → Main 5.1; 864x1920 30 50000000 → Main 5.2; 144x320 30 2000000 → Main 2.1; add High tier and each error with a fake advertised list
  - Configure - KEY_PROFILE HEVCProfileMain and KEY_LEVEL together; refused = error; no retry without them
  - Bitrate - automatic formula unchanged, same for both codecs; outside the encoder's bitrateRange = error with the range; no clamp in ScreenEncoder for either codec
  - Keyframes - HEVC NAL type = (first byte >> 1) & 0x3F; VideoQueue IRAP = 16 to 21; AccessUnits prepends the codec config (VPS, SPS, PPS) when a keyframe has no VPS (32)
  - UI - idle screen: codec dropdown; HEVC selected and unusable = reason shown, sharing does not start, selection kept; streaming stats: codec, profile, tier and level from the encoder output format
  - Tests - HevcLevels, VideoQueue and AccessUnits for both codecs, Hello v2, Reject and Bye reasons in StreamSender
  - Device check - encoder name and level in the stats; 30 and 60 fps; automatic and typed size; 50 Mbit/s; taps still land; PC without an HEVC decoder shows its reason on the phone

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
