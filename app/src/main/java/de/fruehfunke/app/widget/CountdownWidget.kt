package de.fruehfunke.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import de.fruehfunke.app.R
import de.fruehfunke.app.alarm.Countdowns
import de.fruehfunke.app.data.Alarm
import de.fruehfunke.app.data.AlarmRepository
import de.fruehfunke.app.ui.MainActivity
import de.fruehfunke.app.util.TimeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Startbildschirm-Widget mit Schnellwahl-Tasten für Countdown-Wecker (3, 5, 10, 15, 30, 60 Min.).
 * Ein Tipp startet den Countdown sofort mit dem zuletzt im Countdown-Dialog gewählten Weckton.
 * Laufende Countdowns zählen live herunter und lassen sich mit ✕ abbrechen.
 */
class CountdownWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT = DpSize(110.dp, 48.dp)
        private val NORMAL = DpSize(180.dp, 110.dp)
        private val WIDE = DpSize(300.dp, 110.dp)

        suspend fun refresh(context: Context) {
            if (GlanceAppWidgetManager(context).getGlanceIds(CountdownWidget::class.java).isNotEmpty()) {
                CountdownWidget().updateAll(context)
            }
        }
    }

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, NORMAL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                val alarms by AlarmRepository.alarms.collectAsState()
                CountdownContent(alarms)
            }
        }
    }
}

class CountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()
}

private val MinutesKey = ActionParameters.Key<Int>("minutes")
private val AlarmIdKey = ActionParameters.Key<Int>("alarm_id")

/** Tipp auf eine Minuten-Taste: Countdown sofort starten. */
class StartCountdownAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val minutes = parameters[MinutesKey] ?: return
        val alarm = Countdowns.start(context, minutes)
        withContext(Dispatchers.Main) {
            Toast.makeText(
                context,
                "Countdown ${Countdowns.label(minutes)} – klingelt um ${TimeText.time(context, alarm.exactAt)}",
                Toast.LENGTH_SHORT,
            ).show()
        }
        CountdownWidget.refresh(context)
    }
}

/** Tipp auf ✕: laufenden Countdown abbrechen. */
class CancelCountdownAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[AlarmIdKey] ?: return
        Countdowns.cancel(context, id)
        withContext(Dispatchers.Main) {
            Toast.makeText(context, "Countdown abgebrochen", Toast.LENGTH_SHORT).show()
        }
        CountdownWidget.refresh(context)
    }
}

private fun openCountdownDialog(context: Context) = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(MainActivity.EXTRA_COUNTDOWN, true)
        .setData(Uri.parse("fruehfunke://countdown"))
)

@Composable
private fun CountdownContent(alarms: List<Alarm>) {
    val context = LocalContext.current
    val size = LocalSize.current
    val c = GlanceTheme.colors
    val compact = size.height < 100.dp
    val cols = if (size.width >= 300.dp) 6 else 3
    val presets = Countdowns.WIDGET_PRESETS
    val running = Countdowns.running(alarms)
    val presetRows = if (compact) 1 else (presets.size + cols - 1) / cols
    // Platz für weitere laufende Countdowns unter der Kopfzeile
    val extraRows = if (compact) 0 else
        ((size.height.value - 24f - 30f - presetRows * 46f) / 36f).toInt().coerceIn(0, 3)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(c.widgetBackground)
            .cornerRadius(24.dp)
            .padding(horizontal = 9.dp, vertical = if (compact) 4.dp else 10.dp)
            .clickable(openCountdownDialog(context)),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (!compact) {
            val first = running.firstOrNull()
            if (first == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = GlanceModifier.fillMaxWidth().height(30.dp).padding(horizontal = 4.dp),
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_timer),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(c.primary),
                        modifier = GlanceModifier.size(18.dp),
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    Text(
                        "Countdown",
                        style = TextStyle(color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Text("Andere ›", style = TextStyle(color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                }
            } else {
                RunningRow(first.first, first.second, big = true)
            }
            running.drop(1).take(extraRows).forEach { (alarm, t) -> RunningRow(alarm, t, big = false) }
            Spacer(GlanceModifier.height(4.dp))
        }

        presets.take(presetRows * cols).chunked(cols).forEach { row ->
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                row.forEach { m ->
                    Box(modifier = GlanceModifier.defaultWeight().height(46.dp).padding(3.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .background(c.primaryContainer)
                                .cornerRadius(20.dp)
                                .clickable(actionRunCallback<StartCountdownAction>(actionParametersOf(MinutesKey to m))),
                        ) {
                            Text(
                                Countdowns.label(m),
                                style = TextStyle(
                                    color = c.onPrimaryContainer,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Laufender Countdown: Restzeit (live), Klingelzeit, Abbrechen. */
@Composable
private fun RunningRow(alarm: Alarm, trigger: Long, big: Boolean) {
    val context = LocalContext.current
    val c = GlanceTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier.fillMaxWidth().height(if (big) 40.dp else 36.dp).padding(start = 4.dp),
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_timer),
            contentDescription = null,
            colorFilter = ColorFilter.tint(c.primary),
            modifier = GlanceModifier.size(if (big) 20.dp else 16.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        Chrono(trigger, c.primary, if (big) 26f else 18f)
        Spacer(GlanceModifier.width(8.dp))
        Text(
            buildString {
                append(if (alarm.snoozeUntil > System.currentTimeMillis()) "schlummert bis " else "um ")
                append(TimeText.time(context, trigger))
                if (alarm.usesRadio) append(" · Radio")
            },
            style = TextStyle(color = c.onSurfaceVariant, fontSize = 12.sp),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier
                .size(36.dp)
                .cornerRadius(18.dp)
                .clickable(actionRunCallback<CancelCountdownAction>(actionParametersOf(AlarmIdKey to alarm.id))),
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_close),
                contentDescription = "Countdown abbrechen",
                colorFilter = ColorFilter.tint(c.onSurfaceVariant),
                modifier = GlanceModifier.size(20.dp),
            )
        }
    }
}

/** Sekundengenaue Restzeit über einen Chronometer in RemoteViews – läuft ohne Widget-Aktualisierung weiter. */
@Composable
private fun Chrono(trigger: Long, color: ColorProvider, sizeSp: Float) {
    val context = LocalContext.current
    val base = SystemClock.elapsedRealtime() + (trigger - System.currentTimeMillis())
    val rv = RemoteViews(context.packageName, R.layout.widget_countdown_chrono).apply {
        setChronometer(R.id.countdown_chrono, base, null, true)
        setChronometerCountDown(R.id.countdown_chrono, true)
        setTextColor(R.id.countdown_chrono, color.getColor(context).toArgb())
        setTextViewTextSize(R.id.countdown_chrono, TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
    AndroidRemoteViews(rv)
}
