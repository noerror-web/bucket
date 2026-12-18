package dev.mlai.bucket.core

data class Probe(
    val label: String,
    val command: String,
    val purpose: String
)

data class ProbeResult(
    val label: String,
    val command: String,
    val purpose: String,
    val code: Int,
    val ok: Boolean,
    val output: String
)

data class Diagnostics(
    val profile: DeviceProfile,
    val rootManager: String,
    val uid: Int,
    val probes: List<ProbeResult>
)

object DiagnosticProbes {
    val probes = listOf(
        Probe("Standby bucket read", "am get-standby-bucket --user 0 dev.mlai.bucket.probe", "Lists apps and their buckets; fails if UsageStats access is blocked."),
        Probe("Standby bucket set", "am set-standby-bucket --user 0 dev.mlai.bucket.probe restricted", "The command Bucket uses to restrict an app."),
        Probe("Standby bucket restore", "am set-standby-bucket --user 0 dev.mlai.bucket.probe active", "The command Bucket uses to restore an app."),
        Probe("AppOps read", "cmd appops get --user 0 dev.mlai.bucket.probe RUN_ANY_IN_BACKGROUND", "Reads the background AppOps state."),
        Probe("AppOps set", "cmd appops set --user 0 dev.mlai.bucket.probe RUN_ANY_IN_BACKGROUND allow", "The command Bucket uses to allow background AppOps."),
        Probe("Deviceidle whitelist", "cmd deviceidle whitelist \\+dev.mlai.bucket.probe", "Optional Doze allowlist control; unsupported on some ROMs."),
        Probe("Root manager", "su -v || su -c 'echo su'", "Names the root manager (Magisk, KernelSU, APatch).")
    )
}

class DiagnosticsRunner(
    private val shell: ShellRunner,
    private val userId: Int = 0
) {
    fun run(): Diagnostics {
        val connect = shell.run("id -u; getprop", 60)
        val uid = connect.output.lineSequence().map { it.trim() }.takeWhile { !it.startsWith("[") }
            .firstNotNullOfOrNull { it.toIntOrNull() } ?: -1
        if (connect.code != 0 || uid != 0) {
            throw RootException("Root access denied", "Allow Bucket in your root manager and retry. ${connect.output.take(180)}".trim())
        }
        val profile = RomDetector.detect(connect.output)
        val manager = shell.run(DiagnosticProbes.probes.last().command, 30)
        val results = DiagnosticProbes.probes.dropLast(1).map { probe ->
            val result = shell.run(probe.command, 30)
            ProbeResult(
                label = probe.label,
                command = probe.command.replace("dev.mlai.bucket.probe", "<package>"),
                purpose = probe.purpose,
                code = result.code,
                ok = result.code == 0,
                output = Sanitizer.sanitize(result.output.take(400))
            )
        } + ProbeResult(
            label = DiagnosticProbes.probes.last().label,
            command = DiagnosticProbes.probes.last().command,
            purpose = DiagnosticProbes.probes.last().purpose,
            code = manager.code,
            ok = manager.code == 0,
            output = Sanitizer.sanitize(manager.output.take(160)).ifBlank { "unknown" }
        )
        return Diagnostics(profile, manager.output.trim().ifBlank { "unknown" }, uid, results)
    }
}

object Sanitizer {
    private val propsToRedact = listOf(
        "serialno", "bootloader", "wifi.mac", "bluetooth", "device.id", "oem_lock", "security_patch"
    )

    fun sanitize(text: String): String = text.lineSequence().joinToString("\n") { line ->
        var value = line
        propsToRedact.forEach { key ->
            if (value.lowercase().contains(key)) {
                value = value.replace(Regex("\\[[^]]*]"), "[]")
            }
        }
        value.replace(Regex("(?i)(serial|mac|imei|token|key)[:=]\\S+"), "$1<redacted>")
    }.replace(Regex("[A-Fa-f0-9]{16,}"), "<hex>")
}

object ReportBuilder {
    fun build(diagnostics: Diagnostics, failing: List<String> = emptyList()): String = buildString {
        appendLine("Bucket compatibility report")
        appendLine("===========================")
        appendLine("ROM: ${diagnostics.profile.rom} ${diagnostics.profile.version}")
        appendLine("Android: ${diagnostics.profile.android}")
        appendLine("Model: ${diagnostics.profile.model}")
        appendLine("Root manager: ${diagnostics.rootManager}")
        appendLine("Root uid: ${diagnostics.uid}")
        appendLine()
        appendLine("Command checks")
        appendLine("--------------")
        diagnostics.probes.forEach { probe ->
            appendLine("${probe.label}: ${if (probe.ok) "OK" else "FAILED (exit ${probe.code})"}")
            appendLine("  command: ${probe.command}")
            if (!probe.ok) appendLine("  output: ${probe.output.lineSequence().take(3).joinToString(" | ")}")
        }
        if (failing.isNotEmpty()) {
            appendLine()
            appendLine("Failing commands reported by the user")
            appendLine("------------------------------------")
            failing.forEach { appendLine("- $it") }
        }
        appendLine()
        appendLine("No personal data is included: package names are placeholders and property values that can identify the device are redacted.")
    }
}
