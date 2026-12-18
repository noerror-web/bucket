package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryControllerTest {
    @Test fun `inspect script contains checks for every package and current user`() {
        val script = BatteryCommands.inspect(listOf("com.a", "com.b"), userId = 0)
        assertTrue(script.contains("am get-standby-bucket --user 0 com.a"))
        assertTrue(script.contains("cmd appops get --user 0 com.b RUN_IN_BACKGROUND"))
        assertEquals(2, Regex("__BUCKET_APP__:").findAll(script).count())
    }

    @Test fun `restrict changes bucket and both background ops then reads back`() {
        val script = BatteryCommands.change(listOf("com.a", "com.b"), restrict = true, userId = 0)
        assertTrue(script.contains("am set-standby-bucket --user 0 com.a restricted com.b restricted"))
        assertEquals(2, Regex("RUN_ANY_IN_BACKGROUND ignore").findAll(script).count())
        assertEquals(2, Regex("RUN_IN_BACKGROUND ignore").findAll(script).count())
        assertTrue(script.contains("__BUCKET_APP__:com.a"))
    }

    @Test fun `restore sets active and allows background ops`() {
        val script = BatteryCommands.change(listOf("com.a"), restrict = false, userId = 5)
        assertTrue(script.contains("am set-standby-bucket --user 5 com.a active"))
        assertTrue(script.contains("cmd appops set --user 5 com.a RUN_ANY_IN_BACKGROUND allow"))
        assertTrue(script.contains("cmd appops set --user 5 com.a RUN_IN_BACKGROUND allow"))
    }

    @Test fun `invalid package never reaches shell`() {
        assertTrue(runCatching { BatteryCommands.change(listOf("com.a; reboot"), true, 0) }.isFailure)
    }

    @Test fun `connect accepts root banner before uid and rejects non-root`() {
        val root = BatteryController({ _, _ -> ShellResult(0, "SU granted\n0\n[ro.build.version.release]: [15]") }, 0)
        assertEquals("15", root.connect().android)

        val denied = BatteryController({ _, _ -> ShellResult(0, "2000\n[ro.build.version.release]: [15]") }, 0)
        assertTrue(runCatching { denied.connect() }.exceptionOrNull() is RootException)
    }

    @Test fun `change verifies state and reports partial result`() {
        val scriptOutput = """
            __BUCKET_APP__:com.a
            __BUCKET_VALUE__
            45
            __BUCKET_ANY__
            RUN_ANY_IN_BACKGROUND: ignore
            __BUCKET_LEGACY__
            RUN_IN_BACKGROUND: ignore
            __BUCKET_APP__:com.b
            __BUCKET_VALUE__
            45
            __BUCKET_ANY__
            RUN_ANY_IN_BACKGROUND: allow
            __BUCKET_LEGACY__
            RUN_IN_BACKGROUND: allow
        """.trimIndent()
        val controller = BatteryController({ _, _ -> ShellResult(0, scriptOutput) }, 0)
        val results = controller.change(listOf("com.a", "com.b"), restrict = true)
        assertTrue(results[0].verified)
        assertEquals("Verified by Android read-back.", results[0].detail)
        assertFalse(results[1].verified)
        assertTrue(results[1].detail.contains("Not fully verified"))
        assertEquals(45, results[1].state.bucket)
    }
}
