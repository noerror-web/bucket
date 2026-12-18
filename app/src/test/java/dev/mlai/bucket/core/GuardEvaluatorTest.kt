package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardEvaluatorTest {
    private val states = mapOf(
        "com.held" to BatteryState(bucket = 45, background = "ignore", legacyBackground = "ignore"),
        "com.drifted" to BatteryState(bucket = 10, background = "allow", legacyBackground = "allow"),
        "com.partial" to BatteryState(bucket = 45, background = "allow", legacyBackground = null)
    )

    @Test fun `guarded packages are restrict rules minus overrides`() {
        val rules = mapOf(
            "com.a" to RuleMode.RESTRICT,
            "com.b" to RuleMode.RESTORE,
            "com.c" to RuleMode.RESTRICT
        )
        assertEquals(listOf("com.a", "com.c"), GuardEvaluator.guardedPackages(rules, setOf("com.missing")))
        assertEquals(listOf("com.a"), GuardEvaluator.guardedPackages(rules, setOf("com.c", "com.missing")))
        assertEquals(listOf("com.a", "com.c"), GuardEvaluator.guardedPackages(rules, emptySet()))
    }

    @Test fun `drifted apps are guarded apps no longer fully restricted`() {
        val guarded = listOf("com.held", "com.drifted", "com.partial", "com.unknown")
        assertEquals(listOf("com.drifted", "com.partial", "com.unknown"), GuardEvaluator.drifted(states, guarded))
    }

    @Test fun `apps still restricted do not drift`() {
        assertTrue(GuardEvaluator.drifted(states, listOf("com.held")).isEmpty())
    }

    @Test fun `parses topResumedActivity from dumpsys`() {
        val output = """
            some noise
              * HistTaskRecord ...
            #26: topResumedActivity=ActivityRecord{8240118 u0 com.example.app/.MainActivity t=123}
        """.trimIndent()
        assertEquals("com.example.app", GuardEvaluator.foregroundPackage(output))
    }

    @Test fun `falls back to resumed activity line`() {
        val output = "    mLastPausedActivity: ActivityRecord{111 u0 com.paused.app/.Main}\n" +
            "    mResumedActivity: ActivityRecord{999 u0 com.resumed.app/.Main t=4}\n"
        assertEquals("com.resumed.app", GuardEvaluator.foregroundPackage(output))
    }

    @Test fun `no resumed line yields null foreground`() {
        assertNull(GuardEvaluator.foregroundPackage("nothing useful here"))
    }

    @Test fun `foreground guard app is exempt from the cycle`() {
        val guarded = listOf("com.a", "com.b")
        assertEquals(listOf("com.b"), GuardEvaluator.exemptForeground(guarded, "com.b"))
        assertTrue(GuardEvaluator.exemptForeground(guarded, null).isEmpty())
        assertTrue(GuardEvaluator.exemptForeground(guarded, "com.other").isEmpty())
    }

    @Test fun `optimized is the default guard profile`() {
        assertEquals(GuardProfile.OPTIMIZED, GuardProfile.fromName(null))
        assertEquals(GuardProfile.OPTIMIZED, GuardProfile.fromName("NONSENSE"))
        assertEquals(GuardProfile.AGGRESSIVE, GuardProfile.fromName("AGGRESSIVE"))
        assertEquals(90, GuardProfile.OPTIMIZED.pollIntervalSeconds)
        assertEquals(30, GuardProfile.AGGRESSIVE.pollIntervalSeconds)
        assertEquals(300, GuardProfile.BALANCED.pollIntervalSeconds)
    }

    @Test fun `cycle result summaries`() {
        val quiet = GuardCycleResult(3, emptyList(), emptyList(), emptyList(), emptyList())
        assertTrue(quiet.quiet)
        assertEquals("Guard: 3 apps held restricted.", quiet.summary())
        val clean = GuardCycleResult(3, listOf("com.a", "com.b"), listOf("com.a", "com.b"), emptyList(), emptyList())
        assertFalse(clean.quiet)
        assertEquals("Guard: re-restricted 2 apps, verified.", clean.summary())
        val single = GuardCycleResult(1, listOf("com.a"), listOf("com.a"), emptyList(), emptyList())
        assertEquals("Guard: re-restricted 1 app, verified.", single.summary())
        val unverified = GuardCycleResult(3, listOf("com.a"), emptyList(), emptyList(), listOf("com.a"))
        assertEquals("Guard: 1 app re-restriction not verified.", unverified.summary())
        val mixed = GuardCycleResult(3, listOf("com.a", "com.b"), listOf("com.a"), emptyList(), listOf("com.b"))
        assertEquals("Guard: re-restricted 2, 1 not verified.", mixed.summary())
    }
}
