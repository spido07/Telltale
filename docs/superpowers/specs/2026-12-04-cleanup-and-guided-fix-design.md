# Veyl cleanup + guided Fix — short design

## Why
The owner finds the app cluttered: the same things appear in two places and some cards add nothing.
Goal: every screen shows one clear thing, and "Fix" takes the person straight to the exact switch.
Everything stays on-device, no INTERNET permission, no shell/dumpsys from the app.

## Approaches (guided Fix)
- **A. Settings highlight key (chosen).** Open the system Settings page with the
  `:settings:fragment_args_key` extra. Settings scrolls to that option and highlights it.
  Verified on the owner's Samsung S23 (One UI): USB debugging was scrolled to and highlighted.
  No extra permission. If a phone ignores the key, the page still opens normally.
- B. Veyl's own accessibility service that scrolls and taps for the user. Rejected: a privacy
  app holding accessibility is exactly what Device Check warns about, and Play policy restricts it.
- C. Plain page open (today). Rejected: the owner asked for the guided jump.

## Changes
1. **Device Check = security only.** Remove the "Health right now" section and the
   temperature/storage line on the Timeline card. Heat alerts stay (background, Part 4).
   Charging power and temperature already live on the Battery tab.
2. **Guided Fix.** Each check opens its page with a highlight key: USB debugging (`enable_adb`),
   developer options, accessibility, notification access, unknown apps, screen lock.
   Keys other than `enable_adb` are tried on the phone; a key that doesn't highlight still opens the page.
3. **Running now in one place:** the Timeline "Background" filter (what runs now + background events).
   Removed from the Apps tab. *(Builder's call: Background is where the owner first asked for it.)*
4. **One "Today" card** replaces "Today's brief" + "Your week in privacy": two or three short
   lines for today (no typing animation), then one "This week" line (private-data uses, alerts,
   new apps) that expands to the app list. The row of three number tiles under the cards is removed;
   the filter chips show counts instead (e.g. "Alerts · 2").
5. **Who can access what, upgraded:**
   - Tapping a tile on the Timeline card opens that kind directly.
   - A "Worth reviewing" section first: apps that still hold location/camera/mic/contacts/SMS/
     call log/photos but haven't been opened for 30+ days (from usage access, already granted),
     plus background-location apps. Each has Manage.
   - A "By app" view next to "By data": each app with small icons of everything it can reach.
   - Manage opens the app's page; we try a highlight key for its Permissions row.

## Not in this round
- Battery tab additions: decided together in the next round.
- "Additional applications/systems": the owner will give examples; then a separate round.

## Testing
Unit tests for the new logic (unused-with-access list, by-app grouping, filter counts).
Full suite + lint, release build signed by the owner, phone test only when the owner says the phone is free.
