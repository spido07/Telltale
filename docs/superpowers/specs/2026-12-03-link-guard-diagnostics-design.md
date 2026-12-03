# Veyl 1.5: Link Guard, drain attribution, baselines, motion (design, approved 2026-12-03)

## Intent
Refactor request: offline clipboard link checking, per-app battery attribution for heat
spikes / sudden drain / Night Guard, on-device anomaly detection, and battery-aware
animations, all without internet, shell, or new dangerous permissions.

## Constraints (unchanged)
- No INTERNET permission. Nothing leaves the phone. No dumpsys/shell from the app.
- Read-only: only the existing adb grants (GET_APP_OPS_STATS, BATTERY_STATS).
- No new heavy dependencies; pure Kotlin logic with JVM unit tests.

## Approaches considered
- Clipboard: a background clipboard listener is impossible on Android 10+ (only the
  focused app / default IME may read). Chosen: text-selection "Check with Veyl"
  (ACTION_PROCESS_TEXT), Share target, Quick Settings tile, and a check when Veyl opens
  (only when the clip is classified as a URL, so no needless clipboard-read toasts).
- Wakeups: no public per-app wakeup API. Chosen: snapshot per-app BatteryUsageStats
  consumed power each check and diff across windows (existing BATTERY_STATS grant).
  Rejected: Usage access (new permission, still no wakeup counts).
- Anomalies: rejected bundled ML (size, opacity). Chosen: per-app hour-of-day robust
  baseline (median + MAD, robust z) on hourly drain.

## Design
1. `core/LinkGuard.kt`: URL extraction + heuristics: blocklist (bundled
   `assets/blocklist.txt`), raw IP host, `@` userinfo trick, punycode / non-ASCII and
   confusable letters imitating a brand, brand name on a non-official domain, typosquat
   (edit distance 1), URL shorteners, risky TLDs, excessive subdomains. Verdict
   SAFE / SUSPICIOUS / DANGEROUS with plain reasons.
2. `ui/CheckLinkActivity.kt` (dialog activity) for PROCESS_TEXT, SEND and the tile;
   `work/LinkTileService.kt`; warning notification on channel "Link warnings".
3. `core/Drain.kt`: `DrainAttribution.window(snapshots, start, end)` (sum of per-pair
   deltas, a counter reset counts the new value), `DrainSpikes.find(samples)` for sudden
   unplugged drops. Stored in table `power(time, pkg, mah)`, top 40 apps, at most every
   10 min, kept 15 days.
4. `core/Baseline.kt`: robust z of an app's drain in the last hour vs the same hour on
   previous days (>= 5 days of history, z >= 3.5, >= 20 mAh, >= 3x median). Produces a
   NOTICE event "Unusual battery use" (timeline only, no alarm sound).
5. `ui/Motion.kt`: `LocalMotion` = animations allowed unless Battery Saver is on or the
   system animator scale is 0. Count-up score, animated bars, card entrance using
   graphicsLayer only (no relayout). Off -> snap.
6. UI: Night Guard per-app breakdown, Heat Detective suspects from drain attribution
   (fallback: event proximity), new "Sudden drain" card, Settings "Link Guard" section.

## Left to the builder
Exact copy, colors, brand list contents, blocklist seed (documented as extendable).
