package lt.meteomap.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class UnauthorizedException : IllegalStateException("User must be signed in to call the API")

class MeteoRepository(
    private val isUserSignedIn: () -> Boolean,
    private val callFactory: Call.Factory = OkHttpClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun getStations(): List<WeatherStation> {
        requireSignedIn()
        val body = executeGet("$baseUrl/stations")
        val dtos = json.decodeFromString<List<StationDto>>(body)
        return dtos.map { dto ->
            WeatherStation(
                code = dto.code,
                name = dto.name,
                latitude = dto.coordinates.latitude,
                longitude = dto.coordinates.longitude,
            )
        }
    }

    suspend fun getLatestObservation(stationCode: String): LatestObservation? {
        requireSignedIn()
        val body = executeGet("$baseUrl/stations/$stationCode/observations/latest")
        val response = json.decodeFromString<LatestObservationsResponseDto>(body)
        val newest = response.observations
            .mapNotNull { obs ->
                parseUtcInstant(obs.observationTimeUtc)?.let { instant -> obs to instant }
            }
            .maxByOrNull { (_, instant) -> instant }
            ?: return null

        val (observation, instant) = newest
        val vilniusTime = instant
            .atZone(VILNIUS_ZONE)
            .format(DISPLAY_TIME_FORMATTER)

        return LatestObservation(
            airTemperature = observation.airTemperature,
            measurementTimeVilnius = vilniusTime,
        )
    }

    private fun requireSignedIn() {
        if (!isUserSignedIn()) {
            throw UnauthorizedException()
        }
    }

    private suspend fun executeGet(url: String): String = withContext(ioDispatcher) {
        requireSignedIn()
        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        suspendCancellableCoroutine { continuation ->
            val call = callFactory.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(
                                    IOException("HTTP ${res.code} for $url"),
                                )
                            }
                            return
                        }
                        try {
                            val payload = res.body.string()
                            if (continuation.isActive) {
                                continuation.resume(payload)
                            }
                        } catch (e: IOException) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(e)
                            }
                        }
                    }
                }
            })
        }
    }

    private fun parseUtcInstant(raw: String): Instant? = runCatching {
        LocalDateTime.parse(raw, API_UTC_FORMATTER)
            .atZone(ZoneOffset.UTC)
            .toInstant()
    }.getOrNull()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.meteo.lt/v1"
        private val VILNIUS_ZONE: ZoneId = ZoneId.of("Europe/Vilnius")
        private val API_UTC_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
        private val DISPLAY_TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    }
}
