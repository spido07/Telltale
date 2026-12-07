# Battery test: Telltale 2.0

**Result: about 2.9 mAh in 10 h 34 min on battery, with real-time protection on the whole time.** That is 0.07% of a 3900 mAh battery. At the same rate, a full day is about 7 mAh, or roughly 0.2%.

These are Android's own estimates from one phone, not a lab measurement. See [Limits](#limits).

## Setup

| | |
|---|---|
| Date | 7 December 2026 |
| Phone | Samsung Galaxy S23 (SM-S911B), Android 17, 3900 mAh battery, everyday use |
| App | Telltale 2.0 (version code 7), the APK from the [v2.0 release](https://github.com/spido07/Telltale/releases/tag/v2.0) |
| APK SHA-256 | `c04c24d2694056f96575ea1fd8e79d8e41ae957d254f97fca237cc4de5f54284` (pulled from the phone, same as the release file) |
| Telltale settings | Real-time protection on, exempt from battery optimisation, optional `GET_APP_OPS_STATS` permission not granted |
| Source | `adb shell dumpsys batterystats`, statistics since last charge |

## Results

Time on battery: 10 h 34 min, of which the screen was on for 1 h 45 min.

| | Battery used |
|---|---|
| Whole phone | 1308 mAh |
| **Telltale** | **2.90 mAh** |
| Telltale, screen on | 1.78 mAh |
| Telltale, screen off | 1.12 mAh (about 0.13 mAh an hour) |
| Telltale's share of the phone's use | 0.22% |
| Telltale's share of a full battery | 0.07% |

| Activity on battery | |
|---|---|
| Real-time protection running | 10 h 33 min 38 s |
| CPU time | 2 min 24 s (0.4% of the time) |
| Kept the phone awake | 16 s in total |
| Wakeup alarms | 23 |
| Scheduled checks | 37, all finished |

## Raw output

Only the lines about the battery and Telltale are shown. The full dump lists every app on the phone, so it is not published.

```text
Estimated battery capacity: 3900 mAh
Time on battery: 10h 33m 57s 140ms (93.1%) realtime, 3h 0m 56s 958ms (28.5%) uptime
Discharge: 1308 mAh
Screen on: 1h 44m 35s 763ms (16.5%) 11x

UID u0a1060: 3.42 fg: 0.0288 (26s 267ms) bg: 0.637 fgs: 2.25 (5h 0m 31s 531ms)
    (on battery, screen on) screen=0.503 cpu=1.27 audio=0.00192 (605ms) wakelock=0.00948 (1s 466ms)
    (on battery, screen off/doze) cpu=0.938 audio=0.00313 (989ms) wakelock=0.178 (14s 342ms)
    (not on battery, screen on) cpu=0.485 audio=0.0104 (1s 596ms)
    (not on battery, screen off/doze) cpu=0.0199

u0a1060:
    TOTAL wake: 16s 135ms blamed partial, 44s 380ms actual partial realtime
    Job Completions app.veyl/.work.CheckJobService: successful_finish(37x)
    Foreground services: 10h 33m 38s 291ms realtime (1 times) (running)
    Total cpu time: u=1m 10s 848ms s=1m 12s 987ms
    Wakeup alarm *walarm*:app.veyl/.alert.BackupAlarmReceiver: 23 times
```

Sub-totals such as `cpu:fg` and `cpu:bg` are left out for readability. 2.90 mAh is the sum of the two "on battery" lines. Android's 3.42 mAh total also counts time on the charger.

## Limits

- Android calculates each app's share from a power model. It does not measure apps one by one.
- Work the Android system does when Telltale asks it for information may be counted under the system, not under Telltale, so the true cost can be somewhat higher.
- This is one phone on one day. Other phones, more installed apps or more screen time will give different numbers.
- The full-day figure is calculated from the 10.5-hour test.
- The test covers the 2.0 release only. Later code also looks for a new screen share every 10 seconds while the screen is on. That cost has not been measured yet.

## Try it on your phone

1. With USB debugging on, charge the phone, unplug it and use it normally for a day.
2. Connect it to a computer with [platform-tools](https://developer.android.com/tools/releases/platform-tools) and find Telltale's user ID:

   ```sh
   adb shell pm list packages -U --user 0 app.veyl
   ```

3. Save the statistics:

   ```sh
   adb shell dumpsys batterystats --charged > battery.txt
   ```

4. In `battery.txt`, look under "Estimated power use" for `UID u0a` followed by the user ID minus 10000. For example, `uid:11060` is `u0a1060`.
