package de.fruehfunke.app.util

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Haptics {
    /** Vibrationsmotor des Geräts; VibratorManager gibt es erst ab Android 12. */
    fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)

    /** Als Wecker-Vibration abspielen, damit System-Einstellungen sie nicht unterdrücken. */
    fun vibrateAlarm(v: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    /** Deutlich spürbarer kurzer Impuls. */
    fun pulse(context: Context) {
        val v = vibrator(context) ?: return
        if (!v.hasVibrator()) return
        val effect = if (v.hasAmplitudeControl()) VibrationEffect.createOneShot(200, 255)
        else VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE)
        vibrateAlarm(v, effect)
    }

    fun available(context: Context): Boolean = vibrator(context)?.hasVibrator() == true
}
