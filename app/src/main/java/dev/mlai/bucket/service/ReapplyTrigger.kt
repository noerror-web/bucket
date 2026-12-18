package dev.mlai.bucket.service

import android.content.Context
import dev.mlai.bucket.data.ReapplyCoordinator
import dev.mlai.bucket.data.RuleStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object ReapplyTrigger {
    fun launch(context: Context, onFinished: () -> Unit, beforeRun: suspend () -> Unit = {}) {
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                beforeRun()
                val rules = RuleStore(appContext).current()
                if (!rules.autoReapply || rules.paused) return@launch
                runCatching { ReapplyService.start(appContext) }.onFailure {
                    runCatching { ReapplyCoordinator(appContext).reapplyAll() }
                }
            } finally {
                onFinished()
            }
        }
    }
}
