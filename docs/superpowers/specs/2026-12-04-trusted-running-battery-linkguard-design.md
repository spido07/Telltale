# Veyl 1.6 — smoother start, Trusted apps, Running now, battery tools, Link Guard screen

Approved by the user in chat on 2026-12-04 ("Yes, build it") after the proposal below.

## Intent
The user found the app stutters when scrolling right after opening, gets notified about everyday apps
(contacts, dialer, system apps), wants to see and stop apps running in the background (like Samsung's
"Active apps"), wants more battery features (ideas taken from F-Droid battery apps, done Veyl's way),
asked for Settings sound fixes, and wants Link Guard to be a usable feature.

## Constraints (unchanged)
Zero internet permission, read-only towards other apps, no root, no shell or dumpsys from the app, all
processing on the phone. Animations follow LocalMotion (off in Battery Saver).

## Decisions
1. **Start-up stutter**: measured 10.5 % janky frames when scrolling in the first seconds versus 2 % later.
   Fix: derive Timeline lists once per data change (remember), keep the brief's typing from recomposing the
   whole list, lighter entrance. Target: under 3 % janky frames measured with gfxinfo.
2. **Sounds**: a new preview stops the one still playing (single player). Choosing a sound plays a preview only.
3. **Trusted apps**: logged, never notified. Default members: system apps plus the holders of the dialer,
   SMS, contacts and home roles. User can add or remove any app (switch on its app page, list in Settings).
   Newly installed apps are never trusted automatically. Install and sideload alerts still fire.
4. **Running now**: apps with a foreground service running now, from UsageStats foreground-service events
   (needs Usage access, switched on by the user in phone settings). Android does not let Veyl stop another
   app; one tap opens the app's system page where Force stop is one button.
5. **Battery**: charge-window reminder (unplug at the high limit, plug in at the low limit; defaults 80 / 20),
   battery temperature alarm, live power (W, mA, time to full), charge sessions list with speed, export
   history as CSV through the system "save file" screen (no storage permission).
6. **Link Guard screen**: paste or type a link, Safe / Suspicious / Dangerous with reasons, recent checks
   kept on the phone.
7. **Extras**: weekly privacy summary (apps that touched private data most in 7 days) and a sleeping-apps
   finder (not opened for 30 days yet holding sensitive permissions, button to the app's permission page).

## Left to the builder
Exact layout of new cards, wording, which tab hosts each card (Running now and Sleeping apps on Apps;
battery tools on Battery; Link Guard reachable from Timeline header and Settings).
