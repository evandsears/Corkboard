package com.corkboard.app.util

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Unified, tactile-rich haptics manager for Corkboard.
 * Designed with modern haptic design best practices:
 * - Subtlety over volume (prevents buzz fatigue)
 * - Crisp physical metaphors (springs, detents, heartbeats, vault locks)
 * - User and system preference awareness
 * - Safe debounce to prevent motor queue stacking
 */
object CorkboardHaptics {

    private const val PREFS_NAME = "corkboard_prefs"
    private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
    private const val MIN_INTERVAL_MS = 30L

    private var lastHapticTimestamp = 0L

    @Volatile
    private var cachedHapticsEnabled: Boolean? = null

    @Volatile
    private var cachedVibrator: Vibrator? = null

    @Volatile
    private var vibratorResolved = false

    fun isHapticsEnabled(context: Context): Boolean {
        cachedHapticsEnabled?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true)
        cachedHapticsEnabled = enabled
        return enabled
    }

    fun setHapticsEnabled(context: Context, enabled: Boolean) {
        cachedHapticsEnabled = enabled
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, enabled).apply()
    }

    private fun canPlayHaptic(context: Context): Boolean {
        if (!isHapticsEnabled(context)) return false

        // Throttle rapid repeated triggers BEFORE making any system binder calls
        val now = SystemClock.uptimeMillis()
        if (now - lastHapticTimestamp < MIN_INTERVAL_MS) {
            return false
        }

        // Respect system setting (e.g. if the user disabled haptic feedback in Android settings)
        try {
            @Suppress("DEPRECATION")
            val systemEnabled = Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
            if (!systemEnabled) return false
        } catch (_: Throwable) {
            // Fail open if system setting cannot be queried
        }

        lastHapticTimestamp = now
        return true
    }

    private fun getVibrator(context: Context): Vibrator? {
        if (vibratorResolved) return cachedVibrator
        val appContext = context.applicationContext
        val resolved = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
        cachedVibrator = resolved
        vibratorResolved = true
        return resolved
    }

    /**
     * Tier 1+: Hefty Tab Switch
     * Distinct, punchy tactile notch feeling like a solid physical selector switch.
     */
    fun tabTick(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createOneShot(22, 180))
        }
    }

    /**
     * Tier 1: Donut Chart Slice Selection / Scrubbing
     * Lightest tactile detent when changing slice selection.
     */
    fun sliceTick(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.5f)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createOneShot(8, 50))
        }
    }

    /**
     * Tier 2: The Heartbeat Pop (Favoriting / Liking an Entry)
     * Playful double-pulse timed to match the M3 bouncy heart scale animation.
     */
    fun likePop(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null &&
            vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_TICK,
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
            )
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.4f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.75f, 40)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            // Precise waveform: 12ms pulse, 35ms rest, 22ms rounder pulse
            val timings = longArrayOf(0, 12, 35, 22)
            val amplitudes = intArrayOf(0, 90, 0, 190)
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    /**
     * Tier 1: Unfavoriting / Removing Favorite
     * Single muted click, not celebratory.
     */
    fun unlikeClick(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createOneShot(10, 70))
        }
    }

    /**
     * Tier 2: Chart Settle Snap ("Vault Lock")
     * Fired when the donut chart's entrance spring animation completes and settles at 100%.
     */
    fun chartSettledSnap(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.65f)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createOneShot(15, 120))
        }
    }

    /**
     * Tier 2: FAB Tap (Crisp click on + button)
     */
    fun fabClick(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createOneShot(14, 110))
        }
    }

    /**
     * Tier 3: Journal Entry Saved / Posted
     * Physical wax seal / note stamp confirmation.
     */
    fun entrySaved(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null &&
            vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_TICK,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            )
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.5f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 60)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            val timings = longArrayOf(0, 12, 50, 20)
            val amplitudes = intArrayOf(0, 100, 0, 180)
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    /**
     * Tier 2+: Pull-Down Threshold Detent (Peeling Feed down to reveal Stats)
     * Crisp mechanical latch click right as the user crosses the reveal threshold.
     */
    fun pullThresholdClick(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null &&
            vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            )
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.55f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 22)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            val timings = longArrayOf(0, 10, 18, 18)
            val amplitudes = intArrayOf(0, 95, 0, 210)
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    /**
     * Tier 2: Stats Sheet Settle Snap (Releasing to open or tucking Stats back away)
     */
    fun statsDrawerSnap(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && vibrator != null &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.7f)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
        ) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.75f)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createOneShot(16, 150))
        }
    }

    /**
     * Tier 4: Warning / Destructive (Opening delete dialog or deleting)
     */
    fun warningThud(context: Context, view: View? = null) {
        if (!canPlayHaptic(context)) return
        val vibrator = getVibrator(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator != null) {
            vibrator.vibrate(VibrationEffect.createOneShot(35, 230))
        }
    }
}
