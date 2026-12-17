package lt.meteomap.app.data

import kotlinx.serialization.Serializable

@Serializable
data class CoordinatesDto(
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class StationDto(
    val code: String,
    val name: String,
    val coordinates: CoordinatesDto,
)

@Serializable
data class ObservationDto(
    val observationTimeUtc: String,
    val airTemperature: Double? = null,
)

@Serializable
data class LatestObservationsResponseDto(
    val station: StationDto? = null,
    val observations: List<ObservationDto> = emptyList(),
)

data class WeatherStation(
    val code: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
)

data class LatestObservation(
    val airTemperature: Double?,
    val measurementTimeVilnius: String,
)
