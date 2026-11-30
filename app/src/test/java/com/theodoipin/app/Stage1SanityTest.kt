package com.theodoipin.app

import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.AppThemeMode
import com.theodoipin.app.domain.model.TrackingMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class Stage1SanityTest {

    @Test
    fun appLanguage_fromTag_mapsSupportedAndDefaultsToVietnamese() {
        assertEquals(AppLanguage.VIETNAMESE, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.VIETNAMESE, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.VIETNAMESE, AppLanguage.fromTag("vi"))
        assertEquals(AppLanguage.VIETNAMESE, AppLanguage.fromTag("vi-VN"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("EN-US"))
        assertEquals(AppLanguage.VIETNAMESE, AppLanguage.fromTag("fr"))
    }

    @Test
    fun trackingModes_and_themeModes_containExpectedEntries() {
        assertEquals(listOf(TrackingMode.ACCURATE, TrackingMode.ULTRA_SAVER), TrackingMode.entries)
        assertEquals(listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT, AppThemeMode.DARK), AppThemeMode.entries)
    }

    @Test
    fun stringResources_viAndEn_haveExactSameKeys() {
        val viFile = resolveResFile("src/main/res/values/strings.xml")
        val enFile = resolveResFile("src/main/res/values-en/strings.xml")
        val viKeys = parseStringKeys(viFile)
        val enKeys = parseStringKeys(enFile)

        assertEquals("Vietnamese and English string keys must match 1:1", viKeys, enKeys)
    }

    private fun resolveResFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val fromRoot = File("app/$relativePath")
        require(fromRoot.exists()) { "Could not locate $relativePath" }
        return fromRoot
    }

    private fun parseStringKeys(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val keys = linkedSetOf<String>()
        for (i in 0 until nodes.length) {
            val name = nodes.item(i).attributes.getNamedItem("name").nodeValue
            keys.add(name)
        }
        return keys
    }
}
