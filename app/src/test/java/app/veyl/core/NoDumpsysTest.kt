package app.veyl.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Barrier, not advice: `dumpsys` writes its output while holding a global system lock.
 * If the app side of the pipe stalls (frozen or killed app), system_server hangs and the
 * watchdog restarts the phone's framework (seen on 2026-12-02). App code must never start
 * `dumpsys`, a shell, or any child process.
 */
class NoDumpsysTest {
    private val banned = listOf("\"dumpsys", "ProcessBuilder", "Runtime.getRuntime()", ".exec(")

    @Test fun appCodeStartsNoShellOrDumpsys() {
        val root = File("src/main").takeIf { it.isDirectory } ?: File("app/src/main")
        assertTrue("source root not found from ${File(".").absolutePath}", root.isDirectory)
        val hits = root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> banned.firstOrNull { l.contains(it) }?.let { "${f.name}:${i + 1}: $it" } } }
            .toList()
        assertTrue("Forbidden process/dumpsys use:\n" + hits.joinToString("\n"), hits.isEmpty())
    }
}
