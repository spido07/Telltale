package app.veyl.core

import java.net.IDN

enum class LinkLevel { SAFE, SUSPICIOUS, DANGEROUS }

/** [host] is where the link really goes (after any `user@` disguise). */
data class LinkVerdict(val url: String, val host: String, val level: LinkLevel, val reasons: List<String>)

/**
 * Offline link checker: a bundled blocklist plus heuristics. Pure Kotlin, no network, no I/O.
 * It never opens or resolves a link; it only reads the text of the address.
 */
class LinkGuard(blocklist: Set<String>) {
    private val blocked = blocklist.map { it.lowercase().trimEnd('.') }.toSet()

    /** Links found in free text, in order, without duplicates. Plain words like "1.4.2" or "e.g." are not links. */
    fun extract(text: String): List<String> = URL_RE.findAll(text)
        .map { it.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '\'', '"', '>') }
        .filter(::linkLike).distinct().toList()

    /** Every link in [text], worst first. */
    fun checkText(text: String): List<LinkVerdict> = extract(text).map(::check).sortedByDescending { it.level.ordinal }

    fun check(url: String): LinkVerdict {
        val full = if (SCHEME_RE.containsMatchIn(url)) url else "http://$url"
        val authority = full.substringAfter("://").takeWhile { it !in "/?#" }
        val userinfo = authority.substringBeforeLast('@', "")
        val hostPort = authority.substringAfterLast('@')
        val host = (if (hostPort.startsWith("[")) hostPort.substringBefore("]") + "]" else hostPort.substringBefore(':'))
            .lowercase().trimEnd('.')
        val findings = ArrayList<Pair<LinkLevel, String>>()
        fun warn(l: LinkLevel, why: String) { findings += l to why }

        if (userinfo.isNotEmpty()) warn(LinkLevel.DANGEROUS,
            "The part before \"@\" (${userinfo.take(40)}) is a disguise: this link really opens $host")

        val isIp = host.startsWith("[") || IPV4_RE.matches(host) || host.all(Char::isDigit) && host.isNotEmpty()
        if (isIp) warn(LinkLevel.SUSPICIOUS, "Goes to a raw IP address instead of a website name. Real services almost never do this")

        val ascii = runCatching { IDN.toASCII(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host).lowercase()
        val unicode = runCatching { IDN.toUnicode(ascii, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host).lowercase()

        if (!isIp) {
            blocked.firstOrNull { ascii == it || ascii.endsWith(".$it") }?.let {
                warn(LinkLevel.DANGEROUS, "$it is on Veyl's offline blocklist")
            }
            val reg = registrable(ascii)
            val tld = ascii.substringAfterLast('.')
            val tokens = ascii.split('.', '-').toSet()
            val lure = tokens.any { it in LURE_WORDS }

            // Look-alike letters (Cyrillic "а" for Latin "a", punycode "xn--").
            if (ascii != unicode || "xn--" in ascii) {
                val skeleton = unicode.map { CONFUSABLES[it] ?: it }.joinToString("")
                val imitated = brandOf(skeleton)
                if (imitated != null) warn(LinkLevel.DANGEROUS, "Uses look-alike letters to imitate ${imitated.name}")
                else warn(LinkLevel.SUSPICIOUS, "Uses international letters (punycode), which can hide look-alike characters")
            }

            val official = BRANDS.any { b -> b.domains.any { reg == it || ascii == it || ascii.endsWith(".$it") } }
            if (!official) {
                val named = BRANDS.firstOrNull { b -> b.key in tokens }
                val spoofsDomain = BRANDS.firstOrNull { b -> b.domains.any { ".$it." in ".$ascii." } }
                when {
                    spoofsDomain != null -> warn(LinkLevel.DANGEROUS,
                        "Starts like a ${spoofsDomain.name} address but really belongs to $reg")
                    named != null -> warn(if (lure || tld in RISKY_TLDS) LinkLevel.DANGEROUS else LinkLevel.SUSPICIOUS,
                        "Mentions ${named.name} but isn't a ${named.name} website (it belongs to $reg)")
                }
                typosquat(reg)?.let { warn(LinkLevel.DANGEROUS, "Looks like ${it.name} with a letter changed ($reg)") }
            }

            if (reg in SHORTENERS) warn(LinkLevel.SUSPICIOUS, "A link shortener hides where this really goes")
            if (tld in RISKY_TLDS) warn(LinkLevel.SUSPICIOUS, "The .$tld ending is common in scam links")
            if (ascii.count { it == '.' } >= 5) warn(LinkLevel.SUSPICIOUS, "Unusually many sub-domains, a trick to hide the real site")
            if (ascii.length > 60) warn(LinkLevel.SUSPICIOUS, "Unusually long website name")
        }

        val level = findings.maxOfOrNull { it.first } ?: LinkLevel.SAFE
        return LinkVerdict(url, host, level, findings.sortedByDescending { it.first.ordinal }.map { it.second }.distinct())
    }

    private fun brandOf(skeletonHost: String): Brand? {
        val reg = registrable(skeletonHost)
        val tokens = skeletonHost.split('.', '-').toSet()
        return BRANDS.firstOrNull { b -> reg in b.domains || b.key in tokens } ?: typosquat(reg)
    }

    private fun typosquat(reg: String): Brand? {
        val name = reg.substringBefore('.')
        if (name.length < 4) return null
        val normalized = DIGIT_SWAPS.entries.fold(name) { s, (from, to) -> s.replace(from, to) }
        return BRANDS.firstOrNull { b ->
            b.domains.any { d ->
                val real = d.substringBefore('.')
                real != name && (normalized == real || real.length >= 6 && editDistance(name, real) == 1)
            }
        }
    }

    data class Brand(val key: String, val name: String, val domains: List<String>)

    companion object {
        /** One domain per line; `#` starts a comment. A listed domain also covers its sub-domains. */
        fun parseBlocklist(text: String): Set<String> =
            text.lineSequence().map { it.substringBefore('#').trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

        /** example.com, or example.co.uk for two-part country endings. */
        fun registrable(host: String): String {
            val l = host.split('.').filter { it.isNotEmpty() }
            if (l.size <= 2) return l.joinToString(".")
            val take = if (l[l.size - 2] in SECOND_LEVEL && l.last().length == 2) 3 else 2
            return l.takeLast(take).joinToString(".")
        }

        fun editDistance(a: String, b: String): Int {
            var prev = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val cur = IntArray(b.length + 1); cur[0] = i
                for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = cur
            }
            return prev[b.length]
        }

        private fun linkLike(c: String): Boolean {
            if (SCHEME_RE.containsMatchIn(c) || c.startsWith("www.", ignoreCase = true)) return true
            val host = c.takeWhile { it !in "/?#:" }
            if (host.any(Char::isUpperCase)) return false
            val tld = host.substringAfterLast('.')
            return host.length < c.length || tld in COMMON_TLDS || tld in RISKY_TLDS || tld.length == 2 || tld.startsWith("xn--")
        }

        private val SCHEME_RE = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)
        private val IPV4_RE = Regex("""\d{1,3}(\.\d{1,3}){3}""")
        private const val L = """a-z0-9¡-￿"""
        private val URL_RE = Regex(
            """(?<![@\w.\-/])(?:(?:https?|ftp)://[^\s<>"']+|(?:[$L](?:[$L-]*[$L])?\.)+(?:[a-z¡-￿]{2,}|xn--[a-z0-9-]+)(?::\d{2,5})?(?:[/?#][^\s<>"']*)?)""",
            RegexOption.IGNORE_CASE)

        private val SECOND_LEVEL = setOf("co", "com", "org", "net", "gov", "ac", "edu", "gob", "or", "ne", "bank")
        private val COMMON_TLDS = setOf("com", "net", "org", "info", "biz", "app", "dev", "io", "me", "online", "site", "shop",
            "store", "link", "live", "page", "tech", "bank", "gov", "edu")
        val RISKY_TLDS = setOf("zip", "mov", "top", "xyz", "tk", "ml", "ga", "cf", "gq", "click", "country", "kim", "work",
            "rest", "fit", "loan", "cam", "buzz", "icu", "cyou", "sbs", "quest", "monster", "lol", "bond")
        val SHORTENERS = setOf("bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "buff.ly", "cutt.ly", "rebrand.ly",
            "shorturl.at", "rb.gy", "tiny.cc", "s.id", "t.ly", "v.gd", "bl.ink", "lnkd.in", "shorte.st", "adf.ly", "tinyurl.is")
        private val LURE_WORDS = setOf("login", "signin", "verify", "verification", "secure", "security", "account", "update",
            "support", "wallet", "bank", "banking", "pay", "payment", "confirm", "auth", "recover", "recovery", "unlock",
            "billing", "id", "track", "tracking", "delivery", "refund", "prize", "bonus", "gift", "kyc", "reward", "alert", "help")
        private val DIGIT_SWAPS = linkedMapOf("rn" to "m", "vv" to "w", "1" to "l", "0" to "o", "3" to "e", "5" to "s", "4" to "a", "7" to "t")
        /** Cyrillic and Greek letters that look like Latin ones. */
        private val CONFUSABLES = mapOf(
            'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'у' to 'y', 'х' to 'x', 'і' to 'i', 'ј' to 'j',
            'ѕ' to 's', 'ԁ' to 'd', 'һ' to 'h', 'ӏ' to 'l', 'ԛ' to 'q', 'ԝ' to 'w', 'ɡ' to 'g', 'ο' to 'o', 'α' to 'a',
            'ν' to 'v', 'ρ' to 'p', 'τ' to 't', 'κ' to 'k', 'ι' to 'i', 'υ' to 'u', 'ı' to 'i', 'ℓ' to 'l', 'в' to 'b',
            'к' to 'k', 'м' to 'm', 'н' to 'h', 'т' to 't', 'ԍ' to 'g', 'ү' to 'y')

        val BRANDS = listOf(
            Brand("paypal", "PayPal", listOf("paypal.com", "paypal.me")),
            Brand("google", "Google", listOf("google.com", "google.co.in", "youtube.com", "gmail.com")),
            Brand("apple", "Apple", listOf("apple.com", "icloud.com", "apple.co")),
            Brand("microsoft", "Microsoft", listOf("microsoft.com", "live.com", "outlook.com", "office.com", "microsoftonline.com")),
            Brand("amazon", "Amazon", listOf("amazon.com", "amazon.in", "amazon.co.uk", "amazon.de", "amazon.ae", "amzn.to", "a.co")),
            Brand("facebook", "Facebook", listOf("facebook.com", "fb.com", "fb.me", "meta.com")),
            Brand("instagram", "Instagram", listOf("instagram.com")),
            Brand("whatsapp", "WhatsApp", listOf("whatsapp.com", "whatsapp.net", "wa.me")),
            Brand("netflix", "Netflix", listOf("netflix.com")),
            Brand("telegram", "Telegram", listOf("telegram.org", "t.me")),
            Brand("binance", "Binance", listOf("binance.com")),
            Brand("coinbase", "Coinbase", listOf("coinbase.com")),
            Brand("github", "GitHub", listOf("github.com", "github.io")),
            Brand("linkedin", "LinkedIn", listOf("linkedin.com")),
            Brand("dhl", "DHL", listOf("dhl.com", "dhl.de")),
            Brand("fedex", "FedEx", listOf("fedex.com")),
            Brand("usps", "USPS", listOf("usps.com")),
            Brand("sbi", "SBI", listOf("onlinesbi.sbi", "sbi.co.in", "bank.sbi")),
            Brand("hdfc", "HDFC Bank", listOf("hdfcbank.com", "hdfc.com")),
            Brand("icici", "ICICI Bank", listOf("icicibank.com")),
            Brand("paytm", "Paytm", listOf("paytm.com")),
            Brand("phonepe", "PhonePe", listOf("phonepe.com")),
            Brand("flipkart", "Flipkart", listOf("flipkart.com")),
            Brand("indiapost", "India Post", listOf("indiapost.gov.in")),
            Brand("steam", "Steam", listOf("steampowered.com", "steamcommunity.com")),
        )
    }
}
