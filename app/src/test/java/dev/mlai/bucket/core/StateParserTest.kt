package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StateParserTest {
    @Test fun `parses standby buckets`() {
        val parsed = StateParser.buckets("com.a: 10\ncom.b: 45\nnot a bucket line\ncom.c: 30\n")
        assertEquals(mapOf("com.a" to 10, "com.b" to 45, "com.c" to 30), parsed)
    }

    @Test fun `parses marked app states`() {
        val script = """
            __BUCKET_APP__:com.a
            __BUCKET_VALUE__
            45
            __BUCKET_ANY__
            RUN_ANY_IN_BACKGROUND: ignore
            __BUCKET_LEGACY__
            RUN_IN_BACKGROUND: ignore; rejectTime=+1m
            __BUCKET_APP__:com.b
            __BUCKET_VALUE__
            10
            __BUCKET_ANY__
            RUN_ANY_IN_BACKGROUND: allow
            __BUCKET_LEGACY__
            RUN_IN_BACKGROUND: allow
        """.trimIndent()
        val states = StateParser.states(script)
        assertEquals(45, states.getValue("com.a").bucket)
        assertTrue(states.getValue("com.a").restricted)
        assertEquals("ignore", states.getValue("com.a").legacyBackground)
        assertEquals(10, states.getValue("com.b").bucket)
        assertTrue(states.getValue("com.b").restored)
        assertFalse(states.getValue("com.b").restricted)
    }

    @Test fun `handles missing operations and malformed sections`() {
        val text = "__BUCKET_APP__:bad pkg\n__BUCKET_VALUE__\n45\n" +
            "__BUCKET_APP__:com.c\n__BUCKET_VALUE__\n45\n__BUCKET_ANY__\nNo operations.\n__BUCKET_LEGACY__\n"
        val states = StateParser.states(text)
        assertEquals(setOf("com.c"), states.keys)
        assertEquals("default", states.getValue("com.c").background)
        assertNull(states.getValue("com.c").legacyBackground)
        assertTrue(states.getValue("com.c").partiallyRestricted)
        assertEquals("Partial", states.getValue("com.c").label)
    }

    @Test fun `flags only bucket restriction as partial`() {
        val state = BatteryState(bucket = 45, background = "allow", legacyBackground = "ignore")
        assertFalse(state.restricted)
        assertTrue(state.partiallyRestricted)
        assertFalse(state.restored)
        assertEquals("Partial", state.label)
    }

    @Test fun `rejects injection in package names`() {
        listOf("com.foo; reboot", "com.foo bar", "foo", "", "com..foo", "com.foo\nreboot").forEach { name ->
            assertTrue(name, runCatching { PackageNames.requireValid(name) }.isFailure)
        }
        assertEquals("com.example_2.app", PackageNames.requireValid("com.example_2.app"))
    }
}
