# The call screen and the ring

JARVIS can call him. Not a phone call and not a VoIP call: the app rings with a
real incoming-call notification, a ringtone and a vibration, and the call screen
comes up over the lock screen. Answering opens the microphone and the normal
voice loop, so a call is just the app, starting a conversation on its own.

## What happens when it rings

1. `CallRinger.ring()` posts a `NotificationCompat.CallStyle.forIncomingCall`
   notification on the `jarvis_calls` channel: high importance, `CATEGORY_CALL`,
   public on the lock screen, with **Answer** and **Decline**.
2. The same notification carries a full-screen intent to `CallActivity`, so the
   call screen covers the lock screen even while the phone is asleep.
3. The ringtone loops and the phone vibrates in a repeating pattern. The channel
   itself is silent: `CallRinger` plays the sound so it can loop until someone
   answers, which a notification channel cannot do.
4. **Answer** (or the call screen's "رد") stops the ring, starts `MainActivity`
   with `EXTRA_CALL_ANSWER`, and the app greets him and starts listening.
5. **Decline** (or "ارفض") stops the ring and closes the call screen.

While the call is up, the call screen stays on top of the app: his name, the
reason for the call, a moving waveform, and mute / speaker / end. Muting closes
the microphone (a muted call does not listen); the speaker button routes the
reply audio to the loudspeaker; end stops the microphone and drops back to the
HUD.

## What triggers a call

- **A reminder.** "فكرني بعد نص ساعة أشرب المية" sets an exact alarm; when it
  fires, JARVIS rings with the reminder as the reason instead of posting a
  notification that scrolls away. Reminders are kept in `Reminders` and are put
  back after a reboot.
- **The test row** in the HUD ("الرن والمكالمة" → "جرّب"). It rings after three
  seconds, so the whole thing can be checked without waiting for a reminder.
- Anything else that decides it needs him later: a single call to
  `CallRinger.ring(context, reason)`.

## What he has to allow once

The ring is only as reliable as the phone's settings. On ColorOS (his OPPO Reno
11F) the settings that matter are:

1. **Full-screen notifications.** Android 14+ only lets calling and alarm apps
   open a full-screen intent without asking. A sideloaded app has the permission
   at install, but if it is off the ring shows as a normal heads-up
   notification instead of covering the lock screen. The HUD's ring test tells
   him when it is off and opens the right screen
   (`Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`). On ColorOS the same
   switch lives in Settings → Apps → JARVIS → **Full screen notifications**.
2. **Autostart.** Settings → Apps → JARVIS → **Allow auto start**. Without it
   ColorOS stops the app's alarms when the app is swiped away.
3. **Battery.** Settings → Battery → App battery management → JARVIS →
   **Unrestricted** (not "Optimized"). Otherwise Doze can delay an alarm by
   minutes.
4. **Lock-screen notifications.** Settings → Notification & status bar → Lock
   screen → show **all** notification content for JARVIS, so the call screen and
   its buttons are not hidden.
5. **Notifications allowed** for JARVIS (Android 13+), or the ring has no
   notification and the app opens the call screen directly instead.

Exact alarms: the manifest declares `USE_EXACT_ALARM` and
`SCHEDULE_EXACT_ALARM`. If a phone refuses them, `Reminders` falls back to
`setAndAllowWhileIdle`, which is less precise but still fires.

## What it is not

- It is not a phone call from a real number, and it cannot ring when the app has
  been force-stopped (Android gives a stopped app nothing, by design).
- It cannot unlock the phone by itself: the call screen appears over the lock
  screen, and answering dismisses the keyguard, but a PIN or fingerprint is
  still the phone's own decision.
- A reminder that fires while the phone is off stays pending until the phone
  boots again.
