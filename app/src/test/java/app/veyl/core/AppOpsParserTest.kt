package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AppOpsParserTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun ok(text: String) = (AppOpsParser.parse(text, ist) as ParseResult.Ok).value

    @Test fun parsesInstagramReadMediaImagesTopAccess() {
        val recs = ok(res("appops_sample.txt"))
        assertTrue(recs.any { it.pkg == "com.instagram.android" && it.op == "READ_CONTACTS" && it.state == AccessState.OPEN })
    }

    @Test fun parsesBackgroundState() {
        val recs = ok(res("appops_sample.txt"))
        assertTrue(recs.any { it.state == AccessState.BACKGROUND })
    }

    @Test fun absoluteTimestampParsed() {
        val text = """
            |  Uid u0a305:
            |    Package com.example.carrier:
            |      READ_MEDIA_IMAGES (allow):
            |        null=[
            |          Access: [bg-s] 2026-12-02 02:28:37.364 (-9h44m21s793ms)
            |        ]
        """.trimMargin()
        val r = ok(text).single()
        val expected = LocalDateTime.of(2026, 12, 2, 2, 28, 37, 364_000_000).atZone(ist).toInstant().toEpochMilli()
        assertEquals("com.example.carrier", r.pkg)
        assertEquals("READ_MEDIA_IMAGES", r.op)
        assertEquals(AccessState.BACKGROUND, r.state)
        assertEquals(expected, r.timeMillis)
    }

    @Test fun rejectLinesAreIgnored() {
        val text = """
            |    Package com.instagram.android:
            |      COARSE_LOCATION (allow):
            |        null=[
            |          Reject: [bg-s]2026-12-02 11:02:17.510 (-3h1m24s177ms)
            |          Access: [top-s] 2026-12-02 10:00:00.000 (-4h)
            |        ]
        """.trimMargin()
        val recs = ok(text)
        assertEquals(1, recs.size)
        assertEquals(AccessState.OPEN, recs[0].state)
    }

    @Test fun proxyAccessFlagged() {
        val text = """
            |    Package com.example.lender:
            |      RECORD_AUDIO (allow):
            |        null=[
            |          Access: [top-tpd] 2026-12-02 11:00:22.691 (-1h12m5s838ms) duration=+1s67ms proxy[uid=10274, pkg=com.google.android.tts, attributionTag=null]
            |        ]
        """.trimMargin()
        val r = ok(text).single()
        assertTrue(r.viaProxy)
        assertEquals(AccessState.OPEN, r.state)
    }

    @Test fun foregroundServiceState() {
        val text = """
            |    Package com.instagram.android:
            |      RECORD_AUDIO (allow):
            |        null=[
            |          Access: [fgsvc-s] 2026-10-10 19:14:12.430 (-52d16h58m16s658ms) duration=+1m25s56ms
            |        ]
        """.trimMargin()
        assertEquals(AccessState.FOREGROUND_SERVICE, ok(text).single().state)
    }

    @Test fun packagesButNoAccessRecordsIsFailed() {
        val text = "    Package a.b:\n      CAMERA (allow): \n    Package c.d:\n      VIBRATE (allow): \n"
        assertTrue(AppOpsParser.parse(text, ist) is ParseResult.Failed)
    }

    @Test fun unparsableAccessLineIsFailed() {
        val text = """
            |    Package a.b:
            |      CAMERA (allow):
            |        null=[
            |          Access: [top-s] 2026-12-02 02:28:37.364 (-1h)
            |          Access: [bg] 02/12/2026 02:28 (-1h)
            |        ]
        """.trimMargin()
        assertTrue(AppOpsParser.parse(text, ist) is ParseResult.Failed)
    }

    @Test fun garbageIsFailedNotEmpty() {
        assertTrue(AppOpsParser.parse(res("appops_garbage.txt"), ist) is ParseResult.Failed)
        assertTrue(AppOpsParser.parse("", ist) is ParseResult.Failed)
    }
}
