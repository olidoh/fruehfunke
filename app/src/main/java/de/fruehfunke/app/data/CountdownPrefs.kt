package de.fruehfunke.app.data

import android.content.Context

/** Weckton-Auswahl für Countdown-Wecker. */
enum class CountdownSoundKind { STANDARD, TONE, RADIO }

data class CountdownSound(
    val kind: CountdownSoundKind = CountdownSoundKind.STANDARD,
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null,
    val streamUrl: String? = null,
    val streamName: String? = null,
)

/** Merkt sich die zuletzt genutzte Dauer und den Weckton des Countdown-Dialogs. */
object CountdownPrefs {
    private fun prefs(context: Context) = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("countdown", Context.MODE_PRIVATE)

    fun minutes(context: Context): Int = prefs(context).getInt("minutes", 15)

    fun sound(context: Context): CountdownSound {
        val p = prefs(context)
        val kind = runCatching { CountdownSoundKind.valueOf(p.getString("kind", null) ?: "") }
            .getOrDefault(CountdownSoundKind.STANDARD)
        return CountdownSound(
            kind = kind,
            ringtoneUri = p.getString("ringtoneUri", null),
            ringtoneTitle = p.getString("ringtoneTitle", null),
            streamUrl = p.getString("streamUrl", null),
            streamName = p.getString("streamName", null),
        )
    }

    fun save(context: Context, minutes: Int, sound: CountdownSound) {
        prefs(context).edit()
            .putInt("minutes", minutes)
            .putString("kind", sound.kind.name)
            .putString("ringtoneUri", sound.ringtoneUri)
            .putString("ringtoneTitle", sound.ringtoneTitle)
            .putString("streamUrl", sound.streamUrl)
            .putString("streamName", sound.streamName)
            .apply()
    }
}
