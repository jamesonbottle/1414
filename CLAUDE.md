# ScreenShare Sender (Android) - CLAUDE.md

Sender half of a local screen share: Android phone → Windows PC over the regular LAN (TCP + TLS). Not Miracast.
Receiver repo: github.com/jamesonbottle/1313. Wire spec: `docs/PROTOCOL.md` (identical in both repos; edit both together).

## Status (update every session)

- State - M1 to M8 done; all features work on devices (user check 2026-12-22)
- Untested - M9 (rewritten 2026-12-22) on a device; no Android SDK in the authoring sandbox, CI is the only Android build
- Next - check M9 on devices
- [x] M1 Protocol - FrameType, Frame, FrameCodec, HelloMessage, PairingCode + tests green (CI run 50695258390: FrameCodecTest 13, HelloMessageTest 14, PairingCodeTest 4, 0 failed; pairing vectors cross-checked in Python and in the Windows repo's tests)
- [x] M2 Session - TlsConnector, StreamSender, SessionController, pairing code on screen; manual host:port for dev (CI run 50792987920)
- [x] M3 Discovery - PcDiscovery, PC list, permission (checked on devices)
- [x] M4 Capture - rewritten 2026-12-22 (ProjectionConsent, ScreenCaptureService, CaptureTicket, ScreenMirror, ScreenEncoder, AccessUnits); CI green (run 50915700536); checked on devices
- [x] M5 Polish - rewritten 2026-12-22 (StreamSender, VideoQueue: keyframe request on drop, Bye, link errors); notification Stop and error states kept; checked on devices
- [x] M6 Input - TouchInjector rewritten 2026-12-22 (GesturePlanner); InputMessage, InputSink, InputService, routing, Allow-control switch kept; checked on devices
- [x] M7 Encryption toggle - TXT `tls`, PlainConnector, ConfirmUnencrypted screen, Encrypted switch written; code review 2026-12-22 found no defect; checked on devices
- [x] M8 Video stats - written 2026-12-22 (VideoStats, SenderCounters, EncoderInfo, stats lines while streaming); checked on devices; PC side is 1313 M8
- [ ] M9 FPS, resolution and bitrate controls - rewritten 2026-12-22 (VideoForm, VideoSection, VideoChoice, VideoPlan, DeviceEncoder, PictureMapping); 30 or 60 fps, long side Native, 1920, 1280 or 960, or custom width and height, custom Mbit/s or automatic; a wrong field blocks Start; before a session only; tick after a device check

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

Control (PC → phone): SSLSocket → StreamSender → InputMessage → SessionController → TouchInjector → InputService (dispatchGesture, performGlobalAction)

## Commands

- Build - `./gradlew assembleDebug`
- Test - `./gradlew testDebugUnitTest`
- Lint - `./gradlew lintDebug`

## Decisions (need - used - rejected)

- Capture area - MediaProjectionConfig.createConfigForDefaultDisplay (whole screen only) - user choice of a single app (size and input coordinates would not match)
- Capture - MediaProjection + VirtualDisplay in a foreground service of type mediaProjection - ImageReader (raw frames, needs own encoding); MediaRecorder (writes files, not a stream)
- Encode - MediaCodec H.264 with input Surface (hardware) - software encoders, third-party libs
- Connection - SSLSocket, TLS 1.3 - Miracast (user requires regular connection; Android has no public sender API beyond opening Settings.ACTION_CAST_SETTINGS)
- Discovery - NsdManager discoverServices + ServiceInfoCallback - third-party mDNS; manual IP only as dev fallback
- Local network - ACCESS_LOCAL_NETWORK runtime permission (enforced for targetSdk 37; covers raw sockets and NsdManager) - none
- JSON - org.json (platform) - kotlinx.serialization
- JSON in unit tests - org.json:json as testImplementation (version looked up on Maven Central) - Robolectric (heavy); unitTests.isReturnDefaultValues (stubs return null and hide failures)
- Backpressure - coroutines Channel - custom queue
- Notification - NotificationManager channel for the foreground service - none
- Pairing - 6-digit code shown on both screens, nothing persisted - saved pairing (later)
- Input injection - AccessibilityService with canPerformGestures: dispatchGesture for touch, performGlobalAction for Back, Home, Recents - Wi-Fi ADB (needs an adb client on the PC, developer options and wireless debugging on the phone, one shell spawn per event is slow, custom protocol); Instrumentation or INJECT_EVENTS (system-signature permission only)
- Drag - StrokeDescription.continueStroke chained from onCompleted - one separate tap per Move
- Input consent - per-session "Allow PC control" switch, default off, plus the service enabled in system settings; Hello `input` = both true - control on whenever the service is enabled
- Input coordinates - normalized u16 over the video frame - pixel coordinates (would tie the PC to phone resolution)
- Service handle - `InputService.instance` set in onServiceConnected, cleared in onUnbind (system creates the service, the app cannot) - bound service or broadcast
- Encryption toggle - owned by the PC; phone reads TXT `tls` from NsdManager ServiceInfo.attributes and follows it; manual host:port has an Encrypted switch - phone-side switch for discovered PCs (PC listener must know the mode before the first byte)
- Plaintext link - plain java.net.Socket in PlainConnector - TLS NULL cipher suite (TLS 1.3 has none)
- Downgrade guard - plaintext only on explicit TXT `0`, and only after the ConfirmUnencrypted screen - silent fallback; a spoofed mDNS record could otherwise pull the stream
- Plaintext limits - no pairing code, Hello `input` always false - none
- Video stats - MediaCodec.codecInfo (name, isHardwareAccelerated) and the output format, plus own counters in StreamSender - MediaCodec.getMetrics (no frame, drop or bitrate counts)
- Captured fps - not shown; a Surface-input encoder only reports what it encoded - GL stage between VirtualDisplay and encoder just to count
- Capture controls - on the phone, applied at the next session through Hello, not persisted - PC-side or mid-stream controls (protocol change)
- Size step - width and height rounded down to VideoCapabilities widthAlignment and heightAlignment (at least 2), 16 if unreadable - fixed 16 (Native 1080 became 1072)
- Wrong video field - Start and PC buttons off until fixed - silently using a default
- Custom size - typed width and height, rounded to the size step; the mirrored screen is fitted inside, bars are part of the video - cropping or stretching the screen
- Control mapping - PictureMapping turns frame coordinates into screen coordinates on the phone, using the screen's current size - mapping on the PC (does not know the screen size)
- Encoder limits - areSizeAndRateSupported and bitrateRange of the default encoder, as a warning only - hiding choices (declared limits can differ from what works); first listed codec (may not be the one used)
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
- app/src/main/AndroidManifest.xml - permissions (INTERNET, ACCESS_LOCAL_NETWORK, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROJECTION, POST_NOTIFICATIONS); MainActivity launcher; ScreenCaptureService with type mediaProjection; InputService bound by BIND_ACCESSIBILITY_SERVICE; both services declared
- app/src/main/res/values/strings.xml - app name, connect screen texts, notification texts, input service label and description, control switch texts, unencrypted warning texts
- app/src/main/res/xml/input_service_config.xml - accessibility config: canPerformGestures on, window content off

### app/src/main/java/io/github/jamesonbottle/screenshare

- App.kt - Application; creates the SessionController singleton with a TouchInjector; builds a CaptureSource per consent (EncoderConfig, Hello with `input` = switch and service running, service start)
- session/SessionState.kt - sealed state: Idle, Connecting, ConfirmCode(code), Streaming(encrypted), Error(message). ConfirmUnencrypted(host, port), WaitingForAllow (plaintext)
- session/SessionController.kt - runs one session: TlsConnector, Hello, pairing code, wait Accept or Reject, start capture, send video until Bye, close, capture end or stop; closes sockets on the IO dispatcher; exposes StateFlow<SessionState> and StateFlow<VideoStats?> (once a second while streaming); forwards control frames to InputSink on the main thread, only while the switch is on and Hello `input` was true; releases the touch on stop, end and switch off. plaintext sessions use PlainConnector, have no pairing code and never take input
- input/InputSink.kt - handle(InputMessage) and release(); what SessionController feeds
- input/InputService.kt - AccessibilityService; holds `instance` while connected; thin wrapper over dispatchGesture, performGlobalAction and the screen size; no event handling
- input/PictureMapping.kt - control coordinates on the video frame → on the screen inside it
- input/GesturePlanner.kt - control events → next gesture step, one at a time; queued taps; scrolls add up while a gesture runs
- input/TouchInjector.kt - InputSink; performs planner steps (20 ms continued strokes, 200 ms swipe); Nav → global action; scales with WindowMetrics; no-op when the service is off
- capture/Capture.kt - CaptureSource, CaptureSink, Capture: the seam between SessionController and screen capture
- capture/ProjectionConsent.kt - asks POST_NOTIFICATIONS, then MediaProjection consent for the whole default display, before connecting; fresh every session
- capture/CaptureTicket.kt - one requested capture: consent data for the service, Capture handle for the session
- capture/ScreenCaptureService.kt - foreground service (type mediaProjection), started after Accept: startForeground first, then one ScreenMirror; notification Stop ends the session
- capture/ScreenMirror.kt - MediaProjection → VirtualDisplay → ScreenEncoder, built whole or not at all; projection onStop ends the session
- capture/CaptureNotification.kt - notification channel and ongoing notification with Stop action
- encode/EncoderInfo.kt - name, hardware flag, size and target bitrate of the running encoder
- encode/VideoChoice.kt - checked choice of fps, size (native, long side, exact) and bitrate
- encode/DeviceEncoder.kt - size step and listed support of the default H.264 encoder
- encode/EncoderConfig.kt - size, fps and bitrate of one session
- encode/VideoPlan.kt - display size + VideoChoice + size step → EncoderConfig; automatic bitrate 2-12 Mbit/s, 20 at 60 fps
- encode/ScreenEncoder.kt - MediaCodec H.264: input Surface, async callback, CBR, no B-frames, IDR every 1 s, frame rate capped with max-fps-to-encoder, repeats still frames; all codec calls on its own thread; requestKeyframe; reports EncoderInfo on output format change
- encode/AccessUnits.kt - encoder output → access units: SPS and PPS before every IDR, pts from zero
- net/PcDiscovery.kt - NsdManager discoverServices for `_screenshare._tcp` plus registerServiceInfoCallback; Flow of the current FoundPc list with `encrypted` from TXT `tls` (only an explicit `0` means plaintext; absent or junk = encrypted)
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
- ui/MainViewModel.kt - exposes SessionState and the found PCs (discovery runs only after permission and while the screen is visible); start and stop; Allow-control switch state (off at app start, not persisted). Encrypted switch for manual host:port (on at app start)
- ui/VideoForm.kt - video fields as typed; errors; → VideoChoice or nothing
- ui/VideoSection.kt - fps and resolution chips, custom width and height, bitrate field, resulting size, encoder warning
- ui/MainScreen.kt - PC list (unencrypted ones labelled), host and port fields, Start and Stop, pairing code, status, Allow-control switch (disabled until the service is on) and a button to Accessibility settings. unencrypted confirm screen, warning and video stats while streaming, Encrypted switch
- ui/Permissions.kt - runtime request for ACCESS_LOCAL_NETWORK (API 37+ only), asked at launch and on Start
- ui/theme/Theme.kt - Material3 theme with dynamic color

### app/src/test/java/io/github/jamesonbottle/screenshare

- protocol/FrameCodecTest.kt - round trip, byte layout, oversize, truncated, unknown type
- protocol/PairingCodeTest.kt - PROTOCOL.md test vector, other cert, leading zeros, wrong lengths
- protocol/HelloMessageTest.kt - mirrors the Windows HelloMessageTests: spec shape, round trip, lowercase nonce, input default, limits, every invalid field (string-typed numbers, wrapped Long, full-width nonce digits), non-object JSON, constructor limits
- protocol/InputMessageTest.kt - decode each type, extreme coordinates, signed dy, wrong length, unknown action (TouchInjector is untested: it needs a device)
- net/PcDiscoveryTest.kt - TXT `tls`: `1`, `0`, absent, junk, empty → only explicit `0` is plaintext
- stats/VideoStatsTest.kt - rates, totals, zero interval
- net/StreamSenderTest.kt - counters, drop-until-IDR, write failure, silence after Bye, Accept or Reject, control frames decoded, unexpected frames and bad control payloads
- encode/VideoPlanTest.kt - scaling, size step, bitrate limits
- ui/VideoFormTest.kt - typed values, wrong fields
- input/PictureMappingTest.kt - bars, clamping, scroll distance
- input/GesturePlannerTest.kt - one step at a time, double tap, scroll accumulation, release, cancel
- encode/AccessUnitsTest.kt - parameter sets, timestamps, empty output

## Gotchas

- Frame rate - KEY_FRAME_RATE is only a hint for Surface input; without max-fps-to-encoder the encoder takes every display frame, the PC queue overflows and video drops to a few blocky fps; the PC stats panel (1313) shows `in` fps

- Projection token - single-use on Android 14+: new consent per session; one createVirtualDisplay per projection; Callback must be registered first
- Service start - happens at Accept; if the app is in the background then, Android may refuse it and the session ends with an error
- Foreground service - startForeground (mediaProjection) must run before getMediaProjection
- Projection end - screen lock or status-bar chip stop triggers onStop; end the session
- Rotation - fixed encoder size; the system letterboxes into the Surface (Android 12L+); no resize in v1; PictureMapping uses the current screen size for taps (not checked on a device)
- Accessibility service - cannot be enabled from code; user turns it on in Settings > Accessibility; sideloaded APKs first need App info > Allow restricted settings (Android 13+)
- dispatchGesture - one gesture at a time, a new one cancels it (swipes too); keep only the latest Move and send the next step from onCompleted; on onCancelled drop the stroke and wait for the next Down
- Stuck touch - on session end, projection stop or control off, finish the open stroke so no finger stays down
- TXT attributes - ServiceInfo.attributes values are nullable byte arrays; parse as UTF-8 and trim; the record can change, so re-read it from the ServiceInfoCallback
- Plaintext - anyone on the LAN can watch the stream or answer as the PC; never auto-connect; ConfirmUnencrypted every time
- Local network - without ACCESS_LOCAL_NETWORK (API 37+) TCP connects time out
- TrustManager - accept-all is deliberate; never ship without the pairing-code check; suppress lint with a comment pointing to PROTOCOL.md
- SPS and PPS - encoder must prepend them to every IDR; the PC has no separate config frame
- Unit tests and org.json - the platform stubs in android.jar throw "not mocked", so unit tests run the org.json:json library; the device runs the platform JSONObject, which coerces types (getInt("1920") works, getString(5) = "5"); HelloMessage.parse checks types itself so both behave alike
- StreamSender.run - `onKeyframeRequest` is required and `onInput` defaults, so a trailing lambda binds to onInput; pass `onKeyframeRequest =` by name
- Frame writes - FrameCodec.write is one write per frame but not thread-safe; StreamSender must serialize its sends
