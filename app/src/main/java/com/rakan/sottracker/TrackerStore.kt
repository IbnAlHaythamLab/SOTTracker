package com.rakan.sottracker

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class SessionLogEntry(
    val id: Long,
    val timestamp: String,
    val note: String,
    val sotMs: Long,
    val offMs: Long,
    val consumedCycles: Double,
    val maxTempC: Float,
    val startPct: Int,
    val endPct: Int
)

data class ChargeSessionEntry(
    val id: Long,
    val timestamp: String,
    val startPct: Int,
    val endPct: Int,
    val gainedPct: Int,
    val cycleImpact: Double,
    val durationMs: Long,
    val maxTempC: Float,
    val isActive: Boolean = false
)

data class AlertEventEntry(
    val id: Long,
    val timestamp: String,
    val type: String,
    val batteryPct: Int,
    val tempC: Float,
    val thresholdValue: String,
    val titleAr: String,
    val titleEn: String
)

data class BatteryUpdateResult(
    val shouldFireChargeAlert: Boolean,
    val shouldFireTempAlert: Boolean,
    val shouldTriggerAutomation: Boolean,
    val chargerUnplugged: Boolean = false
)

data class HistoryStats(
    val totalSotMs: Long,
    val avgPeakTempC: Float,
    val totalConsumedCycles: Double,
    val sessionCount: Int
)

data class BatteryAdvisorReport(
    val hasData: Boolean,
    val score: Int,
    val level: Int,
    val optimalStopsCount: Int,
    val fullStopsCount: Int,
    val deepDischargeCount: Int,
    val hold100DurationMs: Long,
    val hold100EpisodesCount: Int,
    val avgChargePeakTempC: Float,
    val totalAnalyzedCharges: Int,
    val summaryAr: String,
    val summaryEn: String,
    val tipsAr: List<String>,
    val tipsEn: List<String>
)

data class TrackerSnapshot(
    val language: String,
    val sotMs: Long,
    val offMs: Long,
    val sessionElapsedMs: Long,
    val currentPct: Int,
    val startPct: Int,
    val deepDischargeCount: Int,
    val hold100DurationMs: Long,
    val hold100EpisodesCount: Int,
    val currentTempC: Float,
    val maxTempC: Float,
    val maxTempTime: String,
    val maxTempTimeShort: String,
    val unplugTimeText: String,
    val isCharging: Boolean,
    val voltageV: Double?,
    val currentMa: Int?,
    val chargePeakCurrentMa: Int?,
    val chargeAvgCurrentMa: Int?,
    val hideUnsupportedTelemetry: Boolean,
    val healthCode: Int,
    val pluggedType: Int,
    val drainRatePctPerHour: Double?,
    val drainRateScreenOnPctPerHour: Double?,
    val drainRateScreenOffPctPerHour: Double?,
    val consumedCycles: Double,
    val appUsageCycles: Double,
    val systemCycles: Int?,
    val manualDeviceCyclesBase: Double,
    val deviceCyclesTotal: Double,
    val alertEnabled: Boolean,
    val alertTargetPct: Int,
    val alertMode: Int,
    val alertToneUri: String,
    val alertToneName: String,
    val tempAlertEnabled: Boolean,
    val tempAlertThresholdC: Float,
    val tempAlertMode: Int,
    val tempAlertToneUri: String,
    val tempAlertToneName: String,
    val isChargeAlertRinging: Boolean,
    val isTempAlertRinging: Boolean,
    val broadcastEnabled: Boolean,
    val smartPlugEnabled: Boolean,
    val smartPlugUrl: String,
    val smartPlugMethod: String,
    val smartPlugPayload: String,
    val smartPlugLastStatus: String,
    val lastCheckpointTimeText: String,
    val notifShowSot: Boolean,
    val notifShowOff: Boolean,
    val notifShowDeviceCycles: Boolean,
    val notifShowAppCycles: Boolean,
    val notifShowBatteryPct: Boolean,
    val notifShowTemp: Boolean,
    val hideWelcome: Boolean,
    val historyLogs: List<SessionLogEntry>,
    val chargeSessions: List<ChargeSessionEntry>,
    val alertEvents: List<AlertEventEntry>
)

object TrackerStore {
    private const val PREF_NAME = "sot_tracker_v1_2_prefs"
    const val LANG_EN = "en"
    const val LANG_AR = "ar"
    const val ALERT_MODE_TONE = 0
    const val ALERT_MODE_VIBRATE = 1
    const val ALERT_MODE_SILENT = 2
    const val ALERT_MODE_TONE_VIBRATE = 3
    const val DEFAULT_SMART_PLUG_PAYLOAD = "{\"event\":\"charge_target_reached\",\"battery_pct\":{{pct}},\"target_pct\":{{target}},\"temp_c\":{{temp}}}"

    fun getLanguage(context: Context): String {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return p.getString("app_language", LANG_EN) ?: LANG_EN
    }

    fun setLanguage(context: Context, lang: String) {
        val normalized = if (lang == LANG_AR) LANG_AR else LANG_EN
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString("app_language", normalized).apply()
    }

