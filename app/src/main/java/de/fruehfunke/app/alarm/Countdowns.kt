package de.fruehfunke.app.alarm

import android.content.Context
import de.fruehfunke.app.data.Alarm
import de.fruehfunke.app.data.AlarmRepository
import de.fruehfunke.app.data.CountdownPrefs
import de.fruehfunke.app.data.CountdownSound
import de.fruehfunke.app.data.CountdownSoundKind

/** Countdown-Wecker anlegen und abbrechen – genutzt vom Dialog in der App und vom Countdown-Widget. */
object Countdowns {

    /** Feste Schnellwahl im Countdown-Widget (Minuten). */
    val WIDGET_PRESETS = listOf(3, 5, 10, 15, 30, 60)

    fun start(context: Context, minutes: Int, sound: CountdownSound = CountdownPrefs.sound(context)): Alarm {
        val at = System.currentTimeMillis() + minutes * 60_000L
        val z = AlarmScheduler.zoned(at)
        val saved = AlarmRepository.upsert(
            Alarm(
                hour = z.hour,
                minute = z.minute,
                exactAt = at,
                label = "Countdown " + label(minutes),
                rampSeconds = 10,
                ringtoneUri = if (sound.kind == CountdownSoundKind.TONE) sound.ringtoneUri else null,
                ringtoneTitle = if (sound.kind == CountdownSoundKind.TONE) sound.ringtoneTitle else null,
                streamUrl = if (sound.kind == CountdownSoundKind.RADIO) sound.streamUrl else null,
                streamName = if (sound.kind == CountdownSoundKind.RADIO) sound.streamName else null,
            )
        )
        AlarmScheduler.rescheduleAll(context)
        return saved
    }

    /** Bricht einen laufenden (oder gerade klingelnden) Countdown ab und löscht ihn. */
    fun cancel(context: Context, id: Int) = AlarmActions.stop(context, id)

    /** Laufende Countdowns mit ihrem Klingelzeitpunkt, der früheste zuerst. */
    fun running(alarms: List<Alarm>, now: Long = System.currentTimeMillis()): List<Pair<Alarm, Long>> =
        alarms.filter { it.isCountdown }
            .mapNotNull { a ->
                val t = if (a.snoozeUntil > now) a.snoozeUntil else a.exactAt.takeIf { a.enabled && it > now }
                t?.let { a to it }
            }
            .sortedBy { it.second }

    fun label(minutes: Int): String =
        if (minutes >= 60 && minutes % 60 == 0) "${minutes / 60} Std." else "$minutes Min."
}
