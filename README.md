# SurFí: iPod-style wheel navigation for the Surfans F20 Pro+

![AI-Generated](https://img.shields.io/badge/Code-100%25%20AI--Generated-6366F1?style=flat-square)

> **AI Disclosure:** This project's code and documentation were generated entirely by AI.

SurFí is an Android 12 accessibility service that turns the Surfans F20 Pro+ scroll wheel and buttons into iPod-style navigation. No root is needed. [Shizuku](https://shizuku.rikka.app/) is required.

## Known issue: Android system crash

**What happens:** the player appears to reboot while you turn the wheel. Android's `system_server` process has crashed with `IndexOutOfBoundsException` in `KeyCombinationManager`.

**Cause (from reading the crash trace):** a race condition in the player's Android 12 firmware, triggered when a service filters keys and the wheel sends rapid volume presses. It is not something SurFí's own key handling can repair.

**Workaround:** SurFí reads the wheel directly through Shizuku, so Android never sees those volume presses. Until the wheel is grabbed, SurFí turns key filtering off: the wheel only changes volume and button remaps are paused.

**Permanent fix:** only a firmware update from Surfans can patch Android. An app cannot do it without root, and no such update is available as of 10 December 2026.

**Limitations of the workaround:**
- Shizuku must be started again after every reboot, which needs Wi-Fi and Wireless debugging.
- The screen may time out while you scroll, because Android does not count the wheel as activity.
- Another app that filters keys could still trigger the crash.
- Tested only briefly, on one F20 Pro+ (firmware build dated 22 September 2026).

## Setup

1. Install the SurFí APK and Shizuku.
2. Turn on Developer options, USB debugging and Wireless debugging, while on Wi-Fi.
3. In Shizuku, pair (first time only) and tap **Start**.
4. Open SurFí and follow the setup checklist: allow Shizuku and turn on SurFí in Accessibility.
5. Wait for the **Wheel grabbed** banner before using the wheel for navigation.

After a reboot, turn on Wireless debugging and start Shizuku again. Leave USB debugging on.

## Controls

| Control | Navigation mode | Volume / Media mode |
| --- | --- | --- |
| Wheel | Move highlight, or swipe in Swipe mode | Volume |
| Center | Select | Configurable action |
| Center (hold) | Radial wheel | Radial wheel |
| Play/Pause | Home | Play/Pause |
| Play/Pause (hold) | Switch mode | Switch mode |
| Reverse | Back | Previous track |
| Reverse (hold) | Vertical/horizontal axis | Seek back |
| Forward | Recents | Next track |
| Forward (hold) | Focus/Swipe wheel mode | Seek forward |

In the radial wheel, turn to choose, press Center to confirm and Reverse to cancel. If focus moves the wrong way, change the invert wheel direction setting.

## Building

1. Fork this repository and enable Actions.
2. Optional, for updates that install over each other: add your own keystore, base64 encoded, as the Actions secret `KEYSTORE_B64`, and decode it to `debug.keystore` before the build step. If the workflow already has that step, the secret is required. Never commit the keystore.
3. Run **Actions → Build Android APK**, then download the `SurFi` artifact.

The wheel reader's source is in `native/wheelgrab.c`; a prebuilt arm64 binary is in `app/src/main/jniLibs`.
