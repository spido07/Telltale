package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkGuardTest {
    private val guard = LinkGuard(setOf("grabify.link", "evil-example.test"))
    private fun level(url: String) = guard.check(url).level
    private fun reasons(url: String) = guard.check(url).reasons.joinToString(" | ")

    @Test fun officialSitesAreSafe() {
        listOf("https://www.paypal.com/signin", "https://accounts.google.com", "amazon.in/orders",
            "https://github.com/spido07/Veyl", "https://onlinesbi.sbi/").forEach {
            assertEquals(it, LinkLevel.SAFE, level(it))
        }
    }

    @Test fun blocklistedDomainAndItsSubdomainsAreDangerous() {
        assertEquals(LinkLevel.DANGEROUS, level("https://grabify.link/ABC123"))
        assertEquals(LinkLevel.DANGEROUS, level("http://x.evil-example.test/a"))
        assertTrue(reasons("https://grabify.link/x").contains("blocklist"))
    }

    @Test fun rawIpAddressIsSuspicious() {
        assertEquals(LinkLevel.SUSPICIOUS, level("http://185.23.11.9/login"))
        assertTrue(reasons("http://185.23.11.9/login").contains("IP address"))
        assertEquals(LinkLevel.SUSPICIOUS, level("http://[2001:db8::1]/x"))
    }

    @Test fun userinfoTrickIsDangerous() {
        val v = guard.check("https://www.paypal.com@phish.example.net/login")
        assertEquals(LinkLevel.DANGEROUS, v.level)
        assertEquals("phish.example.net", v.host)
    }

    @Test fun brandOnUnofficialDomainIsDangerous() {
        assertEquals(LinkLevel.DANGEROUS, level("https://paypal-login.secure-verify.top/x"))
        assertEquals(LinkLevel.DANGEROUS, level("https://www.paypal.com.account-check.net/"))
        assertTrue(reasons("https://paypal-login.secure-verify.top/x").contains("PayPal"))
    }

    @Test fun typosquatIsDangerous() {
        assertEquals(LinkLevel.DANGEROUS, level("https://paypa1.com/"))
        assertEquals(LinkLevel.DANGEROUS, level("https://gooogle.com"))
        assertEquals(LinkLevel.DANGEROUS, level("amazn.com"))
    }

    @Test fun confusableLettersImitatingABrandAreDangerous() {
        // Cyrillic "р" and "а" in place of Latin p and a
        assertEquals(LinkLevel.DANGEROUS, level("https://раypal.com/"))
        assertEquals(LinkLevel.DANGEROUS, level("https://xn--ypal-43d9g.com/"))
    }

    @Test fun punycodeWithoutABrandIsSuspicious() {
        assertEquals(LinkLevel.SUSPICIOUS, level("https://xn--e1afmkfd.com/")) // "пример" (example), imitates no brand
    }

    @Test fun shortenerIsSuspicious() {
        assertEquals(LinkLevel.SUSPICIOUS, level("https://bit.ly/3abcd"))
        assertTrue(reasons("https://bit.ly/3abcd").contains("short"))
    }

    @Test fun riskyTldIsSuspicious() {
        assertEquals(LinkLevel.SUSPICIOUS, level("https://free-prizes.zip/claim"))
    }

    @Test fun manySubdomainsAreSuspicious() {
        assertEquals(LinkLevel.SUSPICIOUS, level("https://a.b.c.d.e.example.com/"))
    }

    @Test fun extractsLinksFromText() {
        val urls = guard.extract("Your parcel is held: https://dhl-track.top/p?id=1. Or visit www.github.com today, mail me a@b.com")
        assertEquals(listOf("https://dhl-track.top/p?id=1", "www.github.com"), urls)
    }

    @Test fun extractsBareIpUrlAndIgnoresPlainText() {
        assertEquals(listOf("http://10.0.0.1:8080/x"), guard.extract("go to http://10.0.0.1:8080/x now"))
        assertTrue(guard.extract("no links here, version 1.4.2 and 3.5 stars").isEmpty())
    }

    @Test fun checkTextReturnsWorstFirst() {
        val r = guard.checkText("ok https://github.com and bad https://grabify.link/z")
        assertEquals(LinkLevel.DANGEROUS, r.first().level)
        assertEquals(2, r.size)
    }

    @Test fun parsesBlocklistFileIgnoringCommentsAndCase() {
        val set = LinkGuard.parseBlocklist("# comment\nGrabify.Link\n\n  iplogger.org  # trailing\n")
        assertEquals(setOf("grabify.link", "iplogger.org"), set)
    }
}
