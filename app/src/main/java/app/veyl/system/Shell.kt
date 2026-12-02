package app.veyl.system

import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Runs a command as this app's own user. Returns stdout, or null on failure/timeout. */
object Shell {
    fun run(vararg cmd: String, timeoutMs: Long = 15_000): String? = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        var out = ""
        val reader = thread(isDaemon = true) { out = p.inputStream.bufferedReader().readText() }
        if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) { p.destroyForcibly(); return null }
        reader.join(2_000)
        if (p.exitValue() != 0) null else out
    }.getOrNull()
}
