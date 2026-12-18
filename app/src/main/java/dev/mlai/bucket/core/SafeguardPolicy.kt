package dev.mlai.bucket.core

object SafeguardPolicy {
    private val messaging = setOf(
        "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
        "com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms",
        "com.facebook.orca", "com.discord", "com.slack", "com.microsoft.teams",
        "com.google.android.apps.messaging", "com.google.android.deskclock",
        "com.android.deskclock", "com.google.android.dialer", "com.android.dialer",
        "com.google.android.apps.authenticator2", "com.azure.authenticator",
        "com.beemdevelopment.aegis", "com.viber.voip", "jp.naver.line.android"
    )

    fun reason(packageName: String, intentProtected: Set<String>, ownPackage: String): String? = when {
        packageName == ownPackage -> "Bucket itself"
        packageName in intentProtected -> "Phone, messaging, alarm or launcher"
        packageName in messaging -> "Messaging, alarm or authentication app"
        else -> null
    }
}
