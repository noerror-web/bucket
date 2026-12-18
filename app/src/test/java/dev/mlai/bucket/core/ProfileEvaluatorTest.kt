package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileEvaluatorTest {
    private val base = mapOf("com.a" to RuleMode.RESTRICT, "com.b" to RuleMode.RESTORE)
    private val restricted = BatteryState(BucketValues.RESTRICTED, "ignore", "ignore")
    private val active = BatteryState(BucketValues.ACTIVE, "allow", "allow")

    private fun app(pkg: String, state: BatteryState = active, system: Boolean = false, protectedReason: String? = null) =
        AppSnapshot(pkg, 1L, state, system, protectedReason)

    @Test fun nullProfileFallsBackToBaseRules() {
        assertEquals(setOf("com.a"), ProfileEvaluator.restrictedSet(null, base))
        assertEquals(setOf("com.b"), ProfileEvaluator.restoreSet(null, base))
    }

    @Test fun profileAddsAndRemovesApps() {
        val profile = AppProfile("p1", "Travel", restrict = setOf("com.c"), restore = setOf("com.a"))
        assertEquals(setOf("com.c"), ProfileEvaluator.restrictedSet(profile, base))
        assertEquals(setOf("com.a", "com.b"), ProfileEvaluator.restoreSet(profile, base))
    }

    @Test fun conflictPrefersRestrictAndOverridesWin() {
        val profile = AppProfile("p1", "Work", restrict = setOf("com.b", "com.x"), restore = setOf("com.a", "com.x"), overrides = setOf("com.x"))
        assertEquals(setOf("com.b"), ProfileEvaluator.restrictedSet(profile, base))
        assertEquals(setOf("com.a"), ProfileEvaluator.restoreSet(profile, base))
    }

    @Test fun targetsOnlyListsMismatchedApps() {
        val profile = AppProfile("p1", "Gaming", restrict = setOf("com.a", "com.gone"))
        val snapshots = listOf(app("com.a", restricted), app("com.b", restricted))
        val targets = ProfileEvaluator.targets(profile, base, snapshots)
        assertEquals(listOf(PendingRule("com.b", RuleMode.RESTORE, PendingReason.RULE_DRIFT)), targets)
    }

    @Test fun overridesAreSkippedByBulkEligibility() {
        val snapshots = listOf(
            app("com.user"),
            app("com.protected", protectedReason = "Default dialer"),
            app("com.override", protectedReason = "Default SMS"),
            app("com.system", system = true)
        )
        val eligible = ProfileEvaluator.eligibleForBulk(snapshots, overrides = setOf("com.override"))
        assertEquals(listOf("com.user", "com.override"), eligible.map { it.packageName })
    }

    @Test fun priorStateCapturesRestrictedAndActive() {
        assertEquals(RuleMode.RESTRICT, ProfileEvaluator.priorStateOf(restricted))
        assertEquals(RuleMode.RESTORE, ProfileEvaluator.priorStateOf(active))
        assertEquals(RuleMode.RESTORE, ProfileEvaluator.priorStateOf(BatteryState(BucketValues.RARE, "allow", "ignore")))
    }
}
