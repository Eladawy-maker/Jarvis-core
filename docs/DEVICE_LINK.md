# More than one device

He has one phone today. This document is the honest state of the multi-device
option: what is built, what it needs, and what is not built.

## What is built (`DeviceLink.kt`)

- **A device identity.** Every install creates a random id the first time it
  needs one and keeps it. The HUD's devices row shows the device name
  (`Build.MANUFACTURER` + `Build.MODEL`).
- **A pairing code.** Six digits derived from that id, stable for the phone and
  meaningless anywhere else. It is what a second device would be paired with.
- **A paired-device list.** `addDevice`, `removeDevice`, `pairedDevices`, and the
  count the HUD shows.
- **An honest explanation in the app.** The devices screen says, in his words,
  that controlling a second phone needs a server between them and the app
  installed on the other phone, and that this part is not built.

`DeviceLink.TRANSPORT_READY` is `false` and the app does not pretend otherwise.

## What it needs to actually work

1. **A relay both devices can reach.** The existing Cloudflare Worker is the
   natural place: each device keeps an outbound WebSocket to the Worker, the
   Worker forwards an action from one device to another. No port forwarding, no
   local network, works on mobile data.
2. **The app on the other device**, signed in as the same user (or paired with
   the code), so it knows which actions it is allowed to accept.
3. **An allow-list per device**, because "open the camera on the other phone"
   is a remote action and should be a decision, not a default.
4. **The Worker's source in this repository.** It is not here today, which is
   why the transport half cannot be finished in the app alone.

## What one phone can already do

The pieces that a multi-device setup would reuse are done: the action router
turns a sentence into an intent, the voice loop is state machine driven, and the
call screen can be started from a notification or an alarm. A second device is
"the same action, delivered over the relay, executed there".

## What Android does not allow

- An app cannot control an unpaired device: no Bluetooth-pairing-free remote
  control, no adb, no screen mirroring without the other side's consent.
- A phone cannot be woken by an app that has been force-stopped on it.
- Anything that needs the lock screen dismissed needs the other phone's own
  biometric or PIN.
