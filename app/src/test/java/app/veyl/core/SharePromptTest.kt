package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sequences are real ones from a Galaxy S23 on Android 17 (times in ms around the prompt). */
class SharePromptTest {
    private val t = 1_796_538_616_540L
    private val ui = "com.android.systemui"
    private val prompt = "com.android.systemui.mediaprojection.permission.MediaProjectionPermissionActivity"
    private val selector = "com.android.systemui.mediaprojection.appselector.MediaProjectionAppSelectorActivity"
    private fun on(dt: Long, pkg: String, cls: String = "Main") = UsageStep(t + dt, UsageStep.Kind.RESUMED, pkg, cls)
    private fun off(dt: Long, pkg: String, cls: String = "Main") = UsageStep(t + dt, UsageStep.Kind.PAUSED, pkg, cls)
    private fun service(dt: Long, pkg: String, cls: String) = UsageStep(t + dt, UsageStep.Kind.SERVICE_START, pkg, cls)
    private fun find(now: Long, vararg e: UsageStep, displays: List<Long> = emptyList(), changes: List<Pair<String, Long>> = emptyList()) =
        SharePrompt.find(e.toList(), "$ui/$prompt", setOf("launcher"), t + now, displays, changes) { _, c -> c == "ScreenShareService" || c == "CallService" }

    @Test fun aShareServiceRightAfterThePromptMeansTheShareStarted() = assertEquals(
        listOf(ScreenCapture("google", t + 800, true, t)),
        find(1_000, off(-10, "google"), on(0, ui, prompt), off(800, ui, prompt), on(810, "google"), service(820, "google", "ScreenShareService")))

    @Test fun choosingOneAppToShareMeansTheShareStarted() = assertEquals(
        listOf(ScreenCapture("discord", t + 7_700, true, t)),
        find(8_000, off(-10, "discord"), on(0, ui, prompt), off(790, ui, prompt), on(795, ui, selector), off(7_700, ui, selector), on(7_800, "whatsapp")))

    @Test fun goingBackFromTheAppChoiceIsOnlyARequest() = assertEquals(
        listOf(ScreenCapture("discord", t + 3_000, false, t)),
        find(20_000, off(-10, "discord"), on(0, ui, prompt), off(790, ui, prompt), on(795, ui, selector), off(3_000, ui, selector), on(3_010, "discord")))

    @Test fun withoutProofOfAStartItIsOnlyARequest() = assertEquals(
        listOf(ScreenCapture("whatsapp", t + 2_000, false, t)),
        find(20_000, off(-10, "whatsapp"), on(0, ui, prompt), off(2_000, ui, prompt), on(2_010, "whatsapp"), service(2_500, "whatsapp", "GcmFGService")))

    @Test fun aNewDisplayRightAfterThePromptMeansTheShareStarted() = assertEquals(
        listOf(ScreenCapture("discord", t + 2_000, true, t)),
        find(3_800, off(-10, "discord"), on(0, ui, prompt), off(2_000, ui, prompt), on(2_010, "discord"), displays = listOf(t + 3_500)))

    @Test fun androidChangingTheAppsAccessRightAfterThePromptMeansTheShareStarted() = assertEquals(
        // While an app captures the screen, Android lets it draw over other apps, and takes that back at the end.
        listOf(ScreenCapture("discord", t + 2_000, true, t)),
        find(3_800, off(-10, "discord"), on(0, ui, prompt), off(2_000, ui, prompt), on(2_010, "discord"), changes = listOf("discord" to t + 3_500)))

    @Test fun anotherAppsAccessChangeProvesNothing() = assertEquals(
        listOf(ScreenCapture("discord", t + 2_000, false, t)),
        find(20_000, off(-10, "discord"), on(0, ui, prompt), off(2_000, ui, prompt), on(2_010, "discord"), changes = listOf("maps" to t + 3_500)))

    @Test fun aDisplayFromBeforeThePromptProvesNothing() = assertEquals(
        listOf(ScreenCapture("discord", t + 2_000, false, t)),
        find(20_000, off(-10, "discord"), on(0, ui, prompt), off(2_000, ui, prompt), on(2_010, "discord"), displays = listOf(t - 60_000)))

    @Test fun backingOutAndTryingAgainAtOnceIsOneCapture() = assertEquals(
        // Discord, 7 Dec: backed out of the app choice, asked again 3 s later and shared the whole screen.
        listOf(ScreenCapture("discord", t + 8_000, true, t + 6_200)),
        find(10_000, off(-10, "discord"), on(0, ui, prompt), off(790, ui, prompt), on(795, ui, selector), off(3_000, ui, selector), on(3_010, "discord"),
            off(6_190, "discord"), on(6_200, ui, prompt), off(8_000, ui, prompt), on(8_010, "discord"), displays = listOf(t + 9_500)))

    @Test fun waitsAMomentForTheProofBeforeReporting() =
        assertTrue(find(2_500, off(-10, "whatsapp"), on(0, ui, prompt), off(2_000, ui, prompt), on(2_010, "whatsapp")).isEmpty())

    @Test fun nothingIsReportedWhileThePromptIsOpen() =
        assertTrue(find(60_000, off(-10, "discord"), on(0, ui, prompt)).isEmpty())

    @Test fun startedFromTheHomeScreenTheShareServiceNamesTheApp() = assertEquals(
        listOf(ScreenCapture("caster", t + 900, true, t)),
        find(1_500, off(-10, "launcher"), on(0, ui, prompt), off(900, ui, prompt), service(1_000, "caster", "ScreenShareService")))

    @Test fun startedFromTheHomeScreenWithoutAServiceHasNoName() = assertEquals(
        listOf(ScreenCapture(null, t + 900, false, t)),
        find(20_000, off(-10, "launcher"), on(0, ui, prompt), off(900, ui, prompt)))

    @Test fun aCallServiceWithoutAPromptIsNotAShare() =
        assertTrue(find(60_000, on(0, "whatsapp"), service(100, "whatsapp", "CallService")).isEmpty())
}
