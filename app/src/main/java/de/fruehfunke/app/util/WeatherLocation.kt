package de.fruehfunke.app.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import de.fruehfunke.app.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToLong

/**
 * Wetter-Ort aus dem ungefähren Gerätestandort (nur ACCESS_COARSE_LOCATION, nie der genaue Standort).
 * Drei Betriebsarten (Einstellungen → Sprechende Uhr & Wetter → Wetter-Ort):
 *  - fester Ort aus der Ortssuche (kein Standort),
 *  - Standort per Knopf im Widget (und beim Öffnen der App),
 *  - Standort automatisch, solange das Display an ist (braucht zusätzlich ACCESS_BACKGROUND_LOCATION,
 *    weil das Widget für Android nicht als „App sichtbar“ zählt).
 * Gespeichert und an Bright Sky gesendet werden nur auf zwei Nachkommastellen gerundete
 * Koordinaten (ca. 1 km).
 */
object WeatherLocation {
    /** So oft wird der Standort bei eingeschaltetem Display höchstens neu bestimmt. */
    const val AUTO_INTERVAL_MS = 15 * 60_000L

    @Volatile private var lastAutoAttempt = 0L

    fun permitted(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** „Standort immer erlauben“ – nötig für die automatische Aktualisierung ohne geöffnete App. */
    fun backgroundPermitted(context: Context): Boolean =
        permitted(context) && (Build.VERSION.SDK_INT < 29 ||
            context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED)

    /** Vollautomatik eingestellt und von Android erlaubt. */
    fun autoActive(context: Context): Boolean {
        val s = AppSettings.state.value
        return s.weatherUseLocation && s.weatherLocationAuto && backgroundPermitted(context)
    }

    /**
     * Vom Minuten-Takt des Widgets aufgerufen (der nur bei eingeschaltetem Gerät ankommt):
     * Bei eingeschaltetem Display und Vollautomatik höchstens alle [AUTO_INTERVAL_MS] den Standort
     * auffrischen und das Wetter nachladen, wenn es älter als 30 Minuten ist.
     */
    suspend fun autoUpdate(context: Context) {
        if (!autoActive(context)) return
        val pm = context.getSystemService(android.os.PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return
        val now = System.currentTimeMillis()
        if (now - lastAutoAttempt < AUTO_INTERVAL_MS) return
        lastAutoAttempt = now
        withTimeoutOrNull(40_000L) {
            if (!updateIfEnabled(context)) Weather.refresh()
        }
    }

    /**
     * Standort holen und als Wetter-Ort übernehmen, wenn „Aktueller Standort“ eingeschaltet ist.
     * @param fresh true = nicht auf einen bis zu 15 Minuten alten Standort zurückgreifen (Knopf im Widget)
     * @return true, wenn sich der Ort geändert hat (dann wurde das Wetter neu geladen)
     */
    suspend fun updateIfEnabled(context: Context, fresh: Boolean = false): Boolean {
        if (!AppSettings.state.value.weatherUseLocation || !permitted(context)) return false
        val loc = currentLocation(context, fresh) ?: return false
        val lat = round2(loc.latitude)
        val lon = round2(loc.longitude)
        val name = placeName(context, lat, lon) ?: "Aktueller Standort"
        val s = AppSettings.state.value
        if (!s.weatherUseLocation) return false
        if (s.weatherLat == lat && s.weatherLon == lon && s.weatherName == name) return false
        AppSettings.update { it.copy(weatherName = name, weatherLat = lat, weatherLon = lon) }
        Weather.refresh(maxAgeMs = 0L)
        return true
    }

    private fun round2(v: Double) = (v * 100).roundToLong() / 100.0

    @Suppress("MissingPermission")
    private suspend fun currentLocation(context: Context, fresh: Boolean): Location? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null

        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        // Ein höchstens 15 Minuten alter Standort reicht für das Wetter
        if (!fresh && last != null && System.currentTimeMillis() - last.time < 15 * 60_000L) return last
        if (Build.VERSION.SDK_INT < 30) return last

        val current = withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = android.os.CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    lm.getCurrentLocation(providers.first(), signal, context.mainExecutor) { l ->
                        if (cont.isActive) cont.resume(l)
                    }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
        return current ?: last
    }

    /** „Duisburg-Huckingen“, „Duisburg“ oder null. */
    private suspend fun placeName(context: Context, lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.GERMANY)
        val address = if (Build.VERSION.SDK_INT >= 33) {
            withTimeoutOrNull(10_000L) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<android.location.Address>) {
                            if (cont.isActive) cont.resume(addresses.firstOrNull())
                        }
                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { geocoder.getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull()
            }
        } ?: return null
        val city = address.locality ?: address.subAdminArea
        val district = address.subLocality?.takeIf { it != city }
        return listOfNotNull(city, district).joinToString("-").ifBlank { null }
    }
}
