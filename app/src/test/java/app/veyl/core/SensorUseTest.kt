package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorUseTest {
    private val smart = "com.samsung.android.smartface"

    @Test fun picksTheAccessClosestToTheStart() {
        val ops = listOf(
            OpAccess("com.other", "CAMERA", 9_000, 100, null, null),
            OpAccess(smart, "CAMERA", 10_100, 229, null, null),
            OpAccess("com.mic", "MIC", 10_000, 500, null, null),
        )
        assertEquals(smart, OpMatch.pick(ops, "CAMERA", start = 10_000, end = 10_300, self = "app.veyl")?.pkg)
    }

    @Test fun ignoresAccessOutsideTheWindowAndVeylItself() {
        val ops = listOf(OpAccess("com.old", "CAMERA", 1_000, 50, null, null), OpAccess("app.veyl", "CAMERA", 10_000, 50, null, null))
        assertNull(OpMatch.pick(ops, "CAMERA", start = 10_000, end = 10_300, self = "app.veyl"))
    }

    @Test fun durationText() {
        assertEquals("0.2 s", SensorText.duration(229))
        assertEquals("12 s", SensorText.duration(12_400))
        assertEquals("3 min 4 s", SensorText.duration(184_000))
    }

    private fun use(pkg: String? = smart, lens: String? = "front", dur: Long = 229, screenOn: Boolean = true, onScreen: Boolean = false,
                    tag: String? = null, proxy: String? = null, candidates: List<String> = emptyList(), ongoing: Boolean = false) =
        SensorUse(1_000, "CAMERA", pkg, candidates, dur, lens, screenOn, onScreen, tag, proxy, ongoing)

    @Test fun titleNamesAppAndLens() {
        assertEquals("Smart stay used the front camera", SensorText.title(use()) { "Smart stay" })
        assertEquals("Smart stay is using the front camera", SensorText.title(use(ongoing = true)) { "Smart stay" })
        assertEquals("Recorder used the microphone", SensorText.title(use(pkg = "rec").copy(sensor = "MIC", lens = null)) { "Recorder" })
    }

    @Test fun titleWithoutAName() {
        assertEquals("Camera used by one of: A, B", SensorText.title(use(pkg = null, candidates = listOf("a", "b"))) { it.uppercase() })
        assertEquals("An app used the front camera", SensorText.title(use(pkg = null)) { it })
    }

    @Test fun aBuiltInFeatureIsNamedAsProbable() {
        assertEquals("Samsung Smart stay probably used the front camera", SensorText.title(use().copy(guess = "Samsung Smart stay")) { "SmartFaceService" })
        assertEquals("A built-in Xiaomi feature probably used the front camera",
            SensorText.title(use(pkg = null).copy(guess = "A built-in Xiaomi feature")) { it })
    }

    @Test fun detailsOfAProbableFeatureSayHowItWasWorkedOut() {
        val d = SensorText.details(use(pkg = null).copy(guess = "A built-in Xiaomi feature"), null, false, null, null, { it }, grantMissing = true)
        assertTrue(d.contains("No app that can use the camera was seen running"))
        assertTrue(d.contains("face unlock"))
        assertTrue(d.contains("full access history"))
    }

    @Test fun onlyABriefFrontCameraUseWithTheScreenOnFitsAFaceCheck() {
        val has = { p: String -> p == smart }
        assertEquals(smart, KnownFeatures.faceCheck("CAMERA", "front", 699, true, has))
        assertNull(KnownFeatures.faceCheck("CAMERA", "back", 699, true, has))
        assertNull(KnownFeatures.faceCheck("CAMERA", "front", 20_000, true, has))
        assertNull(KnownFeatures.faceCheck("CAMERA", "front", 699, false, has))
        assertNull(KnownFeatures.faceCheck("MIC", null, 699, true, has))
        assertNull(KnownFeatures.faceCheck("CAMERA", "front", 699, true) { false })
    }

    @Test fun summaryLine() {
        assertEquals("0.2 s · screen on · 6× today", SensorText.summary(use(), todayCount = 6))
        assertEquals("12 s · screen off", SensorText.summary(use(dur = 12_000, screenOn = false), todayCount = 1))
    }

    @Test fun detailsSayWhoAndWhyWithoutTechnicalNames() {
        val d = SensorText.details(use(tag = "face_detect", proxy = "com.x"), company = "Samsung", system = true,
            purpose = "Smart stay: checks whether you're looking at the screen", reason = null, label = { "X app" }, grantMissing = false)
        assertFalse(d.contains("com.samsung.android.smartface"))
        assertTrue(d.contains("Samsung · system app"))
        assertTrue(d.contains("Probably Smart stay"))
        assertFalse(d.contains("face_detect"))
        assertTrue(d.contains("On behalf of X app"))
    }

    @Test fun detailsExplainTheGrantWhenAppUnknown() {
        val d = SensorText.details(use(pkg = null), null, false, null, null, { it }, grantMissing = true)
        assertTrue(d.contains("full access history"))
        assertFalse(d.contains("Usage access"))
    }

    @Test fun eventSeverityFollowsTheDecision() {
        val e = SensorText.event(use(), ExpectedUse.Decision(true, "Used it at night"), { "Smart stay" }, "details")
        assertEquals(Severity.ALERT, e.severity)
        assertEquals(smart, e.pkg)
        assertTrue(e.key.startsWith("sensor:CAMERA:$smart:"))
        assertEquals(Severity.NOTICE, SensorText.event(use(), ExpectedUse.Decision(false, null), { "x" }, "d").severity)
        assertEquals(Severity.NORMAL, SensorText.event(use(onScreen = true), ExpectedUse.Decision(false, null), { "x" }, "d").severity)
    }
}

class SensorCollapseTest {
    private fun cam(pkg: String, t: Long, sensor: String = "CAMERA") =
        Event(t, Severity.NOTICE, "sensor", pkg, "$pkg used it", "", "sensor:$sensor:$pkg:${t / 1000}")
    private val other = Event(5_000, Severity.NORMAL, "install", "x", "x installed", "", "install:x:5")
    private val day = { t: Long -> t / 100_000 }

    @Test fun sameAppSensorAndDayBecomeOneCardWithACount() {
        val list = listOf(cam("a", 9_000), other, cam("a", 4_000), cam("a", 1_000, "MIC"), cam("b", 3_000))
        val out = SensorCollapse.collapse(list, day)
        assertEquals(listOf("sensor:CAMERA:a:9", "install:x:5", "sensor:MIC:a:1", "sensor:CAMERA:b:3"), out.map { it.first.key })
        assertEquals(2, out[0].second)
        assertEquals(1, out[1].second)
    }

    @Test fun differentDaysStaySeparate() {
        val out = SensorCollapse.collapse(listOf(cam("a", 250_000), cam("a", 50_000)), day)
        assertEquals(2, out.size)
    }
}

class SensorOnScreenTest {
    @Test fun judgedByWhatWasOnScreenWhenTheUseStarted() {
        // The user left the camera app before the sensor was released: still their own use.
        assertTrue(SensorText.onScreen("cam", topAtStart = "cam", topAtEnd = "launcher", screenOn = true))
        assertTrue(SensorText.onScreen("cam", topAtStart = null, topAtEnd = "cam", screenOn = true))
        assertFalse(SensorText.onScreen("spy", topAtStart = "cam", topAtEnd = "launcher", screenOn = true))
        assertFalse(SensorText.onScreen("cam", topAtStart = "cam", topAtEnd = "cam", screenOn = false))
        assertFalse(SensorText.onScreen(null, topAtStart = null, topAtEnd = null, screenOn = true))
    }
}
