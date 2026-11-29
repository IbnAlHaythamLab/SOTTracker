package com.rakan.sottracker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.UserManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class BootReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_WATCHDOG_START = "com.rakan.sottracker.ACTION_WATCHDOG_START"
        private const val UNIQUE_BOOT_WORK = "sot_boot_resume_work"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_USER_UNLOCKED ||
            action == Intent.ACTION_USER_PRESENT ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == ACTION_WATCHDOG_START
        ) {
            val pendingResult = goAsync()
            try {
                val appCtx = context.applicationContext
                if (TrackingForegroundService.isServiceRunning) {
                    return
                }

                val isUserUnlocked = try {
                    val um = appCtx.getSystemService(Context.USER_SERVICE) as UserManager
                    um.isUserUnlocked
                } catch (_: Exception) {
                    true
                }

                if (isUserUnlocked) {
                    try {
                        TrackerStore.checkpointCounters(appCtx)
                    } catch (_: Exception) {
                    }
                }

                val started = TrackingForegroundService.start(appCtx)
                if (!started) {
                    if (isUserUnlocked) {
                        TrackingForegroundService.postBootResumeNotification(appCtx)
                        enqueueExpeditedWork(appCtx)
                    }
                    scheduleExactRetry(appCtx, requestCode = 7701, delayMs = 3_000L)
                    scheduleExactRetry(appCtx, requestCode = 7702, delayMs = 12_000L)
                }
            } finally {
                try {
                    pendingResult.finish()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun enqueueExpeditedWork(context: Context) {
        try {
            val req = OneTimeWorkRequestBuilder<BootResumeWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_BOOT_WORK,
                ExistingWorkPolicy.REPLACE,
                req
            )

            val delayedReq = OneTimeWorkRequestBuilder<BootResumeWorker>()
                .setInitialDelay(10, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "${UNIQUE_BOOT_WORK}_delayed",
                ExistingWorkPolicy.REPLACE,
                delayedReq
            )
        } catch (_: Exception) {
        }
    }

    private fun scheduleExactRetry(context: Context, requestCode: Int, delayMs: Long) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val retryIntent = Intent(context, BootReceiver::class.java).apply {
                action = ACTION_WATCHDOG_START
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                retryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            }
        } catch (_: Exception) {
        }
    }
}
