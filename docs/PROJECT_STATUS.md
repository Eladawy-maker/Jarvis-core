# JARVIS CORE - Project Status

_Last updated: 4 December 2026._

## 1. Current Stage

Working prototype. The Android app exists, builds in CI, and can hold a spoken conversation end to end.

## 2. What Is Done

- [x] GitHub repository and CI (debug APK built on every push to `main` and every pull request).
- [x] Android app: Kotlin, Jetpack Compose, `minSdk 26`, `compileSdk 35`.
- [x] Interface: cinematic intro plus a particle orb that follows the assistant state (listening / thinking / speaking / waiting), tap to interrupt.
- [x] Voice input: continuous `ar-EG` speech recognition with automatic restart.
- [x] Server round trip: transcript sent to the Cloudflare Worker, reply and audio returned.
- [x] Voice output: plays the returned audio, then Gemini TTS when a key is configured (skipped for the rest of the session after two failures), then a voicebox Edge-TTS service, then the phone TTS engine (a neural sherpa-onnx engine when installed, else Google, else the system default, preferring an `ar-EG` voice).
- [x] Runtime permissions: microphone and notifications asked at startup, camera asked the first time a camera command runs, each with the exact settings path when refused.
- [x] Wake word: a foreground service keeps the microphone open and opens the app on "هاي جارفيس".
- [x] On-device actions through `JarvisActionRouter`: camera, settings, Wi-Fi, Bluetooth, alarms, maps, YouTube, WhatsApp, web search, dialing, browser.
- [x] Architecture, roadmap and status documents.

## 3. Known Gaps

- [ ] No Gradle wrapper in the repo; CI installs Gradle itself, so local builds depend on the machine.
- [ ] No tests, and no `ViewModel` / repository split: UI, networking and audio all live in `MainActivity`.
- [ ] The recognizer is not stopped when the app goes to the background (only in `onDestroy`).
- [ ] The server URL and the voicebox URL are hardcoded and there is no settings screen.
- [ ] `CAMERA` and `POST_NOTIFICATIONS` are declared but unused: no camera, vision or notification features yet.
- [ ] The server (Cloudflare Worker) source is not in this repository.
- [ ] No wake word and no streaming: each turn is listen, wait, speak.

## 4. Next

- Wake word and a foreground service so the assistant can listen while the app is in the background.
- Settings screen: server URL, voice, TTS engine.
- Camera and vision.
- Notifications and reminders.
- A test suite for the action router.
