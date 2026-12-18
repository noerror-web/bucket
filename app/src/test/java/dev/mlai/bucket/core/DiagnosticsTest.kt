package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {
    @Test fun sanitizeRedactsIdentifyingPropsAndHex() {
        val text = "[ro.serialno]: [ABC123XYZ]\n[ro.build.version.release]: [15]\nsession token=abcdef0123456789\nmiui.mac=AA:BB:CC:DD:EE:FF"
        val clean = Sanitizer.sanitize(text)
        assertFalse(clean.contains("ABC123XYZ"))
        assertTrue(clean.contains("[ro.build.version.release]: [15]"))
        assertFalse(clean.contains("abcdef0123456789"))
        assertFalse(clean.contains("AA:BB:CC:DD:EE:FF"))
    }

    @Test fun reportNamesRomRootAndFailingCommand() {
        val shell = FakeShell()
        val diagnostics = Diagnostics(
            DeviceProfile("Evolution X", "9.2", "15", "Pixel 7"),
            rootManager = "Magisk",
            uid = 0,
            probes = listOf(
                ProbeResult("Standby bucket read", "am get-standby-bucket --user 0 <package>", "read", 0, true, ""),
                ProbeResult("AppOps set", "cmd appops set --user 0 <package> RUN_ANY_IN_BACKGROUND allow", "set", 1, false, "Error: Unknown option")
            )
        )
        val report = ReportBuilder.build(diagnostics, failing = listOf("AppOps set"))
        assertTrue(report.contains("Evolution X 9.2"))
        assertTrue(report.contains("Magisk"))
        assertTrue(report.contains("cmd appops set --user 0 <package> RUN_ANY_IN_BACKGROUND allow"))
        assertTrue(report.contains("FAILED (exit 1)"))
        assertTrue(report.contains("AppOps set"))
        assertFalse(report.contains("dev.mlai.bucket.probe"))
    }

    @Test fun runnerRunsAllProbesAndSanitizesOutput() {
        val shell = FakeShell()
        val diagnostics = DiagnosticsRunner(shell).run()
        assertEquals(7, diagnostics.probes.size)
        assertTrue(diagnostics.probes.none { it.command.contains("dev.mlai.bucket.probe") })
        assertTrue(diagnostics.probes.last().label == "Root manager")
    }

    @Test fun runnerRejectsNonRoot() {
        val error = runCatching { DiagnosticsRunner(FakeShell(uid = 2000)).run() }.exceptionOrNull()
        assertTrue(error is RootException)
        assertEquals("Root access denied", (error as RootException).title)
    }
}

private class FakeShell(private val uid: Int = 0) : ShellRunner {
    override fun run(script: String, timeoutSeconds: Long): ShellResult {
        if (script.startsWith("id -u")) return ShellResult(0, "$uid\n[ro.build.version.release]: [15]")
        if (script.contains("su -v")) return ShellResult(0, "Magisk")
        if (script.contains("dev.mlai.bucket.probe")) return ShellResult(0, "[ro.serialno]: [XYZ]")
        return ShellResult(0, "")
    }
}
