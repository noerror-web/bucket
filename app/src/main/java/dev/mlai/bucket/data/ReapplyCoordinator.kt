package dev.mlai.bucket.data

import android.content.Context
import dev.mlai.bucket.core.BatteryController
import dev.mlai.bucket.core.PendingReason
import dev.mlai.bucket.core.PendingRule
import dev.mlai.bucket.core.RootShell
import dev.mlai.bucket.core.RuleEvaluator
import dev.mlai.bucket.core.RuleMode
import dev.mlai.bucket.core.SavedRules

class ReapplyCoordinator(context: Context) {
    private val store = RuleStore(context.applicationContext)
    private val controller = BatteryController(RootShell(), userId = 0)
    private val repository = InstalledAppsRepository(context.applicationContext)

    data class Summary(val attempted: Int, val verified: Int, val failed: Int, val message: String)

    suspend fun applyPending(items: List<PendingRule>): Summary {
        if (items.isEmpty()) return Summary(0, 0, 0, "Nothing pending")
        val verified = mutableSetOf<String>()
        val failed = mutableListOf<String>()
        items.groupBy { it.action }.forEach { (mode, group) ->
            runCatching {
                controller.change(group.map { it.packageName }, restrict = mode == RuleMode.RESTRICT).forEach { result ->
                    if (result.verified) verified += result.packageName else failed += result.packageName
                }
            }.onFailure {
                group.forEach { item -> failed += item.packageName }
            }
        }
        if (verified.isNotEmpty()) store.removePending(verified)
        val message = when {
            failed.isEmpty() -> "Reapplied ${verified.size} app${plural(verified.size)} and verified."
            verified.isEmpty() -> "Reapply failed for ${failed.size} app${plural(failed.size)}."
            else -> "Reapplied ${verified.size}, ${failed.size} not verified."
        }
        store.recordReapply(System.currentTimeMillis(), message)
        return Summary(items.size, verified.size, failed.size, message)
    }

    suspend fun reapplyAll(): Summary {
        val rules = store.current()
        if (rules.paused) return Summary(0, 0, 0, "Paused")
        val drift = if (rules.rules.isEmpty()) emptyList() else {
            val states = controller.inspect(rules.rules.keys.toList())
            rules.rules.mapNotNull { (pkg, mode) ->
                val state = states[pkg] ?: return@mapNotNull null
                if (RuleEvaluator.matches(mode, state)) null else PendingRule(pkg, mode, PendingReason.RULE_DRIFT)
            }
        }
        val installedPending = rules.persistedPending.filter { repository.snapshotFor(it.packageName, 0L) != null }
        val targets = (drift + installedPending).associateBy { it.packageName }.values.toList()
        if (targets.isEmpty()) return Summary(0, 0, 0, "All saved rules match.")
        return applyPending(targets)
    }

    suspend fun handlePackageChange(packageName: String, versionCode: Long): SavedRules {
        val snapshot = repository.snapshotFor(packageName, versionCode)
        store.recordPackageChange(packageName, versionCode, snapshot)
        return store.current()
    }

    private fun plural(count: Int) = if (count == 1) "" else "s"
}
