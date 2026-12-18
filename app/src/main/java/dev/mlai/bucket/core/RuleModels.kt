package dev.mlai.bucket.core

enum class RuleMode(val label: String, val actionLabel: String) {
    RESTRICT("Keep restricted", "Restrict"),
    RESTORE("Keep active", "Restore")
}

enum class PendingReason(val label: String) {
    RULE_DRIFT("No longer matches saved rule"),
    NEW_APP("Newly installed"),
    UPDATED_APP("Updated since last check")
}

data class PendingRule(
    val packageName: String,
    val action: RuleMode,
    val reason: PendingReason
)

data class SavedRules(
    val rules: Map<String, RuleMode> = emptyMap(),
    val restrictNewApps: Boolean = false,
    val autoReapply: Boolean = false,
    val paused: Boolean = false,
    val knownVersions: Map<String, Long> = emptyMap(),
    val persistedPending: List<PendingRule> = emptyList(),
    val lastReapplyAt: Long? = null,
    val lastReapplySummary: String? = null,
    val profiles: List<AppProfile> = emptyList(),
    val activeProfileId: String? = null,
    val guardEnabled: Boolean = false,
    val guardProfile: GuardProfile = GuardProfile.OPTIMIZED,
    val guardLastAt: Long? = null,
    val guardLastSummary: String? = null
)

data class AppSnapshot(
    val packageName: String,
    val versionCode: Long,
    val state: BatteryState,
    val system: Boolean,
    val protectedReason: String?
)

object RuleCodec {
    fun encodeRule(rule: Pair<String, RuleMode>): String = "${rule.first}|${rule.second.name}"

    fun decodeRule(value: String): Pair<String, RuleMode>? {
        val parts = value.split('|')
        if (parts.size != 2) return null
        val pkg = parts[0].takeIf { runCatching { PackageNames.requireValid(it) }.isSuccess } ?: return null
        val mode = RuleMode.entries.firstOrNull { it.name == parts[1] } ?: return null
        return pkg to mode
    }

    private const val FIELD = ";"

    fun encodeProfile(profile: AppProfile): String =
        listOf(
            profile.id,
            profile.name.replace(FIELD, "_").replace("\n", " ").trim().ifEmpty { "Profile" },
            profile.restrict.joinToString(","),
            profile.restore.joinToString(","),
            profile.overrides.joinToString(",")
        ).joinToString(FIELD)

    fun decodeProfile(value: String): AppProfile? {
        val parts = value.split(FIELD)
        if (parts.size != 5) return null
        val id = parts[0].takeIf { it.isNotBlank() } ?: return null
        return AppProfile(
            id = id,
            name = parts[1].ifBlank { "Profile" },
            restrict = decodePackages(parts[2]),
            restore = decodePackages(parts[3]),
            overrides = decodePackages(parts[4])
        )
    }

    private fun decodePackages(value: String): Set<String> = value.split(',')
        .mapNotNull { pkg -> pkg.takeIf { runCatching { PackageNames.requireValid(it) }.isSuccess } }
        .toSet()

    fun encodePending(pending: PendingRule): String = "${pending.packageName}|${pending.action.name}|${pending.reason.name}"

    fun decodePending(value: String): PendingRule? {
        val parts = value.split('|')
        if (parts.size != 3) return null
        val pkg = parts[0].takeIf { runCatching { PackageNames.requireValid(it) }.isSuccess } ?: return null
        val action = RuleMode.entries.firstOrNull { it.name == parts[1] } ?: return null
        val reason = PendingReason.entries.firstOrNull { it.name == parts[2] && it != PendingReason.RULE_DRIFT } ?: return null
        return PendingRule(pkg, action, reason)
    }

    fun encodeVersion(packageName: String, versionCode: Long): String = "$packageName=$versionCode"

    fun decodeVersion(value: String): Pair<String, Long>? {
        val index = value.lastIndexOf('=')
        if (index <= 0) return null
        val pkg = value.substring(0, index).takeIf { runCatching { PackageNames.requireValid(it) }.isSuccess } ?: return null
        val version = value.substring(index + 1).toLongOrNull() ?: return null
        return pkg to version
    }
}

object RuleEvaluator {
    fun matches(mode: RuleMode, state: BatteryState): Boolean = when (mode) {
        RuleMode.RESTRICT -> state.restricted
        RuleMode.RESTORE -> state.restored
    }

    fun drift(rules: Map<String, RuleMode>, snapshots: List<AppSnapshot>): List<PendingRule> {
        val byPackage = snapshots.associateBy { it.packageName }
        return rules.mapNotNull { (pkg, mode) ->
            val app = byPackage[pkg] ?: return@mapNotNull null
            if (matches(mode, app.state)) null else PendingRule(pkg, mode, PendingReason.RULE_DRIFT)
        }.sortedBy { it.packageName }
    }

    fun detectChanges(
        knownVersions: Map<String, Long>,
        snapshots: List<AppSnapshot>,
        rules: Map<String, RuleMode>,
        restrictNewApps: Boolean
    ): List<PendingRule> {
        if (knownVersions.isEmpty()) return emptyList()
        return snapshots.mapNotNull { app ->
            val known = knownVersions[app.packageName]
            val reason = when {
                known == null -> PendingReason.NEW_APP
                known != app.versionCode -> PendingReason.UPDATED_APP
                else -> return@mapNotNull null
            }
            val saved = rules[app.packageName]
            val action = when {
                saved != null -> saved
                restrictNewApps && !app.system && app.protectedReason == null -> RuleMode.RESTRICT
                else -> return@mapNotNull null
            }
            PendingRule(app.packageName, action, reason)
        }.sortedBy { it.packageName }
    }

    fun pending(
        snapshots: List<AppSnapshot>,
        persisted: List<PendingRule>,
        rules: Map<String, RuleMode>
    ): List<PendingRule> {
        val byPackage = snapshots.associateBy { it.packageName }
        val merged = linkedMapOf<String, PendingRule>()
        drift(rules, snapshots).forEach { merged[it.packageName] = it }
        persisted.forEach { item ->
            if (item.packageName in merged) return@forEach
            val app = byPackage[item.packageName] ?: return@forEach
            if (!matches(item.action, app.state)) merged[item.packageName] = item
        }
        return merged.values.sortedBy { it.packageName }
    }
}
