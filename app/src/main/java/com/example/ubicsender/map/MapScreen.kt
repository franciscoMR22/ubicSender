package com.example.ubicsender.map

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ubicsender.R
import com.example.ubicsender.dem.DemFiles
import com.example.ubicsender.dem.DemImportController
import com.example.ubicsender.dem.DemImportButton
import com.example.ubicsender.dem.DemImportUiState
import com.example.ubicsender.elevation.ElevationControls
import com.example.ubicsender.elevation.ElevationLookup
import com.example.ubicsender.elevation.ElevationModel
import com.example.ubicsender.elevation.ElevationSettings
import com.example.ubicsender.elevation.ElevationTileLoader
import com.example.ubicsender.elevation.GpxFormatException
import com.example.ubicsender.elevation.GpxReader
import com.example.ubicsender.elevation.TapAltitudeMessage
import com.example.ubicsender.elevation.TapResult
import com.example.ubicsender.weather.WeatherControls
import com.example.ubicsender.weather.WeatherPoint
import com.example.ubicsender.location.LocationError
import com.example.ubicsender.location.rememberLocationState
import com.example.ubicsender.recording.RecordingPanel
import com.example.ubicsender.recording.RecordingStore
import com.example.ubicsender.recording.SavedRecordings
import com.example.ubicsender.recording.TrackPoint
import com.example.ubicsender.routing.RouteButton
import com.example.ubicsender.routing.RoutePanel
import com.example.ubicsender.routing.RoutePoint
import com.example.ubicsender.routing.rememberRouteController
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

object MapDefaults {
    const val MIN_ZOOM = 4.0
    const val MAX_ZOOM = 25.0

    /**
     * Zoom que aplican la acción de centrar en la posición actual, el encuadre inicial sobre la primera
     * posición y el toque sobre un punto del mapa.
     */
    const val TARGET_ZOOM = 17.0

    /** Límites del bbox de cobertura de `mexico.pmtiles`: -118.5,14.5,-86.7,32.8. */
    const val COVERAGE_WEST = -118.5
    const val COVERAGE_SOUTH = 14.5
    const val COVERAGE_EAST = -86.7
    const val COVERAGE_NORTH = 32.8

    /** Los bordes del bbox de cobertura se consideran dentro. */
    fun isInsideCoverage(latitude: Double, longitude: Double): Boolean =
        latitude in COVERAGE_SOUTH..COVERAGE_NORTH && longitude in COVERAGE_WEST..COVERAGE_EAST

    fun coverageBounds(): LatLngBounds = LatLngBounds.from(COVERAGE_NORTH, COVERAGE_EAST, COVERAGE_SOUTH, COVERAGE_WEST)
}

@Composable
fun MapScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mapasDir = remember { MapFiles.mapasDir(context) }

    when {
        mapasDir == null -> MapErrorMessage(
            title = stringResource(R.string.error_storage_title),
            detail = stringResource(R.string.error_storage_detail),
            modifier = modifier,
        )

        !MapFiles.pmtilesFile(mapasDir).isFile -> MapErrorMessage(
            title = stringResource(R.string.error_pmtiles_title),
            detail = stringResource(
                R.string.error_pmtiles_detail,
                MapFiles.PMTILES_NAME,
                mapasDir.absolutePath,
            ),
            modifier = modifier,
        )

        !MapFiles.glyphsAvailable(mapasDir) || !MapFiles.spritesAvailable(mapasDir) -> MissingResourcesMessage(
            mapasDir = mapasDir,
            glyphsMissing = !MapFiles.glyphsAvailable(mapasDir),
            spritesMissing = !MapFiles.spritesAvailable(mapasDir),
            modifier = modifier,
        )

        else -> MapContent(mapasDir = mapasDir, modifier = modifier)
    }
}

