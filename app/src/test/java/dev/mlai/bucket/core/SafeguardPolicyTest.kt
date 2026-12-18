package dev.mlai.bucket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SafeguardPolicyTest {
    @Test fun `protects Bucket itself`() {
        assertEquals("Bucket itself", SafeguardPolicy.reason("dev.mlai.bucket", emptySet(), "dev.mlai.bucket"))
    }

    @Test fun `protects intent handlers and known messaging apps`() {
        assertEquals("Phone, messaging, alarm or launcher", SafeguardPolicy.reason("com.android.dialer", setOf("com.android.dialer"), "dev.mlai.bucket"))
        assertEquals("Messaging, alarm or authentication app", SafeguardPolicy.reason("com.whatsapp", emptySet(), "dev.mlai.bucket"))
        assertEquals("Messaging, alarm or authentication app", SafeguardPolicy.reason("org.thoughtcrime.securesms", emptySet(), "dev.mlai.bucket"))
    }

    @Test fun `allows ordinary user apps in the bulk preset`() {
        assertNull(SafeguardPolicy.reason("com.spotify.music", emptySet(), "dev.mlai.bucket"))
        assertNull(SafeguardPolicy.reason("com.reddit.frontpage", emptySet(), "dev.mlai.bucket"))
    }
}
