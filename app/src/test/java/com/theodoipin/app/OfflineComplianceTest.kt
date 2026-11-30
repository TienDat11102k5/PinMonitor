package com.theodoipin.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OfflineComplianceTest {

    @Test
    fun sourceManifest_hasNoInternetOrQueryAllPackages_and_keepsLauncherQueries() {
        val manifest = resolveFile("src/main/AndroidManifest.xml").readText()
        assertFalse(
            "Manifest must NEVER declare android.permission.INTERNET",
            manifest.contains("android.permission.INTERNET")
        )
        assertFalse(
            "Manifest must NEVER declare QUERY_ALL_PACKAGES permission",
            manifest.contains("""android:name="android.permission.QUERY_ALL_PACKAGES"""")
        )
        assertTrue(
            "Manifest must keep launcher intent query",
            manifest.contains("android.intent.action.MAIN") &&
                manifest.contains("android.intent.category.LAUNCHER")
        )
    }

    private fun resolveFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val fromRoot = File("app/$relativePath")
        require(fromRoot.exists()) { "Could not locate $relativePath" }
        return fromRoot
    }
}
