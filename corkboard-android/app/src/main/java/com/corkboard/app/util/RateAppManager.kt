package com.corkboard.app.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.play.core.review.ReviewManagerFactory
import kotlin.random.Random

object RateAppManager {
    private const val PREFS_NAME = "corkboard_rating_prefs"
    private const val KEY_ALREADY_RATED = "already_rated"
    private const val KEY_DONT_ASK_AGAIN = "dont_ask_again"
    private const val KEY_LAST_PROMPT_TIME = "last_prompt_time"

    // 7-day cooldown between prompts if user dismisses with "Maybe later"
    private const val COOLDOWN_MS = 7 * 24 * 60 * 60 * 1000L

    /**
     * Determines whether to show the rating sheet.
     * Requires:
     * - User has not already rated
     * - User has not selected "Don't ask again"
     * - User has created at least 2 entries (meaningful engagement)
     * - At least 7 days have passed since the last prompt
     * - Random roll succeeds based on chancePercent (e.g. 33%)
     */
    fun shouldShowPrompt(context: Context, totalEntries: Int, chancePercent: Int = 33): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (prefs.getBoolean(KEY_ALREADY_RATED, false) || prefs.getBoolean(KEY_DONT_ASK_AGAIN, false)) {
            return false
        }

        if (totalEntries < 2) return false

        val lastPrompt = prefs.getLong(KEY_LAST_PROMPT_TIME, 0L)
        val now = System.currentTimeMillis()
        if (now - lastPrompt < COOLDOWN_MS) return false

        return Random.nextInt(100) < chancePercent
    }

    fun onPromptShown(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_PROMPT_TIME, System.currentTimeMillis())
            .apply()
    }

    fun markAsRated(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ALREADY_RATED, true)
            .apply()
    }

    fun markDontAskAgain(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DONT_ASK_AGAIN, true)
            .apply()
    }

    /**
     * Launches Google Play's native In-App Review sheet.
     * Falls back to opening the Play Store listing if the review flow cannot be requested
     * (e.g. on devices without Google Play or sideloaded builds).
     */
    fun launchInAppReview(activity: Activity, fallbackToStore: Boolean = true) {
        val manager = ReviewManagerFactory.create(activity)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            if (task.isSuccessful) {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    manager.launchReviewFlow(activity, task.result)
                }
            } else if (fallbackToStore) {
                openPlayStore(activity)
            }
        }
    }

    fun openPlayStore(context: Context) {
        val packageName = context.packageName
        try {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
            context.startActivity(marketIntent)
        } catch (e: ActivityNotFoundException) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
        }
    }
}
