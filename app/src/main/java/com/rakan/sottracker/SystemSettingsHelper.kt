package com.rakan.sottracker

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

object SystemSettingsHelper {

    fun openBackgroundActivitySettings(context: Context, isAr: Boolean) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val msg = if (isAr) "تعذر فتح إعدادات العمل في الخلفية" else "Unable to open background activity settings"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }
}
