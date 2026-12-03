# Veyl 2.0: F-Droid release, any-phone support, accurate health, theme, new logo

Date: 2026-12-04. Status: draft for approval.

## Why

Veyl moves from "installed from a computer onto one Samsung phone" to "anyone downloads it from F-Droid and it just works".
The owner's priorities, in their words: easy to install and use; every number accurate (that is Veyl's speciality);
battery health accurate quickly, not after days of collecting data.

## Goals

1. Published on F-Droid; installs and runs on any Android phone from Android 11 up, any brand.
2. Useful the moment it is installed, with no PC, no developer mode, no second app.
3. Live camera and microphone alerts for everyone; deeper history only as an optional advanced step.
4. Battery Health: an accurate figure within hours, shown simply (one big number).
5. Settings › Alerts: the warning-sound part redone cleanly.
6. Theme: System / Light / Dark.
7. New logo: the in-app shield with a small eye inside; a short tagline after the name.

## Non-goals

- Root support. Play Store release. Translations (English only for now).
- Keeping the computer (`adb`) install as the main path (it still works, documented as an alternative).

## Anti-goals (a failure even if it works)

- Any data leaving the phone. Any number shown as exact when it is a guess.
- A setup that must be repeated after every restart (this is why Shizuku was rejected).
- Samsung-only wording or advice shown on other phones.

## Approaches considered

| | Approach | Trade-off | Decision |
|---|---|---|---|
| A | Shizuku (third-party helper app) | No Internet permission in Veyl, but a second app, restarted after every reboot | Rejected: owner wants no other app |
| B | Lighter mode only | Simplest, but the main feature is missing for everyone | Kept only as the no-setup mode |
| C | Computer `adb` step | Works, but most people won't do it | Kept as a documented alternative |
| D | Separate "Veyl Setup" helper app | Veyl stays without Internet permission, but two downloads | Rejected: owner chose ease |
| E | Built-in Wireless-debugging setup inside Veyl | One app, but needs Developer options (looks unsafe to privacy-minded users) and the Internet permission | Rejected by owner: no developer mode |
| **F** | **Normal install, only normal switches the user turns on in Settings; camera and microphone watched live through public Android callbacks** | No developer mode, no PC, no Internet permission. Background reads of contacts/SMS/call log/location/photos cannot be seen by any normal app; Veyl says so and opens the phone's own Privacy dashboard for those | **Chosen** |

## Design

### 1. What works with a normal install (no PC, no developer mode)

Install: from F-Droid (or the APK from GitHub Releases) like any app; it appears in the app drawer. No computer at any point.

Switches the user turns on inside normal Settings, each from a one-tap card in Veyl: notifications, Usage access,
battery "unrestricted" (so background checks are not paused).

- **Camera and microphone, live (new):** a public `CameraManager.AvailabilityCallback` reports when any app opens a camera,
  and `AudioManager.AudioRecordingCallback` when any app starts recording. Neither needs a permission. Veyl's protection
  service listens while it runs.
- **Who used it:** from Usage access, the app on screen at that moment ("while you were using it"); if the screen is off or
  another app is on screen, the app running a foreground service (Android 11+ only lets an app use camera/mic in the
  background through one). One candidate → named. Several → "one of: A, B", never a guess presented as fact.
  Nothing on screen and no candidate → "an unknown app used the camera".
- Already working without special access: new and updated apps and where they came from, permission grants and revokes
  (polled every check), special access (Accessibility, notification access, device admin, all-files), Running now,
  Sleeping apps, Link Guard, all battery tools, battery health (see §4).
- **Not possible for any normal app:** past background reads of contacts, SMS, call log, location, photos. Android keeps
  this for itself. Veyl states this plainly and offers one tap to the phone's own Privacy dashboard
  (Android 12+, `Settings.ACTION_REVIEW_PERMISSION_USAGE` where available, else Settings › Privacy).

### 2. Advanced (optional, for people with a computer)

- The existing `adb shell pm grant … GET_APP_OPS_STATS BATTERY_STATS` path stays, documented in README and in a collapsed
  "Advanced" section in Settings. It adds the full contacts/SMS/location history and per-app battery. Never shown during
  first use.
