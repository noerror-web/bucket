package dev.mlai.bucket.core

data class AppProfile(
    val id: String,
    val name: String,
    val restrict: Set<String> = emptySet(),
    val restore: Set<String> = emptySet(),
    val overrides: Set<String> = emptySet()
)

object ProfileEvaluator {
    fun restrictedSet(profile: AppProfile?, base: Map<String, RuleMode>): Set<String> {
        if (profile == null) return base.filterValues { it == RuleMode.RESTRICT }.keys
        return base.filterValues { it == RuleMode.RESTRICT }.keys + profile.restrict - profile.restore - profile.overrides
    }

    fun restoreSet(profile: AppProfile?, base: Map<String, RuleMode>): Set<String> {
        if (profile == null) return base.filterValues { it == RuleMode.RESTORE }.keys
        return base.filterValues { it == RuleMode.RESTORE }.keys + profile.restore - profile.restrict - profile.overrides
    }

    fun targets(
        profile: AppProfile?,
        base: Map<String, RuleMode>,
        snapshots: List<AppSnapshot>
    ): List<PendingRule> {
        val restrict = restrictedSet(profile, base)
        val restore = restoreSet(profile, base)
        val byPackage = snapshots.associateBy { it.packageName }
        return (restrict + restore).mapNotNull { pkg ->
            val app = byPackage[pkg] ?: return@mapNotNull null
            val mode = if (pkg in restrict) RuleMode.RESTRICT else RuleMode.RESTORE
            if (RuleEvaluator.matches(mode, app.state)) null else PendingRule(pkg, mode, PendingReason.RULE_DRIFT)
        }.sortedBy { it.packageName }
    }

    fun eligibleForBulk(snapshots: List<AppSnapshot>, overrides: Set<String>): List<AppSnapshot> =
        snapshots.filter { !it.system && it.protectedReason == null || it.packageName in overrides }

    fun priorStateOf(state: BatteryState): RuleMode = if (state.restricted) RuleMode.RESTRICT else RuleMode.RESTORE
}