    fun formatHms(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L)) / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatDecimal(v: Double): String = String.format(Locale.US, "%.2f", v)

    fun formatVoltage(volts: Double): String = "‎" + String.format(Locale.US, "%.2fV", volts)

    fun formatTemp(tempC: Float): String = "‎" + String.format(Locale.US, "%.1f°C", tempC)

    fun healthLabel(healthCode: Int, isAr: Boolean): String {
        return when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> if (isAr) "ممتازة (Good)" else "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> if (isAr) "حرارة مرتفعة" else "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> if (isAr) "منتهية الصلاحية" else "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> if (isAr) "فولت مرتفع" else "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> if (isAr) "برودة منخفضة" else "Cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> if (isAr) "خلل غير محدد" else "Failure"
            else -> if (isAr) "غير معروفة" else "Unknown"
        }
    }

    fun powerSourceLabel(pluggedType: Int, isCharging: Boolean, isAr: Boolean): String {
        return when (pluggedType) {
            BatteryManager.BATTERY_PLUGGED_AC -> if (isAr) "شاحن جداري (AC)" else "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> if (isAr) "منفذ USB" else "USB Port"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> if (isAr) "شحن لاسلكي" else "Wireless"
            else -> if (isCharging) {
                if (isAr) "متصل بالشاحن" else "Charging"
            } else {
                if (isAr) "على البطارية" else "On Battery"
            }
        }
    }

    /**
     * Capability + confidence reader for battery current (mA).
     * Returns null when the ROM/HAL does not expose reliable current data or only reports sensor noise.
     */
    fun readBatteryCurrentMa(context: Context): Int? {
        val bm = try {
            context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        } catch (_: Exception) {
            null
        }
        if (bm != null) {
            val props = listOf(
                BatteryManager.BATTERY_PROPERTY_CURRENT_NOW,
                BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE
            )
            for (prop in props) {
                try {
                    val rawVal = bm.getIntProperty(prop)
                    if (rawVal != Int.MIN_VALUE && rawVal != 0) {
                        val absRaw = abs(rawVal.toLong())
                        val ma = when {
                            absRaw > 15_000_000L -> null
                            absRaw >= 15_000L -> (rawVal / 1000.0).toInt()
                            else -> rawVal
                        }
                        if (ma != null && abs(ma) in 5..15_000) return ma
                    }
                } catch (_: Exception) {
                }
            }
        }

        val sysPaths = listOf(
            "/sys/class/power_supply/battery/current_now",
            "/sys/class/power_supply/battery/BatteryCurrentNow",
            "/sys/class/power_supply/battery/current_avg",
            "/sys/class/power_supply/bms/current_now",
            "/sys/class/power_supply/bq27xxx-0/current_now",
            "/sys/class/power_supply/max170xx_battery/current_now",
            "/sys/class/power_supply/oplus_chg_battery/current_now",
            "/sys/class/power_supply/mtk-gauge/current_now"
        )
        for (p in sysPaths) {
            try {
                val f = java.io.File(p)
                if (f.exists() && f.canRead()) {
                    val txt = f.readText().trim()
                    val v = txt.toLongOrNull() ?: txt.toDoubleOrNull()?.toLong() ?: continue
                    if (v != 0L) {
                        val absV = abs(v)
                        val ma = when {
                            absV > 15_000_000L -> null
                            absV >= 15_000L -> (v / 1000.0).toInt()
                            else -> v.toInt()
                        }
                        if (ma != null && abs(ma) in 5..15_000) return ma
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    /**
     * Capability + sanity-checked reader for battery voltage (V).
     * Filters out implausible or zeroed readings on restricted ROMs and returns null when unsupported.
     */
    fun readBatteryVoltageV(context: Context): Double? {
        try {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val rawV = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
            if (rawV > 0) {
                val volts = if (rawV > 100) rawV / 1000.0 else rawV.toDouble()
                if (volts in 2.2..5.5) return volts
            }
        } catch (_: Exception) {
        }
        val sysPaths = listOf(
            "/sys/class/power_supply/battery/voltage_now",
            "/sys/class/power_supply/battery/BatteryVoltageNow",
            "/sys/class/power_supply/battery/voltage_avg",
            "/sys/class/power_supply/bms/voltage_now",
            "/sys/class/power_supply/bq27xxx-0/voltage_now",
            "/sys/class/power_supply/max170xx_battery/voltage_now",
            "/sys/class/power_supply/oplus_chg_battery/voltage_now",
            "/sys/class/power_supply/mtk-gauge/voltage_now"
        )
        for (p in sysPaths) {
            try {
                val f = java.io.File(p)
                if (f.exists() && f.canRead()) {
                    val raw = f.readText().trim().toDoubleOrNull() ?: continue
                    if (raw > 0.0) {
                        val volts = when {
                            raw > 100_000.0 -> raw / 1_000_000.0
                            raw > 100.0 -> raw / 1000.0
                            else -> raw
                        }
                        if (volts in 2.2..5.5) return volts
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun nowFormatted(lang: String = LANG_EN): String {
        val loc = if (lang == LANG_AR) Locale("ar") else Locale.US
        return SimpleDateFormat("dd/MM - hh:mm a", loc).format(Date())
    }

    fun nowTimeOnly(lang: String = LANG_EN): String {
        val loc = if (lang == LANG_AR) Locale("ar") else Locale.US
        return SimpleDateFormat("hh:mm a", loc).format(Date())
    }

    fun nowIso(): String {
        return SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date())
    }

    fun readSystemBatteryCycles(context: Context): Int? {
        return try {
            if (Build.VERSION.SDK_INT >= 34) {
                val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val cycle = intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
                if (cycle > 0) cycle else null
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun safeElapsedDelta(now: Long, lastElapsed: Long): Long {
        if (lastElapsed <= 0L || now < lastElapsed) return 0L
        return (now - lastElapsed).coerceAtLeast(0L)
    }

    @Synchronized
    fun syncScreenStateWithHardware(context: Context) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val isInteractive = pm.isInteractive
        val storedState = p.getBoolean("is_screen_on", true)
        val now = SystemClock.elapsedRealtime()
        val lastElapsed = p.getLong("last_state_elapsed", now)

        if (now < lastElapsed) {
            p.edit()
                .putBoolean("is_screen_on", isInteractive)
                .putLong("last_state_elapsed", now)
                .putLong("session_start_elapsed", now)
                .apply()
            return
        }

        if (isInteractive != storedState) {
            val delta = safeElapsedDelta(now, lastElapsed)
            var accSot = p.getLong("acc_sot_ms", 0L)
            var accOff = p.getLong("acc_off_ms", 0L)

            if (storedState) accSot += delta else accOff += delta

            p.edit()
                .putBoolean("is_screen_on", isInteractive)
                .putLong("last_state_elapsed", now)
                .putLong("acc_sot_ms", accSot)
                .putLong("acc_off_ms", accOff)
                .apply()
        }
    }

    @Synchronized
    fun checkpointCounters(context: Context) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (!p.getBoolean("initialized", false)) return

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val isInteractive = pm.isInteractive
        val storedState = p.getBoolean("is_screen_on", isInteractive)
        val now = SystemClock.elapsedRealtime()
        val lastElapsed = p.getLong("last_state_elapsed", now)
        val delta = safeElapsedDelta(now, lastElapsed)

        var accSot = p.getLong("acc_sot_ms", 0L)
        var accOff = p.getLong("acc_off_ms", 0L)
        if (storedState) accSot += delta else accOff += delta

        val sessStart = p.getLong("session_start_elapsed", now)
        val sessAcc = p.getLong("session_acc_ms", 0L)
        val sessDelta = safeElapsedDelta(now, sessStart)

        val lang = getLanguage(context)
        val ed = p.edit()
            .putBoolean("is_screen_on", isInteractive)
            .putLong("last_state_elapsed", now)
            .putLong("acc_sot_ms", accSot)
            .putLong("acc_off_ms", accOff)
            .putLong("session_acc_ms", sessAcc + sessDelta)
            .putLong("session_start_elapsed", now)
            .putString("last_checkpoint_time", nowTimeOnly(lang))

        val isCharging = p.getBoolean("is_charging", false)
        val csActive = p.getBoolean("charge_session_active", false)
        if (isCharging && csActive) {
            val csStartElapsed = p.getLong("charge_session_start_elapsed", now)
            val csAccMs = p.getLong("charge_session_acc_ms", 0L)
            val csDelta = safeElapsedDelta(now, csStartElapsed)
            ed.putLong("charge_session_acc_ms", csAccMs + csDelta)
                .putLong("charge_session_start_elapsed", now)
        }
        val curPctCkpt = p.getInt("current_pct", 0)
        val holdLast = p.getLong("hold_100_last_elapsed", 0L)
        if (isCharging && curPctCkpt >= 100 && holdLast > 0L) {
            val hDelta = safeElapsedDelta(now, holdLast)
            val hAcc = p.getLong("hold_100_acc_ms", 0L)
            val epMs = p.getLong("hold_100_current_episode_ms", 0L) + hDelta
            val prevEpCounted = epMs >= 900_000L
            val nowEpCounted = epMs >= 900_000L
            var epCount = p.getInt("hold_100_episodes_count", 0)
            if (!prevEpCounted && nowEpCounted) epCount += 1
            ed.putLong("hold_100_acc_ms", hAcc + hDelta)
                .putLong("hold_100_last_elapsed", now)
                .putLong("hold_100_current_episode_ms", epMs)
                .putInt("hold_100_episodes_count", epCount)
        } else {
            ed.putLong("hold_100_last_elapsed", if (isCharging && curPctCkpt >= 100) now else 0L)
            if (!isCharging || curPctCkpt < 100) {
                ed.putLong("hold_100_current_episode_ms", 0L)
            }
        }

        ed.apply()
    }

    @Synchronized
    fun ensureInitialized(
        context: Context,
        isScreenOn: Boolean,
        pct: Int,
        tempC: Float,
        isCharging: Boolean,
        voltageV: Double? = null,
        healthCode: Int = BatteryManager.BATTERY_HEALTH_GOOD,
        pluggedType: Int = 0
    ) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val now = SystemClock.elapsedRealtime()
        if (!p.getBoolean("initialized", false)) {
            val lang = getLanguage(context)
            val tShort = nowTimeOnly(lang)
            val tFull = nowFormatted(lang)
            p.edit()
                .putBoolean("initialized", true)
                .putString("app_language", lang)
                .putBoolean("is_screen_on", isScreenOn)
                .putLong("last_state_elapsed", now)
                .putLong("acc_sot_ms", 0L)
                .putLong("acc_off_ms", 0L)
                .putLong("session_start_elapsed", now)
                .putLong("session_acc_ms", 0L)
                .putInt("start_pct", pct)
                .putInt("last_pct", pct)
                .putInt("current_pct", pct)
                .putInt("deep_discharge_count", 0)
                .putBoolean("deep_discharge_episode_active", pct < 20 && !isCharging)
                .putLong("hold_100_acc_ms", 0L)
                .putLong("hold_100_last_elapsed", if (pct >= 100 && isCharging) now else 0L)
                .putInt("hold_100_episodes_count", 0)
                .putLong("hold_100_current_episode_ms", 0L)
                .putFloat("current_temp", tempC)
                .putFloat("max_temp", tempC)
                .putFloat("battery_voltage_v", (voltageV ?: 0.0).toFloat())
                .putInt("battery_health_code", healthCode)
                .putInt("battery_plugged_type", pluggedType)
                .putString("max_temp_time", tFull)
                .putString("max_temp_time_short", tShort)
                .putString("unplug_time_text", tFull)
                .putBoolean("is_charging", isCharging)
                .putFloat("consumed_pct_acc", 0f)
            .putFloat("consumed_sot_pct_acc", 0f)
            .putFloat("consumed_off_pct_acc", 0f)
                .putFloat("consumed_sot_pct_acc", 0f)
                .putFloat("consumed_off_pct_acc", 0f)
                .putFloat("app_cycles_acc", 0f)
                .putFloat("manual_device_cycles_base", 0f)
                .putInt("system_cycles_baseline", readSystemBatteryCycles(context) ?: -1)
                .putBoolean("charge_session_active", isCharging)
                .putInt("charge_peak_current_ma", 0)
                .putLong("charge_current_sum_ma", 0L)
                .putInt("charge_current_samples", 0)
                .putInt("charge_session_start_pct", pct)
                .putInt("charge_session_current_pct", pct)
                .putLong("charge_session_start_elapsed", now)
                .putLong("charge_session_acc_ms", 0L)
                .putFloat("charge_session_max_temp", tempC)
                .putString("charge_sessions_json", "[]")
                .putString("last_checkpoint_time", tShort)
                .apply()
        } else {
            val ed = p.edit()
            if (voltageV != null && voltageV > 0.0) ed.putFloat("battery_voltage_v", voltageV.toFloat())
            ed.putInt("battery_health_code", healthCode)
            ed.putInt("battery_plugged_type", pluggedType)
            val lastElapsed = p.getLong("last_state_elapsed", now)
            if (now < lastElapsed) {
                ed.putBoolean("is_screen_on", isScreenOn)
                    .putLong("last_state_elapsed", now)
                    .putLong("session_start_elapsed", now)
                    .putLong("charge_session_start_elapsed", now)
            }
            ed.apply()
        }
    }

    @Synchronized
    fun onScreenStateChanged(context: Context, screenOn: Boolean) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val now = SystemClock.elapsedRealtime()
        val prevOn = p.getBoolean("is_screen_on", screenOn)
        val lastElapsed = p.getLong("last_state_elapsed", now)
        val delta = safeElapsedDelta(now, lastElapsed)

        var accSot = p.getLong("acc_sot_ms", 0L)
        var accOff = p.getLong("acc_off_ms", 0L)
        if (prevOn) accSot += delta else accOff += delta

        val sessStart = p.getLong("session_start_elapsed", now)
        val sessAcc = p.getLong("session_acc_ms", 0L)

        p.edit()
            .putBoolean("is_screen_on", screenOn)
            .putLong("last_state_elapsed", now)
            .putLong("acc_sot_ms", accSot)
            .putLong("acc_off_ms", accOff)
            .putLong("session_acc_ms", sessAcc + safeElapsedDelta(now, sessStart))
            .putLong("session_start_elapsed", now)
            .putString("last_checkpoint_time", nowTimeOnly(getLanguage(context)))
            .apply()
    }

    @Synchronized
    private fun appendAlertEvent(
        p: android.content.SharedPreferences,
        type: String,
        batteryPct: Int,
        tempC: Float,
        thresholdValue: String,
        titleAr: String,
        titleEn: String
    ) {
        try {
            val obj = JSONObject().apply {
                put("id", System.currentTimeMillis() + (0..99).random())
                put("timestamp", nowIso())
                put("type", type)
                put("batteryPct", batteryPct)
                put("tempC", tempC.toDouble())
                put("thresholdValue", thresholdValue)
                put("titleAr", titleAr)
                put("titleEn", titleEn)
            }
            val arr = JSONArray(p.getString("alert_events_json", "[]") ?: "[]")
            val next = JSONArray()
            next.put(obj)
            for (i in 0 until minOf(arr.length(), 59)) {
                next.put(arr.getJSONObject(i))
            }
            p.edit().putString("alert_events_json", next.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun deleteAlertEvent(context: Context, eventId: Long) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray(p.getString("alert_events_json", "[]") ?: "[]")
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            if (obj.optLong("id", -1L) != eventId) {
                next.put(obj)
            }
        }
        p.edit().putString("alert_events_json", next.toString()).apply()
    }

    fun clearAllAlertEvents(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString("alert_events_json", "[]").apply()
    }

    fun onBatteryUpdated(
        context: Context,
        pct: Int,
        tempC: Float,
        isCharging: Boolean,
        voltageV: Double? = null,
        healthCode: Int = BatteryManager.BATTERY_HEALTH_GOOD,
        pluggedType: Int = 0
    ): BatteryUpdateResult {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val lang = getLanguage(context)
        val now = SystemClock.elapsedRealtime()
        val wasCharging = p.getBoolean("is_charging", isCharging)
        val lastPct = p.getInt("last_pct", pct)
        var consumedPct = p.getFloat("consumed_pct_acc", 0f)
        var appCycles = p.getFloat("app_cycles_acc", 0f)
        var maxTemp = p.getFloat("max_temp", tempC)
        var maxTempTime = p.getString("max_temp_time", nowFormatted(lang)) ?: nowFormatted(lang)
        var maxTempTimeShort = p.getString("max_temp_time_short", nowTimeOnly(lang)) ?: nowTimeOnly(lang)
        var unplugTime = p.getString("unplug_time_text", nowFormatted(lang)) ?: nowFormatted(lang)
        var startPct = p.getInt("start_pct", pct)
        var alertTriggered = p.getBoolean("alert_triggered_this_charge", false)
        var automationTriggered = p.getBoolean("automation_triggered_this_charge", false)
        var tempAlertTriggered = p.getBoolean("temp_alert_triggered_episode", false)
        var chargerUnplugged = false

        var csActive = p.getBoolean("charge_session_active", false)
        var csStartPct = p.getInt("charge_session_start_pct", pct)
        var csCurrentPct = p.getInt("charge_session_current_pct", pct)
        var csStartElapsed = p.getLong("charge_session_start_elapsed", now)
        var csAccMs = p.getLong("charge_session_acc_ms", 0L)
        var csMaxTemp = p.getFloat("charge_session_max_temp", tempC)

        var csPeakMa = p.getInt("charge_peak_current_ma", 0)
        var csSumMa = p.getLong("charge_current_sum_ma", 0L)
        var csSamplesMa = p.getInt("charge_current_samples", 0)
        val liveCurOnBat = readBatteryCurrentMa(context)
        if (isCharging && liveCurOnBat != null) {
            val absMa = kotlin.math.abs(liveCurOnBat)
            if (absMa >= 150) {
                if (absMa > csPeakMa) csPeakMa = absMa
                csSumMa += absMa.toLong()
                csSamplesMa += 1
            }
        } else if (!isCharging) {
            csPeakMa = 0
            csSumMa = 0L
            csSamplesMa = 0
        }

        if (!wasCharging && isCharging) {
            csActive = true
            csStartPct = pct
            csCurrentPct = pct
            csStartElapsed = now
            csAccMs = 0L
            csMaxTemp = tempC
            csPeakMa = 0
            csSumMa = 0L
            csSamplesMa = 0
            alertTriggered = false
            automationTriggered = false
            tempAlertTriggered = false
        } else if (wasCharging && isCharging) {
            if (!csActive) {
                csActive = true
                csStartPct = lastPct
                csStartElapsed = now
                csAccMs = 0L
                csMaxTemp = tempC
            }
            csCurrentPct = pct
            if (tempC > csMaxTemp) csMaxTemp = tempC
        } else if (wasCharging && !isCharging) {
            chargerUnplugged = true
            val totalDurationMs = csAccMs + safeElapsedDelta(now, csStartElapsed)
            val finalPct = maxOf(csCurrentPct, pct)
            val gainedPct = (finalPct - csStartPct).coerceAtLeast(0)
            if (csActive && (gainedPct > 0 || totalDurationMs >= 10_000L)) {
                val cycleImpact = gainedPct / 100.0
                val entryObj = JSONObject().apply {
                    put("id", System.currentTimeMillis())
                    put("timestamp", nowIso())
                    put("startPct", csStartPct)
                    put("endPct", finalPct)
                    put("gainedPct", gainedPct)
                    put("cycleImpact", cycleImpact)
                    put("durationMs", totalDurationMs)
                    put("maxTempC", csMaxTemp.toDouble())
                }
                val existingCs = JSONArray(p.getString("charge_sessions_json", "[]") ?: "[]")
                val updatedCs = JSONArray()
                updatedCs.put(entryObj)
                for (i in 0 until minOf(existingCs.length(), 49)) {
                    updatedCs.put(existingCs.getJSONObject(i))
                }
                p.edit().putString("charge_sessions_json", updatedCs.toString()).apply()
            }
            csActive = false
            csAccMs = 0L

            unplugTime = nowFormatted(lang)
            startPct = pct
            consumedPct = 0f
            p.edit().putFloat("consumed_sot_pct_acc", 0f).putFloat("consumed_off_pct_acc", 0f).apply()
            maxTemp = tempC
            maxTempTime = nowFormatted(lang)
            maxTempTimeShort = nowTimeOnly(lang)
            alertTriggered = false
            automationTriggered = false
            tempAlertTriggered = false
            p.edit()
                .putLong("acc_sot_ms", 0L)
                .putLong("acc_off_ms", 0L)
                .putLong("session_acc_ms", 0L)
                .putLong("session_start_elapsed", now)
                .putLong("last_state_elapsed", now)
                .apply()
        } else if (!isCharging && pct < lastPct) {
            val rawDrop = (lastPct - pct).toFloat()
            // Cap single-event jump at 8.0% to mitigate buffered/delayed ROM percentage bursts
            val drop = rawDrop.coerceAtMost(8.0f)
            consumedPct += drop
            appCycles += (drop / 100f)
            val screenActiveNow = p.getBoolean("is_screen_on", true)
            if (screenActiveNow) {
                val curSotDrop = p.getFloat("consumed_sot_pct_acc", 0f)
                p.edit().putFloat("consumed_sot_pct_acc", curSotDrop + drop).apply()
            } else {
                val curOffDrop = p.getFloat("consumed_off_pct_acc", 0f)
                p.edit().putFloat("consumed_off_pct_acc", curOffDrop + drop).apply()
            }
        }

        if (tempC > maxTemp) {
            maxTemp = tempC
            maxTempTime = nowFormatted(lang)
            maxTempTimeShort = nowTimeOnly(lang)
        }

        val targetPct = p.getInt("alert_target_pct", 80).coerceIn(80, 100)
        val alertEnabled = p.getBoolean("alert_enabled", false)
        var shouldFireChargeAlert = false
        if (alertEnabled && isCharging && pct >= targetPct && !alertTriggered) {
            alertTriggered = true
            shouldFireChargeAlert = true
            appendAlertEvent(
                p = p,
                type = "TARGET_REACHED",
                batteryPct = pct,
                tempC = tempC,
                thresholdValue = "$targetPct%",
                titleAr = "الوصول إلى نسبة الشحن المستهدفة ($targetPct%)",
                titleEn = "Target Charge Percentage Reached ($targetPct%)"
            )
        }

        val broadcastEnabled = p.getBoolean("automation_broadcast_enabled", false)
        val smartPlugEnabled = p.getBoolean("smart_plug_enabled", false)
        var shouldTriggerAutomation = false
        if ((broadcastEnabled || smartPlugEnabled) && isCharging && pct >= targetPct && !automationTriggered) {
            automationTriggered = true
            shouldTriggerAutomation = true
        }

        val tempAlertEnabled = p.getBoolean("temp_alert_enabled", false)
        val tempThreshold = p.getFloat("temp_alert_threshold_c", 40.0f).coerceIn(10.0f, 70.0f)
        var shouldFireTempAlert = false
        if (tempAlertEnabled && isCharging) {
            if (tempC >= tempThreshold && !tempAlertTriggered) {
                tempAlertTriggered = true
                shouldFireTempAlert = true
                val thrStr = String.format(Locale.US, "%.1f°C", tempThreshold)
                appendAlertEvent(
                    p = p,
                    type = "HIGH_TEMP",
                    batteryPct = pct,
                    tempC = tempC,
                    thresholdValue = thrStr,
                    titleAr = "تنبيه ارتفاع حرارة البطارية (تجاوز $thrStr)",
                    titleEn = "High Battery Temperature Alert (Exceeded $thrStr)"
                )
            } else if (tempC <= (tempThreshold - 1.5f) && tempAlertTriggered) {
                tempAlertTriggered = false
            }
        } else if (!isCharging) {
            tempAlertTriggered = false
        }

        val savedVoltage = if (voltageV != null && voltageV > 0.0) voltageV.toFloat() else p.getFloat("battery_voltage_v", 0f)

        var deepCount = p.getInt("deep_discharge_count", 0)
        var deepActive = p.getBoolean("deep_discharge_episode_active", false)
        if (!isCharging && pct < 20) {
            if (!deepActive) {
                deepActive = true
                deepCount += 1
                appendAlertEvent(
                    p = p,
                    type = "DEEP_DISCHARGE",
                    batteryPct = pct,
                    tempC = tempC,
                    thresholdValue = "<20%",
                    titleAr = "رصد تفريغ عميق للبطارية أقل من 20% ($pct%)",
                    titleEn = "Deep Battery Discharge Detected Below 20% ($pct%)"
                )
            }
        } else if (pct >= 25 || isCharging) {
            deepActive = false
        }

        var hold100Acc = p.getLong("hold_100_acc_ms", 0L)
        var hold100Last = p.getLong("hold_100_last_elapsed", 0L)
        var hold100EpCount = p.getInt("hold_100_episodes_count", 0)
        var hold100EpMs = p.getLong("hold_100_current_episode_ms", 0L)
        if (isCharging && pct >= 100) {
            if (hold100Last > 0L) {
                val hDelta = safeElapsedDelta(now, hold100Last)
                hold100Acc += hDelta
                val wasOver15Min = hold100EpMs >= 900_000L
                hold100EpMs += hDelta
                if (!wasOver15Min && hold100EpMs >= 900_000L) {
                    hold100EpCount += 1
                    appendAlertEvent(
                        p = p,
                        type = "HOLD_100_15M",
                        batteryPct = pct,
                        tempC = tempC,
                        thresholdValue = "100% >= 15m",
                        titleAr = "بقاء البطارية متصلة عند 100% لأكثر من 15 دقيقة",
                        titleEn = "Battery Held at 100% While Charging for Over 15 Minutes"
                    )
                }
            }
            hold100Last = now
        } else {
            if (hold100Last > 0L) {
                val hDelta = safeElapsedDelta(now, hold100Last)
                hold100Acc += hDelta
            }
            hold100Last = 0L
            hold100EpMs = 0L
        }

        p.edit()
            .putInt("charge_peak_current_ma", csPeakMa)
            .putLong("charge_current_sum_ma", csSumMa)
            .putInt("charge_current_samples", csSamplesMa)
            .putInt("deep_discharge_count", deepCount)
            .putBoolean("deep_discharge_episode_active", deepActive)
            .putLong("hold_100_acc_ms", hold100Acc)
            .putLong("hold_100_last_elapsed", hold100Last)
            .putInt("hold_100_episodes_count", hold100EpCount)
            .putLong("hold_100_current_episode_ms", hold100EpMs)
            .putBoolean("is_charging", isCharging)
            .putInt("current_pct", pct)
            .putInt("last_pct", pct)
            .putInt("start_pct", startPct)
            .putFloat("current_temp", tempC)
            .putFloat("max_temp", maxTemp)
            .putFloat("battery_voltage_v", savedVoltage)
            .putInt("battery_health_code", healthCode)
            .putInt("battery_plugged_type", pluggedType)
            .putString("max_temp_time", maxTempTime)
            .putString("max_temp_time_short", maxTempTimeShort)
            .putString("unplug_time_text", unplugTime)
            .putFloat("consumed_pct_acc", consumedPct)
            .putFloat("app_cycles_acc", appCycles)
            .putBoolean("alert_triggered_this_charge", alertTriggered)
            .putBoolean("automation_triggered_this_charge", automationTriggered)
            .putBoolean("temp_alert_triggered_episode", tempAlertTriggered)
            .putBoolean("charge_session_active", csActive)
            .putInt("charge_session_start_pct", csStartPct)
            .putInt("charge_session_current_pct", csCurrentPct)
            .putLong("charge_session_start_elapsed", csStartElapsed)
            .putLong("charge_session_acc_ms", csAccMs)
            .putFloat("charge_session_max_temp", csMaxTemp)
            .apply()

        if (pct != lastPct || chargerUnplugged) {
            checkpointCounters(context)
        }

        return BatteryUpdateResult(
            shouldFireChargeAlert = shouldFireChargeAlert,
            shouldFireTempAlert = shouldFireTempAlert,
            shouldTriggerAutomation = shouldTriggerAutomation,
            chargerUnplugged = chargerUnplugged
        )
    }

    fun setAlertRingingState(context: Context, chargeRinging: Boolean? = null, tempRinging: Boolean? = null) {
        val ed = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
        chargeRinging?.let { ed.putBoolean("charge_alert_ringing", it) }
        tempRinging?.let { ed.putBoolean("temp_alert_ringing", it) }
        ed.apply()
    }

    @Synchronized
    fun deleteChargeSession(context: Context, sessionId: Long) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val existingJson = p.getString("charge_sessions_json", "[]") ?: "[]"
        val arr = JSONArray(existingJson)
        val updatedArr = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optLong("id") != sessionId) {
                updatedArr.put(o)
            }
        }
        p.edit().putString("charge_sessions_json", updatedArr.toString()).apply()
    }

    @Synchronized
    fun clearAllChargeSessions(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString("charge_sessions_json", "[]").apply()
    }

    @Synchronized
    fun resetSessionWithNote(context: Context, noteText: String) {
        val snap = getSnapshot(context)
        val lang = snap.language
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val existingJson = p.getString("history_logs_json", "[]") ?: "[]"
        val arr = JSONArray(existingJson)

        val defaultEmptyNote = if (lang == LANG_AR) "بدون ملاحظة" else "No note"
        val obj = JSONObject().apply {
            put("id", System.currentTimeMillis())
            put("timestamp", nowIso())
            put("note", noteText.trim().ifEmpty { defaultEmptyNote })
            put("sotMs", snap.sotMs)
            put("offMs", snap.offMs)
            put("consumedCycles", snap.consumedCycles)
            put("maxTempC", snap.maxTempC.toDouble())
            put("startPct", snap.startPct)
            put("endPct", snap.currentPct)
        }
        val newArr = JSONArray()
        newArr.put(obj)
        for (i in 0 until arr.length()) {
            newArr.put(arr.getJSONObject(i))
        }

        val now = SystemClock.elapsedRealtime()
        p.edit()
            .putString("history_logs_json", newArr.toString())
            .putLong("acc_sot_ms", 0L)
            .putLong("acc_off_ms", 0L)
            .putLong("session_acc_ms", 0L)
            .putLong("session_start_elapsed", now)
            .putLong("last_state_elapsed", now)
            .putInt("start_pct", snap.currentPct)
            .putInt("last_pct", snap.currentPct)
            .putFloat("consumed_pct_acc", 0f)
            .putFloat("max_temp", snap.currentTempC)
            .putString("max_temp_time", nowFormatted(lang))
            .putString("max_temp_time_short", nowTimeOnly(lang))
            .putString("unplug_time_text", nowFormatted(lang))
            .putString("last_checkpoint_time", nowTimeOnly(lang))
            .apply()
    }

    @Synchronized
    fun setManualDeviceCycles(context: Context, userCycles: Double) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val currentAppCycles = p.getFloat("app_cycles_acc", 0f)
        p.edit()
            .putFloat("manual_device_cycles_base", userCycles.coerceAtLeast(0.0).toFloat())
            .putFloat("manual_device_cycles_anchor_app", currentAppCycles)
            .apply()
    }

    fun updateAlertSettings(
        context: Context,
        enabled: Boolean? = null,
        targetPct: Int? = null,
        mode: Int? = null,
        toneUri: String? = null,
        toneName: String? = null
    ) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val ed = p.edit()
        enabled?.let { ed.putBoolean("alert_enabled", it) }
        targetPct?.let {
            ed.putInt("alert_target_pct", it.coerceIn(80, 100))
            ed.putBoolean("alert_triggered_this_charge", false)
            ed.putBoolean("automation_triggered_this_charge", false)
        }
        mode?.let { ed.putInt("alert_mode", it) }
        toneUri?.let { ed.putString("alert_tone_uri", it) }
        toneName?.let { ed.putString("alert_tone_name", it) }
        ed.apply()
    }

    fun updateTempAlertSettings(
        context: Context,
        enabled: Boolean? = null,
        thresholdC: Float? = null,
        mode: Int? = null,
        toneUri: String? = null,
        toneName: String? = null
    ) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val ed = p.edit()
        enabled?.let {
            ed.putBoolean("temp_alert_enabled", it)
            if (it) ed.putBoolean("temp_alert_triggered_episode", false)
        }
        thresholdC?.let {
            ed.putFloat("temp_alert_threshold_c", it.coerceIn(10.0f, 70.0f))
            ed.putBoolean("temp_alert_triggered_episode", false)
        }
        mode?.let { ed.putInt("temp_alert_mode", it) }
        toneUri?.let { ed.putString("temp_alert_tone_uri", it) }
        toneName?.let { ed.putString("temp_alert_tone_name", it) }
        ed.apply()
    }

    fun updateAutomationSettings(
        context: Context,
        broadcastEnabled: Boolean? = null,
        smartPlugEnabled: Boolean? = null,
        smartPlugUrl: String? = null,
        smartPlugMethod: String? = null,
        smartPlugPayload: String? = null
    ) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val ed = p.edit()
        broadcastEnabled?.let {
            ed.putBoolean("automation_broadcast_enabled", it)
            ed.putBoolean("automation_triggered_this_charge", false)
        }
        smartPlugEnabled?.let {
            ed.putBoolean("smart_plug_enabled", it)
            ed.putBoolean("automation_triggered_this_charge", false)
        }
        smartPlugUrl?.let { ed.putString("smart_plug_url", it.trim()) }
        smartPlugMethod?.let { ed.putString("smart_plug_method", if (it.equals("GET", ignoreCase = true)) "GET" else "POST") }
        smartPlugPayload?.let { ed.putString("smart_plug_payload", it) }
        ed.apply()
    }

    fun setSmartPlugLastStatus(context: Context, status: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString("smart_plug_last_status", status).apply()
    }

    fun updateNotificationSettings(
        context: Context,
        showSot: Boolean? = null,
        showOff: Boolean? = null,
        showDeviceCycles: Boolean? = null,
        showAppCycles: Boolean? = null,
        showBatteryPct: Boolean? = null,
        showTemp: Boolean? = null
    ) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val ed = p.edit()
        showSot?.let { ed.putBoolean("notif_show_sot", it) }
        showOff?.let { ed.putBoolean("notif_show_off", it) }
        showDeviceCycles?.let { ed.putBoolean("notif_show_dev_cycles", it) }
        showAppCycles?.let { ed.putBoolean("notif_show_app_cycles", it) }
        showBatteryPct?.let { ed.putBoolean("notif_show_battery_pct", it) }
        showTemp?.let { ed.putBoolean("notif_show_temp", it) }
        ed.apply()
    }

    fun setHideUnsupportedTelemetry(context: Context, hide: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean("hide_unsupported_telemetry", hide).apply()
    }

    fun setHideWelcome(context: Context, hide: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean("hide_welcome", hide).commit()
    }

    fun computeHistoryStats(logs: List<SessionLogEntry>): HistoryStats {
        if (logs.isEmpty()) {
            return HistoryStats(0L, 0f, 0.0, 0)
        }
        var totalSot = 0L
        var totalTemp = 0.0
        var totalCycles = 0.0
        for (entry in logs) {
            totalSot += entry.sotMs.coerceAtLeast(0L)
            totalTemp += entry.maxTempC.toDouble()
            totalCycles += entry.consumedCycles.coerceAtLeast(0.0)
        }
        return HistoryStats(
            totalSotMs = totalSot,
            avgPeakTempC = (totalTemp / logs.size).toFloat(),
            totalConsumedCycles = totalCycles,
            sessionCount = logs.size
        )
    }

    data class ChargingSpeedAnalysis(
        val supported: Boolean,
        val tierCode: Int,
        val badgeAr: String,
        val badgeEn: String,
        val liveMa: Int?,
        val peakMa: Int?,
        val dropPct: Int,
        val throttleReasonCode: Int,
        val noteAr: String,
        val noteEn: String
    )

    fun analyzeChargingSpeed(snap: TrackerSnapshot): ChargingSpeedAnalysis {
        val rawLiveMa = snap.currentMa?.let { kotlin.math.abs(it) }?.takeIf { it >= 50 }
        val peakMa = snap.chargePeakCurrentMa ?: rawLiveMa

        if (!snap.isCharging) {
            return if (snap.currentMa != null) {
                ChargingSpeedAnalysis(
                    supported = true,
                    tierCode = 0,
                    badgeAr = "بانتظار الشاحن",
                    badgeEn = "Idle",
                    liveMa = snap.currentMa,
                    peakMa = null,
                    dropPct = 0,
                    throttleReasonCode = 0,
                    noteAr = "الحساس مدعوم على هذا الجهاز؛ وصّل الشاحن لقياس سرعة الشحن ورصد تباطؤ التيار لحظياً.",
                    noteEn = "Current sensor supported; plug in charger to measure charging speed and throttling."
                )
            } else {
                ChargingSpeedAnalysis(
                    supported = false,
                    tierCode = -1,
                    badgeAr = "غير مدعوم",
                    badgeEn = "Unsupported",
                    liveMa = null,
                    peakMa = null,
                    dropPct = 0,
                    throttleReasonCode = 0,
                    noteAr = "نظام الجهاز لا يمرّر قراءة التيار (mA) لتحديد سرعة الشحن أو تباطؤ التيار.",
                    noteEn = "Device ROM does not expose battery current (mA) for speed/throttling detection."
                )
            }
        }

        if (rawLiveMa == null && peakMa == null) {
            return ChargingSpeedAnalysis(
                supported = false,
                tierCode = -1,
                badgeAr = "غير مدعوم",
                badgeEn = "Unsupported",
                liveMa = null,
                peakMa = null,
                dropPct = 0,
                throttleReasonCode = 0,
                noteAr = "الشاحن متصل، لكن هذا النظام يحجب قراءة التيار الفعلي (mA) أثناء الشحن.",
                noteEn = "Charger connected, but this ROM blocks live current (mA) telemetry."
            )
        }

        val refMa = rawLiveMa ?: peakMa ?: 0
        val tierCode = when {
            refMa >= 3200 -> 3
            refMa >= 1800 -> 2
            else -> 1
        }
        val badgeAr = when (tierCode) {
            3 -> "شحن فائق السرعة"
            2 -> "شحن سريع"
            else -> "شحن قياسي"
        }
        val badgeEn = when (tierCode) {
            3 -> "Super Fast"
            2 -> "Fast Charging"
            else -> "Standard Charge"
        }

        val dropPct = if (peakMa != null && rawLiveMa != null && peakMa >= 800 && rawLiveMa < peakMa) {
            (((peakMa - rawLiveMa).toDouble() / peakMa.toDouble()) * 100.0).toInt().coerceIn(0, 99)
        } else {
            0
        }

        val nearTarget = (snap.alertEnabled && snap.currentPct >= (snap.alertTargetPct - 5)) || snap.currentPct >= 80
        val highTemp = snap.currentTempC >= 38.5f
        val isThrottled = dropPct >= 22

        val reasonCode = when {
            isThrottled && nearTarget && highTemp -> 3
            isThrottled && highTemp -> 2
            isThrottled && nearTarget -> 1
            isThrottled -> 1
            else -> 0
        }

        val noteAr = when {
            reasonCode == 3 -> "تباطؤ ملحوظ في التيار (-$dropPct% عن الذروة) بسبب ارتفاع الحرارة (${formatTemp(snap.currentTempC)}) والاقتراب من نسبة التوقف (${snap.currentPct}%)."
            reasonCode == 2 -> "تباطؤ حراري في التيار (-$dropPct% عن الذروة) لحماية البطارية عند ${formatTemp(snap.currentTempC)}."
            reasonCode == 1 -> "تباطؤ طبيعي في التيار (-$dropPct% عن الذروة) مع اقتراب الشحن من ${if (snap.alertEnabled) "${snap.alertTargetPct}%" else "الامتلاء"} (${snap.currentPct}%)."
            highTemp -> "حرارة البطارية مرتفعة نسبياً (${formatTemp(snap.currentTempC)})؛ قد يخفض النظام التيار تلقائياً للحماية."
            nearTarget -> "الشحن يقترب من الحد المستهدف (${snap.currentPct}%)؛ يبدأ النظام عادةً بتخفيف التيار تدريجياً."
            else -> "التيار مستقر دون تباطؤ ملحوظ أثناء مرحلة الشحن الحالية."
        }
        val noteEn = when {
            reasonCode == 3 -> "Notable current throttling (-$dropPct% from peak) due to elevated heat (${formatTemp(snap.currentTempC)}) and nearing target (${snap.currentPct}%)."
            reasonCode == 2 -> "Thermal current throttling (-$dropPct% from peak) protecting battery at ${formatTemp(snap.currentTempC)}."
            reasonCode == 1 -> "Normal current taper (-$dropPct% from peak) as charge nears ${if (snap.alertEnabled) "${snap.alertTargetPct}%" else "full"} (${snap.currentPct}%)."
            highTemp -> "Battery temperature is elevated (${formatTemp(snap.currentTempC)}); system may throttle current soon."
            nearTarget -> "Approaching target charge (${snap.currentPct}%); gradual current taper is expected."
            else -> "Charging current is steady with no significant throttling detected."
        }

        return ChargingSpeedAnalysis(
            supported = true,
            tierCode = tierCode,
            badgeAr = badgeAr,
            badgeEn = badgeEn,
            liveMa = rawLiveMa,
            peakMa = peakMa,
            dropPct = dropPct,
            throttleReasonCode = reasonCode,
            noteAr = noteAr,
            noteEn = noteEn
        )
    }

    fun computeBatteryAdvisor(snap: TrackerSnapshot): BatteryAdvisorReport {
        val completedCharges = snap.chargeSessions.filter { !it.isActive }
        val optimalStops = completedCharges.count { it.endPct in 75..88 }
        val fullStops = completedCharges.count { it.endPct >= 98 }
        val avgTemp = if (completedCharges.isNotEmpty()) {
            completedCharges.map { it.maxTempC.toDouble() }.average().toFloat()
        } else {
            snap.currentTempC
        }
        val deepCount = snap.deepDischargeCount
        val hold100Ms = snap.hold100DurationMs
        val hold100EpCount = snap.hold100EpisodesCount
        val hold100Mins = (hold100Ms / 60_000L).toInt()

        val tipsAr = mutableListOf<String>()
        val tipsEn = mutableListOf<String>()

        if (deepCount > 0) {
            tipsAr.add("تم رصد التفريغ دون 20% ($deepCount مرة)؛ يُفضّل إعادة الشحن قبل هبوط البطارية إلى المستويات الدنيا.")
            tipsEn.add("Detected drops below 20% ($deepCount times); try recharging before battery drops too low.")
        }
        if (hold100EpCount > 0 || hold100Mins >= 15) {
            tipsAr.add("البقاء عند 100% أثناء الشحن بلغ ${formatHms(hold100Ms)}؛ فصل الشاحن مبكراً يقلل إجهاد الجهد العالي.")
            tipsEn.add("Staying at 100% while plugged in reached ${formatHms(hold100Ms)}; unplugging sooner reduces high-voltage stress.")
        }

        if (completedCharges.isEmpty()) {
            if (tipsAr.isEmpty()) {
                tipsAr.add("أكمل جلسة شحن واحدة على الأقل ليبدأ المستشار بحساب التقييم الفعلي لعادات الشحن.")
                tipsEn.add("Complete at least one charging session so the advisor can compute your real habit score.")
            }
            if (!snap.alertEnabled || snap.alertTargetPct > 88) {
                tipsAr.add("يُنصح بتفعيل تنبيه وصول الشحن بين 80% و86% لتقليل إجهاد خلايا الليثيوم.")
                tipsEn.add("Enable Charge Target Alert between 80% and 86% to reduce lithium-ion wear.")
            }
            if (!snap.tempAlertEnabled) {
                tipsAr.add("فعّل تنبيه ارتفاع حرارة الشحن لحماية البطارية أثناء الشحن السريع.")
                tipsEn.add("Enable the charging heat alert to protect your battery during fast charging.")
            }
            return BatteryAdvisorReport(
                hasData = deepCount > 0 || hold100Ms > 0L,
                score = if (deepCount > 0 || hold100Ms > 0L) {
                    (85 - (deepCount * 6).coerceAtMost(24) - (hold100EpCount * 6).coerceAtMost(24)).coerceIn(40, 100)
                } else {
                    -1
                },
                level = if (deepCount > 0 || hold100Ms > 0L) 2 else -1,
                optimalStopsCount = 0,
                fullStopsCount = 0,
                deepDischargeCount = deepCount,
                hold100DurationMs = hold100Ms,
                hold100EpisodesCount = hold100EpCount,
                avgChargePeakTempC = avgTemp,
                totalAnalyzedCharges = 0,
                summaryAr = if (deepCount > 0 || hold100Ms > 0L)
                    "رصد مبدئي للجهد والتفريغ — أكمل جلسة شحن لتقييم أدق"
                else
                    "بانتظار أول جلسة شحن مكتملة لحساب التقييم",
                summaryEn = if (deepCount > 0 || hold100Ms > 0L)
                    "Initial discharge/100% hold telemetry — complete a charge for full score"
                else
                    "Waiting for your first completed charge to calculate score",
                tipsAr = tipsAr.take(3),
                tipsEn = tipsEn.take(3)
            )
        }

        var score = 82
        val total = completedCharges.size.toDouble()
        val optimalRatio = optimalStops / total
        val fullRatio = fullStops / total

        score += (optimalRatio * 14.0).toInt()
        score -= (fullRatio * 24.0).toInt()
        score -= (deepCount * 6).coerceAtMost(24)
        score -= (hold100EpCount * 6).coerceAtMost(24)

        when {
            avgTemp >= 41.0f -> score -= 18
            avgTemp >= 39.0f -> score -= 10
            avgTemp >= 37.5f -> score -= 4
            avgTemp <= 35.0f -> score += 6
        }

        if (snap.alertEnabled && snap.alertTargetPct <= 88) score += 4
        if (snap.tempAlertEnabled) score += 4

        if (fullStops > 0 && fullRatio >= 0.4) {
            tipsAr.add("تكرار الشحن حتى 100% ($fullStops من ${completedCharges.size} جلسات) يسرّع تآكل البطارية؛ حاول الفصل عند 80%–86%.")
            tipsEn.add("Frequent 100% charges ($fullStops of ${completedCharges.size} sessions) accelerate wear; aim to unplug at 80%–86%.")
        } else if (optimalStops > 0) {
            tipsAr.add("التزام ممتاز بإيقاف الشحن في النطاق الصحي 80%–86% ($optimalStops جلسات).")
            tipsEn.add("Great habit stopping charges in the healthy 80%–86% window ($optimalStops sessions).")
        }

        val tFmt = formatTemp(avgTemp)
        if (avgTemp >= 39.0f) {
            tipsAr.add("متوسط ذروة الحرارة أثناء الشحن مرتفع ($tFmt)؛ تجنّب الاستخدام الثقيل أو انزع الغطاء أثناء الشحن السريع.")
            tipsEn.add("Average peak charging temp is elevated ($tFmt); avoid heavy use or remove thick cases while fast charging.")
        } else {
            tipsAr.add("حرارة الشحن ضمن النطاق الآمن (متوسط الذروة $tFmt).")
            tipsEn.add("Charging temperatures are well controlled (avg peak $tFmt).")
        }

        if (!snap.tempAlertEnabled) {
            tipsAr.add("تفعيل تنبيه حرارة الشحن يضيف طبقة حماية فورية ضد السخونة المفاجئة.")
            tipsEn.add("Enabling the charging heat alert adds instant protection against unexpected thermal spikes.")
        } else if (!snap.smartPlugEnabled && !snap.broadcastEnabled) {
            tipsEn.add("يمكنك ربط التطبيق بمقبس ذكي أو MacroDroid من تبويب «الأتمتة والإعدادات» لفصل الشاحن تلقائياً عند ${snap.alertTargetPct}%.")
            tipsEn.add("Connect a smart plug or MacroDroid from the Automation tab to cut charger power at ${snap.alertTargetPct}%.")
        }

        val finalScore = score.coerceIn(35, 100)
        val level = when {
            finalScore >= 85 -> 3
            finalScore >= 70 -> 2
            finalScore >= 55 -> 1
            else -> 0
        }

        val summaryAr = when (level) {
            3 -> "ممتاز — سلوك شحن صحي يحافظ على عمر البطارية"
            2 -> "جيد جداً — أداء متوازن مع فرص تحسين بسيطة"
            1 -> "مقبول — يُنصح بتقليل الشحن الكامل ومراقبة الحرارة"
            else -> "يحتاج عناية — ارتفاع الحرارة أو التفريغ أو البقاء عند 100% يجهد الخلايا"
        }
        val summaryEn = when (level) {
            3 -> "Excellent — healthy charging habits preserving battery lifespan"
            2 -> "Very Good — solid habits with minor room to optimize"
            1 -> "Fair — consider reducing 100% charges and watching heat"
            else -> "Needs Care — heat, deep discharge, or 100% hold stressing cells"
        }

        return BatteryAdvisorReport(
            hasData = true,
            score = finalScore,
            level = level,
            optimalStopsCount = optimalStops,
            fullStopsCount = fullStops,
            deepDischargeCount = deepCount,
            hold100DurationMs = hold100Ms,
            hold100EpisodesCount = hold100EpCount,
            avgChargePeakTempC = avgTemp,
            totalAnalyzedCharges = completedCharges.size,
            summaryAr = summaryAr,
            summaryEn = summaryEn,
            tipsAr = tipsAr.take(3),
            tipsEn = tipsEn.take(3)
        )
    }

    @Synchronized
    fun getSnapshot(context: Context): TrackerSnapshot {
        syncScreenStateWithHardware(context)

        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val lang = getLanguage(context)
        val now = SystemClock.elapsedRealtime()
        val isScreenOn = p.getBoolean("is_screen_on", true)
        val lastElapsed = p.getLong("last_state_elapsed", now)
        val delta = safeElapsedDelta(now, lastElapsed)

        var sotMs = p.getLong("acc_sot_ms", 0L)
        var offMs = p.getLong("acc_off_ms", 0L)
        if (isScreenOn) sotMs += delta else offMs += delta

        val sessStart = p.getLong("session_start_elapsed", now)
        val sessAcc = p.getLong("session_acc_ms", 0L)
        val sessionElapsedMs = (sessAcc + safeElapsedDelta(now, sessStart)).coerceAtLeast(sotMs + offMs)

        val consumedPct = p.getFloat("consumed_pct_acc", 0f).toDouble()
        val drainRatePctPerHour = if (consumedPct > 0.0 && sessionElapsedMs >= 180_000L) {
            (consumedPct * 3_600_000.0) / sessionElapsedMs.toDouble()
        } else {
            null
        }
        val consumedSotPct = p.getFloat("consumed_sot_pct_acc", 0f).toDouble()
        val drainRateScreenOnPctPerHour = if (consumedSotPct > 0.0 && sotMs >= 180_000L) {
            (consumedSotPct * 3_600_000.0) / sotMs.toDouble()
        } else {
            null
        }
        val consumedOffPct = p.getFloat("consumed_off_pct_acc", 0f).toDouble()
        val drainRateScreenOffPctPerHour = if (consumedOffPct > 0.0 && offMs >= 180_000L) {
            (consumedOffPct * 3_600_000.0) / offMs.toDouble()
        } else {
            null
        }

        val consumedCycles = consumedPct / 100.0
        val appUsageCycles = p.getFloat("app_cycles_acc", 0f).toDouble()

        val sysCycles = readSystemBatteryCycles(context)
        val manualBase = p.getFloat("manual_device_cycles_base", 0f).toDouble()
        val manualAnchor = p.getFloat("manual_device_cycles_anchor_app", 0f).toDouble()
        val deltaSinceManual = (appUsageCycles - manualAnchor).coerceAtLeast(0.0)
        val deviceCyclesTotal = sysCycles?.toDouble() ?: (manualBase + deltaSinceManual)

        val logs = mutableListOf<SessionLogEntry>()
        val arr = JSONArray(p.getString("history_logs_json", "[]") ?: "[]")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            logs.add(
                SessionLogEntry(
                    id = o.optLong("id"),
                    timestamp = o.optString("timestamp"),
                    note = o.optString("note"),
                    sotMs = o.optLong("sotMs"),
                    offMs = o.optLong("offMs"),
                    consumedCycles = o.optDouble("consumedCycles"),
                    maxTempC = o.optDouble("maxTempC").toFloat(),
                    startPct = o.optInt("startPct"),
                    endPct = o.optInt("endPct")
                )
            )
        }

        val chargeSessionList = mutableListOf<ChargeSessionEntry>()
        val isChargingNow = p.getBoolean("is_charging", false)
        val csActiveNow = p.getBoolean("charge_session_active", false)
        val curPctNow = p.getInt("current_pct", 100)
        val curTempNow = p.getFloat("current_temp", 25.0f)
        val storedVoltage = p.getFloat("battery_voltage_v", 0f).toDouble().takeIf { it in 2.5..5.2 }
        val voltageV = readBatteryVoltageV(context) ?: storedVoltage
        val currentMa = readBatteryCurrentMa(context)
        val snapPeakCurrentMa: Int? = run {
            val liveAbs = currentMa?.let { kotlin.math.abs(it) } ?: 0
            val peak = maxOf(p.getInt("charge_peak_current_ma", 0), if (isChargingNow && liveAbs >= 150) liveAbs else 0)
            if (isChargingNow && peak >= 150) peak else null
        }
        val snapAvgCurrentMa: Int? = run {
            val sum = p.getLong("charge_current_sum_ma", 0L)
            val cnt = p.getInt("charge_current_samples", 0)
            if (isChargingNow && cnt > 0) (sum / cnt.toLong()).toInt() else null
        }
        val healthCode = p.getInt("battery_health_code", BatteryManager.BATTERY_HEALTH_GOOD)
        val pluggedType = p.getInt("battery_plugged_type", 0)

        if (isChargingNow && csActiveNow) {
            val csStartPct = p.getInt("charge_session_start_pct", curPctNow)
            val csStartElapsed = p.getLong("charge_session_start_elapsed", now)
            val csAccMs = p.getLong("charge_session_acc_ms", 0L)
            val elapsedChargeMs = csAccMs + safeElapsedDelta(now, csStartElapsed)
            val gained = (curPctNow - csStartPct).coerceAtLeast(0)
            val csMaxT = maxOf(p.getFloat("charge_session_max_temp", curTempNow), curTempNow)
            chargeSessionList.add(
                ChargeSessionEntry(
                    id = -1L,
                    timestamp = if (lang == LANG_AR) "جارية الآن" else "Charging now",
                    startPct = csStartPct,
                    endPct = curPctNow,
                    gainedPct = gained,
                    cycleImpact = gained / 100.0,
                    durationMs = elapsedChargeMs,
                    maxTempC = csMaxT,
                    isActive = true
                )
            )
        }

        val csArr = JSONArray(p.getString("charge_sessions_json", "[]") ?: "[]")
        for (i in 0 until csArr.length()) {
            val co = csArr.getJSONObject(i)
            chargeSessionList.add(
                ChargeSessionEntry(
                    id = co.optLong("id"),
                    timestamp = co.optString("timestamp"),
                    startPct = co.optInt("startPct"),
                    endPct = co.optInt("endPct"),
                    gainedPct = co.optInt("gainedPct"),
                    cycleImpact = co.optDouble("cycleImpact"),
                    durationMs = co.optLong("durationMs"),
                    maxTempC = co.optDouble("maxTempC").toFloat(),
                    isActive = false
                )
            )
        }

        val fallbackShort = nowTimeOnly(lang)
        val fallbackFull = nowFormatted(lang)
        val defaultToneLabel = if (lang == LANG_AR) "نغمة الإشعار الافتراضية" else "Default notification tone"
        val savedToneName = p.getString("alert_tone_name", "") ?: ""
        val savedTempToneName = p.getString("temp_alert_tone_name", "") ?: ""

        val parsedAlertEvents: List<AlertEventEntry> = run {
            val evArr = JSONArray(p.getString("alert_events_json", "[]") ?: "[]")
            val evList = mutableListOf<AlertEventEntry>()
            for (i in 0 until evArr.length()) {
                val o = evArr.getJSONObject(i)
                evList.add(
                    AlertEventEntry(
                        id = o.optLong("id", i.toLong()),
                        timestamp = o.optString("timestamp", ""),
                        type = o.optString("type", "INFO"),
                        batteryPct = o.optInt("batteryPct", 0),
                        tempC = o.optDouble("tempC", 25.0).toFloat(),
                        thresholdValue = o.optString("thresholdValue", ""),
                        titleAr = o.optString("titleAr", ""),
                        titleEn = o.optString("titleEn", "")
                    )
                )
            }
            evList
        }

        return TrackerSnapshot(
            language = lang,
            sotMs = sotMs,
            offMs = offMs,
            sessionElapsedMs = sessionElapsedMs,
            currentPct = curPctNow,
            startPct = p.getInt("start_pct", 100),
            deepDischargeCount = p.getInt("deep_discharge_count", 0),
            hold100DurationMs = p.getLong("hold_100_acc_ms", 0L) + run {
                val hLast = p.getLong("hold_100_last_elapsed", 0L)
                if (isChargingNow && curPctNow >= 100 && hLast > 0L) safeElapsedDelta(now, hLast) else 0L
            },
            hold100EpisodesCount = p.getInt("hold_100_episodes_count", 0),
            currentTempC = curTempNow,
            maxTempC = p.getFloat("max_temp", 25.0f),
            maxTempTime = p.getString("max_temp_time", fallbackFull) ?: fallbackFull,
            maxTempTimeShort = p.getString("max_temp_time_short", fallbackShort) ?: fallbackShort,
            unplugTimeText = p.getString("unplug_time_text", fallbackFull) ?: fallbackFull,
            isCharging = isChargingNow,
            voltageV = voltageV,
            currentMa = currentMa,
            chargePeakCurrentMa = snapPeakCurrentMa,
            chargeAvgCurrentMa = snapAvgCurrentMa,
            hideUnsupportedTelemetry = p.getBoolean("hide_unsupported_telemetry", false),
            healthCode = healthCode,
            pluggedType = pluggedType,
            drainRatePctPerHour = drainRatePctPerHour,
            drainRateScreenOnPctPerHour = drainRateScreenOnPctPerHour,
            drainRateScreenOffPctPerHour = drainRateScreenOffPctPerHour,
            consumedCycles = consumedCycles,
            appUsageCycles = appUsageCycles,
            systemCycles = sysCycles,
            manualDeviceCyclesBase = manualBase,
            deviceCyclesTotal = deviceCyclesTotal,
            alertEnabled = p.getBoolean("alert_enabled", false),
            alertTargetPct = p.getInt("alert_target_pct", 80).coerceIn(80, 100),
            alertMode = p.getInt("alert_mode", ALERT_MODE_TONE),
            alertToneUri = p.getString("alert_tone_uri", "") ?: "",
            alertToneName = savedToneName.ifEmpty { defaultToneLabel },
            tempAlertEnabled = p.getBoolean("temp_alert_enabled", false),
            tempAlertThresholdC = p.getFloat("temp_alert_threshold_c", 40.0f).coerceIn(10.0f, 70.0f),
            tempAlertMode = p.getInt("temp_alert_mode", ALERT_MODE_TONE_VIBRATE),
            tempAlertToneUri = p.getString("temp_alert_tone_uri", "") ?: "",
            tempAlertToneName = savedTempToneName.ifEmpty { defaultToneLabel },
            isChargeAlertRinging = p.getBoolean("charge_alert_ringing", false),
            isTempAlertRinging = p.getBoolean("temp_alert_ringing", false),
            broadcastEnabled = p.getBoolean("automation_broadcast_enabled", false),
            smartPlugEnabled = p.getBoolean("smart_plug_enabled", false),
            smartPlugUrl = p.getString("smart_plug_url", "") ?: "",
            smartPlugMethod = p.getString("smart_plug_method", "POST") ?: "POST",
            smartPlugPayload = p.getString("smart_plug_payload", DEFAULT_SMART_PLUG_PAYLOAD) ?: DEFAULT_SMART_PLUG_PAYLOAD,
            smartPlugLastStatus = p.getString("smart_plug_last_status", "") ?: "",
            lastCheckpointTimeText = p.getString("last_checkpoint_time", fallbackShort) ?: fallbackShort,
            notifShowSot = p.getBoolean("notif_show_sot", true),
            notifShowOff = p.getBoolean("notif_show_off", true),
            notifShowDeviceCycles = p.getBoolean("notif_show_dev_cycles", false),
            notifShowAppCycles = p.getBoolean("notif_show_app_cycles", true),
            notifShowBatteryPct = p.getBoolean("notif_show_battery_pct", true),
            notifShowTemp = p.getBoolean("notif_show_temp", true),
            hideWelcome = p.getBoolean("hide_welcome", false),
            historyLogs = logs,
            chargeSessions = chargeSessionList,
            alertEvents = parsedAlertEvents
        )
    }

    @Synchronized
    fun deleteSessionLog(context: Context, logId: Long) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val existingJson = p.getString("history_logs_json", "[]") ?: "[]"
        val arr = JSONArray(existingJson)
        val updatedArr = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optLong("id") != logId) {
                updatedArr.put(o)
            }
        }
        p.edit().putString("history_logs_json", updatedArr.toString()).apply()
    }
}