- **Veyl keeps NO Internet permission.** The current no-`dumpsys` rule and test stay as they are; add a test that the
  manifest never contains `android.permission.INTERNET`.

### 3. Any phone

- `minSdk` 33 → 30 (Android 11: background camera/mic needs a foreground service from 11, which the attribution relies on). Guard every API above 30 (`RECEIVER_NOT_EXPORTED`, notification
  permission, `EXTRA_CYCLE_COUNT` 34, app-ops history APIs, etc.). Basic mode must work on 30.
- Remove Samsung-specific text; manufacturer-aware tips (battery-optimisation wording per brand, generic fallback;
  "Battery protection 80%" only where the phone has such a setting, otherwise the generic tip).
- Charge-counter sanity: detect µAh vs mAh and reject impossible values (e.g. capacity < 500 mAh or > 20,000 mAh).
- Release build: R8 shrink + minify, resource shrinking, no debug flags; version 2.0, versionCode 7.

### 4. Battery Health: accurate quickly

Sources, best first; the screen names which one it used:

1. **System state of health** (Android 14+, only with the advanced permission, `BATTERY_PROPERTY_STATE_OF_HEALTH` or the equivalent extra where
   the phone reports it). Shown as "Reported by your phone".
2. **Measured by Veyl (coulomb counting):** whenever the level moves by at least 10 points (charging or discharging),
   full capacity = Δcharge-counter ÷ Δlevel × 100. Several spans are averaged (outliers dropped). A first measured figure
   usually exists within a few hours of normal use. Shown as "Measured · N readings".
3. **First estimate:** charge counter ÷ current level, only when level ≥ 50 % (smaller rounding error); shown as
   "First estimate · gets more exact as you use your phone".

Design capacity: system battery capacity (advanced permission only) → Android's power profile value (read without permission where the
phone allows) → otherwise ask the user once ("capacity when new, from the box or spec sheet"), clearly marked as theirs.
Health % = full ÷ design, capped at 100.

Screen, simple: one big ring with the health %, one word (Excellent ≥ 90, Good ≥ 80, Fair ≥ 70, Replace soon < 70), one
line of meaning, the source label. Below, a collapsed "Details" (capacity now/new, cycles, temperatures) and three short
tips. The same number on the Battery tab tile.

### 5. Settings › Alerts

- "Warning sound" becomes a clean list: one row per sound, radio mark on the chosen one, a play/stop button on each row
  (no separate "Test sound" button, no chips). Under it: "Plays at alarm volume", the Respect silent mode switch,
  Spoken alerts switch. Consistent row height and spacing with the rest of Settings.

### 6. Theme

Settings › Appearance: System (default) / Light / Dark, saved, applied instantly without restart. Dynamic colour stays
where the phone supports it.

### 7. Logo and name

- Logo: the in-app rounded shield (gradient) with a small eye inside. Used for the launcher icon (adaptive + monochrome),
  splash screen, in-app header, and the notification icon (monochrome eye-in-shield).
- Launcher label stays "Veyl" (launchers cut long names). Tagline everywhere else (F-Droid title, splash, About):
  **"Veyl: Privacy Guard"** (proposed; owner may choose another).

### 8. F-Droid

- Owner's steps (outside this code): make the GitHub repo public; push v2.0 with a tag; open the inclusion request on
  F-Droid's GitLab (fdroiddata). I prepare the metadata file and the text.
- In the repo: `LICENSE` (proposed **GPL-3.0-or-later**), `fastlane/metadata/android/en-US/` with title, short and full
  description, icon, 4–6 phone screenshots, changelog for versionCode 7.
- F-Droid builds and signs the app itself; first review typically takes a few weeks.
- Anti-features: none expected. No Internet permission.

## What's left to the builder

Exact attribution timing window for camera/mic events; exact wording; icon drawing; which brands get specific tips; how outliers are dropped
in coulomb counting; test plan for API 30–36 (emulators, if the owner agrees to the download).

## Calls made for the owner to check

- Tagline "Veyl: Privacy Guard". Licence GPL-3.0-or-later. minSdk 30. Health word thresholds (90/80/70).
