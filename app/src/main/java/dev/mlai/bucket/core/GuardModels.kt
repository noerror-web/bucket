package dev.mlai.bucket.core

/**
 * Guard = continuous watchdog. While enabled, a foreground service re-checks every
 * guarded app's standby bucket and re-restricts any app that Android promoted back
 * out of the restricted bucket (background alarms, jobs, pushes, sync).
 *
 * The poll interval is the profile knob: faster polls catch background launches
 * sooner but spend slightly more battery on the checks themselves.
 */
enum class GuardProfile(val label: String, val pollIntervalSeconds: Int, val detail: String) {
    OPTIMIZED(
        "Optimized", 90,
        "Re-restricts about a minute after an app escapes its bucket. Best balance for daily use."
    ),
    AGGRESSIVE(
        "Aggressive", 30,
        "Catches background launches within ~30 seconds. Highest guard overhead."
    ),
    BALANCED(
        "Balanced", 300,
        "Checks every few minutes. Least overhead, slowest catch."
    );

    companion object {
        fun fromName(name: String?): GuardProfile = entries.firstOrNull { it.name == name } ?: OPTIMIZED
    }
}

data class GuardCycleResult(
    val guardedCount: Int,
    val reRestricted: List<String>,
    val verified: List<String>,
    val skippedForeground: List<String>,
    val failed: List<String>
) {
    val quiet: Boolean get() = reRestricted.isEmpty()
    fun summary(): String = when {
        reRestricted.isEmpty() -> "Guard: ${guardedCount} app${plural(guardedCount)} held restricted."
        failed.isEmpty() -> "Guard: re-restricted ${reRestricted.size} app${plural(reRestricted.size)}, verified."
        verified.isEmpty() -> "Guard: ${reRestricted.size} app${plural(reRestricted.size)} re-restriction not verified."
        else -> "Guard: re-restricted ${reRestricted.size}, ${failed.size} not verified."
    }

    private fun plural(count: Int) = if (count == 1) "" else "s"
}

object GuardEvaluator {
    /** Apps the Guard must hold restricted: RESTRICT rules minus the active profile's protected overrides. */
    fun guardedPackages(rules: Map<String, RuleMode>, overrides: Set<String>): List<String> =
        rules.filterValues { it == RuleMode.RESTRICT }.keys.subtract(overrides).sorted()

    /** Guarded apps Android promoted out of the fully restricted state since the last cycle. */
    fun drifted(states: Map<String, BatteryState>, guarded: Collection<String>): List<String> =
        guarded.filter { pkg -> states[pkg]?.restricted != true }.sorted()

    /**
     * Package of the current foreground activity, parsed from `dumpsys activity activities`
     * via root. Falls back through topResumedActivity (Android 10+) to ResumedActivity.
     */
    fun foregroundPackage(dumpsysOutput: String): String? {
        val record = Regex("""\{[^}]*\bu0\s([A-Za-z][A-Za-z0-9_.]*)/""")
        val resumed = dumpsysOutput.lineSequence()
            .filter { it.contains("ResumedActivity") }
            .toList()
        val chosen = resumed.firstOrNull { it.contains("topResumedActivity") } ?: resumed.firstOrNull() ?: return null
        return record.find(chosen)?.groupValues?.get(1)
    }

    /** Guarded apps currently on screen must not be re-restricted mid-use. */
    fun exemptForeground(guarded: Collection<String>, foregroundPackage: String?): List<String> {
        if (foregroundPackage == null) return emptyList()
        return guarded.filter { it == foregroundPackage }.sorted()
    }
}
