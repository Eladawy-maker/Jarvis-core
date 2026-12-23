# JARVIS CORE

A personal AI assistant for Android, built voice-first and in Egyptian Arabic.

## What works today

- **Voice in.** Continuous speech recognition in `ar-EG` (`SpeechRecognizer`), restarted automatically after each turn.
- **Brain.** Each transcript is sent to a Cloudflare Worker (`POST /chat`), which returns the reply text plus a base64 audio clip. When the free model tier answers with its rate limit, the app reads the wait out of the response, waits, and retries once instead of reporting a failure. See [docs/BRAIN.md](docs/BRAIN.md).
- **Voice out.** Three steps, in order: the clip the server returns (ElevenLabs), then the free Edge-TTS service (`voicebox-render`, `ar-EG-ShakirNeural`), then Android's own TTS in `ar-EG`. Each step is skipped when the one above it has no audio or fails.
- **On-device actions.** `JarvisActionRouter` maps spoken commands to Android intents: camera, settings, Wi-Fi, Bluetooth, alarms, maps, YouTube, WhatsApp, web search, dialing, browser, opening any installed app by name, volume, battery and the time. Matching is normalized (hamza forms, ta marbuta, punctuation and "يا جارفيس" stripped) so different recognizer spellings hit the same command. Device commands run and answer on the phone, with no server round trip, so they work offline and answer instantly.
- **Interface.** Jetpack Compose: a cinematic intro, then a particle orb that reacts to the current state (listening, thinking, speaking, waiting). Tap to interrupt.
- **One listening loop.** The app reuses a single recognizer and asks each session to wait out 25 seconds of silence, so a pause does not restart the microphone; the state stays listening across session boundaries and "thinking" only appears when he actually spoke. See [docs/LISTENING.md](docs/LISTENING.md).
- **Background listening that says whether it is alive.** The wake word service starts while the app is in front (Android 14 refuses a background start), writes a heartbeat, and the HUD shows "شغال في الخلفية" only when something is really listening. Hearing "هاي جارفيس" posts a heads-up notification with a full-screen intent and opens the app, because Android blocks background activity launches.
- **A face.** Two eyes and a mouth inside the arc reactor that narrow, lift, brighten and blink with the state, with a line of its own under each one ("قول يا مهند، سامعك" / "ثانية واحدة، بفكر"). See [docs/MEMORY.md](docs/MEMORY.md).
- **Memory.** Facts he asks it to keep, plus the last six turns, kept on the phone and handed to the brain with each request. "افتكر إن ..." / "إنت فاكر إيه" / "امسح ذاكرتك". See [docs/MEMORY.md](docs/MEMORY.md).
- **Live data.** Prayer times for Cairo (Aladhan, Egyptian General Authority of Survey method), the weather (Open-Meteo) and the dollar rate (open.er-api.com) on the home screen and answered by voice from the same sources. See [docs/LIVE_DATA.md](docs/LIVE_DATA.md).
- **Calls.** JARVIS can ring him: a `CallStyle` notification with a full-screen intent, a looping ringtone and vibration, and a call screen over the lock screen with Answer / Decline. Answering starts the voice loop; while the call is up the screen has mute, speaker and end. See [docs/CALLS.md](docs/CALLS.md).
- **Reminders that ring.** "فكرني بعد نص ساعة أشرب المية" sets an exact alarm that rings like a call, so the reminder is something he answers instead of a notification he scrolls past.
- **Hands-free actions.** Torch, media play/pause/next/previous, do-not-disturb, timers, alarms, WhatsApp messages, navigation, YouTube search, and app deep links (Instagram, Facebook, Telegram, Spotify, TikTok, Gmail) — all on the phone, all offline where Android allows it.
- **More than one device.** Device identity, a six-digit pairing code and a paired-device list, plus an honest account of what a second device still needs. See [docs/DEVICE_LINK.md](docs/DEVICE_LINK.md).

## Project layout

```
app/src/main/java/com/jarvis/ai/
  MainActivity.kt          UI, voice loop, server calls, audio playback, call mode
  JarvisActionRouter.kt    Egyptian Arabic command -> Android intent
  DeviceActions.kt         Torch, media keys, DND, reminders, timers, deep links
  CallRinger.kt            CallStyle notification, ringtone, vibration
  CallActivity.kt          The ringing screen over the lock screen
  JarvisCallScreen.kt      The call UI: name, waveform, mute/speaker/end
  Reminders.kt             Exact alarms that ring, restored after a reboot
  DeviceLink.kt            Device identity, pairing code, paired devices
  GoogleTts.kt             Google's free Arabic read-aloud (no key)
docs/                      Architecture, calls, voices, devices, status, roadmap
.github/workflows/         CI: builds a debug APK on every push to main and every PR
```

## Build

- Android Studio (Ladybug or newer), or a local Gradle 8.9+ with JDK 17.
- `gradle assembleDebug` produces `app/build/outputs/apk/debug/app-debug.apk`.
- There is no Gradle wrapper in the repo yet; CI installs Gradle itself.

