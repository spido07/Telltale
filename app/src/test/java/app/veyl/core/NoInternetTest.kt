package app.veyl.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Veyl's promise: nothing can leave the phone. The manifest must never ask for network access. */
class NoInternetTest {
    @Test fun manifestHasNoNetworkPermission() {
        val m = File("src/main/AndroidManifest.xml").takeIf { it.isFile } ?: File("app/src/main/AndroidManifest.xml")
        assertTrue("manifest not found from ${File(".").absolutePath}", m.isFile)
        val text = m.readText()
        assertFalse("INTERNET permission found", text.contains("android.permission.INTERNET"))
        assertFalse("ACCESS_NETWORK_STATE found", text.contains("android.permission.ACCESS_NETWORK_STATE"))
    }
}

class AppNameTest {
    @org.junit.Test fun launcherNameIsTelltale() {
        val m = java.io.File("src/main/AndroidManifest.xml").takeIf { it.isFile } ?: java.io.File("app/src/main/AndroidManifest.xml")
        org.junit.Assert.assertTrue(m.readText().contains("android:label=\"Telltale\""))
    }
}
