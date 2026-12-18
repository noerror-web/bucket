package dev.mlai.bucket.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.core.content.pm.PackageInfoCompat
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Telephony
import android.telecom.TelecomManager
import dev.mlai.bucket.core.AppSnapshot
import dev.mlai.bucket.core.BatteryState
import dev.mlai.bucket.core.BucketValues
import dev.mlai.bucket.core.SafeguardPolicy

data class AppEntry(
    val packageName: String,
    val name: String,
    val icon: Drawable,
    val system: Boolean,
    val protectedReason: String?,
    val state: BatteryState = BatteryState(),
    val versionCode: Long = 0L
)

class InstalledAppsRepository(private val context: Context) {
    @Suppress("DEPRECATION")
    fun load(buckets: Map<String, Int>): List<AppEntry> {
        val pm = context.packageManager
        val protected = protectedPackages(pm)
        return pm.getInstalledApplications(PackageManager.GET_META_DATA).mapNotNull { info ->
            val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            if (info.packageName == context.packageName || (system && buckets[info.packageName] != BucketValues.RESTRICTED)) {
                return@mapNotNull null
            }
            runCatching {
                AppEntry(
                    info.packageName,
                    info.loadLabel(pm).toString(),
                    info.loadIcon(pm),
                    system,
                    SafeguardPolicy.reason(info.packageName, protected, context.packageName),
                    BatteryState(bucket = buckets[info.packageName]),
                    PackageInfoCompat.getLongVersionCode(pm.getPackageInfo(info.packageName, 0))
                )
            }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    fun snapshotFor(packageName: String, versionCode: Long): AppSnapshot? {
        if (packageName == context.packageName) return null
        val pm = context.packageManager
        return runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            AppSnapshot(
                packageName = packageName,
                versionCode = versionCode,
                state = BatteryState(),
                system = system,
                protectedReason = SafeguardPolicy.reason(packageName, protectedPackages(pm), context.packageName)
            )
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun protectedPackages(pm: PackageManager): Set<String> = buildSet {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(::add)
        Telephony.Sms.getDefaultSmsPackage(context)?.let(::add)
        val intents = listOf(
            Intent(AlarmClock.ACTION_SET_ALARM),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:")),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(Intent.ACTION_ASSIST).addCategory(Intent.CATEGORY_DEFAULT),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
        )
        intents.forEach { intent ->
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .forEach { add(it.activityInfo.packageName) }
        }
        listOf("android.net.VpnService", "android.service.notification.NotificationListenerService",
            "android.accessibilityservice.AccessibilityService").forEach { action ->
            pm.queryIntentServices(Intent(action), 0).forEach { add(it.serviceInfo.packageName) }
        }
    }
}
