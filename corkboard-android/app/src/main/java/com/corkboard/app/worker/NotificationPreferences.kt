package com.corkboard.app.worker

import android.content.Context

enum class ReminderMode(val title: String) {
    OFF("Off"),
    RANDOM("Random"),
    SCHEDULED("Set Time")
}

object NotificationPreferences {
    private const val PREFS_NAME = "corkboard_reminder_prefs"
    private const val KEY_REMINDER_MODE = "reminder_mode"
    private const val KEY_SCHEDULED_HOUR = "reminder_scheduled_hour"
    private const val KEY_SCHEDULED_MINUTE = "reminder_scheduled_minute"

    const val DEFAULT_SCHEDULED_HOUR = 20 // 8:00 PM
    const val DEFAULT_SCHEDULED_MINUTE = 0

    // Awake hours window for random reminders: 8:00 AM to 11:00 PM
    const val AWAKE_START_HOUR = 8
    const val AWAKE_END_HOUR = 23

    fun getReminderMode(context: Context): ReminderMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val value = prefs.getString(KEY_REMINDER_MODE, ReminderMode.RANDOM.name)
        return try {
            ReminderMode.valueOf(value ?: ReminderMode.RANDOM.name)
        } catch (_: Exception) {
            ReminderMode.RANDOM
        }
    }

    fun setReminderMode(context: Context, mode: ReminderMode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_REMINDER_MODE, mode.name).apply()
    }

    fun getScheduledHour(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_SCHEDULED_HOUR, DEFAULT_SCHEDULED_HOUR).coerceIn(0, 23)
    }

    fun getScheduledMinute(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_SCHEDULED_MINUTE, DEFAULT_SCHEDULED_MINUTE).coerceIn(0, 59)
    }

    fun setScheduledTime(context: Context, hour: Int, minute: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_SCHEDULED_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_SCHEDULED_MINUTE, minute.coerceIn(0, 59))
            .apply()
    }
}
