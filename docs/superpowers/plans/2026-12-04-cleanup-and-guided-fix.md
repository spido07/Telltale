# Veyl cleanup + guided Fix Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove duplicated and low-value cards. Make every Fix/Manage button jump to the exact system switch. Upgrade "Who can access what".

**Architecture:** Pure logic in `core/` (unit-tested, no Android): `GuidedFix`, `AccessReview`, `Filter` counts. Compose screens in `ui/` consume it. Android reads stay in `system/Collector.kt`.

**Tech Stack:** Kotlin, Jetpack Compose, JUnit4. Build: `B="/d/Data 138/android-build"; JAVA_HOME="$B/jdk" "$B/gradle/bin/gradle" --no-daemon -q :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`.

**Spec:** `docs/superpowers/specs/2026-12-04-cleanup-and-guided-fix-design.md`

## Global Constraints
- No INTERNET permission; no shell/dumpsys from the app.
- Highlight extra name: `:settings:fragment_args_key` (also passed inside a `:settings:show_fragment_args` Bundle under the same name).
- "Unused" threshold: 30 days. The usage query window is 60 days (`Collector.lastUsed(60)`).
- The phone is tested only when the owner says it is free.

## Review Focus
- Usage access not granted: "Worth reviewing" must not call every app unused. It shows only the background-location apps.
- An app never opened in the 60-day window (no lastUsed entry) while usage access is on counts as unused, with "60+ days" shown.
- System apps never appear in "Worth reviewing".
- A phone that ignores the highlight key still opens the page. The Fix button must never do nothing.
- Filter counts use today's events, matching the Hero's "today" wording.

---

### Task 1: GuidedFix + Device Check security-only
**Files:** Create `core/GuidedFix.kt`, `test/core/GuidedFixTest.kt`. Modify `ui/DeviceCheckScreen.kt`, `ui/AccessScreen.kt` (`openAppSettings`).
**Produces:** `data class FixTarget(val action: String, val highlight: String?)`; `object GuidedFix { fun forCheck(id: CheckId): List<FixTarget>; val APP_PERMISSIONS_KEY = "permission_settings" }`.
- [ ] Test `usbDebuggingHighlightsEnableAdb`: `forCheck(USB_DEBUGGING).first() == FixTarget("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "enable_adb")`.
- [ ] Test `everyCheckHasATarget`: `CheckId.entries.all { GuidedFix.forCheck(it).isNotEmpty() }`.
- [ ] Test `securityUpdateFallsBackToDeviceInfo`: the targets end with `android.settings.DEVICE_INFO_SETTINGS`.
- [ ] RED, then implement. UI: `openFix` tries the targets in order, adding the highlight extras; the last resort is `ACTION_SETTINGS`. Delete `HealthSection`, the `deviceHealth` line on `DeviceCheckCard`, and the 3 s live-power loop (keep `refreshDevice`).
- [ ] GREEN.

### Task 2: Running now in one place + Today card + filter counts
**Files:** Modify `core/TimelineFilter.kt`, `ui/TimelineScreen.kt`, `ui/AppsScreen.kt`, `ui/ActivityCards.kt`. Test `test/core/TimelineFilterTest.kt`.
**Produces:** `fun filterCounts(events: List<Event>): Map<Filter, Int>`.
- [ ] Test `countsPerFilter`: three events (ALERT access in the background, NORMAL install, NOTICE grant) → ALL 3, ALERTS 2, BACKGROUND 1, APPS 1, PERMISSIONS 1.
- [ ] RED, then implement.
- [ ] UI changes:
  - Remove `RunningNowCard` from AppsScreen.
  - Remove the 3-Stat row.
  - Chips read `"Alerts · 2"` from today's counts (ALL shows no count).
  - New `TodayCard(s, todayEvents)`: brief lines as plain Text (no typewriter), then a divider and the "This week" row from `WeeklySummary`, expandable to the top 5 untrusted apps (reuse the WeeklySummaryCard body).
  - Delete `BriefCard` and `WeeklySummaryCard`.
- [ ] GREEN.

### Task 3: Who can access what upgrade
**Files:** Create `core/AccessReview.kt`, `test/core/AccessReviewTest.kt`. Modify `ui/AccessScreen.kt`, `ui/VeylState.kt`, `ui/MainActivity.kt`.
**Consumes:** `AccessMap.build` output `Map<AccessKind, List<AccessEntry>>`.
**Produces:**
- `data class AppAccess(val pkg: String, val label: String, val kinds: List<AccessKind>, val allTheTime: Boolean, val system: Boolean)`
- `data class ReviewItem(val app: AppAccess, val unusedDays: Int?)` — null means flagged only for background location.
- `object AccessReview { fun byApp(m): List<AppAccess>; fun worthReviewing(m, lastUsed: Map<String, Long>?, now: Long): List<ReviewItem> }` — `lastUsed == null` means no usage access.
- [ ] Tests:
  - `byAppMergesKindsAndSortsByMost`
  - `unusedFor30DaysIsFlagged` (35 days → unusedDays 35)
  - `recentlyUsedIsNotFlagged`
  - `neverOpenedInWindowShowsSixtyPlus` (absent → 60)
  - `withoutUsageAccessOnlyBackgroundLocation`
  - `systemAppsNeverListed`
- [ ] RED, then implement.
- [ ] UI:
  - VeylState gets `var lastUsed: Map<String, Long>?`, loaded with access (`if (ua) collector.lastUsed(60) else null`).
  - `AccessSummaryCard` tiles call `open(kind)`; MainActivity keeps the chosen kind (`accessKind` state) and passes it to `AccessScreen(initial)`.
  - AccessScreen:
    - A "By data / By app" toggle.
    - A "Worth reviewing" card on top with Manage.
    - In the By-app rows, small kind icons.
  - Manage uses the GuidedFix permissions key.
- [ ] GREEN.

### Task 4: Verify
- [ ] Full suite + lint + release build; read the results XML totals and `lint-api.txt`.
- [ ] Ask the owner to sign and to say when the phone is free; install; screenshot Timeline, Device Check, Access; check the highlight lands on the phone.
