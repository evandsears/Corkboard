package com.corkboard.app.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.corkboard.app.MainActivity
import com.corkboard.app.R
import com.corkboard.app.data.repository.FirestoreProvider
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

enum class JournalCheckResult {
    JOURNALED,
    NOT_JOURNALED,
    UNVERIFIED
}

enum class ReminderClaimResult {
    CLAIMED,
    ALREADY_CLAIMED,
    FAILED
}

class DailyReminderWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val mode = NotificationPreferences.getReminderMode(context)
        if (mode == ReminderMode.OFF) {
            cancelReminderNotification(context)
            return Result.success()
        }

        val nowMillis = System.currentTimeMillis()
        val todayKey = formatLocalDateKey(nowMillis)

        when (mode) {
            ReminderMode.OFF -> return Result.success()
            ReminderMode.RANDOM -> {
                // Guard against WorkManager Doze/reboot deferral firing in the middle of the night
                if (!isWithinAwakeHours(nowMillis)) {
                    scheduleNext(context, forceReschedule = true, forTomorrowOnly = false)
                    return Result.success()
                }
            }
            ReminderMode.SCHEDULED -> {
                val scheduledHour = NotificationPreferences.getScheduledHour(context)
                val scheduledMinute = NotificationPreferences.getScheduledMinute(context)
                // If delayed hours past the user's chosen time (e.g., phone was off overnight),
                // skip the stale notification and schedule the next occurrence instead.
                if (!isWithinScheduledWindow(nowMillis, scheduledHour, scheduledMinute)) {
                    scheduleNext(context, forceReschedule = true, forTomorrowOnly = false)
                    return Result.success()
                }
            }
        }

        // 1. Check overall (local + live Firestore server) if the user has already posted today on any device
        when (checkUserJournaledToday(context)) {
            JournalCheckResult.JOURNALED -> {
                cancelReminderNotification(context)
                scheduleNext(context, forceReschedule = true, forTomorrowOnly = true)
                return Result.success()
            }
            JournalCheckResult.UNVERIFIED -> {
                // Do not blindly notify if offline/Doze prevented checking other devices' posts
                if (runAttemptCount < MAX_NETWORK_RETRIES) {
                    return Result.retry()
                }
                scheduleNext(context, forceReschedule = true, forTomorrowOnly = true)
                return Result.success()
            }
            JournalCheckResult.NOT_JOURNALED -> {
                // Continue to account-wide daily reminder claim
            }
        }

        // 2. Atomically claim today's reminder slot across all devices signed into this account
        when (claimDailyReminderSlot(context, todayKey)) {
            ReminderClaimResult.CLAIMED -> {
                showReminderNotification(context)
            }
            ReminderClaimResult.ALREADY_CLAIMED -> {
                // Another device already sent today's reminder — stay silent
                cancelReminderNotification(context)
            }
            ReminderClaimResult.FAILED -> {
                if (runAttemptCount < MAX_NETWORK_RETRIES) {
                    return Result.retry()
                }
                // Skip rather than risking duplicate reminders across devices
            }
        }

        // 3. Chain the next day's reminder
        scheduleNext(context, forceReschedule = true, forTomorrowOnly = true)
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "corkboard_reminders"
        const val LEGACY_WORK_NAME = "corkboard_daily_reminder"
        const val PREVIOUS_WORK_NAME = "corkboard_daily_reminder_v2"
        const val WORK_NAME = "corkboard_daily_reminder_v3"
        const val NOTIFICATION_ID = 1001

        const val FIELD_LAST_REMINDER_DATE = "lastReminderDate"
        const val FIELD_LAST_REMINDER_SENT_AT = "lastReminderSentAt"

        private const val PREFS_NAME = "corkboard_reminder_prefs"
        private const val KEY_LAST_JOURNALED_AT = "last_journaled_timestamp"
        private const val KEY_LAST_REMINDED_DATE = "last_reminded_date"
        private const val KEY_LAST_SCHEDULED_UID = "last_scheduled_uid"

        private const val MIN_DELAY_MILLIS = 60_000L // 1 minute minimum delay
        private const val SCHEDULED_EARLY_TOLERANCE_MINUTES = 15
        private const val SCHEDULED_LATE_TOLERANCE_MINUTES = 120
        private const val MAX_NETWORK_RETRIES = 3
        private const val RETRY_BACKOFF_MINUTES = 2L

        fun schedule(context: Context, forceReschedule: Boolean = false) {
            scheduleNext(
                context = context,
                forceReschedule = forceReschedule,
                forTomorrowOnly = false
            )
        }

        fun cancelAll(context: Context) {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(LEGACY_WORK_NAME)
            workManager.cancelUniqueWork(PREVIOUS_WORK_NAME)
            workManager.cancelUniqueWork(WORK_NAME)
            cancelReminderNotification(context)
        }

        internal fun scheduleNext(
            context: Context,
            forceReschedule: Boolean,
            forTomorrowOnly: Boolean
        ) {
            val workManager = WorkManager.getInstance(context)
            // Always clean up legacy / previous work requests
            workManager.cancelUniqueWork(LEGACY_WORK_NAME)
            workManager.cancelUniqueWork(PREVIOUS_WORK_NAME)

            val mode = NotificationPreferences.getReminderMode(context)
            if (mode == ReminderMode.OFF) {
                workManager.cancelUniqueWork(WORK_NAME)
                cancelReminderNotification(context)
                return
            }

            val currentUid = getCurrentUserId() ?: ""
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val previousUid = prefs.getString(KEY_LAST_SCHEDULED_UID, null)
            val shouldReplace = forceReschedule || previousUid != currentUid
            prefs.edit().putString(KEY_LAST_SCHEDULED_UID, currentUid).apply()

            val nowMillis = System.currentTimeMillis()
            val nextTriggerMillis = when (mode) {
                ReminderMode.OFF -> return
                ReminderMode.RANDOM -> {
                    val pushToTomorrow = forTomorrowOnly ||
                        hasJournaledTodayLocally(context) ||
                        hasRemindedTodayLocally(context, nowMillis)
                    calculateNextRandomTriggerMillis(
                        nowMillis = nowMillis,
                        forTomorrowOnly = pushToTomorrow
                    )
                }
                ReminderMode.SCHEDULED -> {
                    val hour = NotificationPreferences.getScheduledHour(context)
                    val minute = NotificationPreferences.getScheduledMinute(context)
                    calculateNextScheduledTriggerMillis(
                        nowMillis = nowMillis,
                        hour = hour,
                        minute = minute,
                        forTomorrowOnly = forTomorrowOnly
                    )
                }
            }

            val delayMillis = (nextTriggerMillis - nowMillis).coerceAtLeast(MIN_DELAY_MILLIS)
            val requestBuilder = OneTimeWorkRequestBuilder<DailyReminderWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, RETRY_BACKOFF_MINUTES, TimeUnit.MINUTES)

            // Require active network for signed-in users so the worker verifies Firestore server state
            // instead of firing stale/duplicate reminders across devices while offline.
            if (currentUid.isNotBlank()) {
                requestBuilder.setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
            }

            val workRequest = requestBuilder.build()
            val policy = if (shouldReplace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            workManager.enqueueUniqueWork(WORK_NAME, policy, workRequest)
        }

        /**
         * Returns true if [timestampMillis] falls within awake hours:
         * 8:00 AM (08:00) through 11:00 PM (23:00) inclusive.
         */
        fun isWithinAwakeHours(timestampMillis: Long): Boolean {
            val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
            val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val startMinute = NotificationPreferences.AWAKE_START_HOUR * 60
            val endMinute = NotificationPreferences.AWAKE_END_HOUR * 60
            return minuteOfDay in startMinute..endMinute
        }

        /**
         * Calculates the next random trigger timestamp within awake hours (8:00 AM – 11:00 PM).
         * If [forTomorrowOnly] is true (or if it is too close to / past 11:00 PM today),
         * picks a random minute between 8:00 AM and 11:00 PM tomorrow.
         */
        fun calculateNextRandomTriggerMillis(
            nowMillis: Long,
            forTomorrowOnly: Boolean = false,
            random: Random = Random.Default
        ): Long {
            val startMinute = NotificationPreferences.AWAKE_START_HOUR * 60 // 480 (8:00 AM)
            val endMinute = NotificationPreferences.AWAKE_END_HOUR * 60     // 1380 (11:00 PM)

            val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val currentMinuteOfDay = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)

            // Leave at least a 15-minute buffer if scheduling later today
            val earliestTodayMinute = maxOf(startMinute, currentMinuteOfDay + 15)

            val targetCal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val chosenMinute = if (!forTomorrowOnly && earliestTodayMinute <= endMinute) {
                if (earliestTodayMinute == endMinute) {
                    endMinute
                } else {
                    random.nextInt(earliestTodayMinute, endMinute + 1)
                }
            } else {
                targetCal.add(Calendar.DAY_OF_YEAR, 1)
                random.nextInt(startMinute, endMinute + 1)
            }

            targetCal.set(Calendar.HOUR_OF_DAY, chosenMinute / 60)
            targetCal.set(Calendar.MINUTE, chosenMinute % 60)
            return targetCal.timeInMillis
        }

        /**
         * Calculates the next trigger timestamp for a user-specified [hour]:[minute].
         * If [forTomorrowOnly] is true or the time has already passed today, schedules for tomorrow.
         */
        fun calculateNextScheduledTriggerMillis(
            nowMillis: Long,
            hour: Int,
            minute: Int,
            forTomorrowOnly: Boolean = false
        ): Long {
            val safeHour = hour.coerceIn(0, 23)
            val safeMinute = minute.coerceIn(0, 59)

            val targetCal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, safeHour)
                set(Calendar.MINUTE, safeMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            if (forTomorrowOnly || targetCal.timeInMillis <= nowMillis + MIN_DELAY_MILLIS) {
                targetCal.add(Calendar.DAY_OF_YEAR, 1)
            }

            return targetCal.timeInMillis
        }

        /**
         * Returns true if [nowMillis] is within [-15 min, +120 min] of the scheduled [hour]:[minute],
         * accounting for midnight wrap-around.
         */
        fun isWithinScheduledWindow(
            nowMillis: Long,
            hour: Int,
            minute: Int
        ): Boolean {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val targetMinute = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)

            // Signed delta in minutes, normalized to [-720, +720)
            var delta = nowMinute - targetMinute
            if (delta < -720) delta += 1440
            if (delta >= 720) delta -= 1440

            return delta in -SCHEDULED_EARLY_TOLERANCE_MINUTES..SCHEDULED_LATE_TOLERANCE_MINUTES
        }

        fun formatLocalDateKey(timestampMillis: Long): String {
            val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
            return String.format(
                Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        private fun getCurrentUserId(): String? {
            return try {
                FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        }

        fun recordJournaledToday(context: Context, timestamp: Long = System.currentTimeMillis()) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putLong(KEY_LAST_JOURNALED_AT, timestamp).apply()
            cancelReminderNotification(context)
        }

        fun clearJournaledToday(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().remove(KEY_LAST_JOURNALED_AT).apply()
        }

        fun recordRemindedTodayLocally(
            context: Context,
            dateKey: String = formatLocalDateKey(System.currentTimeMillis())
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_LAST_REMINDED_DATE, dateKey).apply()
        }

        fun hasRemindedTodayLocally(
            context: Context,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedDate = prefs.getString(KEY_LAST_REMINDED_DATE, null) ?: return false
            return savedDate == formatLocalDateKey(nowMillis)
        }

        fun clearLocalReminderState(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .remove(KEY_LAST_JOURNALED_AT)
                .remove(KEY_LAST_REMINDED_DATE)
                .remove(KEY_LAST_SCHEDULED_UID)
                .apply()
            cancelReminderNotification(context)
        }

        fun hasJournaledTodayLocally(context: Context): Boolean {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastTimestamp = prefs.getLong(KEY_LAST_JOURNALED_AT, 0L)
            if (lastTimestamp <= 0L) return false
            return isTimestampToday(lastTimestamp)
        }

        fun isTimestampToday(timestampMillis: Long): Boolean {
            if (timestampMillis <= 0L) return false
            val cal = Calendar.getInstance()
            val todayYear = cal.get(Calendar.YEAR)
            val todayDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

            val targetCal = Calendar.getInstance().apply {
                timeInMillis = timestampMillis
            }
            return targetCal.get(Calendar.YEAR) == todayYear &&
                   targetCal.get(Calendar.DAY_OF_YEAR) == todayDayOfYear
        }

        suspend fun checkUserJournaledToday(context: Context): JournalCheckResult {
            // 1. Fast local check (handles offline & demo mode)
            if (hasJournaledTodayLocally(context)) {
                return JournalCheckResult.JOURNALED
            }

            // 2. Live remote check via Firestore SERVER if authenticated (never trust stale local cache)
            val userId = getCurrentUserId() ?: return JournalCheckResult.NOT_JOURNALED

            return try {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val startOfDay = cal.time

                val snapshot = FirestoreProvider.instance
                    .collection("users")
                    .document(userId)
                    .collection("entries")
                    .whereGreaterThanOrEqualTo("createdAt", Timestamp(startOfDay))
                    .limit(1)
                    .get(Source.SERVER)
                    .await()

                if (!snapshot.isEmpty) {
                    recordJournaledToday(context)
                    JournalCheckResult.JOURNALED
                } else {
                    JournalCheckResult.NOT_JOURNALED
                }
            } catch (e: Exception) {
                android.util.Log.w("DailyReminderWorker", "Failed to verify today's entries from Firestore server: ${e.message}")
                JournalCheckResult.UNVERIFIED
            }
        }

        suspend fun hasUserJournaledToday(context: Context): Boolean {
            return checkUserJournaledToday(context) == JournalCheckResult.JOURNALED
        }

        /**
         * Atomically claims today's reminder slot on `users/{uid}` so at most one device
         * signed into the account fires a daily reminder per calendar day.
         */
        suspend fun claimDailyReminderSlot(
            context: Context,
            todayKey: String = formatLocalDateKey(System.currentTimeMillis())
        ): ReminderClaimResult {
            if (hasRemindedTodayLocally(context)) {
                return ReminderClaimResult.ALREADY_CLAIMED
            }

            val userId = getCurrentUserId()
            if (userId == null) {
                // Local-only / Guest mode
                recordRemindedTodayLocally(context, todayKey)
                return ReminderClaimResult.CLAIMED
            }

            return try {
                val firestore = FirestoreProvider.instance
                val userRef = firestore.collection("users").document(userId)

                val claimed = firestore.runTransaction { transaction ->
                    val snapshot = transaction.get(userRef)
                    val existingDate = snapshot.getString(FIELD_LAST_REMINDER_DATE)
                    if (existingDate == todayKey) {
                        false
                    } else {
                        transaction.set(
                            userRef,
                            mapOf(
                                FIELD_LAST_REMINDER_DATE to todayKey,
                                FIELD_LAST_REMINDER_SENT_AT to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                        true
                    }
                }.await()

                recordRemindedTodayLocally(context, todayKey)
                if (claimed) ReminderClaimResult.CLAIMED else ReminderClaimResult.ALREADY_CLAIMED
            } catch (e: Exception) {
                android.util.Log.w("DailyReminderWorker", "Failed to claim account-wide daily reminder slot: ${e.message}")
                ReminderClaimResult.FAILED
            }
        }

        fun cancelReminderNotification(context: Context) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(NOTIFICATION_ID)
        }

        private const val KEY_LAST_NUDGE_INDEX = "last_reminder_nudge_index"

        private val REMINDER_NUDGES: List<Pair<String, String>> = listOf(
            "Pin a thought before it floats away 📌" to "Got 30 seconds? Jot down one little moment from today.",
            "Quick vibe check ✨" to "How's today feeling so far? Drop a quick note on your board.",
            "Your corkboard has an open spot 🗒️" to "Anything funny, cozy, or worth remembering today?",
            "Tiny moment check-in ☕" to "Big day or quiet day — either way, future-you will love reading this.",
            "What's on your mind? 💭" to "Leave a quick sticky note for today before it slips by.",
            "Catch today in a sentence ✍️" to "You don't need a whole essay — even one line counts.",
            "Little snapshot of today? 📸" to "Write a quick thought or pin a favorite photo from today.",
            "Hey, how's your headspace? 🍃" to "Log your mood and a quick note to keep your streak cozy.",
            "Don't let today blur together 🌤️" to "What's one small thing that stood out today?",
            "Fresh sticky note ready 📝" to "Tap to pin whatever you're feeling right now.",
            "A quick hello from your journal 👋" to "Take a breather and jot down a quick memory from today.",
            "Mood of the day? 🎨" to "Drop a mood pill and a few words onto your corkboard.",
            "Save a tiny piece of today 🫙" to "Even the ordinary days make great memories later.",
            "Pause for a quick reflection 🌙" to "What made you smile, sigh, or think today?",
            "Your board misses you 📌" to "Pin a quick thought, win, or random observation from today.",
            "One minute for yourself 💛" to "Check in with how you're feeling and drop a quick entry.",
            "Today's highlight reel 🎞️" to "What's one detail from today you don't want to forget?",
            "Washi tape is ready 🎀" to "Stick a quick reflection onto your board before the day wraps up."
        )

        internal fun pickNextReminderNudge(context: Context): Pair<String, String> {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastIndex = prefs.getInt(KEY_LAST_NUDGE_INDEX, -1)
            val candidates = REMINDER_NUDGES.indices.filter { it != lastIndex }
            val nextIndex = candidates.random()
            prefs.edit().putInt(KEY_LAST_NUDGE_INDEX, nextIndex).apply()
            return REMINDER_NUDGES[nextIndex]
        }

        fun showReminderNotification(context: Context) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Daily Reflection Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Gentle daily prompts to record your micro-journal reflections"
                }
                notificationManager.createNotificationChannel(channel)
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val (title, body) = pickNextReminderNudge(context)

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_corkboard)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }
}
