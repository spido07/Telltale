# Camera/mic detail, Expected use, and a stricter Device Check — design

## Why
The owner got an hourly "An app used the camera; Android did not say which" alert. The phone's own record shows it was
Samsung's face detection (com.samsung.android.smartface, 229 ms, Smart stay). A privacy-minded owner wants every camera/mic
use named — system apps from Samsung, Google, Xiaomi, Realme included — with how long, how often, and why, in a compact
card that opens to full detail. Trusted apps hid system apps' use; the owner wants it removed and replaced.
Device Check should be more advanced, stricter in its score, and still compact.
Order (owner's call): camera/mic first, then Device Check; phone test once at the end of both.

## Constraints
No INTERNET permission. No dumpsys/shell from the app. Compact UI: no new tabs or cards; detail opens on tap; nothing
duplicated across screens. Never state a guess as fact ("probably" when inferred).

## Part A — camera and microphone

### Approaches
- **A1. Android's own access record (chosen).** With GET_APP_OPS_STATS (one adb grant, already offered in Settings) the
  app-ops record names the package, access time, duration, the app's declared feature tag and any proxy app.
  Veyl measures the duration itself from the open/close callbacks, so duration works even without the grant.
- A2. Guess from screen/foreground services only (today). Rejected: cannot see system services like smartface.
- A3. Accessibility or root. Rejected: a privacy app must not hold either.

### Behaviour
- Each use is recorded when the camera/mic is released: app, front/back camera, start, duration, screen on/off,
  feature tag, proxy app. A use still running after 30 s is reported then too (no waiting for a long spy session).
- Without the grant: today's attribution (app on screen / the only background candidate), plus the measured duration;
  the details say the grant names every app.
- **Company:** from the app's signing certificate (organisation), else the package prefix (Samsung, Google, Xiaomi,
  OPPO/Realme, OnePlus, vivo, Huawei, Honor, Motorola, Meta, …); phone-platform apps get the phone maker.
- **Purpose:** the feature tag if the app gave one; else Veyl's built-in list of common system features
  (e.g. smartface → "Smart stay: checks whether you're looking at the screen"), marked "probably".
- History table (sensor_use) keeps 30 days for counts ("6× today, 1.4 s total, longest 0.3 s").

### Expected use (replaces Trusted apps)
- Trusted apps (settings page, app-page switch, notification button, hidden-from-week logic) is removed.
- Each camera/mic card has **I expected this** and **I didn't do this**. "Expected" stores app+sensor; later uses are
  recorded quietly unless unusual: longer than 3× its longest expected use (and over 10 s), between 00:00–05:00,
  screen off when its expected uses were screen-on, or more than 3× its usual daily count (at least 20).
- "I didn't do this" opens the app's permission page (Permissions row highlighted).
- Other data kinds (location, contacts, …): system apps start as expected for those kinds only, so the switch-over does
  not flood notifications; camera/mic never start expected. Settings › Notifications lists expected entries with Remove.
- Powerful access and apps from outside the stores always alert, as today.

### Card (Timeline)
Two lines: "Samsung Smart stay used the front camera" / "0.2 s · 04:08 · screen on · 6× today". Same app + sensor on the
same day collapse into one card. Tap opens: package and company, purpose, today's count/total/longest, tag/proxy if any,
and the two buttons.

## Part B — Device Check

### New checks (all on-device)
Wireless debugging; rooted / bootloader unlocked (verified boot state, su binary); user-installed CA certificates;
third-party keyboard (named); message content on the lock screen; screen timeout over 5 min; apps that can draw over
other apps; apps with all-files access; apps with usage access; VPN active (info) and Private DNS off (info).
Developer options folds into the debugging items (no separate penalty). Permissions already on the Apps page are not repeated.

### Strict score
Penalties by severity (RISK 20, WARN 8, INFO 0) and caps for critical issues: no screen lock → max 30; rooted/unlocked
→ 40; user CA → 50; security update > 6 months → 60. Grade word: Strong ≥ 85, Fair ≥ 60, Weak below, with a one-line reason.

### Compact layout
Summary line (score, grade, reason); only problems listed, one line each with Fix; tap a row for "why it matters / what
someone could do / how to fix"; passed checks collapse into "✓ N checks passed ›". Phone-health warnings unchanged.

## Testing
Unit tests: op-record matching, company naming, purpose lookup, expected-use rules, card text, new checks, caps and
grades. Full suite + lint + release build. Phone test after both parts, once the owner signs and says the phone is free.
