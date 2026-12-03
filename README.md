# Veyl

**Veyl: Privacy Guard** · Android 11+ · any brand · developed by [spido07](https://github.com/spido07) · GPL-3.0-or-later

> Install it like any app (F-Droid or the APK from Releases). No computer, no developer mode, no Internet permission.

A modern, on-device privacy timeline for Android. Veyl shows, in plain English, every change on your phone:

- **Apps** installed, updated or uninstalled (and whether they came from outside your app stores)
- **Permissions** granted or taken away
- **Special access** switched on or off: Accessibility, Device admin, Notification access, All-files access, Usage access, Install unknown apps, Display over other apps
- **Private data use**: when an app used your photos, camera, microphone, location, SMS, contacts, call log or clipboard, and whether it was **open or in the background**

It also has a **Battery** tab with an iPhone-style **Battery Health** screen (maximum capacity, peak performance, cycles): charge level, temperature, health, a "Charge by" estimate learned from your own usage, and how far to charge. Four insight cards go further:

- **Night Guard**: how much battery the phone lost between midnight and 6 am, which apps used it (per-app breakdown), and which apps touched private data in the background while you slept.
- **Sudden drain**: unplugged stretches this week where the battery fell 8 % an hour or faster, and the apps that used the most battery then.
- **Heat Detective**: every time the battery passed 40 °C this week, whether it was charging, and the apps that used the most battery around then.
- **Battery Life Score**: a 0–100 score for your charging habits (heat, sitting at 100 %, deep discharge) and a projection of when maximum capacity will reach 80 %.

Android has no per-app wakeup count, so the per-app figures come from Android's own battery accounting: Veyl records each app's battery use at most every 10 minutes and adds up the differences (kept 15 days). The same readings feed an **on-device baseline**: an app's use in the last hour is compared with the same hour on previous days (median and spread, no ML library, nothing leaves the phone). An app far above its normal (at least 3×, 20 mAh, after 5 days of history) gets a quiet *Unusual battery use* entry in the timeline.

### Link Guard

Checks links for scams entirely offline: a bundled blocklist (`app/src/main/assets/blocklist.txt`, IP loggers to start with; add your own and rebuild) plus rules for raw IP addresses, `user@host` disguises, look-alike letters and punycode imitating a brand, brand names on someone else's domain, one-letter typos of brands, link shorteners, risky endings like `.zip` or `.top`, and piles of sub-domains. Risky links raise a local warning notification.

Android (10 and later) lets only the app on screen read the clipboard, so a background clipboard watcher is impossible. Veyl checks a link when you:

- select text anywhere and choose **Check with Veyl**,
- **share** a link to Veyl,
- tap the **Check copied link** Quick Settings tile,
- open Veyl (copied links are checked once; Settings › Link Guard).

Animations are drawn on the GPU layer and switch off completely in Battery Saver or when system animations are off.

Background use of sensitive data by an installed app raises an **Alert**: a notification plus a warning sound on the alarm stream (it plays even on Silent, unless you switch on *Respect silent mode*). Five synthesised warning tones are included, plus optional short English spoken alerts (off by default; Settings › Alerts › Spoken alerts).

## Privacy by construction

- **No `INTERNET` permission.** Veyl cannot send anything anywhere.
- No analytics, ads or third-party SDKs. Only Google's AndroidX / Jetpack Compose libraries.
- History stays in the app's private storage for 90 days; app backup is disabled.
- On the lock screen, alerts show only "Privacy alert"; details appear after unlocking.

## How it works

Every ~15 minutes (JobScheduler), or within seconds with **Real-time protection** on (a foreground service that listens for app-op changes and checks every minute), Veyl:

1. snapshots every installed app (version, installer, granted permissions, special access) and diffs it against the previous snapshot;
2. asks Android's app-ops service (over binder) for the last foreground and background access of each sensitive data type, so nothing is missed between checks;
3. stores new events, and alerts only for events that happened since the previous check.

**Veyl never runs `dumpsys` or any shell command.** `dumpsys` writes its output while holding a global system lock; if the reading app is frozen or killed mid-dump, `system_server` hangs and the watchdog restarts the framework. Everything is read through binder APIs instead, and a unit test (`NoDumpsysTest`) fails the build if process or `dumpsys` calls ever come back.

Built-in system apps' background access is logged as *Normal* to avoid alert fatigue.

## Install

1. Install Veyl from **F-Droid** (once it is listed) or download the APK from GitHub Releases and open it.
2. Open Veyl and go to **Settings › Setup**. Three switches, each one tap away in your phone's normal settings:
   - **Notifications**: so alerts can reach you.
   - **Usage access**: so a camera or microphone alert can name the app.
   - **Battery unrestricted**: so your phone does not pause Veyl's checks.
3. Turn on **Real-time protection** for instant camera and microphone alerts.

That is all. Everything below works straight away ("Basic mode"):

| Works with a normal install | Needs the optional Advanced step |
|---|---|
| Live camera and microphone alerts, with the app named (on screen, background, or "one of" when Android can't tell) | History of contacts, SMS, call log, location, photos and clipboard reads |
| New, updated and removed apps, and where they came from | Per-app battery use (Night Guard, Sudden drain, Heat Detective app lists) |
| Permission grants and revokes, special access (Accessibility, device admin, notification access…) | |
| Battery Health, charge tools, Link Guard, Running now, Sleeping apps | |

Android keeps the history of contacts, SMS and location reads to itself; no normal app can read it. In Basic mode Veyl says so and opens the phone's own **Privacy dashboard** (Android 12+).

### Advanced (optional, needs a computer once)

Two extra permissions unlock the full access history and per-app battery use. With [Android platform-tools](https://developer.android.com/tools/releases/platform-tools) and USB debugging on for a minute:

```sh
adb shell "pm grant app.veyl android.permission.GET_APP_OPS_STATS; pm grant app.veyl android.permission.BATTERY_STATS"
```

You can switch USB debugging off again straight after; the permissions stay until Veyl is uninstalled. The same command is in Settings › Advanced, tap to copy.

## Build

Requirements: JDK 21 and the Android SDK (platform `android-37.2`, build-tools 36.x). Create `local.properties` with your SDK path:

```properties
sdk.dir=/path/to/Android/sdk
```

Then:

```sh
./gradlew :app:testDebugUnitTest   # JVM unit tests
./gradlew :app:assembleDebug
```

Stack: Kotlin (AGP 9.5 built-in), Jetpack Compose + Material 3, platform SQLite, JobScheduler. minSdk 33, targetSdk 36.

The warning tones are generated by `tools/make_alert_wav.js` (`node tools/make_alert_wav.js app/src/main/res/raw`).

## Credits

- Developed by [spido07](https://github.com/spido07).
- Font: [Inter](https://github.com/rsms/inter) by Rasmus Andersson, SIL Open Font License 1.1 (`app/src/main/assets/licenses/inter-OFL.txt`).
