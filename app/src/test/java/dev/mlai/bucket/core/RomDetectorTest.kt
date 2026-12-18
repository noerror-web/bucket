package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RomDetectorTest {
    private fun props(vararg entries: Pair<String, String>) = entries.joinToString("\n") { "[${it.first}]: [${it.second}]" }

    private val base = arrayOf(
        "ro.build.version.release" to "15",
        "ro.product.model" to "Pixel 8",
        "ro.build.display.id" to "AP4A.250105.002"
    )

    @Test fun `detects Evolution X`() {
        val profile = RomDetector.detect(props(*base, "ro.evolution.version" to "10.2", "ro.modversion" to "EvolutionX-15"))
        assertEquals("Evolution X", profile.rom)
        assertEquals("10.2", profile.version)
        assertEquals("15", profile.android)
        assertEquals("Pixel 8", profile.model)
    }

    @Test fun `detects AxionOS`() {
        val profile = RomDetector.detect(props(*base, "ro.axion.version" to "1.5"))
        assertEquals("AxionOS", profile.rom)
        assertEquals("1.5", profile.version)
    }

    @Test fun `detects DerpFest`() {
        val profile = RomDetector.detect(props(*base, "ro.derpfest.version" to "15.1"))
        assertEquals("DerpFest", profile.rom)
        assertEquals("15.1", profile.version)
    }

    @Test fun `falls back to AOSP and keeps display id`() {
        val profile = RomDetector.detect(props(*base, "ro.build.flavor" to "aosp_husky-userdebug"))
        assertEquals("AOSP / custom ROM", profile.rom)
        assertEquals("AP4A.250105.002", profile.version)
    }

    @Test fun `ignores unrelated properties`() {
        val profile = RomDetector.detect(props(*base, "ro.product.manufacturer" to "Evolution"))
        assertEquals("AOSP / custom ROM", profile.rom)
    }
}
