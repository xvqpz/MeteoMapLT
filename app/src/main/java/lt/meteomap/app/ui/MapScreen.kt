package lt.meteomap.app.ui

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import lt.meteomap.app.R
import lt.meteomap.app.data.WeatherStation
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val STATIONS_SOURCE_ID = "stations-source"
private const val STATIONS_LAYER_ID = "stations-layer"
private const val MARKER_ICON_ID = "station-marker-icon"
private const val PROP_STATION_CODE = "station_code"

private val LITHUANIA_CENTER = LatLng(55.1694, 23.8813)
private const val LITHUANIA_ZOOM = 6.2

@Composable
fun MapScreen(
    uiState: MapUiState,
    onSearchQueryChange: (String) -> Unit,
    onStationSelected: (WeatherStation) -> Unit,
    onClearSelection: () -> Unit,
    onRetryStations: () -> Unit,
    onRetryObservation: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            MeteoMapLibreView(
                stations = uiState.filteredStations,
                onStationSelected = onStationSelected,
                onClearSelection = onClearSelection,
                modifier = Modifier.fillMaxSize(),
            )

            TopOverlayBar(
                searchQuery = uiState.searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onSignOut = onSignOut,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )

            if (uiState.isLoadingStations) {
                LoadingStationsPill(
                    modifier = Modifier.align(Alignment.Center),
                )
            } else if (uiState.stationsErrorResId != null) {
                StationsErrorCard(
                    message = stringResource(uiState.stationsErrorResId),
                    onRetry = onRetryStations,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                )
            }

            uiState.selectedStation?.let { station ->
                StationDetailsCard(
                    station = station,
                    observationState = uiState.observationState,
                    onRetry = onRetryObservation,
                    onDismiss = onClearSelection,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.meteo_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun MeteoMapLibreView(
    stations: List<WeatherStation>,
    onStationSelected: (WeatherStation) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentStations by rememberUpdatedState(stations)
    val currentOnStationSelected by rememberUpdatedState(onStationSelected)
    val currentOnClearSelection by rememberUpdatedState(onClearSelection)

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var geoJsonSource by remember { mutableStateOf<GeoJsonSource?>(null) }

    DisposableEffect(lifecycleOwner, mapView) {
        var isStarted = false
        var isResumed = false
        var isDestroyed = false

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!isStarted && !isDestroyed) {
                        mapView.onStart()
                        isStarted = true
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    if (!isResumed && !isDestroyed) {
                        mapView.onResume()
                        isResumed = true
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    if (isResumed && !isDestroyed) {
                        mapView.onPause()
                        isResumed = false
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    if (isStarted && !isDestroyed) {
                        mapView.onStop()
                        isStarted = false
                    }
                }

                Lifecycle.Event.ON_DESTROY -> {
                    if (!isDestroyed) {
                        mapView.onDestroy()
                        isDestroyed = true
                    }
                }

                else -> Unit
            }
        }

        val componentCallbacks = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in ComponentCallbacks")
            override fun onLowMemory() {
                if (!isDestroyed) mapView.onLowMemory()
            }

            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND && !isDestroyed) {
                    mapView.onLowMemory()
                }
            }
        }

        val appContext = context.applicationContext
        appContext.registerComponentCallbacks(componentCallbacks)
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            appContext.unregisterComponentCallbacks(componentCallbacks)
            if (isResumed && !isDestroyed) {
                mapView.onPause()
            }
            if (isStarted && !isDestroyed) {
                mapView.onStop()
            }
            if (!isDestroyed) {
                mapView.onDestroy()
                isDestroyed = true
            }
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            mapLibreMap = map
            map.cameraPosition = CameraPosition.Builder()
                .target(LITHUANIA_CENTER)
                .zoom(LITHUANIA_ZOOM)
                .build()

            map.setStyle(Style.Builder().fromUri(MAP_STYLE_URL)) { style ->
                val markerBitmap = createStationMarkerBitmap(context.resources.displayMetrics.density)
                style.addImage(MARKER_ICON_ID, markerBitmap)

                val source = GeoJsonSource(
                    STATIONS_SOURCE_ID,
                    stationsToFeatureCollection(currentStations),
                )
                style.addSource(source)

                val layer = SymbolLayer(STATIONS_LAYER_ID, STATIONS_SOURCE_ID).withProperties(
                    iconImage(MARKER_ICON_ID),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true),
                )
                style.addLayer(layer)
                geoJsonSource = source
            }

            val hitRadiusPx = 24f * context.resources.displayMetrics.density
            map.addOnMapClickListener { latLng ->
                val screenPoint = map.projection.toScreenLocation(latLng)
                val tapRect = RectF(
                    screenPoint.x - hitRadiusPx,
                    screenPoint.y - hitRadiusPx,
                    screenPoint.x + hitRadiusPx,
                    screenPoint.y + hitRadiusPx,
                )
                val features = map.queryRenderedFeatures(tapRect, STATIONS_LAYER_ID)
                val code = features.firstOrNull()?.getStringProperty(PROP_STATION_CODE)
                val station = code?.let { targetCode ->
                    currentStations.firstOrNull { it.code == targetCode }
                }
                if (station != null) {
                    currentOnStationSelected(station)
                    true
                } else {
                    currentOnClearSelection()
                    false
                }
            }
        }
    }

    LaunchedEffect(stations, geoJsonSource, mapLibreMap) {
        geoJsonSource?.setGeoJson(stationsToFeatureCollection(stations))
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}

@Composable
private fun TopOverlayBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.search_stations_hint)) },
            singleLine = true,
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    TextButton(onClick = { onSearchQueryChange("") }) {
                        Text("×")
                    }
                }
            } else {
                null
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            ),
            modifier = Modifier.weight(1f),
        )

        FilledTonalButton(onClick = onSignOut) {
            Text(stringResource(R.string.sign_out_button))
        }
    }
}

@Composable
private fun LoadingStationsPill(modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.loading_stations),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun StationsErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onRetry) {
                Text(stringResource(R.string.retry_button))
            }
        }
    }
}

@Composable
private fun StationDetailsCard(
    station: WeatherStation,
    observationState: ObservationUiState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.close_description))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (observationState) {
                ObservationUiState.Idle -> Unit
                ObservationUiState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.loading_observation),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                is ObservationUiState.Success -> {
                    val observation = observationState.observation
                    if (observation == null) {
                        Text(
                            text = stringResource(R.string.no_observations_found),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        val tempText = observation.airTemperature?.let { temp ->
                            stringResource(R.string.temperature_format, temp)
                        } ?: stringResource(R.string.no_temperature_data)

                        Text(
                            text = tempText,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.measurement_time_label,
                                observation.measurementTimeVilnius,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is ObservationUiState.Error -> {
                    Text(
                        text = stringResource(observationState.messageResId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = onRetry) {
                        Text(stringResource(R.string.retry_button))
                    }
                }
            }
        }
    }
}

private fun stationsToFeatureCollection(stations: List<WeatherStation>): FeatureCollection {
    val features = stations.map { station ->
        Feature.fromGeometry(Point.fromLngLat(station.longitude, station.latitude)).apply {
            addStringProperty(PROP_STATION_CODE, station.code)
        }
    }
    return FeatureCollection.fromFeatures(features)
}

private fun createStationMarkerBitmap(density: Float): Bitmap {
    val sizePx = (24f * density).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(21, 101, 192)
        style = Paint.Style.FILL
    }

    canvas.drawCircle(center, center, center - 1f, borderPaint)
    canvas.drawCircle(center, center, center * 0.72f, fillPaint)
    return bitmap
}
