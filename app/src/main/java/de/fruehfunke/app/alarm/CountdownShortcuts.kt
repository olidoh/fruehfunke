package de.fruehfunke.app.alarm

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import de.fruehfunke.app.ui.CountdownShortcutActivity

/**
 * Countdown-Symbole für den Startbildschirm: sehen aus wie normale App-Symbole
 * (Frühfunke-Farben, Zahl in der Mitte, „5 Min.“ als Beschriftung) und starten
 * den Countdown mit einem Tipp.
 *
 * - lange auf das Frühfunke-Symbol drücken → 3/5/10/15 Min. erscheinen und lassen sich auf den Startbildschirm ziehen
 * - Widget-Liste → „Countdown-Symbol“ → Dauer wählen
 * - Countdown-Dialog in der App → „Als Symbol ablegen“
 */
object CountdownShortcuts {
    const val ACTION_START = "de.fruehfunke.app.action.START_COUNTDOWN"
    const val EXTRA_MINUTES = "minutes"

    /** Im Lang-Druck-Menü (Launcher zeigen meist höchstens 4). */
    private val MENU = listOf(3, 5, 10, 15)

    private const val BG = 0xFF1E1A3A.toInt()      // wie der Hintergrund des App-Symbols
    private const val AMBER = 0xFFFFB300.toInt()   // Sonne
    private const val LIGHT = 0xFFFFE7A3.toInt()   // Horizont
    private const val RING = 0x40FFC94D

    private fun builder(context: Context, minutes: Int) =
        ShortcutInfo.Builder(context, "countdown_$minutes")
            .setShortLabel(Countdowns.label(minutes))
            .setLongLabel("Countdown " + Countdowns.label(minutes))
            .setIcon(Icon.createWithAdaptiveBitmap(icon(context, minutes)))
            .setIntent(
                Intent(context, CountdownShortcutActivity::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_MINUTES, minutes)
            )

    fun build(context: Context, minutes: Int): ShortcutInfo = builder(context, minutes).build()

    /** Lang-Druck-Menü des App-Symbols füllen (beim App-Start). */
    fun publish(context: Context) {
        runCatching {
            val sm = context.getSystemService(ShortcutManager::class.java) ?: return
            val max = sm.maxShortcutCountPerActivity.coerceAtLeast(1)
            sm.dynamicShortcuts = MENU.take(max).mapIndexed { i, m -> builder(context, m).setRank(i).build() }
        }
    }

    /** Fragt den Launcher, ein Symbol für diese Dauer auf den Startbildschirm zu legen. */
    fun requestPin(context: Context, minutes: Int): Boolean = runCatching {
        val sm = context.getSystemService(ShortcutManager::class.java)
        sm != null && sm.isRequestPinShortcutSupported && sm.requestPinShortcut(build(context, minutes), null)
    }.getOrDefault(false)

    /** Ergebnis für die Widget-Liste (ACTION_CREATE_SHORTCUT). */
    fun resultIntent(context: Context, minutes: Int): Intent? = runCatching {
        context.getSystemService(ShortcutManager::class.java)?.createShortcutResultIntent(build(context, minutes))
    }.getOrNull()

    /**
     * Adaptives Symbol (108 dp, sichtbare Fläche ca. 72 dp in der Mitte):
     * dunkler Grund, Ring als Anteil einer Stunde, große Zahl, Einheit darunter.
     */
    private fun icon(context: Context, minutes: Int): Bitmap {
        val px = (108 * context.resources.displayMetrics.density).toInt().coerceIn(108, 432)
        val u = px / 108f
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(BG)
        val cx = px / 2f
        val cy = px / 2f

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * u
            strokeCap = Paint.Cap.ROUND
        }
        val oval = RectF(cx - 28 * u, cy - 28 * u, cx + 28 * u, cy + 28 * u)
        ring.color = RING
        cv.drawArc(oval, 0f, 360f, false, ring)
        ring.color = AMBER
        val sweep = (minutes.coerceAtMost(60) / 60f * 360f).coerceAtLeast(12f)
        cv.drawArc(oval, -90f, sweep, false, ring)

        val (number, unit) =
            if (minutes >= 60 && minutes % 60 == 0) "${minutes / 60}" to "Std." else "$minutes" to "Min."
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AMBER
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = (if (number.length >= 3) 19f else 26f) * u
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = LIGHT
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 9.5f * u
        }
        cv.drawText(number, cx, cy + 6 * u, numPaint)
        cv.drawText(unit, cx, cy + 18 * u, unitPaint)
        return bmp
    }
}
