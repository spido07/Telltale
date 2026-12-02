package app.veyl.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Parses `dumpsys appops` output into the access records Android has kept.
 * Never returns a silent empty result: no package sections, no access records at all,
 * or any "Access:" line it cannot read all give [ParseResult.Failed].
 */
object AppOpsParser {
    private val packageLine = Regex("""^\s*Package ([\w.]+):\s*$""")
    private val opLine = Regex("""^\s{4,}([A-Z][A-Z0-9_]+) \(""")
    private val accessLine = Regex("""^\s*Access: \[([a-z]+)-[a-z]*\]\s*(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})""")
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    fun parse(text: String, zone: ZoneId = ZoneId.systemDefault()): ParseResult<List<AccessRecord>> {
        if (text.isBlank()) return ParseResult.Failed("empty output")
        val out = ArrayList<AccessRecord>()
        var pkg: String? = null
        var op: String? = null
        var sawPackage = false
        for (line in text.lineSequence()) {
            val p = packageLine.find(line)
            if (p != null) { pkg = p.groupValues[1]; op = null; sawPackage = true; continue }
            val o = opLine.find(line)
            if (o != null) { if (pkg != null) op = o.groupValues[1]; continue }
            if (!line.trimStart().startsWith("Access:")) continue
            val m = accessLine.find(line) ?: return ParseResult.Failed("unrecognised access line")
            val time = runCatching { LocalDateTime.parse(m.groupValues[2], fmt).atZone(zone).toInstant().toEpochMilli() }
                .getOrNull() ?: return ParseResult.Failed("unrecognised access time")
            val curPkg = pkg; val curOp = op
            if (curPkg != null && curOp != null) out += AccessRecord(curPkg, curOp, stateOf(m.groupValues[1]), time, line.contains("proxy[uid="))
        }
        return when {
            !sawPackage -> ParseResult.Failed("no package sections found")
            out.isEmpty() -> ParseResult.Failed("no access records found")
            else -> ParseResult.Ok(out)
        }
    }

    private fun stateOf(s: String): AccessState = when {
        s.startsWith("top") -> AccessState.OPEN
        s.startsWith("fg") -> AccessState.FOREGROUND_SERVICE
        s.startsWith("bg") || s.startsWith("cch") -> AccessState.BACKGROUND
        else -> AccessState.UNKNOWN
    }
}
