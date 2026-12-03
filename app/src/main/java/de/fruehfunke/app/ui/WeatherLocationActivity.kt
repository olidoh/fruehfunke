package de.fruehfunke.app.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import de.fruehfunke.app.data.AppSettings
import de.fruehfunke.app.util.Weather
import de.fruehfunke.app.util.WeatherLocation
import de.fruehfunke.app.widget.FruehfunkeWidget
import kotlinx.coroutines.launch

/**
 * Unsichtbare Aktivität hinter dem Standort-Knopf im Widget: bestimmt den Standort neu und lädt das Wetter.
 * Läuft als (durchsichtige) Aktivität, weil Android den Standort ohne Hintergrund-Berechtigung
 * nur liefert, solange etwas von der App sichtbar ist.
 */
class WeatherLocationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val msg = when {
                !AppSettings.state.value.weatherUseLocation ->
                    "„Aktuellen Standort verwenden“ ist in Frühfunke ausgeschaltet."
                !WeatherLocation.permitted(this@WeatherLocationActivity) ->
                    "Keine Standort-Freigabe – bitte in Frühfunke unter „Sprechende Uhr & Wetter“ einschalten."
                else -> {
                    WeatherLocation.updateIfEnabled(this@WeatherLocationActivity, fresh = true)
                    val w = Weather.refresh(maxAgeMs = 0L)
                    if (w != null) "Wetter für ${w.place} aktualisiert" else "Wetter konnte nicht geladen werden"
                }
            }
            runCatching { FruehfunkeWidget.refresh(applicationContext) }
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
