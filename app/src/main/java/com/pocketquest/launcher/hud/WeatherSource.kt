package com.pocketquest.launcher.hud

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.pocketquest.launcher.model.Place
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.model.WeatherReport
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject

/**
 * The real weather for EQUIP > WEATHER, from Open-Meteo (open-meteo.com, no account). The one
 * thing in Pocket Quest that goes online. It sends the phone's location rounded to
 * about 10 km and nothing else about the player.
 */
class WeatherSource(private val context: Context, private val get: (String) -> String = ::httpGet) {
    private val locations = context.getSystemService(LocationManager::class.java)

    /** The weather where the phone is or, while Android won't say (its location is off, say), at the [last] known place. */
    suspend fun read(last: Place?): WeatherReport {
        // Without the permission the player doesn't want it asked for, not even at the last place.
        if (!hasPermission(context, PERMISSION)) return WeatherReport.NoPlace
        val place = location()?.let { Place.near(it.latitude, it.longitude) } ?: last ?: return WeatherReport.NoPlace
        return withContext(Dispatchers.IO) {
            try {
                parse(get(url(place)), System.currentTimeMillis())
            } catch (e: IOException) {
                null
            } catch (e: JSONException) {
                null
            }
        }?.let { WeatherReport.Known(it, place) } ?: WeatherReport.NoAnswer
    }

    @SuppressLint("MissingPermission") // Checked first; lint doesn't know hasPermission().
    private suspend fun location(): Location? {
        val manager = locations ?: return null
        if (!hasPermission(context, PERMISSION)) return null
        return try {
            if (!LocationManagerCompat.isLocationEnabled(manager)) return null
            // These two work with approximate location; GPS would need the precise permission.
            val providers = listOfNotNull(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
                LocationManager.NETWORK_PROVIDER,
            ).filter { it in manager.allProviders }
            val last = providers.mapNotNull(manager::getLastKnownLocation).maxByOrNull { it.elapsedRealtimeNanos }
            if (last != null && SystemClock.elapsedRealtimeNanos() - last.elapsedRealtimeNanos < RECENT_NANOS) return last
            val provider = providers.firstOrNull(manager::isProviderEnabled) ?: return last
            // An old place is a better guess than none.
            withTimeoutOrNull(FIX_TIMEOUT) { currentLocation(manager, provider) } ?: last
        } catch (e: SecurityException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(manager: LocationManager, provider: String): Location? = suspendCancellableCoroutine { waiting ->
        val cancel = CancellationSignal()
        waiting.invokeOnCancellation { cancel.cancel() }
        LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) {
            if (waiting.isActive) waiting.resume(it)
        }
    }

    companion object {
        const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION
        private const val FIX_TIMEOUT = 20_000L

        /** A place this fresh needs no new fix: younger than the last report was when the next came due. */
        private const val RECENT_NANOS = Weather.REFRESH_AFTER * 1_000_000L

        fun url(place: Place): String = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f" +
                "&current=weather_code,wind_speed_10m&daily=sunrise,sunset&timeformat=unixtime&timezone=auto&forecast_days=1",
            place.latitudeTenths / 10.0, place.longitudeTenths / 10.0,
        )

        /** Null when the answer has no weather this app knows. */
        fun parse(json: String, now: Long, zone: TimeZone = TimeZone.getDefault()): Weather? {
            val root = JSONObject(json)
            val current = root.getJSONObject("current")
            val kind = WeatherKind.of(current.getInt("weather_code")) ?: return null
            val daily = root.optJSONObject("daily")
            // Zero stands for "no sunrise today" near the poles.
            fun sunTime(name: String): Int? = daily?.optJSONArray(name)?.optLong(0)?.takeIf { it > 0 }?.let { seconds ->
                val c = Calendar.getInstance(zone).apply { timeInMillis = seconds * 1_000 }
                c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
            }
            val wind = current.optDouble("wind_speed_10m", 0.0)
            return Weather(kind, if (wind.isNaN()) 0 else wind.roundToInt(), sunTime("sunrise"), sunTime("sunset"), now)
        }
    }
}

private fun httpGet(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.instanceFollowRedirects = false
        // Android's own would name the phone's model.
        connection.setRequestProperty("User-Agent", "PocketQuest")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
