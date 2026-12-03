package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkLogTest {
    private fun v(url: String, level: LinkLevel = LinkLevel.SAFE) = LinkVerdict(url, url.substringAfter("//").substringBefore('/'), level, emptyList())

    @Test fun newestFirstAndSameLinkOnlyOnce() {
        val a = LinkLog.add(emptyList(), listOf(v("https://a.com")), now = 1)
        val b = LinkLog.add(a, listOf(v("https://b.com", LinkLevel.DANGEROUS), v("https://a.com")), now = 2)
        assertEquals(listOf("https://b.com", "https://a.com"), b.map { it.url })
        assertEquals(2L, b.last().time)
        assertEquals(LinkLevel.DANGEROUS, b.first().level)
    }

    @Test fun keepsOnlyTheLatest30() {
        var log = emptyList<LinkLog.Entry>()
        repeat(40) { log = LinkLog.add(log, listOf(v("https://s$it.com")), now = it.toLong()) }
        assertEquals(30, log.size)
        assertEquals("https://s39.com", log.first().url)
    }

    @Test fun encodeDecodeRoundTrip() {
        val log = LinkLog.add(emptyList(), listOf(v("https://x.com/a|b", LinkLevel.SUSPICIOUS)), now = 5)
        assertEquals(log, LinkLog.decode(LinkLog.encode(log)))
    }
}
