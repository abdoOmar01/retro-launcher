package com.pocketquest.launcher.hud

import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.pocketquest.launcher.model.Place
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.model.WeatherReport
import java.io.IOException
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherSourceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val asked = mutableListOf<String>()
    private val utc = TimeZone.getTimeZone("UTC")

    /** 2026-12-22: sunrise 08:04, sunset 15:54 UTC. */
    private fun answer(code: Int = 63, rise: Long = 1_797_926_640, set: Long = 1_797_954_840) = """
        {"latitude":51.5,"longitude":-0.1,"utc_offset_seconds":0,"timezone":"Europe/London",
         "current_units":{"time":"unixtime"},
         "current":{"time":1797940800,"interval":900,"weather_code":$code,"wind_speed_10m":17.6},
         "daily":{"time":[1797897600],"sunrise":[$rise],"sunset":[$set]}}
    """

    @Test fun `reads the weather, the wind and the sun times`() {
        assertEquals(
            Weather(WeatherKind.RAIN, windKmh = 18, sunrise = 8 * 60 + 4, sunset = 15 * 60 + 54, fetchedAt = 5),
            WeatherSource.parse(answer(), now = 5, zone = utc),
        )
        // Sun times are on the phone's clock.
        assertEquals(9 * 60 + 4, WeatherSource.parse(answer(), 5, TimeZone.getTimeZone("GMT+1"))!!.sunrise)
    }

    @Test fun `no sunrise near the poles, and codes nobody knows`() {
        val polar = WeatherSource.parse(answer(rise = 0, set = 0), 5, utc)!!
        assertNull(polar.sunrise)
        assertNull(polar.sunset)
        assertNull(WeatherSource.parse(answer(code = 42), 5, utc))
    }

    @Test fun `only a place rounded to a tenth of a degree is sent`() {
        val url = WeatherSource.url(Place.near(51.50735, -0.12776))
        assertTrue(url, url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=51.5&longitude=-0.1&"))
        assertTrue(WeatherSource.url(Place.near(30.04, 31.24)).contains("latitude=30.0&longitude=31.2&"))
    }

    private val cairo = Place.near(30.04, 31.24)

    private fun placeThePhone() {
        shadowOf(app).grantPermissions(WeatherSource.PERMISSION)
        val manager = app.getSystemService(LocationManager::class.java)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(manager).setLastKnownLocation(
            LocationManager.NETWORK_PROVIDER,
            Location(LocationManager.NETWORK_PROVIDER).apply {
                latitude = 51.50735
                longitude = -0.12776
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
    }

    private fun read(last: Place? = null, get: (String) -> String) = runBlocking { WeatherSource(app) { asked += it; get(it) }.read(last) }

    @Test fun `asks for the weather where the phone is`() {
        placeThePhone()
        val report = read { answer(code = 75) }
        assertEquals(WeatherKind.SNOW, (report as WeatherReport.Known).weather.kind)
        assertEquals(listOf(WeatherSource.url(Place.near(51.5, -0.1))), asked)
        assertEquals(Place(515, -1), report.place)
    }

    @Test fun `with location off it asks for the last known place`() {
        placeThePhone()
        shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(false)
        val report = read(last = cairo) { answer() } as WeatherReport.Known
        assertEquals(cairo, report.place)
        assertEquals(listOf(WeatherSource.url(cairo)), asked)
    }

    @Test fun `where the phone is comes before where it was`() {
        placeThePhone()
        assertEquals(Place(515, -1), (read(last = cairo) { answer() } as WeatherReport.Known).place)
    }

    @Test fun `without permission it asks nothing, not even for the last place`() {
        assertEquals(WeatherReport.NoPlace, read(last = cairo) { answer() })
        assertEquals(emptyList<String>(), asked)
    }

    @Test fun `asks nothing without permission or with location off`() {
        assertEquals(WeatherReport.NoPlace, read { answer() })
        placeThePhone()
        shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(false)
        assertEquals(WeatherReport.NoPlace, read { answer() })
        assertEquals(emptyList<String>(), asked)
    }

    @Test fun `a lost connection or a strange answer is no answer`() {
        placeThePhone()
        assertEquals(WeatherReport.NoAnswer, read { throw IOException("offline") })
        assertEquals(WeatherReport.NoAnswer, read { "<html>log in to this Wi-Fi</html>" })
        assertEquals(WeatherReport.NoAnswer, read { "{}" })
    }
}
