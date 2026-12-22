# ScreenShare Sender

Android half of a local screen share: Android phone → Windows PC over the regular LAN.

- What - captures the screen and sound, encodes H.264 or H.265 video and AAC or Opus audio, sends them to the PC; optional PC mouse control via an AccessibilityService
- Receiver - https://github.com/jamesonbottle/1313
- Requires - Android 14+ (minSdk 34), JDK 17+
- Build and test - CLAUDE.md > Commands
- File map and decisions - CLAUDE.md
- Wire spec - docs/PROTOCOL.md
