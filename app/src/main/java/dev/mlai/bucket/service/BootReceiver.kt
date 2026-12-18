package dev.mlai.bucket.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.mlai.bucket.data.RuleStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        ReapplyTrigger.launch(context, onFinished = pending::finish) {
            runCatching {
                val saved = RuleStore(context).current()
                if (saved.guardEnabled && !saved.paused) GuardService.start(context)
            }
        }
    }
}
