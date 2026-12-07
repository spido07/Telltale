<p align="center">
  <img src="docs/telltale-banner.png" alt="Telltale: Privacy Monitor for Android" width="100%">
</p>

<p align="center">
  <a href="https://github.com/spido07/Telltale/releases/latest"><img alt="Download" src="https://img.shields.io/github/v/release/spido07/Telltale?label=Download&style=for-the-badge&color=8B9CFF&labelColor=14163A"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-C3A6FF?style=for-the-badge&labelColor=14163A">
  <img alt="No Internet permission" src="https://img.shields.io/badge/Internet-none-4FD69C?style=for-the-badge&labelColor=14163A">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-5CD6FF?style=for-the-badge&labelColor=14163A"></a>
</p>

<p align="center"><b>See which apps use your camera, microphone and private data, the moment it happens.</b><br>
No account, no ads, no trackers. Telltale has no Internet permission, so nothing can leave your phone.</p>

---

## ✨ Features

- 🎥 **Live camera & mic alerts**: know instantly when an app turns on the camera or microphone, and whether you were using it. Built-in features such as Samsung Smart stay are named too, marked "probably" when Android doesn't say.
- 🕒 **Privacy timeline**: new apps, permission changes and powerful access (accessibility, device admin and more), in plain words.
- 🖥️ **Screen alerts**: know when an app records or shares your screen ("Discord can see your screen"), when your screen is cast to a TV, or when USB or wireless debugging is turned on.
- 💬 **Short, clear alerts**: which app and what it can reach, in one line. The details are in the timeline.
- 📊 **Today and this week**: alerts, camera & mic use and changes at a glance, with a 7-day chart.
- 📱 **App privacy view**: every app ranked by what it can reach, the ones you downloaded first, plus an Unused tab for apps you no longer open that still hold access.
- 🌐 **Your language**: English, Hindi, Tamil, Arabic, Spanish and Indonesian.
- 🎨 **Your style**: light, dark or same as your phone.

## 📥 Install

1. Download **[Telltale-2.0.apk](https://github.com/spido07/Telltale/releases/latest)** on your phone and open it.
2. In Telltale, open **Settings › Setup** and turn on the switches: *Notifications*, *Usage access*, *Do Not Disturb access* and *Run in background*. That's it: real-time protection is always on.

> F-Droid listing is planned once the project is three months old.

<details>
<summary><b>Advanced: full access history (optional, needs a computer once)</b></summary>

<br>

Android keeps the history of contacts, SMS, location and photo reads to itself. One extra permission lets Telltale show it. With [platform-tools](https://developer.android.com/tools/releases/platform-tools) and USB debugging on:

```sh
adb shell pm grant app.veyl android.permission.GET_APP_OPS_STATS
```

You can turn USB debugging off again right after. The same command is in **Settings › Advanced**, tap to copy.

</details>

## 🔒 Private by design

- **No Internet permission.** Telltale can't send anything anywhere.
- No analytics, ads or third-party SDKs: only Google's AndroidX and Jetpack Compose.
- History stays on the phone for 90 days. App backup is off.
- Lock-screen alerts say only "Privacy alert" until you unlock.

## 🔋 Light on battery

Real-time protection is always on, so we checked what it costs. With Telltale 2.0 on a Galaxy S23 in everyday use, over 10 h 34 min on battery:

| | Battery used |
|---|---|
| Whole phone | 1308 mAh |
| **Telltale** | **about 2.9 mAh (0.07% of the battery)** |

At that rate, a full day is **roughly 0.2% of the battery**. These are Android's own estimates from one phone, so yours will differ. The code here has since gained a quick screen-share check every 10 seconds while the screen is on, which this test doesn't include. [See the raw data, the limits and how to test it yourself](docs/battery-test.md).

## 🛠️ Build

Needs JDK 21 and the Android SDK (platform 37, build-tools 36). Put `sdk.dir=/path/to/sdk` in `local.properties`, then:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Kotlin · Jetpack Compose · Material 3 · SQLite · minSdk 30.

## 📄 License

[GPL-3.0-or-later](LICENSE) · Made by [spido07](https://github.com/spido07) · Font: [Inter](https://github.com/rsms/inter) (SIL OFL 1.1)
