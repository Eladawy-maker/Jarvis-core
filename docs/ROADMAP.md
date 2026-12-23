# JARVIS CORE - Development Roadmap

## Phase 1: Project Foundation

- [x] Create the GitHub repository.
- [x] Write the README and the architecture document.
- [x] Keep the project status document current.
- [x] Add CI that builds a debug APK on every push and pull request.

## Phase 2: Android Application

- [x] Create a native Android application (Kotlin, Jetpack Compose).
- [x] Configure the build (`minSdk 26`, `compileSdk 35`, Kotlin 2.0, AGP 8.7).
- [x] Build the main JARVIS interface (intro, particle orb, state animations).
- [ ] Add a Gradle wrapper so the build is reproducible without a local Gradle install.
- [ ] Split `MainActivity` into UI, voice, networking and audio layers.

## Phase 3: Voice Interaction

- [x] Speech recognition in `ar-EG`.
- [x] Continuous listening with automatic restart.
- [x] Natural voice replies (server audio, Android TTS fallback).
- [ ] Wake word.
- [ ] Lower latency: partial results and streaming instead of listen-wait-speak.
- [ ] Stop listening when the app is in the background (or move it into a foreground service).

## Phase 4: AI Brain

- [x] Connect a secure AI backend (Cloudflare Worker).
- [ ] Version the server source in a repository.
- [ ] Persistent conversation memory.
- [ ] User settings for model and voice.

## Phase 5: Android Integration

- [x] Permission-based device actions: camera app, settings, Wi-Fi, Bluetooth, alarms, maps, YouTube, WhatsApp, search, dialing, browser.
- [x] Hands-free actions: torch, media keys, do-not-disturb, timers, alarms, WhatsApp messages, navigation, YouTube search.
- [x] Deep links into the app he asked for, instead of the launcher screen.
- [x] Reminders and notifications: reminders ring like a call, and survive a reboot.
- [x] The call screen and the ring (CallStyle notification, full-screen intent, Answer / Decline, mute / speaker / end).
- [ ] Message sending with explicit confirmation.
- [ ] Contact-aware calling ("call Mohamed").

## Phase 5b: More Than One Device

- [x] Device identity, a pairing code, a paired-device list.
- [ ] A relay both devices can reach (needs the Worker source).
- [ ] An allow-list per device for remote actions.

## Phase 6: Vision System

- [ ] Camera access from inside the app.
- [ ] Image understanding.
- [ ] Hand gesture recognition.

## Phase 7: Testing and Optimization

- [ ] Unit tests for the action router and the server client.
- [ ] Battery and latency profiling.
- [ ] Tagged releases with a signed APK.

## Development Rule

Every phase is implemented and tested before the next one starts. Security, privacy and explicit user permission are respected throughout.
