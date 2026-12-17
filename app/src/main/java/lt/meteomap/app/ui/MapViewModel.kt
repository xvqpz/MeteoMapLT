package lt.meteomap.app.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import lt.meteomap.app.R
import lt.meteomap.app.data.LatestObservation
import lt.meteomap.app.data.MeteoRepository
import lt.meteomap.app.data.UnauthorizedException
import lt.meteomap.app.data.WeatherStation
import java.text.Normalizer
import java.util.Locale

sealed interface ObservationUiState {
    data object Idle : ObservationUiState
    data object Loading : ObservationUiState
    data class Success(val observation: LatestObservation?) : ObservationUiState
    data class Error(@param:StringRes val messageResId: Int) : ObservationUiState
}

data class MapUiState(
    val stations: List<WeatherStation> = emptyList(),
    val filteredStations: List<WeatherStation> = emptyList(),
    val searchQuery: String = "",
    val isLoadingStations: Boolean = false,
    @param:StringRes val stationsErrorResId: Int? = null,
    val selectedStation: WeatherStation? = null,
    val observationState: ObservationUiState = ObservationUiState.Idle,
)

class MapViewModel(
    private val meteoRepository: MeteoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var hasLoadedOnce = false
    private var stationsJob: Job? = null
    private var observationJob: Job? = null

    fun ensureStationsLoaded() {
        if (hasLoadedOnce || stationsJob?.isActive == true) return
        loadStations()
    }

    fun retryStations() {
        loadStations()
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            val filtered = filterStations(state.stations, query)
            val keepSelected = state.selectedStation?.let { selected ->
                filtered.any { it.code == selected.code }
            } ?: false

            if (!keepSelected && state.selectedStation != null) {
                observationJob?.cancel()
            }

            state.copy(
                searchQuery = query,
                filteredStations = filtered,
                selectedStation = if (keepSelected) state.selectedStation else null,
                observationState = if (keepSelected) state.observationState else ObservationUiState.Idle,
            )
        }
    }

    fun onStationSelected(station: WeatherStation) {
        observationJob?.cancel()
        _uiState.update {
            it.copy(
                selectedStation = station,
                observationState = ObservationUiState.Loading,
            )
        }

        observationJob = viewModelScope.launch {
            try {
                val observation = meteoRepository.getLatestObservation(station.code)
                _uiState.update {
                    it.copy(observationState = ObservationUiState.Success(observation))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unauthorized: UnauthorizedException) {
                _uiState.update {
                    it.copy(observationState = ObservationUiState.Error(R.string.error_unauthorized))
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        observationState = ObservationUiState.Error(R.string.error_loading_observation),
                    )
                }
            }
        }
    }

    fun retryObservation() {
        val selected = _uiState.value.selectedStation ?: return
        onStationSelected(selected)
    }

    fun clearSelection() {
        observationJob?.cancel()
        _uiState.update {
            it.copy(
                selectedStation = null,
                observationState = ObservationUiState.Idle,
            )
        }
    }

    fun resetSession() {
        stationsJob?.cancel()
        observationJob?.cancel()
        hasLoadedOnce = false
        _uiState.value = MapUiState()
    }

    private fun loadStations() {
        stationsJob?.cancel()
        _uiState.update {
            it.copy(
                isLoadingStations = true,
                stationsErrorResId = null,
            )
        }

        stationsJob = viewModelScope.launch {
            try {
                val stations = meteoRepository.getStations()
                hasLoadedOnce = true
                _uiState.update { state ->
                    state.copy(
                        stations = stations,
                        filteredStations = filterStations(stations, state.searchQuery),
                        isLoadingStations = false,
                        stationsErrorResId = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: UnauthorizedException) {
                _uiState.update {
                    it.copy(
                        isLoadingStations = false,
                        stationsErrorResId = R.string.error_unauthorized,
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingStations = false,
                        stationsErrorResId = R.string.error_loading_stations,
                    )
                }
            }
        }
    }

    companion object {
        internal fun filterStations(
            stations: List<WeatherStation>,
            query: String,
        ): List<WeatherStation> {
            val normalizedQuery = query.trim().normalizeForSearch()
            if (normalizedQuery.isEmpty()) return stations
            return stations.filter { station ->
                stationMatchesQuery(station.name, normalizedQuery)
            }
        }

        internal fun stationMatchesQuery(stationName: String, normalizedQuery: String): Boolean {
            val normalizedName = stationName.normalizeForSearch()
            if (normalizedName.contains(normalizedQuery)) return true

            // Support common Lithuanian nominative queries (e.g. "siauliai") against genitive names ("Šiaulių").
            val words = normalizedName.split(' ', '-', '/')
            val stem = stripLithuanianCaseSuffix(normalizedQuery) ?: return false
            return words.any { word -> word.startsWith(stem) }
        }

        private fun stripLithuanianCaseSuffix(word: String): String? {
            val suffixes = listOf("iaus", "iai", "ius", "ias", "as", "is", "ys", "us", "os", "es", "a", "e", "u")
            for (suffix in suffixes) {
                if (word.endsWith(suffix) && word.length - suffix.length >= 4) {
                    return word.dropLast(suffix.length)
                }
            }
            return null
        }

        private fun String.normalizeForSearch(): String {
            val decomposed = Normalizer.normalize(this, Normalizer.Form.NFD)
            return decomposed
                .replace(COMBINING_MARKS_REGEX, "")
                .lowercase(Locale.ROOT)
        }

        private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    }
}
