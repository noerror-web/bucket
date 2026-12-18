package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEvaluatorTest {
    private val restricted = BatteryState(BucketValues.RESTRICTED, "ignore", "ignore")
    private val active = BatteryState(BucketValues.ACTIVE, "allow", "allow")
    private val rare = BatteryState(BucketValues.RARE, "allow", "allow")

    private fun app(pkg: String, state: BatteryState = active, version: Long = 1, system: Boolean = false, protectedReason: String? = null) =
        AppSnapshot(pkg, version, state, system, protectedReason)

    @Test fun driftReportsRestrictedRuleThatWasRestored() {
        val rules = mapOf("com.example.chat" to RuleMode.RESTRICT, "com.example.mail" to RuleMode.RESTORE)
        val snapshots = listOf(app("com.example.chat", active), app("com.example.mail", restricted))
        val drift = RuleEvaluator.drift(rules, snapshots)
        assertEquals(listOf("com.example.chat", "com.example.mail"), drift.map { it.packageName })
        assertEquals(listOf(RuleMode.RESTRICT, RuleMode.RESTORE), drift.map { it.action })
        assertTrue(drift.all { it.reason == PendingReason.RULE_DRIFT })
    }

    @Test fun ruleMatchesOnlyWhenFullyApplied() {
        assertTrue(RuleEvaluator.matches(RuleMode.RESTRICT, restricted))
        assertTrue(RuleEvaluator.matches(RuleMode.RESTORE, active))
        assertTrue(!RuleEvaluator.matches(RuleMode.RESTORE, rare))
        assertTrue(!RuleEvaluator.matches(RuleMode.RESTRICT, BatteryState(BucketValues.RESTRICTED, "allow", "ignore")))
    }

    @Test fun missingRulePackageIsIgnored() {
        val drift = RuleEvaluator.drift(mapOf("com.example.gone" to RuleMode.RESTRICT), listOf(app("com.example.chat")))
        assertTrue(drift.isEmpty())
    }

    @Test fun firstRunDoesNotFlagEveryInstalledApp() {
        val snapshots = listOf(app("com.example.chat"), app("com.example.mail"))
        val changes = RuleEvaluator.detectChanges(emptyMap(), snapshots, mapOf("com.example.chat" to RuleMode.RESTRICT), restrictNewApps = true)
        assertTrue(changes.isEmpty())
    }

    @Test fun newInstalledAppWithRestrictNewAppsRuleIsPending() {
        val known = mapOf("com.example.old" to 1L)
        val snapshots = listOf(app("com.example.old"), app("com.example.new", version = 5))
        val changes = RuleEvaluator.detectChanges(known, snapshots, emptyMap(), restrictNewApps = true)
        assertEquals(listOf(PendingRule("com.example.new", RuleMode.RESTRICT, PendingReason.NEW_APP)), changes)
    }

    @Test fun newProtectedOrSystemAppIsSkippedByNewAppRule() {
        val known = mapOf("com.example.old" to 1L)
        val snapshots = listOf(
            app("com.example.old"),
            app("com.android.dialer", protectedReason = "Default dialer"),
            app("com.android.system", system = true)
        )
        val changes = RuleEvaluator.detectChanges(known, snapshots, emptyMap(), restrictNewApps = true)
        assertTrue(changes.isEmpty())
    }

    @Test fun updatedAppUsesSavedRuleEvenIfProtected() {
        val known = mapOf("com.example.mail" to 1L)
        val snapshots = listOf(app("com.example.mail", version = 2, protectedReason = "Default SMS"))
        val changes = RuleEvaluator.detectChanges(known, snapshots, mapOf("com.example.mail" to RuleMode.RESTORE), restrictNewApps = false)
        assertEquals(listOf(PendingRule("com.example.mail", RuleMode.RESTORE, PendingReason.UPDATED_APP)), changes)
    }

    @Test fun pendingMergesDriftAndPersistedAndDropsSatisfiedOnes() {
        val snapshots = listOf(
            app("com.example.drift", active),
            app("com.example.pending", active),
            app("com.example.done", restricted),
            app("com.android.home", active, protectedReason = "Home")
        )
        val persisted = listOf(
            PendingRule("com.example.drift", RuleMode.RESTORE, PendingReason.UPDATED_APP),
            PendingRule("com.example.pending", RuleMode.RESTRICT, PendingReason.NEW_APP),
            PendingRule("com.example.done", RuleMode.RESTRICT, PendingReason.UPDATED_APP),
            PendingRule("com.example.uninstalled", RuleMode.RESTRICT, PendingReason.UPDATED_APP),
            PendingRule("com.android.home", RuleMode.RESTRICT, PendingReason.NEW_APP)
        )
        val merged = RuleEvaluator.pending(snapshots, persisted, mapOf("com.example.drift" to RuleMode.RESTRICT))
        assertEquals(
            listOf(
                PendingRule("com.android.home", RuleMode.RESTRICT, PendingReason.NEW_APP),
                PendingRule("com.example.drift", RuleMode.RESTRICT, PendingReason.RULE_DRIFT),
                PendingRule("com.example.pending", RuleMode.RESTRICT, PendingReason.NEW_APP)
            ),
            merged
        )
    }

    @Test fun codecRoundTripsRulesPendingAndVersions() {
        val rule = "com.example.chat" to RuleMode.RESTORE
        assertEquals(rule, RuleCodec.decodeRule(RuleCodec.encodeRule(rule)))
        val pending = PendingRule("com.example.chat", RuleMode.RESTRICT, PendingReason.UPDATED_APP)
        assertEquals(pending, RuleCodec.decodePending(RuleCodec.encodePending(pending)))
        assertEquals("com.example.chat" to 42L, RuleCodec.decodeVersion(RuleCodec.encodeVersion("com.example.chat", 42L)))
    }

    @Test fun codecRejectsInvalidEntries() {
        assertEquals(null, RuleCodec.decodeRule("bad pkg|RESTRICT"))
        assertEquals(null, RuleCodec.decodeRule("com.example.chat|UNKNOWN"))
        assertEquals(null, RuleCodec.decodePending("com.example.chat|RESTRICT|RULE_DRIFT"))
        assertEquals(null, RuleCodec.decodeVersion("com.example.chat=abc"))
        assertEquals(null, RuleCodec.decodeVersion("no-equals"))
    }
}
