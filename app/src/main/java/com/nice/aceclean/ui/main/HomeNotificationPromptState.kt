package com.nice.aceclean.ui.main

import android.content.Context
import java.util.Calendar

internal class HomeNotificationPromptState(context: Context) {
    private val preferences = context.getSharedPreferences("home_notification_prompt", Context.MODE_PRIVATE)
    private val firstInstallTime = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime

    fun beginSession(): Boolean {
        if (preferences.getBoolean(KEY_HOME_ENTERED, false)) return false
        preferences.edit().putBoolean(KEY_HOME_ENTERED, true).apply()
        return true
    }

    fun recordForegroundOpen(now: Long): Int {
        val today = dayKey(now)
        val previousCount = if (preferences.getInt(KEY_OPEN_DAY, 0) == today) {
            preferences.getInt(KEY_OPEN_COUNT, 0)
        } else {
            0
        }
        val count = previousCount + 1
        preferences.edit().putInt(KEY_OPEN_DAY, today).putInt(KEY_OPEN_COUNT, count).apply()
        return count
    }

    fun shouldShow(now: Long, firstFeatureReturn: Boolean, foregroundOpen: Int?): Boolean {
        val today = dayKey(now)
        if (preferences.getInt(KEY_SHOWN_DAY, 0) == today) return false
        val requiredOpen = if (dayKey(firstInstallTime) == today) 2 else 1
        return firstFeatureReturn || foregroundOpen == requiredOpen
    }

    fun recordShown(now: Long) {
        preferences.edit().putInt(KEY_SHOWN_DAY, dayKey(now)).apply()
    }

    private fun dayKey(time: Long): Int = Calendar.getInstance().apply {
        timeInMillis = time
    }.let { it.get(Calendar.YEAR) * 1_000 + it.get(Calendar.DAY_OF_YEAR) }

    private companion object {
        const val KEY_HOME_ENTERED = "home_entered"
        const val KEY_OPEN_DAY = "open_day"
        const val KEY_OPEN_COUNT = "open_count"
        const val KEY_SHOWN_DAY = "shown_day"
    }
}
