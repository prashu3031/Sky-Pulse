package com.example.weather.ui.haptics

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/**
 * Native Android tactile haptic feedback controller for SkyPulse scroll wheels,
 * pickers, sliders, calendar navigation, and segmented controls.
 *
 * Uses View.performHapticFeedback for subtle UI touches and VibrationEffect via
 * the system Vibrator for strong, crisp rotary wheel detents on the Moon & Astronomy dial.
 */
class SkyPulseHapticsController(
    private val view: View?,
    var enabled: Boolean = true
) {
    private var lastTickMs: Long = 0L
    private var lastMilestoneMs: Long = 0L
    private var lastConfirmMs: Long = 0L
    private var lastWheelDetentMs: Long = 0L
    private var lastWheelDaySnapMs: Long = 0L

    private val vibrator: Vibrator? by lazy {
        val ctx = view?.context ?: return@lazy null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    /**
     * Subtle mechanical selection tick as the user moves across a single item
     * (e.g., hourly forecast column, slider notch).
     */
    fun tick() {
        val targetView = view ?: return
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastTickMs < 36L) return
        lastTickMs = now
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        runCatching { targetView.performHapticFeedback(constant) }
    }

    /**
     * Slightly stronger tactile click when crossing an important milestone or snapping
     * (e.g., Prev/Next month).
     */
    fun milestone() {
        val targetView = view ?: return
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastMilestoneMs < 70L) return
        lastMilestoneMs = now
        val constant = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                HapticFeedbackConstants.SEGMENT_TICK
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                HapticFeedbackConstants.GESTURE_START
            else ->
                HapticFeedbackConstants.CONTEXT_CLICK
        }
        runCatching { targetView.performHapticFeedback(constant) }
    }

    /**
     * Crisp confirmation feedback when a user finalizes a selection
     * (e.g., unit switch, theme change, city selection, calendar date pick).
     */
    fun confirm() {
        val targetView = view ?: return
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastConfirmMs < 60L) return
        lastConfirmMs = now
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        runCatching { targetView.performHapticFeedback(constant) }
    }

    /**
     * Strong, punchy mechanical detent for each tick on the Moon & Astronomy scroll wheel,
     * mimicking the crisp ratchet feel of a physical dial.
     */
    fun wheelDetent() {
        val targetView = view ?: return
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastWheelDetentMs < 28L) return
        lastWheelDetentMs = now

        val vib = vibrator
        if (vib != null && vib.hasVibrator()) {
            val fired = runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) -> {
                        vib.vibrate(
                            VibrationEffect.startComposition()
                                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f)
                                .compose()
                        )
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amp = if (vib.hasAmplitudeControl()) 225 else VibrationEffect.DEFAULT_AMPLITUDE
                        vib.vibrate(VibrationEffect.createOneShot(18L, amp))
                    }
                    else -> return@runCatching false
                }
                true
            }.getOrDefault(false)
            if (fired) return
        }

        runCatching {
            targetView.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
    }

    /**
     * Extra-strong solid click when the Moon & Astronomy scroll wheel crosses a midnight
     * day boundary (TODAY / TOMORROW / next calendar day).
     */
    fun wheelDaySnap() {
        val targetView = view ?: return
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastWheelDaySnapMs < 48L) return
        lastWheelDaySnapMs = now
        lastWheelDetentMs = now

        val vib = vibrator
        if (vib != null && vib.hasVibrator()) {
            val fired = runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        vib.areAllPrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_THUD,
                            VibrationEffect.Composition.PRIMITIVE_CLICK
                        ) -> {
                        vib.vibrate(
                            VibrationEffect.startComposition()
                                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 18)
                                .compose()
                        )
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) -> {
                        vib.vibrate(
                            VibrationEffect.startComposition()
                                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 24)
                                .compose()
                        )
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amp = if (vib.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE
                        vib.vibrate(VibrationEffect.createOneShot(28L, amp))
                    }
                    else -> return@runCatching false
                }
                true
            }.getOrDefault(false)
            if (fired) return
        }

        runCatching {
            targetView.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
    }

    /**
     * Firm settle click when a scroll-wheel fling glides to rest.
     */
    fun wheelSettle() {
        val targetView = view ?: return
        if (!enabled) return
        val vib = vibrator
        if (vib != null && vib.hasVibrator()) {
            val fired = runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) -> {
                        vib.vibrate(
                            VibrationEffect.startComposition()
                                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                                .compose()
                        )
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amp = if (vib.hasAmplitudeControl()) 245 else VibrationEffect.DEFAULT_AMPLITUDE
                        vib.vibrate(VibrationEffect.createOneShot(22L, amp))
                    }
                    else -> return@runCatching false
                }
                true
            }.getOrDefault(false)
            if (fired) return
        }
        runCatching {
            targetView.performHapticFeedback(
                HapticFeedbackConstants.VIRTUAL_KEY,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
    }
}

val LocalSkyPulseHaptics = staticCompositionLocalOf {
    SkyPulseHapticsController(view = null, enabled = false)
}

@Composable
fun ProvideSkyPulseHaptics(
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val controller = remember(view) { SkyPulseHapticsController(view = view, enabled = enabled) }
    controller.enabled = enabled
    CompositionLocalProvider(LocalSkyPulseHaptics provides controller) {
        content()
    }
}
