package rs.musicworld.android.engine

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** How a note hit feels when the game's own Vibration option is on. */
enum class HapticStyle(val label: String, val description: String) {
    OFF("Off", "No vibration, even when the game's Vibration option is on"),
    LIGHT("Light", "A short, soft tap on each hit"),
    STRONG("Strong", "A firm, full-power tap on each hit"),
    OLD_PHONE(
        "Old phone",
        "A rough, buzzy motor that winds up and trails off, like a 2000s feature phone",
    ),
}

fun Context.defaultVibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

/**
 * Old feature phones used a cheap eccentric-mass motor: it takes a moment to spin up, rattles
 * rather than taps, and keeps spinning briefly after power is cut. This approximates that with
 * a ramp, an uneven ~60 Hz on/off rattle, and a decaying tail.
 */
private val OLD_PHONE_TIMINGS = longArrayOf(0, 10, 8, 8, 8, 8, 8, 8, 8, 8, 12, 14)
private val OLD_PHONE_AMPLITUDES = intArrayOf(0, 90, 170, 255, 120, 255, 110, 255, 130, 230, 120, 50)

/** Plays one note-hit vibration in [style]. */
fun Vibrator.playHit(style: HapticStyle) {
    if (!hasVibrator()) return
    val effect = when (style) {
        HapticStyle.OFF -> return
        HapticStyle.LIGHT -> VibrationEffect.createOneShot(18L, 140)
        HapticStyle.STRONG -> VibrationEffect.createOneShot(30L, 255)
        HapticStyle.OLD_PHONE ->
            if (hasAmplitudeControl()) {
                VibrationEffect.createWaveform(OLD_PHONE_TIMINGS, OLD_PHONE_AMPLITUDES, -1)
            } else {
                // Without amplitude control the closest is a longer, full-power buzz.
                VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
    }
    vibrate(effect)
}
