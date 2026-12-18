package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheCommandsTest {
    @Test fun `size script includes each valid package and skips invalid ones`() {
        val script = CacheCommands.sizeScript(listOf("com.a", "com.b", "bad/pkg", ""))
        assertTrue(script.contains("for p in com.a com.b;"))
        assertFalse(script.contains("bad/pkg"))
        assertTrue(script.contains("/data/user/0/\$p/cache"))
        assertTrue(script.contains("/storage/emulated/0/Android/data/\$p/cache"))
        assertTrue(script.contains("echo \"CACHE \$p \$s\""))
        assertEquals("true", CacheCommands.sizeScript(emptyList()))
        assertEquals("true", CacheCommands.sizeScript(listOf("bad pkg")))
    }

    @Test fun `size script honors user id`() {
        val script = CacheCommands.sizeScript(listOf("com.a"), userId = 10)
        assertTrue(script.contains("/data/user/10/\$p/cache"))
        assertTrue(script.contains("/data/user_de/10/\$p/cache"))
    }

    @Test fun `clear script tries pm cache-only then falls back to rm`() {
        val script = CacheCommands.clearScript(listOf("com.a"))
        assertTrue(script.contains("pm clear --cache-only --user 0 \"\$p\""))
        assertTrue(script.contains("grep -q Success"))
        assertTrue(script.contains("rm -rf \"/data/user/0/\$p/cache/\"*"))
        assertTrue(script.contains("/data/user/0/\$p/code_cache/"))
        assertTrue(script.contains("CLEARED \$p"))
        assertEquals("true", CacheCommands.clearScript(emptyList()))
    }

    @Test fun `parse sizes converts kilobytes to bytes and ignores noise`() {
        val output = """
            some warning line
            CACHE com.a 1024
            CACHE com.b 0
            CACHE com.c notanumber
            CACHE com.d 2048 extra
            CLEARED com.a rm
            CACHE com.e 512
        """.trimIndent()
        assertEquals(mapOf("com.a" to 1024L * 1024L, "com.b" to 0L, "com.e" to 512L * 1024L), CacheCommands.parseSizes(output))
    }

    @Test fun `parse cleared reads packages from both methods`() {
        val output = "CLEARED com.a pm\nCLEARED com.b rm\nnoise\nCLEARED\nCLEARED com.c\n"
        assertEquals(setOf("com.a", "com.b"), CacheCommands.parseCleared(output))
    }

    @Test fun `format bytes picks readable units`() {
        assertEquals("0 B", CacheCommands.formatBytes(0))
        assertEquals("512 B", CacheCommands.formatBytes(512))
        assertEquals("1 KB", CacheCommands.formatBytes(1024))
        assertEquals("1.5 MB", CacheCommands.formatBytes(1536L * 1024L))
        assertEquals("2.50 GB", CacheCommands.formatBytes(2560L * 1024L * 1024L))
    }
}
