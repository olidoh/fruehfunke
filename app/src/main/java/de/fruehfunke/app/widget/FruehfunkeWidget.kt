package de.fruehfunke.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import de.fruehfunke.app.R
import de.fruehfunke.app.alarm.AlarmScheduler
import de.fruehfunke.app.data.Alarm
import de.fruehfunke.app.data.AlarmRepository
import de.fruehfunke.app.data.AppSettings
import de.fruehfunke.app.ui.MainActivity
import de.fruehfunke.app.util.TimeText
import de.fruehfunke.app.util.Weather
import kotlin.math.roundToInt

/** Startbildschirm-Widget: nächster Wecker, Wetter und die folgenden Weckzeiten. */
class FruehfunkeWidget : GlanceAppWidget() {

    companion object {
        private val SMALL = DpSize(110.dp, 48.dp)
        private val MEDIUM = DpSize(180.dp, 110.dp)
        private val LARGE = DpSize(250.dp, 200.dp)
        // breite Widgets (ab ca. 4 Spalten): zweispaltige Aufteilung
        private val WIDE = DpSize(300.dp, 100.dp)
        private val WIDE_TALL = DpSize(300.dp, 200.dp)
        private val WIDE_XL = DpSize(300.dp, 280.dp)

        /** Alle Widgets neu zeichnen – nach jeder Änderung an Weckern oder Wetter und jede Minute. */
        suspend fun refresh(context: Context) {
            if (GlanceAppWidgetManager(context).getGlanceIds(FruehfunkeWidget::class.java).isNotEmpty()) {
                FruehfunkeWidget().updateAll(context)
                WidgetTicker.schedule(context)
            } else {
                WidgetTicker.cancel(context)
            }
        }
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE, WIDE, WIDE_TALL, WIDE_XL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                val alarms by AlarmRepository.alarms.collectAsState()
                val weather by Weather.latest.collectAsState()
                val settings by AppSettings.state.collectAsState()
                WidgetContent(
                    alarms = alarms,
                    weather = weather?.takeIf {
                        it.place == settings.weatherName && System.currentTimeMillis() - it.fetchedAt < 3 * 60 * 60_000L
                    },
                    // Knopf nur bei „Standort per Knopf“ – oder wenn die Automatik keine Hintergrund-Freigabe hat
                    useLocation = settings.weatherUseLocation &&
                        (!settings.weatherLocationAuto || !de.fruehfunke.app.util.WeatherLocation.backgroundPermitted(context)),
                )
            }
        }
    }
}

class FruehfunkeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FruehfunkeWidget()

    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetTicker.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetTicker.cancel(context)
    }
}

private fun openApp(context: Context, editId: Int? = null) = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .apply { if (editId != null) putExtra(MainActivity.EXTRA_EDIT_ALARM, editId) }
        // eindeutige Daten, damit jede Zeile ihren eigenen Klick bekommt
        .setData(android.net.Uri.parse("fruehfunke://widget/" + (editId ?: 0)))
)

