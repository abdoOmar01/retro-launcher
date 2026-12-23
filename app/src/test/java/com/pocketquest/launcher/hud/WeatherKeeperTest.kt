package com.pocketquest.launcher.hud

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.pocketquest.launcher.data.SettingsStore
import com.pocketquest.launcher.model.Place
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.model.WeatherReport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherKeeperTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val store = SettingsStore(app)
    private val cairo = Place.near(30.04, 31.24)
    private val asked = mutableListOf<Place?>()

    private fun rain(minutesAgo: Long = 0) = Weather(WeatherKind.RAIN, fetchedAt = System.currentTimeMillis() - minutesAgo * 60_000)

    private fun keeper(answer: suspend () -> WeatherReport = { WeatherReport.Known(rain(), cairo) }) =
        WeatherKeeper(app, store).apply { read = { asked += it; answer() } }

    @Before fun setUp() = runBlocking {
        WeatherKeeper.reset()
        shadowOf(app).grantPermissions(WeatherSource.PERMISSION)
        store.update { Settings(weather = true) }
    }

    @After fun tearDown() = runBlocking { store.update { Settings() } }

    @Test fun `it keeps the place, and hands it back the next time`() = runBlocking {
        keeper { WeatherReport.Known(rain(minutesAgo = 31), cairo) }.refreshIfDue()
        assertEquals(cairo, store.current().place)
        WeatherKeeper.reset()
        keeper().refreshIfDue()
        assertEquals(listOf(null, cairo), asked)
    }

    @Test fun `it asks again after half an hour, not before`() = runBlocking {
        store.saveWeather(rain(minutesAgo = 29), cairo)
        keeper().refreshIfDue()
        assertEquals(0, asked.size)
        store.saveWeather(rain(minutesAgo = 31), cairo)
        keeper().refreshIfDue()
        assertEquals(1, asked.size)
    }

    @Test fun `the home screen and the wallpaper make one request between them`() = runBlocking {
        val slow: suspend () -> WeatherReport = { delay(50); WeatherReport.Known(rain(), cairo) }
        listOf(keeper(slow), keeper(slow)).map { async { it.refreshIfDue() } }.awaitAll()
        assertEquals(1, asked.size)
    }

    @Test fun `after no answer it waits before asking again`() = runBlocking {
        repeat(3) { keeper { WeatherReport.NoAnswer }.refreshIfDue() }
        assertEquals(1, asked.size)
    }

    @Test fun `a request that has begun is finished when the screen goes off`() = runBlocking {
        val began = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<WeatherReport>()
        val glance = launch { keeper { began.complete(Unit); answer.await() }.keep() }
        began.await()
        glance.cancel()
        val report = rain()
        answer.complete(WeatherReport.Known(report, cairo))
        glance.join()
        assertEquals(report, store.current().weather)
    }

    @Test fun `off means nothing is asked and nothing is kept`() = runBlocking {
        store.saveWeather(rain(minutesAgo = 31), cairo)
        store.update { it.copy(weather = false) }
        assertNull(store.current().weather)
        assertNull(store.current().place)
        keeper().refreshIfDue()
        assertEquals(0, asked.size)
        // An answer that comes after it was turned off.
        store.saveWeather(rain(), cairo)
        assertNull(store.current().weather)
        assertNull(store.current().place)
    }

    @Test fun `without permission nothing is asked`() = runBlocking {
        shadowOf(app).denyPermissions(WeatherSource.PERMISSION)
        keeper().refreshIfDue()
        assertEquals(0, asked.size)
    }
}
