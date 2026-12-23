# Free Arabic voices, tested

He wants a voice that is free and permanent, sounds Egyptian (or at least not
Fusha and not Jordanian), and is not the robotic Google Arabic voice. This is
what each candidate actually is, what was tested, and what the app does now.

## The four candidates

| Source | Free | Permanent | Offline | Dialect | Needs a key | Where it lives |
| --- | --- | --- | --- | --- | --- | --- |
| **Edge read-aloud** (`ar-EG-ShakirNeural`) | yes | yes, as long as Microsoft's free endpoint stays open | no | Egyptian | no | in the app, default |
| **Google Translate read-aloud** (`tl=ar`) | yes | yes, unofficial endpoint | no | MSA with Egyptian-ish delivery | no | added in this round |
| **Piper `ar_JO-kareem-medium`** (VITS, 63 MB) | yes | yes, Apache-2.0 model, runs on the phone | **yes** | Jordanian MSA | no | through the sherpa-onnx TTS engine app |
| **Nabra-7M-Distill** (7.5M params, 30 MB ONNX) | yes | yes, Apache-2.0 | yes | MSA | no | not wired: needs espeak-ng phonemisation compiled for Android |

The samples that go with this round were rendered from the first three with the
same sentence, so they can be compared by ear:

```
أهلاً يا مهند، أنا جارفيس. الصوت ده تجربة، قولي رأيك بصراحة.
```

- `voice-shakir-edge.mp3` — Edge `ar-EG-ShakirNeural`, the current default.
- `voice-google-ar.mp3` — Google's read-aloud, `tl=ar`.
- `voice-piper-kareem.wav` — Piper `ar_JO-kareem-medium`, the voice an offline
  engine speaks with.

None of these are my choice to make: the samples are for him to listen to and
say which one he wants.

## What is wired into the app

The voice picker in the HUD now has four kinds of entry:

1. **شاكر — مصري (Edge)** — unchanged default. Free, no key, online.
2. **سلمى — مصرية (Edge)** — the second Egyptian Edge voice.
3. **جوجل — عربي مجاني (بدون مفتاح)** — new. Google's read-aloud endpoint,
   `translate.googleapis.com/translate_tts`, no key and no account. It is the
   fallback the app already reaches for when the Edge endpoint refuses, so a
   bad day at Microsoft is no longer a silent day.
4. **صوت الجهاز** — the phone's own engine, and any engine he installed
   (sherpa-onnx included). Only used when he picks it.

The chain inside the app is: the voice he picked, then Edge, then Gemini when a
key is saved, then the phone's engine. Nothing robotic plays behind his back.

## The offline voice, honestly

The only free offline Arabic voice that runs on a phone today without writing a
native phonemiser is a **sherpa-onnx TTS engine** with a Piper Arabic model:

- Install one of the Arabic engine APKs from the sherpa-onnx releases page, for
  example `sherpa-onnx-2.0.2-arm64-v8a-ara-tts-engine-nabra-82m-arabic-int8.apk`
  or `...-vits-piper-ar_JO-SA_miro_V2-high.apk`.
- The app already prefers that engine when it is installed
  (`NEURAL_TTS_ENGINES`), and picking "صوت الجهاز" makes it the voice.
- `ar_JO-kareem` is Jordanian MSA, which he said he did not like; the `nabra`
  engine is MSA too. There is no Egyptian offline model that is free today.
  That is the trade: offline and permanent, or Egyptian and online.

The app does not bundle a model: a 60 MB model in the APK would make every
download that much bigger, and the engine APK already ships its own.
