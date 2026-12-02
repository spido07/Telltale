# Veyl

**[⬇ Download the latest APK](https://github.com/spido07/Veyl/releases/latest)** · Android 13+ · developed by [spido07](https://github.com/spido07)

> **A computer (PC, Mac or Linux) is required for the full setup.** Installing the APK on the phone is enough for the battery features, but the privacy timeline (which app used your photos, microphone, camera, SMS, contacts or location in the background) needs a one-time setup from a computer over USB. See [Install](#install). Without it, Veyl cannot see other apps' data use, and Android gives apps no way to grant that permission to themselves.

A modern, on-device privacy timeline for Android. Veyl shows, in plain English, every change on your phone:

- **Apps** installed, updated or uninstalled (and whether they came from outside the Play Store / Galaxy Store)
- **Permissions** granted or taken away
- **Special access** switched on or off: Accessibility, Device admin, Notification access, All-files access, Usage access, Install unknown apps, Display over other apps
- **Private data use**: when an app used your photos, camera, microphone, location, SMS, contacts, call log or clipboard, and whether it was **open or in the background**

It also has a **Battery** tab with an iPhone-style **Battery Health** screen (maximum capacity, peak performance, cycles): charge level, temperature, health, a "Charge by" estimate learned from your own usage, and how far to charge. Three insight cards go further:

- **Night Guard**: how much battery the phone lost between midnight and 6 am, and which apps touched private data in the background while you slept.
- **Heat Detective**: every time the battery passed 40 °C this week, whether it was charging, and which apps were active around then.
- **Battery Life Score**: a 0–100 score for your charging habits (heat, sitting at 100 %, deep discharge) and a projection of when maximum capacity will reach 80 %.

Background use of sensitive data by an installed app raises an **Alert**: a notification plus a warning sound on the alarm stream (it plays even on Silent, unless you switch on *Respect silent mode*). Five synthesised warning tones are included, plus optional short English spoken alerts (off by default; Settings › Alerts › Spoken alerts).

## Privacy by construction

- **No `INTERNET` permission.** Veyl cannot send anything anywhere.
- No analytics, ads or third-party SDKs. Only Google's AndroidX / Jetpack Compose libraries.
- History stays in the app's private storage for 90 days; app backup is disabled.
- On the lock screen, alerts show only "Privacy alert"; details appear after unlocking.

## How it works

Every ~15 minutes (JobScheduler; an optional Fast mode checks every ~2 minutes while the screen is on) Veyl:

1. snapshots every installed app (version, installer, granted permissions, special access) and diffs it against the previous snapshot;
2. asks Android's app-ops service (over binder) for the last foreground and background access of each sensitive data type, so nothing is missed between checks;
3. stores new events, and alerts only for events that happened since the previous check.

**Veyl never runs `dumpsys` or any shell command.** `dumpsys` writes its output while holding a global system lock; if the reading app is frozen or killed mid-dump, `system_server` hangs and the watchdog restarts the framework. Everything is read through binder APIs instead, and a unit test (`NoDumpsysTest`) fails the build if process or `dumpsys` calls ever come back.

Built-in system apps' background access is logged as *Normal* to avoid alert fatigue.

## Install

### What you need

| | Without a computer | With a computer (full setup) |
|---|---|---|
| Install the APK on the phone | yes | yes |
| Battery tab, Battery Health, Night Guard, Heat Detective, Life Score | yes | yes |
| App installs, updates and permission changes | yes | yes |
| **Which app used photos, mic, camera, SMS, contacts, location in the background** | **no** | **yes** |

The last row is Veyl's main feature, so a **computer is required** to get it. You need it only **once**, for about two minutes.

### Step 1: install the APK

Download `Veyl-<version>.apk` from **[Releases](https://github.com/spido07/Veyl/releases/latest)** on your phone and open it (allow "Install unknown apps" for your browser or file manager when asked). Installing a new version **over** the old one keeps your settings and permissions. If you uninstall first, repeat step 2.

### Step 2: one-time setup from a computer

1. On the phone: turn on **Developer options** (Settings › About phone › tap *Build number* 7 times), then turn on **USB debugging**.
2. Connect the phone to the computer with a USB cable and allow the debugging prompt on the phone.
3. On the computer, install [Android platform-tools](https://developer.android.com/tools/releases/platform-tools) (`adb`) and run this one command (works in PowerShell, cmd and Unix shells):

```sh
adb shell "pm grant app.veyl android.permission.GET_APP_OPS_STATS; pm grant app.veyl android.permission.BATTERY_STATS"
```

4. **You can now turn USB debugging and Developer options off again.** They are only needed while running the command; the permissions stay until you uninstall Veyl.

### Step 3: allow the rest in the app

In the app's **Settings** tab, allow notifications, Do Not Disturb access, and *Never sleeping* (Samsung otherwise delays background checks). Four green ticks under *Setup* means everything is ready.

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