@Composable
private fun WidgetContent(alarms: List<Alarm>, weather: Weather.Report?, useLocation: Boolean) {
    val context = LocalContext.current
    val size = LocalSize.current
    val now = System.currentTimeMillis()
    val zNow = AlarmScheduler.zoned(now)
    val upcoming = alarms
        .mapNotNull { a -> AlarmScheduler.nextTrigger(a, zNow)?.let { a to it } }
        .sortedBy { it.second }
    val next = upcoming.firstOrNull()
    val later = upcoming.drop(1)
    val c = GlanceTheme.colors
    val compact = size.height < 100.dp
    // Ab ca. 300 dp Breite zwei Spalten: links der nächste Wecker, rechts „Danach“ oder großes Wetter
    val twoColumns = !compact && size.width >= 300.dp

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(c.widgetBackground)
            .cornerRadius(24.dp)
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 14.dp)
            .clickable(openApp(context)),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (compact) {
            CompactRow(next, now)
            return@Column
        }
        if (twoColumns) {
            Row(modifier = GlanceModifier.fillMaxSize()) {
                Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                    Header(next != null)
                    Spacer(GlanceModifier.height(4.dp))
                    NextAlarm(next, now, wide = true)
                    // Wetter links nur, wenn rechts die folgenden Wecker stehen
                    if (later.isNotEmpty() && weather != null) WeatherLine(weather, useLocation)
                }
                Spacer(GlanceModifier.width(16.dp))
                Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                    if (later.isNotEmpty()) {
                        Text(
                            "Danach",
                            style = TextStyle(color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        val rows = ((size.height.value - 34f) / 26f).toInt().coerceIn(1, 6)
                        LaterRows(later.take(rows), now, rowPadding = 2.dp)
                    } else if (weather != null) {
                        BigWeather(weather, useLocation)
                    }
                }
            }
            return@Column
        }

        Header(next != null)
        Spacer(GlanceModifier.height(4.dp))
        NextAlarm(next, now, wide = size.width >= 250.dp)
        if (weather != null) WeatherLine(weather, useLocation)

        if (size.height >= 180.dp && later.isNotEmpty()) {
            Spacer(GlanceModifier.height(10.dp))
            Text("Danach", style = TextStyle(color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            val rows = ((size.height.value - 150f) / 34f).toInt().coerceIn(1, 5)
            LaterRows(later.take(rows), now, rowPadding = 4.dp)
        }
    }
}

/** 2×1: Symbol, Uhrzeit, Restzeit (und bei Platz der Tag) in einer Zeile. */
@Composable
private fun CompactRow(next: Pair<Alarm, Long>?, now: Long) {
    val context = LocalContext.current
    val size = LocalSize.current
    val c = GlanceTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        Image(
            provider = ImageProvider(R.drawable.ic_notification),
            contentDescription = null,
            colorFilter = ColorFilter.tint(c.primary),
            modifier = GlanceModifier.size(22.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        if (next != null) {
            Text(
                TimeText.time(context, next.second),
                style = TextStyle(color = c.primary, fontSize = 24.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.width(8.dp))
            Remaining(next.second, now, c.onSurfaceVariant, 13f)
            if (size.width >= 250.dp) {
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    dayLabel(context, next.first, next.second, now),
                    style = TextStyle(color = c.onSurfaceVariant, fontSize = 13.sp),
                    maxLines = 1,
                )
            }
        } else {
            Text("Kein Wecker aktiv", style = TextStyle(color = c.onSurfaceVariant, fontSize = 14.sp))
        }
    }
}

@Composable
private fun Header(hasNext: Boolean) {
    val c = GlanceTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.ic_notification),
            contentDescription = null,
            colorFilter = ColorFilter.tint(c.primary),
            modifier = GlanceModifier.size(18.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            if (hasNext) "Nächster Wecker" else "Frühfunke",
            style = TextStyle(color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium),
        )
    }
}

