package de.fruehfunke.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Zeichnet das Frühfunke-Widget zu jeder vollen Minute neu, damit die Restzeit
 * („in 10 Std. 46 Min.“) stimmt. Der Wecker weckt das Gerät dafür nicht auf (RTC):
 * bei ausgeschaltetem Bildschirm kommt die Aktualisierung beim nächsten Einschalten.
 * Läuft nur, solange mindestens ein Frühfunke-Widget auf dem Startbildschirm liegt.
 * Bei „Standort automatisch“ frischt derselbe Takt bei eingeschaltetem Display auch Standort und Wetter auf.
 */
object WidgetTicker {
    private fun intent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, WidgetTickReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val nextMinute = (now / 60_000L + 1) * 60_000L + 300L
        val pi = intent(context)
        runCatching {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExact(AlarmManager.RTC, nextMinute, pi)
            } else {
                am.setWindow(AlarmManager.RTC, nextMinute, 15_000L, pi)
            }
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(intent(context))
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                FruehfunkeWidget.refresh(app) // plant dabei die nächste Minute ein
                // Standort/Wetter (höchstens alle 15 Min.); ändert sich etwas, zeichnet die App das Widget neu
                runCatching { de.fruehfunke.app.util.WeatherLocation.autoUpdate(app) }
            } finally {
                pending.finish()
            }
        }
    }
}
