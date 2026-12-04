<p align="center">
  <img src="docs/banner.png" alt="Veyl: Privacy Guard for Android" width="100%">
</p>

<p align="center">
  <a href="https://github.com/spido07/Veyl/releases/latest"><img alt="Download" src="https://img.shields.io/github/v/release/spido07/Veyl?label=Download&style=for-the-badge&color=8B9CFF&labelColor=14163A"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-C3A6FF?style=for-the-badge&labelColor=14163A">
  <img alt="No Internet permission" src="https://img.shields.io/badge/Internet-none-4FD69C?style=for-the-badge&labelColor=14163A">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-5CD6FF?style=for-the-badge&labelColor=14163A"></a>
</p>

<p align="center"><b>See which apps use your camera, microphone and private data, the moment it happens.</b><br>
No account, no ads, no trackers. Veyl has no Internet permission, so nothing can leave your phone.</p>

---

## ✨ Features

- 🎥 **Live camera & mic alerts**: know instantly when an app turns on the camera or microphone, and whether you were using it.
- 🕒 **Privacy timeline**: new apps, permission changes and powerful access (accessibility, device admin and more), in plain words.
- 📱 **App privacy view**: every app ranked by what it can reach, plus apps you haven't opened in a month.
- 🔋 **Battery Health**: your battery's real capacity, charge cycles, temperature and per-app battery use.
- 🔗 **Link Guard**: checks links for scams and look-alike sites, fully offline.
- 🎨 **Your style**: light, dark or same as your phone.

## 📥 Install

1. Download **[Veyl-2.0.apk](https://github.com/spido07/Veyl/releases/latest)** on your phone and open it.
2. In Veyl, open **Settings › Setup** and turn on the three switches: *Notifications*, *Usage access* and *Battery unrestricted*.
3. Turn on **Real-time protection**. That's it.

> F-Droid listing is planned once the project is three months old.

<details>
<summary><b>Advanced: full access history (optional, needs a computer once)</b></summary>

<br>

Android keeps the history of contacts, SMS, location and photo reads to itself. Two extra permissions let Veyl show it, plus per-app battery use. With [platform-tools](https://developer.android.com/tools/releases/platform-tools) and USB debugging on:

```sh
adb shell "pm grant app.veyl android.permission.GET_APP_OPS_STATS; pm grant app.veyl android.permission.BATTERY_STATS"
```

You can turn USB debugging off again right after. The same command is in **Settings › Advanced**, tap to copy.

</details>

## 🔒 Private by design

- **No Internet permission.** Veyl can't send anything anywhere.
- No analytics, ads or third-party SDKs: only Google's AndroidX and Jetpack Compose.
- History stays on the phone for 90 days. App backup is off.
- Lock-screen alerts say only "Privacy alert" until you unlock.

## 🛠️ Build

Needs JDK 21 and the Android SDK (platform 37, build-tools 36). Put `sdk.dir=/path/to/sdk` in `local.properties`, then:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Kotlin · Jetpack Compose · Material 3 · SQLite · minSdk 30.

## 📄 License

[GPL-3.0-or-later](LICENSE) · Made by [spido07](https://github.com/spido07) · Font: [Inter](https://github.com/rsms/inter) (SIL OFL 1.1)
