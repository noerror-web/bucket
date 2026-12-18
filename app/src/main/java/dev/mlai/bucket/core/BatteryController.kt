package dev.mlai.bucket.core

object BatteryCommands {
    fun inspect(packages: List<String>, userId: Int): String = buildString {
        require(userId >= 0)
        packages.forEach { name ->
            val pkg = PackageNames.requireValid(name)
            appendLine("printf '__BUCKET_APP__:$pkg\\n__BUCKET_VALUE__\\n'")
            appendLine("am get-standby-bucket --user $userId $pkg")
            appendLine("printf '__BUCKET_ANY__\\n'")
            appendLine("cmd appops get --user $userId $pkg RUN_ANY_IN_BACKGROUND")
            appendLine("printf '__BUCKET_LEGACY__\\n'")
            appendLine("cmd appops get --user $userId $pkg RUN_IN_BACKGROUND")
        }
    }

    fun change(packages: List<String>, restrict: Boolean, userId: Int): String = buildString {
        require(userId >= 0)
        require(packages.isNotEmpty())
        val valid = packages.map(PackageNames::requireValid)
        val bucket = if (restrict) "restricted" else "active"
        val mode = if (restrict) "ignore" else "allow"
        appendLine("am set-standby-bucket --user $userId ${valid.joinToString(" ") { "$it $bucket" }}")
        valid.forEach { pkg ->
            appendLine("cmd appops set --user $userId $pkg RUN_ANY_IN_BACKGROUND $mode")
            appendLine("cmd appops set --user $userId $pkg RUN_IN_BACKGROUND $mode")
        }
        append(inspect(valid, userId))
    }
}

data class ChangeResult(val packageName: String, val state: BatteryState, val verified: Boolean, val detail: String)

class BatteryController(private val shell: ShellRunner, private val userId: Int) {
    fun connect(): DeviceProfile {
        val result = shell.run("id -u; getprop", 60)
        val uid = result.output.lineSequence().map { it.trim() }.takeWhile { !it.startsWith("[") }
            .firstNotNullOfOrNull { it.toIntOrNull() }
        if (result.code != 0 || uid != 0) {
            throw RootException("Root access denied", "Allow Bucket in your root manager and retry. ${result.output.take(180)}".trim())
        }
        return RomDetector.detect(result.output)
    }

    fun buckets(): Map<String, Int> {
        val result = shell.run("am get-standby-bucket --user $userId", 30)
        if (result.code != 0) throw RootException("Android state unavailable", "Standby bucket access failed: ${result.output.take(250)}")
        return StateParser.buckets(result.output)
    }

    fun inspect(packages: List<String>): Map<String, BatteryState> {
        val states = mutableMapOf<String, BatteryState>()
        packages.chunked(12).forEach { group ->
            val result = shell.run(BatteryCommands.inspect(group, userId), 60)
            states.putAll(StateParser.states(result.output))
        }
        return states
    }

    fun change(packages: List<String>, restrict: Boolean): List<ChangeResult> {
        val result = shell.run(BatteryCommands.change(packages, restrict, userId), 90)
        val states = StateParser.states(result.output)
        return packages.map { pkg ->
            val state = states[pkg] ?: BatteryState()
            val verified = if (restrict) state.restricted else state.restored
            val legacyExpected = if (restrict) "ignore" else "allow"
            val detail = when {
                !verified -> "Not fully verified: bucket=${state.bucket ?: "unknown"}, background=${state.background ?: "unknown"}. The ROM may exempt this app."
                state.legacyBackground != legacyExpected -> "Verified. Legacy RUN_IN_BACKGROUND unavailable or unchanged."
                else -> "Verified by Android read-back."
            }
            ChangeResult(pkg, state, verified, detail)
        }
    }
}
