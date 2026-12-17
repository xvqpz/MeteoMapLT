package lt.meteomap.app.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import lt.meteomap.app.ui.MapViewModel
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MeteoRepositoryTest {

    @Test
    fun noRequestIsSentWhenNobodyIsSignedIn() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

            var newCallCount = 0
            val realClient = OkHttpClient()
            val recordingFactory = Call.Factory { request: Request ->
                newCallCount++
                realClient.newCall(request)
            }

            val repository = MeteoRepository(
                isUserSignedIn = { false },
                callFactory = recordingFactory,
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
                baseUrl = server.url("/v1").toString(),
            )

            try {
                repository.getStations()
                fail("Expected UnauthorizedException for getStations()")
            } catch (_: UnauthorizedException) {
                // Expected
            }

            try {
                repository.getLatestObservation("vilniaus-ams")
                fail("Expected UnauthorizedException for getLatestObservation()")
            } catch (_: UnauthorizedException) {
                // Expected
            }

            assertEquals(0, newCallCount)
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun getLatestObservationPicksNewestRecordAndFormatsVilniusTime() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            // Winter time in Europe/Vilnius is UTC+2
            val payload = """
                {
                  "station": {
                    "code": "vilniaus-ams",
                    "name": "Vilniaus AMS",
                    "coordinates": { "latitude": 54.626, "longitude": 25.107 }
                  },
                  "observations": [
                    { "observationTimeUtc": "2026-12-17 18:00:00", "airTemperature": -1.5 },
                    { "observationTimeUtc": "2026-12-17 20:00:00", "airTemperature": null },
                    { "observationTimeUtc": "2026-12-17 19:00:00", "airTemperature": -2.0 }
                  ]
                }
            """.trimIndent()
            server.enqueue(MockResponse().setResponseCode(200).setBody(payload))

            val repository = MeteoRepository(
                isUserSignedIn = { true },
                callFactory = OkHttpClient(),
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
                baseUrl = server.url("/v1").toString(),
            )

            val observation = repository.getLatestObservation("vilniaus-ams")
            assertEquals(1, server.requestCount)
            assertNull(observation?.airTemperature)
            assertEquals("2026-12-17 22:00", observation?.measurementTimeVilnius)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun searchIgnoresCaseAndLithuanianDiacritics() {
        val stations = listOf(
            WeatherStation("siauliu-ams", "Šiaulių AMS", 55.9, 23.3),
            WeatherStation("vilniaus-ams", "Vilniaus AMS", 54.6, 25.1),
        )

        val siauliaiMatch = MapViewModel.filterStations(stations, "siauliai")
        assertEquals(listOf("siauliu-ams"), siauliaiMatch.map { it.code })

        val upperMatch = MapViewModel.filterStations(stations, "ŠIAULIŲ")
        assertEquals(listOf("siauliu-ams"), upperMatch.map { it.code })

        val noneMatch = MapViewModel.filterStations(stations, "kaunas")
        assertTrue(noneMatch.isEmpty())
    }
}
