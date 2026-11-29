package com.rakan.sottracker

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class BootResumeWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    override fun doWork(): Result {
        val ctx = applicationContext
        if (TrackingForegroundService.isServiceRunning) {
            return Result.success()
        }
        try {
            TrackerStore.checkpointCounters(ctx)
        } catch (_: Exception) {
        }
        val started = TrackingForegroundService.start(ctx)
        if (!started && !TrackingForegroundService.isServiceRunning) {
            TrackingForegroundService.postBootResumeNotification(ctx)
        }
        return Result.success()
    }
}
