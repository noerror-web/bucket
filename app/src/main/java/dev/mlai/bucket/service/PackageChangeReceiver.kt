package dev.mlai.bucket.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.PackageInfoCompat
import dev.mlai.bucket.data.ReapplyCoordinator

class PackageChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED && intent.action != Intent.ACTION_PACKAGE_REPLACED) return
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
        val packageName = intent.data?.schemeSpecificPart ?: return
        if (packageName == context.packageName) return
        val pending = goAsync()
        ReapplyTrigger.launch(context, onFinished = pending::finish) {
            val appContext = context.applicationContext
            val info = runCatching { appContext.packageManager.getPackageInfo(packageName, 0) }.getOrNull() ?: return@launch
            ReapplyCoordinator(appContext).handlePackageChange(packageName, PackageInfoCompat.getLongVersionCode(info))
        }
    }
}
