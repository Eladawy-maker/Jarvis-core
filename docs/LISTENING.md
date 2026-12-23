# Listening: one loop in the app, one in the background

Two listeners, one microphone, and a phone that kills background work. This
document is how the two loops behave now and what the phone has to be told.

## In the app

The system recognizer is a one-shot session: it ends after a stretch of silence
and has to be started again. That part cannot be changed. What can be changed is
what it looks like, and that is what was wrong before:

- Every silence ended a session, flipped the interface to "waiting", and waited
  500 ms to 2.5 s before starting again. On a phone that reads as the microphone
  opening and closing by itself.
- A pause in the middle of a sentence also showed "thinking", so the screen
  flickered between thinking and listening while nothing was being said.

Now:

- One recognizer instance is reused for the whole time the app is on screen.
- A session is asked to wait out **25 seconds** of silence instead of the
  default couple of seconds (`EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS`),
  so ordinary pauses inside a sentence do not end it.
- When a session does end (no match, silence, or the recognizer's own timeout),
  the next one starts **220 ms** later and the state stays **listening**. The
  boundary is invisible.
- "Thinking" appears only after he actually spoke in that session
  (`onBeginningOfSpeech`), not on every pause.
- A session that never calls back is cancelled and restarted after 45 s, so the
  app cannot end up deaf while it looks alive.
- While it is thinking or speaking the recognizer is closed, because it would
  otherwise hear JARVIS itself. It reopens 250 ms after the reply ends.
- The HUD shows the state in Arabic: بسمعك / بفكر / بتكلم / مستني.

## In the background

The wake word service was started from `onStop`. Since Android 14 a microphone
foreground service cannot start from the background, so the start was refused
and swallowed: on this phone the service never ran at all. That is why nothing
happened when he said "هاي جارفيس" with the app closed.

Now:

- The service is started from `onStart`, while the app is still in front, and it
  stays alive. It takes the microphone by itself when the app goes away.
- It writes a **heartbeat** every 15 seconds. The app reads it, so the switch in
  the HUD shows the truth: "شغال في الخلفية" only when something is actually
  listening, "متوقف — محتاج صلاحية" when it is not.
- When it hears the wake word it posts a **heads-up notification** with a
  full-screen intent *and* tries to open the app. Android 10+ blocks background
  activity launches, so the notification is the path that always works and the
  activity launch is the fast path when the phone allows it.
- Session restarts after a quiet stretch are 600 ms instead of a second, and
  failures still back off up to 30 s.
- `stopWithTask="false"`: swiping the app away does not stop the service.

## What the phone must allow (OPPO Reno 11F, ColorOS / Android 16)

Do these once, in this order. The first two are what usually decide it.

1. **Battery: unrestricted.** Settings → Battery → App battery management →
   JARVIS → **Unrestricted** (not "Optimized"). The app also asks for the
   standard Android battery exemption the first time the switch is turned on.
2. **Autostart.** Settings → Apps → JARVIS → **Allow auto start**.
3. **Lock it in recents.** Open the recents screen, long-press the JARVIS card,
   tap the lock icon. ColorOS clears unlocked apps from memory.
4. **Display over other apps.** Settings → Apps → JARVIS → **Display over other
   apps** → allow. This is what lets the app come to the front when it hears the
   wake word; without it, the wake notification still appears and one tap opens
   the app.
5. **Microphone: allow all the time** if ColorOS offers the choice, and
   notifications allowed.
6. **Full-screen notifications** for JARVIS (see `docs/CALLS.md`).

## How to check it is alive

- Turn the switch on: the row must read **"شغال في الخلفية // قول هاي جارفيس"**.
  If it reads "متوقف", the service is not beating and one of the settings above
  is still closed.
- With the app closed there must be a permanent notification **"JARVIS بيسمع"**.
  No notification means no service.
- Say "هاي جارفيس": either the app opens, or a "جارفيس سمعك" notification
  appears. Both mean the microphone is working.
- "باي جارفيس", or "إيقاف الاستماع" in the notification, stops it until the app
  is opened again.

## What it still cannot do

- Android will not let an app listen for a wake word after it has been
  force-stopped, and ColorOS will stop it if the app is swiped away without the
  lock.
- The recognizer needs a data connection for Arabic, so a wake word with no
  network does nothing.
