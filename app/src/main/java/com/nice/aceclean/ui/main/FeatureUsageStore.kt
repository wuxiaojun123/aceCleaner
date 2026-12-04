package com.nice.aceclean.ui.main

import android.content.Context
import java.util.Calendar

/** Records actual result visits, rather than home clicks or permission prompts. */
internal object FeatureUsageStore {
    private const val PREFS_NAME = "feature_daily_usage"
    private const val LAST_JUNK_CLEANUP = "last_junk_cleanup"
    private const val RECENT_CLEANUP_MS = 10 * 60 * 1_000L

    fun markJunkCleanupCompleted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(LAST_JUNK_CLEANUP, System.currentTimeMillis())
            .apply()
    }

    fun recentCleanupRemainingMs(context: Context): Long {
        val lastCleanup = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(LAST_JUNK_CLEANUP, 0L)
        val elapsed = System.currentTimeMillis() - lastCleanup
        return if (lastCleanup > 0 && elapsed in 0 until RECENT_CLEANUP_MS) {
            RECENT_CLEANUP_MS - elapsed
        } else {
            0L
        }
    }

    fun markUsed(context: Context, feature: ScanFeature) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(feature.name, todayKey()).apply()
    }

    fun wasUsedToday(context: Context, feature: ScanFeature): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(feature.name, null) == todayKey()

    fun todayKey(): String = localDayKey(Calendar.getInstance())
}

internal fun localDayKey(calendar: Calendar): String =
    "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH)}-${calendar.get(Calendar.DAY_OF_MONTH)}"

internal enum class HomeFeatureBadgeState { PERMISSION_REQUIRED, UNUSED_TODAY, NONE }

internal fun homeFeatureBadgeState(
    hasPermission: Boolean,
    usedToday: Boolean,
    dailyReminder: Boolean,
): HomeFeatureBadgeState = when {
    !hasPermission -> HomeFeatureBadgeState.PERMISSION_REQUIRED
    dailyReminder && !usedToday -> HomeFeatureBadgeState.UNUSED_TODAY
    else -> HomeFeatureBadgeState.NONE
}