/** Große Uhrzeit mit Restzeit (zweizeilig) daneben, darunter Tag/Name. Schmal: kleinere Uhrzeit. */
@Composable
private fun NextAlarm(next: Pair<Alarm, Long>?, now: Long, wide: Boolean) {
    val context = LocalContext.current
    val c = GlanceTheme.colors
    if (next == null) {
        Text("Kein Wecker aktiv", style = TextStyle(color = c.onSurface, fontSize = 18.sp))
        Text("Tippen, um einen anzulegen", style = TextStyle(color = c.onSurfaceVariant, fontSize = 12.sp))
        return
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            TimeText.time(context, next.second),
            style = TextStyle(
                color = c.primary,
                fontSize = if (wide) 40.sp else 28.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(GlanceModifier.width(if (wide) 10.dp else 6.dp))
        Column(modifier = GlanceModifier.padding(bottom = if (wide) 7.dp else 4.dp)) {
            Remaining(next.second, now, c.primary, if (wide) 14f else 12f, stacked = true)
        }
    }
    Text(
        dayLabel(context, next.first, next.second, now),
        style = TextStyle(color = c.onSurface, fontSize = 14.sp),
        maxLines = 1,
    )
}

@Composable
private fun WeatherLine(weather: Weather.Report, useLocation: Boolean) {
    Spacer(GlanceModifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            "${weather.place} · ${weather.condNow} · ${weather.tempNow.roundToInt()}° " +
                "(${weather.min.roundToInt()}–${weather.max.roundToInt()}°)",
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        if (useLocation) LocationButton()
    }
}

/** Knopf „Standort aktualisieren“ – nur bei Wetter-Ort „Standort per Knopf“. */
@Composable
private fun LocationButton() {
    val context = LocalContext.current
    Spacer(GlanceModifier.width(6.dp))
    Image(
        provider = ImageProvider(R.drawable.ic_my_location),
        contentDescription = "Standort und Wetter aktualisieren",
        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
        modifier = GlanceModifier
            .size(28.dp)
            .padding(4.dp)
            .cornerRadius(14.dp)
            .clickable(
                actionStartActivity(
                    Intent(context, de.fruehfunke.app.ui.WeatherLocationActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                )
            ),
    )
}

/** Rechte Spalte ohne weitere Wecker: Wetter groß. */
@Composable
private fun BigWeather(weather: Weather.Report, useLocation: Boolean) {
    val c = GlanceTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            weather.place,
            style = TextStyle(color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        if (useLocation) LocationButton()
    }
    Spacer(GlanceModifier.height(4.dp))
    Text(
        "${weather.tempNow.roundToInt()}°",
        style = TextStyle(color = c.onSurface, fontSize = 36.sp, fontWeight = FontWeight.Bold),
    )
    Text(weather.condNow, style = TextStyle(color = c.onSurface, fontSize = 14.sp), maxLines = 1)
    Text(
        "${weather.min.roundToInt()}–${weather.max.roundToInt()}° · ${weather.condDay}",
        style = TextStyle(color = c.onSurfaceVariant, fontSize = 12.sp),
        maxLines = 1,
    )
}

/** Folgende Wecker: Uhrzeit, Restzeit, Tag/Name; Tipp öffnet den Editor des Weckers. */
@Composable
private fun LaterRows(items: List<Pair<Alarm, Long>>, now: Long, rowPadding: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val c = GlanceTheme.colors
    items.forEach { (alarm, t) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(vertical = rowPadding)
                .clickable(openApp(context, alarm.id)),
        ) {
            Text(
                TimeText.time(context, t),
                style = TextStyle(color = c.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium),
            )
            Spacer(GlanceModifier.width(8.dp))
            Remaining(t, now, c.onSurface, 13f)
            Spacer(GlanceModifier.width(8.dp))
            Text(
                dayLabel(context, alarm, t, now),
                style = TextStyle(color = c.onSurfaceVariant, fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
    }
}

/** „Morgen · Arbeit“, „Schlummert bis 07:09“ oder „Sa., 15. Nov.“ */
private fun dayLabel(context: Context, alarm: Alarm, trigger: Long, now: Long): String {
    if (alarm.snoozeUntil > now) return "Schlummert · ${alarm.label.ifBlank { "Wecker" }}"
    val day = TimeText.dayAndTime(context, trigger).substringBeforeLast(",")
    return listOfNotNull(day, alarm.label.takeIf { it.isNotBlank() }, alarm.streamName?.let { "Radio" })
        .joinToString(" · ")
}

/**
 * Restzeit bis zum Wecker wie in der App („in 10 Std. 46 Min.“, „in 1 Tag 11 Std.“), minutengenau.
 * Das Widget wird dafür jede Minute neu gezeichnet (siehe [WidgetTicker]).
 * [stacked]: zweizeilig („in 10 Std.“ / „46 Min.“) für den Platz neben der großen Uhrzeit.
 */
@Composable
private fun Remaining(trigger: Long, now: Long, color: ColorProvider, sizeSp: Float, stacked: Boolean = false) {
    val text = TimeText.remaining(trigger - now)
    val style = TextStyle(color = color, fontSize = sizeSp.sp)
    if (!stacked) {
        Text(text, style = style, maxLines = 1)
        return
    }
    // in zwei Zeilen teilen: „in“ + erster Teil, Rest darunter
    val words = text.split(" ")
    val cut = if (words.size > 3) 3 else words.size
    Column {
        Text(words.take(cut).joinToString(" "), style = style, maxLines = 1)
        if (cut < words.size) Text(words.drop(cut).joinToString(" "), style = style, maxLines = 1)
    }
}