@Composable
private fun MissingResourcesMessage(
    mapasDir: File,
    glyphsMissing: Boolean,
    spritesMissing: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = stringResource(R.string.error_resources_title),
            style = MaterialTheme.typography.titleLarge,
        )
        if (glyphsMissing) {
            Text(
                text = stringResource(R.string.error_glyphs_detail, MapFiles.glyphsDir(mapasDir).absolutePath),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (spritesMissing) {
            Text(
                text = stringResource(R.string.error_sprites_detail, MapFiles.spritesDir(mapasDir).absolutePath),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Text(
            text = stringResource(R.string.error_resources_action),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun MapErrorMessage(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun MapContent(mapasDir: File, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val styleJson = remember(mapasDir) { MapStyle.load(context, mapasDir) }
    val mapView = rememberMapView()
    val locationState = rememberLocationState()
    val recordingState by RecordingStore.session.state.collectAsState()
    val importState by DemImportController.state.collectAsState()
    val contoursVisible by ElevationSettings.contoursVisible.collectAsState()
    val savedRecording by SavedRecordings.selected.collectAsState()
    val density = LocalContext.current.resources.displayMetrics.density

    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var outsideZoneVisible by remember { mutableStateOf(false) }
    var initialFramingDone by remember { mutableStateOf(false) }
    var savedTrackSources by remember { mutableStateOf<SavedTrackSources?>(null) }
    var styleRef by remember { mutableStateOf<Style?>(null) }
    var markerSource by remember { mutableStateOf<GeoJsonSource?>(null) }
    var tapMarkerSource by remember { mutableStateOf<GeoJsonSource?>(null) }
    var trackSource by remember { mutableStateOf<GeoJsonSource?>(null) }
    var routeSource by remember { mutableStateOf<GeoJsonSource?>(null) }
    var tappedPoint by remember { mutableStateOf<LatLng?>(null) }
    var weatherMapPoint by remember { mutableStateOf<WeatherPoint?>(null) }
    var routeMapPoint by remember { mutableStateOf<RoutePoint?>(null) }
    var routePanelOpen by remember { mutableStateOf(false) }
    var detailRange by remember { mutableStateOf<TileRange?>(null) }
    var contourVersion by remember { mutableStateOf(0) }
    val routeController = rememberRouteController(mapasDir)

    // Las teselas de elevación y las curvas cambian solo cuando termina una importación.
    val importedResult = (importState as? DemImportUiState.Done)?.result
    val demImported = remember(mapasDir, importState) { DemFiles.isImported(mapasDir) }
    val elevationModel = remember(mapasDir, importedResult) {
        ElevationModel(ElevationTileLoader(DemFiles.elevationDir(mapasDir)))
    }

    LaunchedEffect(mapView, styleJson) {
        mapView.getMapAsync { map ->
            mapRef = map
            configureMap(map, styleJson, onMapClick = {
                tappedPoint = it
                weatherMapPoint = WeatherPoint(it.latitude, it.longitude)
                routeMapPoint = RoutePoint(it.latitude, it.longitude)
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(it, MapDefaults.TARGET_ZOOM))
            }, onCameraIdle = {
                detailRange = visibleDetailRange(map)
            }) { style ->
                // Orden de capas: curvas, recorrido guardado seleccionado, ruta calculada, línea del
                // recorrido en grabación, marcador del punto tocado y marcador de posición.
                savedTrackSources = SavedTrack.addTo(style)
                routeSource = RouteLine.addTo(style)
                trackSource = TrackLine.addTo(style)
                tapMarkerSource = TapMarker.addTo(style)
                markerSource = LocationMarker.addTo(style)
                styleRef = style
                detailRange = visibleDetailRange(map)
            }
        }
    }

    LaunchedEffect(markerSource, locationState.location) {
        markerSource?.let { source -> LocationMarker.update(source, locationState.location) }
    }

    // Encuadre inicial: con la primera posición recibida, el mapa se centra una sola vez en ella si está
    // dentro de la cobertura; si está fuera, se mantiene la vista de toda la república y se muestra el
    // mensaje de fuera de zona. Sin permiso o con la ubicación desactivada no hay posición y el mapa
    // conserva la vista de toda la república.
    LaunchedEffect(mapRef, locationState.location, locationState.error, initialFramingDone) {
        val map = mapRef ?: return@LaunchedEffect
        val position = locationState.location
        if (initialFramingDone || position == null || locationState.error != null) return@LaunchedEffect
        initialFramingDone = true
        if (MapDefaults.isInsideCoverage(position.latitude, position.longitude)) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(position.latitude, position.longitude),
                    MapDefaults.TARGET_ZOOM,
                ),
            )
        } else {
            outsideZoneVisible = true
        }
    }

    // El GPX del recorrido guardado seleccionado se lee fuera del hilo principal. Si el archivo no puede
    // leerse, no se dibuja nada.
    val savedSegments by produceState<List<List<TrackPoint>>>(initialValue = emptyList(), savedRecording) {
        val file = savedRecording
        value = if (file == null) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                try {
                    GpxReader.read(file)
                } catch (_: GpxFormatException) {
                    emptyList()
                } catch (_: IOException) {
                    emptyList()
                }
            }
        }
    }

    LaunchedEffect(savedTrackSources, savedSegments) {
        savedTrackSources?.let { sources -> SavedTrack.update(sources, savedSegments) }
    }

    LaunchedEffect(mapRef, savedSegments) {
        val map = mapRef
        if (map != null && savedSegments.isNotEmpty()) {
            SavedTrack.fitCamera(map, savedSegments, density)
        }
    }

    LaunchedEffect(tapMarkerSource, tappedPoint) {
        tapMarkerSource?.let { source -> TapMarker.update(source, tappedPoint) }
    }

    LaunchedEffect(trackSource, recordingState.segments) {
        trackSource?.let { source -> TrackLine.update(source, recordingState.segments) }
    }

    LaunchedEffect(routeSource, routeController.result) {
        routeSource?.let { source -> RouteLine.update(source, routeController.result?.shape.orEmpty()) }
    }

    LaunchedEffect(styleRef, demImported, importedResult) {
        val style = styleRef
        if (style != null && demImported) {
            ContourLayer.ensure(style, DemFiles.stateDirs(mapasDir), ElevationSettings.contoursVisible.value)
            contourVersion++
        }
    }

    LaunchedEffect(styleRef, contoursVisible) {
        styleRef?.let { style -> ContourLayer.setVisible(style, contoursVisible) }
    }

    // Las curvas de detalle se cargan solo para las teselas visibles, desde el zoom 13.
    LaunchedEffect(styleRef, detailRange, contoursVisible, demImported, contourVersion) {
        val style = styleRef ?: return@LaunchedEffect
        val range = detailRange
        val geoJson = if (range == null || !contoursVisible || !demImported) {
            ContourLayer.EMPTY_COLLECTION
        } else {
            withContext(Dispatchers.IO) { DetailContours.load(DemFiles.stateDirs(mapasDir), range) }
        }
        ContourLayer.setDetail(style, geoJson)
    }

    val tapResult by produceState<TapResult?>(initialValue = null, tappedPoint, elevationModel, demImported) {
        val point = tappedPoint
        value = if (point == null) {
            null
        } else {
            withContext(Dispatchers.Default) {
                ElevationLookup.resolve(elevationModel, demImported, point.longitude, point.latitude)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { mapView },
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            locationState.error?.let { error -> LocationErrorBanner(error = error) }
            if (locationState.error == null && locationState.location == null) {
                LocationWaitingNotice(modifier = Modifier.fillMaxWidth())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                DemImportButton(mapasDir = mapasDir)
                Column(
                    modifier = Modifier.padding(start = 8.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WeatherControls(
                        currentPosition = locationState.location?.let { WeatherPoint(it.latitude, it.longitude) },
                        mapPoint = weatherMapPoint,
                    )
                    RouteButton(onClick = { routePanelOpen = !routePanelOpen })
                    CenterLocationButton(
                        enabled = mapRef != null && locationState.error == null && locationState.location != null,
                        onClick = {
                            val map = mapRef
                            val position = locationState.location
                            if (map != null && position != null) {
                                if (MapDefaults.isInsideCoverage(position.latitude, position.longitude)) {
                                    outsideZoneVisible = false
                                    map.animateCamera(
                                        CameraUpdateFactory.newLatLngZoom(
                                            LatLng(position.latitude, position.longitude),
                                            MapDefaults.TARGET_ZOOM,
                                        ),
                                    )
                                } else {
                                    outsideZoneVisible = true
                                }
                            }
                        },
                    )
                    ElevationControls(
                        model = elevationModel,
                        demImported = demImported,
                        location = locationState.location,
                    )
                }
            }
            if (outsideZoneVisible) {
                OutsideZoneMessage(onDismiss = { outsideZoneVisible = false })
            }
            tapResult?.let { result ->
                TapAltitudeMessage(result = result, onDismiss = { tappedPoint = null })
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (routePanelOpen) {
                RoutePanel(
                    controller = routeController,
                    mapasDir = mapasDir,
                    mapPoint = routeMapPoint,
                    currentPosition = locationState.location?.let { RoutePoint(it.latitude, it.longitude) },
                    onClose = { routePanelOpen = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            RecordingPanel(canStart = locationState.error != LocationError.PERMISSION_DENIED)
        }
    }
}

@Composable
private fun LocationErrorBanner(error: LocationError, modifier: Modifier = Modifier) {
    val (titleRes, detailRes) = when (error) {
        LocationError.PERMISSION_DENIED ->
            R.string.error_location_permission_title to R.string.error_location_permission_detail

        LocationError.PROVIDER_DISABLED ->
            R.string.error_location_disabled_title to R.string.error_location_disabled_detail
    }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(detailRes),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** [onStyleLoaded] se invoca cuando el estilo termina de cargar. */
private fun configureMap(
    map: MapLibreMap,
    styleJson: String,
    onMapClick: (LatLng) -> Unit,
    onCameraIdle: () -> Unit,
    onStyleLoaded: (Style) -> Unit,
) {
    map.setMinZoomPreference(MapDefaults.MIN_ZOOM)
    map.setMaxZoomPreference(MapDefaults.MAX_ZOOM)
    val coverage = MapDefaults.coverageBounds()
    map.setLatLngBoundsForCameraTarget(coverage)
    // Vista inicial: toda la república. Se ajusta al bbox de cobertura; sin dimensiones de vista todavía,
    // se usa el centro del bbox con el zoom mínimo.
    map.cameraPosition = map.getCameraForLatLngBounds(coverage, intArrayOf(0, 0, 0, 0))
        ?: CameraPosition.Builder()
            .target(coverage.center)
            .zoom(MapDefaults.MIN_ZOOM)
            .build()
    map.addOnMapClickListener { point ->
        onMapClick(point)
        true
    }
    map.addOnCameraIdleListener(onCameraIdle)
    map.setStyle(Style.Builder().fromJson(styleJson), onStyleLoaded)
}

/** Devuelve `null` si el zoom actual es menor que [ContourLayer.DETAIL_MIN_ZOOM]. */
private fun visibleDetailRange(map: MapLibreMap): TileRange? {
    if (map.cameraPosition.zoom < ContourLayer.DETAIL_MIN_ZOOM) return null
    val bounds = map.projection.visibleRegion.latLngBounds
    return DetailContours.range(
        west = bounds.longitudeWest,
        south = bounds.latitudeSouth,
        east = bounds.longitudeEast,
        north = bounds.latitudeNorth,
    )
}

/**
 * Reenvía al [MapView] los eventos del ciclo de vida. Si la composición sale antes de ON_DESTROY,
 * lleva el mapa al estado destruido recorriendo los pasos pendientes.
 */
@Composable
private fun rememberMapView(): MapView {
    val context = LocalContext.current
    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        MapView(context)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(lifecycle, mapView) {
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(Bundle())
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    destroyed = true
                    mapView.onDestroy()
                }

                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (!destroyed) {
                val state = lifecycle.currentState
                if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
                if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
                mapView.onDestroy()
            }
        }
    }
    return mapView
}
