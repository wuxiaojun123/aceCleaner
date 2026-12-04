package com.nice.aceclean.permission

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatActivity

internal object NotificationPermissionHistory {
    private const val PREFS = "post_notification_permission"
    private const val KEY_DECISION = "has_permission_decision"

    fun recordResult(activity: AppCompatActivity, granted: Boolean) {
        if (Build.VERSION.SDK_INT < 33) return
        val preferences = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (granted || activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            preferences.edit().putBoolean(KEY_DECISION, true).apply()
        }
    }

    fun requiresSettings(activity: AppCompatActivity): Boolean =
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DECISION, false) &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
}
