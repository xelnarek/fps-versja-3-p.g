package com.example.game.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile haptic feedback engine tuned for arcade arena combat.
 * Respects user toggle and supports API 24-37+ cleanly.
 */
class GameHaptics(context: Context) {
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(VibratorManager::class.java)
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    @Volatile var enabled: Boolean = true

    fun shotgunKick() = pulse(durationMs = 28L, amplitude = 175)

    fun daggerJump() = pulse(durationMs = 46L, amplitude = 225)

    fun homingShot() = pulse(durationMs = 16L, amplitude = 110)

    fun enemyKill(heavy: Boolean) {
        if (heavy) pulse(durationMs = 58L, amplitude = 240)
        else pulse(durationMs = 14L, amplitude = 95)
    }

    fun armorHit() = pulse(durationMs = 16L, amplitude = 115)

    fun critHit() = pulse(durationMs = 24L, amplitude = 215)

    fun gemCrack() = pulse(durationMs = 26L, amplitude = 185)

    fun grenadeLaunch() = pulse(durationMs = 42L, amplitude = 215)

    fun grenadeBlast(isCluster: Boolean) {
        if (isCluster) pulse(durationMs = 22L, amplitude = 155)
        else pulse(durationMs = 66L, amplitude = 250)
    }

    fun dash() = pulse(durationMs = 24L, amplitude = 135)

    fun chronoDodge() {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 26, 28, 72),
                        intArrayOf(0, 240, 0, 170),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0, 26, 28, 72), -1)
            }
        } catch (_: Exception) {
        }
    }

    fun centipedeSplit() {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 42, 32, 68),
                        intArrayOf(0, 210, 0, 255),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0, 42, 32, 68), -1)
            }
        } catch (_: Exception) {
        }
    }

    fun levelUp() {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 32, 40, 52, 35, 85),
                        intArrayOf(0, 140, 0, 195, 0, 255),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0, 32, 40, 52), -1)
            }
        } catch (_: Exception) {
        }
    }

    fun playerDeath() {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 110, 45, 160),
                        intArrayOf(0, 255, 0, 180),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(240L)
            }
        } catch (_: Exception) {
        }
    }

    private fun pulse(durationMs: Long, amplitude: Int) {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: Exception) {
        }
    }
}
