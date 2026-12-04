# JARVIS CORE

A personal AI assistant for Android, built voice-first and in Egyptian Arabic.

## What works today

- **Voice in.** Continuous speech recognition in `ar-EG` (`SpeechRecognizer`), restarted automatically after each turn.
- **Brain.** Each transcript is sent to a Cloudflare Worker (`POST /chat`), which returns the reply text plus a base64 audio clip.
- **Voice out.** Three steps, in order: the clip the server returns (ElevenLabs), then the free Edge-TTS service (`voicebox-render`, `ar-EG-ShakirNeural`), then Android's own TTS in `ar-EG`. Each step is skipped when the one above it has no audio or fails.
- **On-device actions.** `JarvisActionRouter` maps spoken commands to Android intents: camera, settings, Wi-Fi, Bluetooth, alarms, maps, YouTube, WhatsApp, web search, dialing, browser, opening any installed app by name, volume, battery and the time. Matching is normalized (hamza forms, ta marbuta, punctuation and "يا جارفيس" stripped) so different recognizer spellings hit the same command. Device commands run and answer on the phone, with no server round trip, so they work offline and answer instantly.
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

## Voice setup (natural Arabic voice, optional)

Out of the box the app speaks with Android's own TTS, and it prefers Google's
engine and the best `ar-EG` voice installed on the phone instead of whatever
engine the device defaults to.

For a natural Egyptian Arabic voice, give the build a **Gemini TTS** key. It runs
on the Gemini API free tier, supports Egyptian Arabic, and needs no card:

1. Create an API key at `aistudio.google.com/apikey`.
2. Add an Actions secret `GEMINI_API_KEY` with that value.
3. Re-run the build.

The app calls the Interactions API (`/v1beta/interactions`) with
`gemini-3.8-flash-tts` and falls back to `:generateContent` if that endpoint is
unavailable; the reply comes back as a WAV and plays directly. Model and voice
are build constants (`GEMINI_TTS_MODEL`, `GEMINI_TTS_VOICE`, default `Charon`).
With no key, the app never calls Google and uses the next voice in the chain.

To use the free Edge-TTS voice instead, point the build at a `voicebox-render`
service **you own**:

1. Deploy `voicebox-render` on Render (or any host) and set its `API_TOKEN` to a long random string.
2. In this repository add an Actions secret `VOICEBOX_URL` (the service base URL, e.g. `https://your-service.onrender.com`) and `VOICEBOX_TOKEN` (the same string).
3. Re-run the build. The APK carries both in `BuildConfig` and uses the free voice.

For a local build, export `VOICEBOX_URL` and `VOICEBOX_TOKEN`, or pass `-PVOICEBOX_URL=... -PVOICEBOX_TOKEN=...`.

There is no default URL: with either value missing the app never calls a third
party and stays on Android TTS. Render's free tier sleeps after 15 minutes; when
a URL is configured the app pings `/health` at launch so the first reply is not
stuck waiting for a cold start.

## Security notes

- No API keys are committed. The model and ElevenLabs calls happen behind the Worker; the voicebox token is injected at build time from a CI secret.
- Permissions: microphone is requested at runtime. Camera and notifications are declared but not used yet.

## Roadmap

See [docs/ROADMAP.md](docs/ROADMAP.md) and [docs/PROJECT_STATUS.md](docs/PROJECT_STATUS.md).
