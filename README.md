# JARVIS CORE

A personal AI assistant for Android, built voice-first and in Egyptian Arabic.

## What works today

- **Voice in.** Continuous speech recognition in `ar-EG` (`SpeechRecognizer`), restarted automatically after each turn.
- **Brain.** Each transcript is sent to a Cloudflare Worker (`POST /chat`), which returns the reply text plus a base64 audio clip.
- **Voice out.** The returned clip plays through `MediaPlayer`; if it is missing or fails, the app falls back to Android's own TTS voice in `ar-EG`.
- **On-device actions.** `JarvisActionRouter` maps spoken commands to Android intents: camera, settings, Wi-Fi, Bluetooth, alarms, maps, YouTube, WhatsApp, web search, dialing, browser. After acting it asks the server for a short spoken confirmation.
- **Interface.** Jetpack Compose: a cinematic intro, then a particle orb that reacts to the current state (listening, thinking, speaking, waiting). Tap to interrupt.

## Project layout

```
app/src/main/java/com/jarvis/ai/
  MainActivity.kt          UI, voice loop, server calls, audio playback
  JarvisActionRouter.kt    Egyptian Arabic command -> Android intent
docs/                      Architecture, status and roadmap
.github/workflows/         CI: builds a debug APK on every push to main and every PR
```

## Build

- Android Studio (Ladybug or newer), or a local Gradle 8.9+ with JDK 17.
- `gradle assembleDebug` produces `app/build/outputs/apk/debug/app-debug.apk`.
- There is no Gradle wrapper in the repo yet; CI installs Gradle itself.

Requires `minSdk 26`, `compileSdk 35`, Kotlin 2.0 and AGP 8.7.

## Security notes

- No API keys live in the app; the model and TTS calls happen behind the server endpoint.
- Permissions requested: microphone (voice), camera and notifications are declared but not used yet.

## Roadmap

See [docs/ROADMAP.md](docs/ROADMAP.md) and [docs/PROJECT_STATUS.md](docs/PROJECT_STATUS.md).
