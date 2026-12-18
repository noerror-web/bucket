package dev.mlai.bucket.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.mlai.bucket.R
import dev.mlai.bucket.core.BatteryController
import dev.mlai.bucket.core.GuardProfile
import dev.mlai.bucket.core.RootShell
import dev.mlai.bucket.data.GuardCoordinator
import dev.mlai.bucket.data.RuleStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Persistent watchdog: loops a [GuardCoordinator] cycle at the active [GuardProfile]'s
 * interval while the user has Guard enabled, holding restricted apps restricted.
 */
class GuardService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val notification = buildNotification("Guard is watching restricted apps")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        scope.launch {
            val store = RuleStore(applicationContext)
            val controller = BatteryController(RootShell(), userId = 0)
            val coordinator = GuardCoordinator(controller, store) {
                runCatching { RootShell().run(DUMPSYS, 15).output }.getOrNull()
            }
            var lastSummary: String? = null
            while (scope.isActive) {
                val saved = store.current()
                if (!saved.guardEnabled || saved.paused) break
                val cycle = runCatching { coordinator.runCycle() }.getOrNull()
                cycle?.let {
                    if (it.result.summary() != lastSummary) {
                        lastSummary = it.result.summary()
                        notify(lastSummary!!)
                    }
                }
                delay((cycle?.profile ?: GuardProfile.OPTIMIZED).pollIntervalSeconds * 1000L)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notify(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            // Foreground services may post without the runtime grant on some OEM builds;
            // skip the in-place update rather than crash when the permission is missing.
            return
        }
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Guard watchdog", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Holds restricted apps restricted when Android promotes them back"
                    setShowBadge(false)
                }
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Bucket Guard")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "guard"
        private const val NOTIFICATION_ID = 4102
        private const val ACTION_STOP = "dev.mlai.bucket.guard.STOP"
        private const val DUMPSYS = "dumpsys activity activities | grep -i 'ResumedActivity'"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, GuardService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, GuardService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
