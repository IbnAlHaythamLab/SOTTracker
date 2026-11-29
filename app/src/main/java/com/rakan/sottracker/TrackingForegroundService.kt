package com.rakan.sottracker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat

class TrackingForegroundService : Service() {

    companion object {
        const val CHANNEL_TRACKING = "sot_tracking_live_channel"
        const val CHANNEL_ALERT = "sot_charge_alert_channel"
        const val CHANNEL_TEMP_ALERT = "sot_temp_alert_channel"
        const val NOTIF_ID = 1001
        const val ALERT_NOTIF_ID = 1002
        const val TEMP_ALERT_NOTIF_ID = 1003
        const val ACTION_REFRESH = "com.rakan.sottracker.ACTION_REFRESH"
        const val ACTION_STOP_ALERT = "com.rakan.sottracker.ACTION_STOP_ALERT"
        const val ACTION_STOP_TEMP_ALERT = "com.rakan.sottracker.ACTION_STOP_TEMP_ALERT"
        const val ACTION_STOP_ALL_ALERTS = "com.rakan.sottracker.ACTION_STOP_ALL_ALERTS"

        const val BOOT_FALLBACK_NOTIF_ID = 1004

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        fun start(context: Context): Boolean {
            return try {
                val appCtx = context.applicationContext
                val intent = Intent(appCtx, TrackingForegroundService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
                true
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalStateException) {
                false
            } catch (_: Exception) {
                false
            }
        }

        fun postBootResumeNotification(context: Context) {
            try {
                val appCtx = context.applicationContext
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val ch = NotificationChannel(
                        CHANNEL_TRACKING,
                        "Live SOT & Battery Tracking",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply { setShowBadge(false) }
                    nm.createNotificationChannel(ch)
                }
                val isAr = TrackerStore.getLanguage(appCtx) == TrackerStore.LANG_AR
                val openIntent = Intent(appCtx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    appCtx,
                    104,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notif = NotificationCompat.Builder(appCtx, CHANNEL_TRACKING)
                    .setSmallIcon(R.drawable.ic_notif_screen_on)
                    .setContentTitle(
                        if (isAr) "SOT Tracker — اضغط لاستئناف التتبع المباشر"
                        else "SOT Tracker — Tap to resume live tracking"
                    )
                    .setContentText(
                        if (isAr) "تمت إعادة تشغيل الجهاز؛ تم حفظ العدادات السابقة."
                        else "Device rebooted; previous counters preserved."
                    )
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build()
                nm.notify(BOOT_FALLBACK_NOTIF_ID, notif)
            } catch (_: Exception) {
            }
        }
    }

    private data class ParsedBatteryState(
        val pct: Int,
        val tempC: Float,
        val isCharging: Boolean,
        val voltageV: Double,
        val healthCode: Int,
        val pluggedType: Int
    )

    private val handler = Handler(Looper.getMainLooper())
    private var activeChargeRingtone: Ringtone? = null
    private var activeTempRingtone: Ringtone? = null
    private var isChargeAlertLoopActive = false
    private var isTempAlertLoopActive = false

    private val chargeAlertRepeatRunnable = object : Runnable {
        override fun run() {
            if (!isChargeAlertLoopActive) return
            val snap = TrackerStore.getSnapshot(this@TrackingForegroundService)
            playAlertPulse(
                mode = snap.alertMode,
                toneUri = snap.alertToneUri,
                isTemp = false
            )
            if (isChargeAlertLoopActive) {
                handler.postDelayed(this, 3500L)
            }
        }
    }

    private val tempAlertRepeatRunnable = object : Runnable {
        override fun run() {
            if (!isTempAlertLoopActive) return
            val snap = TrackerStore.getSnapshot(this@TrackingForegroundService)
            playAlertPulse(
                mode = snap.tempAlertMode,
                toneUri = snap.tempAlertToneUri,
                isTemp = true
            )
            if (isTempAlertLoopActive) {
                handler.postDelayed(this, 3500L)
            }
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateNotification()
            handler.postDelayed(this, 1000L)
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> {
                    TrackerStore.onScreenStateChanged(context, true)
                    updateNotification()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    TrackerStore.onScreenStateChanged(context, false)
                    updateNotification()
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    handleBatteryIntent(intent)
                }
                Intent.ACTION_SHUTDOWN -> {
                    TrackerStore.checkpointCounters(context)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        createChannels()

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val screenOn = pm.isInteractive
        val stickyBattery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val parsed = parseBattery(stickyBattery)

        TrackerStore.ensureInitialized(
            context = this,
            isScreenOn = screenOn,
            pct = parsed.pct,
            tempC = parsed.tempC,
            isCharging = parsed.isCharging,
            voltageV = parsed.voltageV,
            healthCode = parsed.healthCode,
            pluggedType = parsed.pluggedType
        )
        TrackerStore.syncScreenStateWithHardware(this)
        TrackerStore.setAlertRingingState(this, chargeRinging = false, tempRinging = false)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SHUTDOWN)
        }
        registerReceiver(systemReceiver, filter)

        startForeground(NOTIF_ID, buildLiveNotification())
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(BOOT_FALLBACK_NOTIF_ID)
        } catch (_: Exception) {
        }
        handler.post(tickRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        when (intent?.action) {
            ACTION_REFRESH -> updateNotification()
            ACTION_STOP_ALERT -> {
                stopChargeAlertLoop()
                nm.cancel(ALERT_NOTIF_ID)
            }
            ACTION_STOP_TEMP_ALERT -> {
                stopTempAlertLoop()
                nm.cancel(TEMP_ALERT_NOTIF_ID)
            }
            ACTION_STOP_ALL_ALERTS -> {
                stopChargeAlertLoop()
                stopTempAlertLoop()
                nm.cancel(ALERT_NOTIF_ID)
                nm.cancel(TEMP_ALERT_NOTIF_ID)
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        TrackerStore.checkpointCounters(this)
        try {
            start(applicationContext)
        } catch (_: Exception) {
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isServiceRunning = false
        TrackerStore.checkpointCounters(this)
        stopChargeAlertLoop()
        stopTempAlertLoop()
        handler.removeCallbacks(tickRunnable)
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun parseBattery(intent: Intent?): ParsedBatteryState {
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = ((level * 100f) / scale.coerceAtLeast(1)).toInt().coerceIn(0, 100)
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) ?: 250
        val tempC = tempTenths / 10f
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        val mv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = if (mv > 0) mv / 1000.0 else 0.0
        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val pluggedType = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

        return ParsedBatteryState(
            pct = pct,
            tempC = tempC,
            isCharging = isCharging,
            voltageV = voltageV,
            healthCode = healthCode,
            pluggedType = pluggedType
        )
    }

    private fun handleBatteryIntent(intent: Intent) {
        val parsed = parseBattery(intent)
        val result = TrackerStore.onBatteryUpdated(
            context = this,
            pct = parsed.pct,
            tempC = parsed.tempC,
            isCharging = parsed.isCharging,
            voltageV = parsed.voltageV,
            healthCode = parsed.healthCode,
            pluggedType = parsed.pluggedType
        )
        if (result.chargerUnplugged) {
            stopChargeAlertLoop()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(ALERT_NOTIF_ID)
        }
        if (result.shouldFireChargeAlert) {
            triggerChargeAlert(parsed.pct)
        }
        if (result.shouldFireTempAlert) {
            triggerTempAlert(parsed.tempC)
        }
        if (result.shouldTriggerAutomation) {
            triggerChargeAutomation(parsed.pct, parsed.tempC, parsed.isCharging)
        }
        updateNotification()
    }

    private fun triggerChargeAutomation(pct: Int, tempC: Float, isCharging: Boolean) {
        val snap = TrackerStore.getSnapshot(this)
        if (snap.broadcastEnabled) {
            SmartAutomationManager.sendTargetReachedBroadcast(
                context = this,
                batteryPct = pct,
                targetPct = snap.alertTargetPct,
                isCharging = isCharging,
                tempC = tempC,
                isTest = false
            )
        }
        if (snap.smartPlugEnabled && snap.smartPlugUrl.isNotBlank()) {
            SmartAutomationManager.triggerSmartPlugWebhook(
                context = this,
                rawUrl = snap.smartPlugUrl,
                method = snap.smartPlugMethod,
                rawPayload = snap.smartPlugPayload,
                batteryPct = pct,
                targetPct = snap.alertTargetPct,
                tempC = tempC
            )
        }
    }

    private fun stopChargeAlertLoop() {
        isChargeAlertLoopActive = false
        handler.removeCallbacks(chargeAlertRepeatRunnable)
        try {
            if (activeChargeRingtone?.isPlaying == true) {
                activeChargeRingtone?.stop()
            }
        } catch (_: Exception) {
        }
        activeChargeRingtone = null
        TrackerStore.setAlertRingingState(this, chargeRinging = false)
    }

    private fun stopTempAlertLoop() {
        isTempAlertLoopActive = false
        handler.removeCallbacks(tempAlertRepeatRunnable)
        try {
            if (activeTempRingtone?.isPlaying == true) {
                activeTempRingtone?.stop()
            }
        } catch (_: Exception) {
        }
        activeTempRingtone = null
        TrackerStore.setAlertRingingState(this, tempRinging = false)
    }

    private fun vibrateOnce() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(900L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createOneShot(900L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
        }
    }

    private fun playToneOnce(toneUri: String, isTemp: Boolean) {
        try {
            val prev = if (isTemp) activeTempRingtone else activeChargeRingtone
            if (prev?.isPlaying == true) {
                prev.stop()
            }
            val uri = if (toneUri.isNotEmpty()) Uri.parse(toneUri)
            else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val rt = RingtoneManager.getRingtone(applicationContext, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                rt?.isLooping = false
            }
            if (isTemp) activeTempRingtone = rt else activeChargeRingtone = rt
            rt?.play()
        } catch (_: Exception) {
        }
    }

    private fun playAlertPulse(mode: Int, toneUri: String, isTemp: Boolean) {
        when (mode) {
            TrackerStore.ALERT_MODE_TONE -> playToneOnce(toneUri, isTemp)
            TrackerStore.ALERT_MODE_VIBRATE -> vibrateOnce()
            TrackerStore.ALERT_MODE_TONE_VIBRATE -> {
                playToneOnce(toneUri, isTemp)
                vibrateOnce()
            }
            TrackerStore.ALERT_MODE_SILENT -> {
            }
        }
    }

    private fun triggerChargeAlert(pct: Int) {
        val snap = TrackerStore.getSnapshot(this)
        val isAr = snap.language == TrackerStore.LANG_AR
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        stopChargeAlertLoop()
        TrackerStore.setAlertRingingState(this, chargeRinging = true)
        if (snap.alertMode != TrackerStore.ALERT_MODE_SILENT) {
            isChargeAlertLoopActive = true
            handler.post(chargeAlertRepeatRunnable)
        }

        val stopIntent = Intent(this, TrackingForegroundService::class.java).apply {
            action = ACTION_STOP_ALERT
        }
        val stopPi = PendingIntent.getService(
            this, 201, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(this, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            this, 203, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isAr) "تنبيه وصول الشحن (${pct}%)" else "Charge Target Reached (${pct}%)"
        val body = if (isAr)
            "وصلت البطارية إلى النسبة المستهدفة (${snap.alertTargetPct}%). يتوقف تلقائياً عند فصل الشاحن أو بالضغط على «إيقاف التنبيه»."
        else
            "Battery reached target (${snap.alertTargetPct}%). Stops automatically when unplugged or via Stop Alert."
        val actionText = if (isAr) "إيقاف التنبيه" else "Stop Alert"

        val notif = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_sot_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .addAction(0, actionText, stopPi)
            .setDeleteIntent(stopPi)
            .setOngoing(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        nm.notify(ALERT_NOTIF_ID, notif)
    }

    private fun triggerTempAlert(tempC: Float) {
        val snap = TrackerStore.getSnapshot(this)
        val isAr = snap.language == TrackerStore.LANG_AR
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        stopTempAlertLoop()
        TrackerStore.setAlertRingingState(this, tempRinging = true)
        if (snap.tempAlertMode != TrackerStore.ALERT_MODE_SILENT) {
            isTempAlertLoopActive = true
            handler.post(tempAlertRepeatRunnable)
        }

        val stopIntent = Intent(this, TrackingForegroundService::class.java).apply {
            action = ACTION_STOP_TEMP_ALERT
        }
        val stopPi = PendingIntent.getService(
            this, 204, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(this, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            this, 202, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val curStr = TrackerStore.formatTemp(tempC)
        val limStr = TrackerStore.formatTemp(snap.tempAlertThresholdC)

        val title = if (isAr)
            "تنبيه ارتفاع حرارة الشحن ($curStr)"
        else
            "High Charging Temperature ($curStr)"
        val body = if (isAr)
            "تجاوزت حرارة البطارية الحد المحدد ($limStr) أثناء الشحن. مستمر حتى تضغط «إيقاف التنبيه»."
        else
            "Battery temperature exceeded your $limStr limit while charging. Continues until you tap Stop Alert."
        val actionText = if (isAr) "إيقاف التنبيه" else "Stop Alert"

        val notif = NotificationCompat.Builder(this, CHANNEL_TEMP_ALERT)
            .setSmallIcon(R.drawable.ic_sot_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .addAction(0, actionText, stopPi)
            .setDeleteIntent(stopPi)
            .setOngoing(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        nm.notify(TEMP_ALERT_NOTIF_ID, notif)
    }

    private fun buildLiveNotification(): Notification {
        TrackerStore.syncScreenStateWithHardware(this)

        val snap = TrackerStore.getSnapshot(this)
        val isAr = snap.language == TrackerStore.LANG_AR
        val sotStr = TrackerStore.formatHms(snap.sotMs)
        val offStr = TrackerStore.formatHms(snap.offMs)
        val devCycStr = TrackerStore.formatDecimal(snap.deviceCyclesTotal)
        val appCycStr = TrackerStore.formatDecimal(snap.appUsageCycles)
        val tempStr = TrackerStore.formatTemp(snap.currentTempC)

        val cycleParts = mutableListOf<String>()
        if (snap.notifShowDeviceCycles) {
            cycleParts.add(if (isAr) "الجهاز $devCycStr" else "Dev $devCycStr")
        }
        if (snap.notifShowAppCycles) {
            cycleParts.add(if (isAr) "التطبيق $appCycStr" else "App $appCycStr")
        }
        val cyclesSummary = if (cycleParts.isNotEmpty()) {
            val joined = cycleParts.joinToString(" • ")
            if (isAr) "$joined دورة" else "$joined cyc"
        } else {
            ""
        }

        val subParts = mutableListOf<String>()
        if (snap.notifShowBatteryPct) {
            subParts.add(if (isAr) "البطارية ${snap.currentPct}%" else "Battery ${snap.currentPct}%")
        }
        if (snap.notifShowTemp) {
            subParts.add(if (isAr) "الحرارة $tempStr" else "Temp $tempStr")
        }
        val subLineText = subParts.joinToString(" • ")

        val showBothTimers = snap.notifShowSot && snap.notifShowOff
        val hasAnyTimer = snap.notifShowSot || snap.notifShowOff

        val remoteViews = RemoteViews(packageName, R.layout.notification_sot_live).apply {
            setViewVisibility(
                R.id.row_notif_timers,
                if (hasAnyTimer) android.view.View.VISIBLE else android.view.View.GONE
            )
            setViewVisibility(
                R.id.grp_notif_sot,
                if (snap.notifShowSot) android.view.View.VISIBLE else android.view.View.GONE
            )
            setImageViewResource(R.id.iv_sot_icon, R.drawable.ic_notif_screen_on)
            setTextViewText(R.id.tv_sot_val, sotStr)

            setViewVisibility(
                R.id.tv_timer_sep,
                if (showBothTimers) android.view.View.VISIBLE else android.view.View.GONE
            )

            setViewVisibility(
                R.id.grp_notif_off,
                if (snap.notifShowOff) android.view.View.VISIBLE else android.view.View.GONE
            )
            setImageViewResource(R.id.iv_off_icon, R.drawable.ic_notif_screen_off)
            setTextViewText(R.id.tv_off_val, offStr)

            if (cyclesSummary.isNotEmpty()) {
                setViewVisibility(R.id.tv_cyc_val, android.view.View.VISIBLE)
                setTextViewText(R.id.tv_cyc_val, cyclesSummary)
            } else {
                setViewVisibility(R.id.tv_cyc_val, android.view.View.GONE)
            }

            if (subLineText.isNotEmpty()) {
                setViewVisibility(R.id.tv_sub_line, android.view.View.VISIBLE)
                setTextViewText(R.id.tv_sub_line, subLineText)
            } else {
                setViewVisibility(R.id.tv_sub_line, android.view.View.GONE)
            }
        }

        val fallbackParts = mutableListOf<String>()
        if (snap.notifShowSot) fallbackParts.add("SOT $sotStr")
        if (snap.notifShowOff) fallbackParts.add("Off $offStr")
        if (cyclesSummary.isNotEmpty()) fallbackParts.add(cyclesSummary)
        val fallbackTitle = if (fallbackParts.isNotEmpty()) {
            fallbackParts.joinToString(" • ")
        } else {
            "SOT Tracker"
        }
        val fallbackText = subLineText.ifEmpty { "SOT Tracker" }

        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_sot_launcher)
            .setContentTitle(fallbackTitle)
            .setContentText(fallbackText)
            .setCustomContentView(remoteViews)
            .setCustomBigContentView(remoteViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildLiveNotification())
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val trackingCh = NotificationChannel(
                CHANNEL_TRACKING,
                "Live SOT & Battery Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            val alertCh = NotificationChannel(
                CHANNEL_ALERT,
                "Charge Target Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            val tempAlertCh = NotificationChannel(
                CHANNEL_TEMP_ALERT,
                "Charging Heat Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(trackingCh)
            nm.createNotificationChannel(alertCh)
            nm.createNotificationChannel(tempAlertCh)
        }
    }
}
