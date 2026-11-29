package com.rakan.sottracker

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

object SmartAutomationManager {
    const val ACTION_CHARGE_TARGET_REACHED = "com.rakan.sottracker.ACTION_CHARGE_TARGET_REACHED"
    const val EXTRA_BATTERY_PCT = "battery_pct"
    const val EXTRA_TARGET_PCT = "target_pct"
    const val EXTRA_IS_CHARGING = "is_charging"
    const val EXTRA_TEMPERATURE_C = "temperature_c"
    const val EXTRA_TIMESTAMP = "timestamp"
    const val EXTRA_IS_TEST = "is_test"

    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun sendTargetReachedBroadcast(
        context: Context,
        batteryPct: Int,
        targetPct: Int,
        isCharging: Boolean,
        tempC: Float,
        isTest: Boolean = false
    ) {
        try {
            val intent = Intent(ACTION_CHARGE_TARGET_REACHED).apply {
                putExtra(EXTRA_BATTERY_PCT, batteryPct)
                putExtra(EXTRA_TARGET_PCT, targetPct)
                putExtra(EXTRA_IS_CHARGING, isCharging)
                putExtra(EXTRA_TEMPERATURE_C, tempC)
                putExtra(EXTRA_TIMESTAMP, System.currentTimeMillis())
                putExtra(EXTRA_IS_TEST, isTest)
                addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            }
            context.sendBroadcast(intent)
        } catch (_: Exception) {
        }
    }

    fun triggerSmartPlugWebhook(
        context: Context,
        rawUrl: String,
        method: String,
        rawPayload: String,
        batteryPct: Int,
        targetPct: Int,
        tempC: Float,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val trimmedUrl = rawUrl.trim()
        if (trimmedUrl.isEmpty() || (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://"))) {
            val lang = TrackerStore.getLanguage(context)
            val errMsg = if (lang == TrackerStore.LANG_AR)
                "رابط المقبس الذكي غير صالح (يجب أن يبدأ بـ http:// أو https://)"
            else
                "Invalid smart plug URL (must start with http:// or https://)"
            TrackerStore.setSmartPlugLastStatus(context, errMsg)
            onComplete?.let { cb -> mainHandler.post { cb(false, errMsg) } }
            return
        }

        val tempStr = String.format(Locale.US, "%.1f", tempC)
        val resolvedUrl = trimmedUrl
            .replace("{{pct}}", batteryPct.toString())
            .replace("{{target}}", targetPct.toString())
            .replace("{{temp}}", tempStr)

        val resolvedPayload = rawPayload
            .replace("{{pct}}", batteryPct.toString())
            .replace("{{target}}", targetPct.toString())
            .replace("{{temp}}", tempStr)

        val normalizedMethod = if (method.equals("GET", ignoreCase = true)) "GET" else "POST"
        val appContext = context.applicationContext

        networkExecutor.execute {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(resolvedUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = normalizedMethod
                    connectTimeout = 8000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "SOTTracker/3.37")
                    if (normalizedMethod == "POST") {
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }
                }

                if (normalizedMethod == "POST" && resolvedPayload.isNotBlank()) {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(resolvedPayload)
                        writer.flush()
                    }
                }

                val code = conn.responseCode
                val ok = code in 200..299
                val lang = TrackerStore.getLanguage(appContext)
                val timeStr = TrackerStore.nowTimeOnly(lang)
                val statusText = if (ok) {
                    if (lang == TrackerStore.LANG_AR) "تم الإرسال بنجاح (HTTP $code) • $timeStr"
                    else "Sent successfully (HTTP $code) • $timeStr"
                } else {
                    if (lang == TrackerStore.LANG_AR) "استجابة الخادم: HTTP $code • $timeStr"
                    else "Server response: HTTP $code • $timeStr"
                }
                TrackerStore.setSmartPlugLastStatus(appContext, statusText)
                onComplete?.let { cb -> mainHandler.post { cb(ok, statusText) } }
            } catch (e: Exception) {
                val lang = TrackerStore.getLanguage(appContext)
                val timeStr = TrackerStore.nowTimeOnly(lang)
                val shortErr = e.message?.take(60) ?: e.javaClass.simpleName
                val errText = if (lang == TrackerStore.LANG_AR)
                    "تعذر الاتصال ($shortErr) • $timeStr"
                else
                    "Connection failed ($shortErr) • $timeStr"
                TrackerStore.setSmartPlugLastStatus(appContext, errText)
                onComplete?.let { cb -> mainHandler.post { cb(false, errText) } }
            } finally {
                try {
                    conn?.disconnect()
                } catch (_: Exception) {
                }
            }
        }
    }
}