Requires `minSdk 26`, `compileSdk 35`, Kotlin 2.0 and AGP 8.7.

## Voice

The app speaks with the best voice it can reach, in this order:

1. **Edge TTS** (`ar-EG-ShakirNeural`, Egyptian) - free, no key, needs a
   network connection. This is the default voice.
2. **Gemini TTS** when a key is typed into the app's own voice settings and its
   quota still has room.
3. **A voicebox / Edge-TTS endpoint** when a URL and token are typed into the
   app's settings.
4. **The phone's own TTS engine.**

No key is compiled into the APK. The APK is published as a public download, so
the build takes no secrets at all: the Gemini key and the voicebox URL/token are
typed into the app and stored on the phone (`AppKeys`).

Gemini's free TTS quota is small and Google cut it sharply in November 2025, so
it is a nice extra, not a dependable everyday voice. Nothing about a free hosted
tier is guaranteed to stay free or stay working.

For a voice that is free, offline and permanent, install a neural engine. The
app detects it and uses it automatically:

- **sherpa-onnx Arabic TTS engine** (Apache-2.0, runs fully offline). Install one
  of the Arabic engine APKs from the sherpa-onnx releases page, for example
  `sherpa-onnx-2.0.2-arm64-v8a-ara-tts-engine-nabra-82m-arabic-int8.apk` or
  `...-vits-piper-ar_JO-SA_miro_V2-high.apk`. Then set it as the preferred
  engine in Android's text-to-speech settings if the app does not pick it up on
  its own.
- **Google's TTS engine** with the Arabic (Egypt) voice data downloaded in
  Settings, which is what most phones already have.

Engine choice inside the app: a neural engine first, then Google's engine, then
the system default; inside an engine it picks an `ar-EG` voice when one exists.
Gemini model and voice are build constants (`GEMINI_TTS_MODEL`,
`GEMINI_TTS_VOICE`).

## Wake word

Saying **"هاي جارفيس"** opens the app and starts a conversation. This runs in a
foreground service (`JarvisWakeWordService`) that keeps the microphone open and
matches the phrase on partial speech results, so it reacts in about a second.

Background listening is **off until you turn it on**. The switch sits at the
bottom of the HUD ("الاستماع في الخلفية"). With it off, nothing touches the
microphone while the app is closed.

Only one part of the app ever listens: while JARVIS is on screen the app owns
the microphone and the service has no recognizer at all, and when the app goes
to the background the app destroys its own recognizer and the service takes
over after a short settle time. Retries back off (2 s, 4 s, 8 s up to 30 s)
instead of restarting in a loop, and one recognizer session is asked to wait
out long silences so the microphone is not opened and closed every few seconds.

Say **"باي جارفيس"** (or tap "إيقاف الاستماع" in the notification) and the
microphone goes away until you open the app again.

What Android allows and what it does not:

- A microphone foreground service must show a permanent notification. Stopping it
  from that notification stops the wake word until the app is opened again.
- Since Android 14 an app cannot start a microphone foreground service from the
  background, so the listener starts when you open the app. After a phone reboot
  you have to open JARVIS once.
- Phone makers such as Xiaomi, Samsung and Oppo kill background services unless
  the app is exempted. Set JARVIS to **Unrestricted** battery use (or "no battery
  optimization") and allow autostart if your phone has that switch.
- Wake word detection uses the phone's speech recogniser, which needs a data
  connection for Arabic. Nothing is recorded or uploaded by this app beyond the
  recogniser's own service.

## Voice

JARVIS speaks Egyptian Arabic with Microsoft's free Edge read-aloud voices:
`ar-EG-ShakirNeural` by default, `ar-EG-SalmaNeural` in the picker. No key, no
account, no card; it needs a network connection.

The picker also has **Google's free Arabic read-aloud** (no key, no account,
needs a network), which is the fallback when the Edge endpoint refuses. What was
tested for the offline case, and what the samples sound like, is in
[docs/VOICES.md](docs/VOICES.md).

- The voice row in the HUD opens the picker: the two Edge voices, the phone's
  own engine, and any engine you installed (such as sherpa-onnx for offline).
- "اسم جارفيس بيتنطق إزاي" is a text field with the Arabic spelling the voice
  should say, default `جارفيس`. Change it if the name comes out wrong, then hit
  "تجربة الصوت".
- "السرعة" cycles the speaking rate: 0%, +8%, +15%, +25%.
- Offline, the Edge voice cannot answer. The app then uses the engine you
  picked, and if that is the phone's own voice it shows the words instead of
  speaking them: that robotic voice is not used unless you choose it.

## Security notes

- No API keys are committed. The model and ElevenLabs calls happen behind the Worker; the voicebox token is injected at build time from a CI secret.
- Permissions: microphone, camera and notifications are requested at runtime, with a clear settings path when one is refused instead of a silent failure.

## Roadmap

See [docs/ROADMAP.md](docs/ROADMAP.md) and [docs/PROJECT_STATUS.md](docs/PROJECT_STATUS.md).
