package dev.mlai.bucket.data

import dev.mlai.bucket.core.BatteryController
import dev.mlai.bucket.core.ChangeResult
import dev.mlai.bucket.core.GuardCycleResult
import dev.mlai.bucket.core.GuardEvaluator
import dev.mlai.bucket.core.GuardProfile
import dev.mlai.bucket.core.RuleMode

/**
 * One watchdog cycle: read guarded apps' buckets, spot the ones Android promoted
 * back out of restricted, and force them back (skipping the app currently on screen).
 */
class GuardCoordinator(
    private val controller: BatteryController,
    private val store: RuleStore,
    private val dumpsysOutput: () -> String? = { null }
) {
    data class Cycle(
        val result: GuardCycleResult,
        val guardEnabled: Boolean,
        val profile: GuardProfile
    )

    suspend fun runCycle(): Cycle {
        val saved = store.current()
        val activeProfile = saved.activeProfileId?.let { id -> saved.profiles.firstOrNull { it.id == id } }
        val overrides = activeProfile?.overrides ?: emptySet()
        val guarded = GuardEvaluator.guardedPackages(saved.rules, overrides)

        if (!saved.guardEnabled || saved.paused) {
            return Cycle(emptyResult(guarded.size), saved.guardEnabled, saved.guardProfile)
        }
        if (guarded.isEmpty()) {
            val result = emptyResult(0)
            store.recordGuardRun(System.currentTimeMillis(), result.summary())
            return Cycle(result, saved.guardEnabled, saved.guardProfile)
        }

        val foreground = runCatching { dumpsysOutput() }.getOrNull()
            ?.let { GuardEvaluator.foregroundPackage(it) }
        val onScreen = GuardEvaluator.exemptForeground(guarded, foreground).toSet()
        val targets = guarded - onScreen

        val states = runCatching { controller.inspect(targets.toList()) }.getOrDefault(emptyMap())
        val drifted = GuardEvaluator.drifted(states, targets)
        val reRestricted = mutableListOf<String>()
        val verified = mutableListOf<String>()
        val failed = mutableListOf<String>()

        // Force drifted apps back in one batch, then read the results the shell echoed.
        if (drifted.isNotEmpty()) {
            val outcomes: Map<String, ChangeResult> = runCatching {
                controller.change(drifted, restrict = true).associateBy { it.packageName }
            }.getOrDefault(emptyMap())
            for (pkg in drifted) {
                val outcome = outcomes[pkg]
                when {
                    outcome == null -> failed += pkg
                    outcome.verified -> { reRestricted += pkg; verified += pkg }
                    else -> { reRestricted += pkg; failed += pkg }
                }
            }
            if (reRestricted.isNotEmpty()) {
                store.recordGuardRun(System.currentTimeMillis(), summary(reRestricted.size, verified, failed))
            }
        }

        return Cycle(
            GuardCycleResult(guarded.size, reRestricted, verified, onScreen.sorted(), failed),
            saved.guardEnabled,
            saved.guardProfile
        )
    }

    private fun summary(restricted: Int, verified: List<String>, failed: List<String>): String = when {
        failed.isEmpty() -> "Guard: re-restricted $restricted app${if (restricted == 1) "" else "s"}, verified."
        verified.isEmpty() -> "Guard: $restricted app${if (restricted == 1) "" else "s"} re-restriction not verified."
        else -> "Guard: re-restricted $restricted, ${failed.size} not verified."
    }

    private fun emptyResult(count: Int) = GuardCycleResult(count, emptyList(), emptyList(), emptyList(), emptyList())
}
