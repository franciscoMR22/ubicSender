package com.example.ubicsender.elevation

import android.location.Location
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ubicsender.R
import com.example.ubicsender.recording.SavedRecordings
import com.example.ubicsender.recording.toTrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ElevationControls(
    model: ElevationModel,
    demImported: Boolean,
    location: Location?,
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }
    val source by ElevationSettings.source.collectAsState()

    Column(modifier = modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { showDialog = true }) { Text(stringResource(R.string.elevation_button)) }
        if (location != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 4.dp,
            ) {
                CurrentAltitudeText(
                    model = model,
                    demImported = demImported,
                    location = location,
                    source = source,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (showDialog) {
        ElevationDialog(model = model, demImported = demImported, location = location, onDismiss = { showDialog = false })
    }
}

@Composable
private fun CurrentAltitudeText(
    model: ElevationModel,
    demImported: Boolean,
    location: Location,
    source: ElevationSource,
    modifier: Modifier = Modifier,
) {
    val dem by produceState<TapResult?>(initialValue = null, location, model, demImported) {
        value = withContext(Dispatchers.Default) {
            ElevationLookup.resolve(model, demImported, location.longitude, location.latitude)
        }
    }
    val gps = location.toTrackPoint().altitudeMeters

    Column(modifier = modifier) {
        if (source != ElevationSource.GPS) {
            Text(text = demText(dem), style = MaterialTheme.typography.bodySmall)
        }
        if (source != ElevationSource.DEM) {
            Text(text = gpsText(gps), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun demText(result: TapResult?): String = when (result) {
    null -> stringResource(R.string.elevation_dem_loading)
    is TapResult.Altitude -> stringResource(R.string.elevation_dem_value, Math.round(result.meters))
    TapResult.OutsideDem -> stringResource(R.string.elevation_dem_outside)
    TapResult.DemNotImported -> stringResource(R.string.elevation_dem_not_imported)
}

@Composable
private fun gpsText(meters: Double?): String =
    if (meters == null) stringResource(R.string.elevation_gps_missing)
    else stringResource(R.string.elevation_gps_value, Math.round(meters))

@Composable
fun TapAltitudeMessage(result: TapResult, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when (result) {
                    is TapResult.Altitude -> stringResource(R.string.elevation_tap_altitude, Math.round(result.meters))
                    TapResult.OutsideDem -> stringResource(R.string.elevation_tap_outside)
                    TapResult.DemNotImported -> stringResource(R.string.elevation_tap_not_imported)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false),
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.elevation_tap_reset)) }
        }
    }
}

private sealed interface ProfileState {
    data object Loading : ProfileState
    data class Ready(val profile: TrackProfile) : ProfileState
    data class Failed(val message: String) : ProfileState
}

@Composable
private fun ElevationDialog(
    model: ElevationModel,
    demImported: Boolean,
    location: Location?,
    onDismiss: () -> Unit,
) {
    val contoursVisible by ElevationSettings.contoursVisible.collectAsState()
    val source by ElevationSettings.source.collectAsState()
    val selected by SavedRecordings.selected.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.elevation_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.elevation_contours_switch),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = contoursVisible,
                        onCheckedChange = { ElevationSettings.setContoursVisible(it) },
                        enabled = demImported,
                    )
                }
                if (!demImported) {
                    Text(
                        text = stringResource(R.string.elevation_contours_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Text(stringResource(R.string.elevation_source_title), style = MaterialTheme.typography.titleSmall)
                SourceOption(R.string.elevation_source_dem, ElevationSource.DEM, source)
                SourceOption(R.string.elevation_source_gps, ElevationSource.GPS, source)
                SourceOption(R.string.elevation_source_both, ElevationSource.BOTH, source)

                Text(stringResource(R.string.elevation_current_title), style = MaterialTheme.typography.titleSmall)
                if (location == null) {
                    Text(stringResource(R.string.elevation_current_none), style = MaterialTheme.typography.bodyMedium)
                } else {
                    CurrentAltitudeText(model, demImported, location, source)
                }

                SelectedTrackSection(model = model, selected = selected, source = source)

                Text(
                    text = stringResource(R.string.elevation_credit),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.elevation_credit_derived),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun SourceOption(labelRes: Int, option: ElevationSource, current: ElevationSource) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = current == option, onClick = { ElevationSettings.setSource(option) })
        Text(stringResource(labelRes))
    }
}

@Composable
private fun SelectedTrackSection(model: ElevationModel, selected: File?, source: ElevationSource) {
    if (selected == null) {
        Text(stringResource(R.string.elevation_profile_none), style = MaterialTheme.typography.bodyMedium)
        return
    }

    val state by produceState<ProfileState>(initialValue = ProfileState.Loading, selected, model) {
        value = ProfileState.Loading
        value = withContext(Dispatchers.Default) {
            try {
                val segments = GpxReader.read(selected)
                ProfileState.Ready(TrackProfileBuilder.build(segments, model))
            } catch (e: GpxFormatException) {
                ProfileState.Failed(e.message.orEmpty())
            } catch (e: java.io.IOException) {
                ProfileState.Failed(e.message.orEmpty())
            }
        }
    }

    Text(
        text = stringResource(R.string.elevation_profile_title, selected.nameWithoutExtension),
        style = MaterialTheme.typography.titleSmall,
    )
    when (val current = state) {
        ProfileState.Loading -> Text(stringResource(R.string.elevation_profile_loading))
        is ProfileState.Failed -> Text(stringResource(R.string.elevation_profile_error, current.message))
        is ProfileState.Ready -> {
            val profile = current.profile
            if (profile.points.isEmpty()) {
                Text(stringResource(R.string.elevation_profile_empty))
            } else {
                Text(
                    text = stringResource(R.string.elevation_profile_distance, profile.totalDistanceMeters / 1000.0),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (source != ElevationSource.GPS) {
                    GainText(R.string.elevation_gain_dem, R.string.elevation_gain_dem_missing, profile.demGain)
                }
                if (source != ElevationSource.DEM) {
                    GainText(R.string.elevation_gain_gps, R.string.elevation_gain_gps_missing, profile.gpsGain)
                }
                ProfileChart(profile = profile, source = source)
            }
        }
    }
}

@Composable
private fun GainText(valueRes: Int, missingRes: Int, gain: ElevationGain?) {
    Text(
        text = if (gain == null) {
            stringResource(missingRes)
        } else {
            stringResource(valueRes, Math.round(gain.ascent), Math.round(gain.descent))
        },
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun ProfileChart(profile: TrackProfile, source: ElevationSource, modifier: Modifier = Modifier) {
    val showDem = source != ElevationSource.GPS
    val showGps = source != ElevationSource.DEM
    val points = remember(profile) { TrackProfileBuilder.downsample(profile.points, MAX_CHART_POINTS) }
    val values = points.flatMap { listOfNotNull(if (showDem) it.demElevation else null, if (showGps) it.gpsElevation else null) }
    if (values.isEmpty()) {
        Text(stringResource(R.string.elevation_chart_empty), style = MaterialTheme.typography.bodySmall)
        return
    }
    val minValue = values.min()
    val maxValue = values.max()
    val span = (maxValue - minValue).coerceAtLeast(1.0)
    val totalDistance = profile.totalDistanceMeters.coerceAtLeast(1.0)
    val demColor = MaterialTheme.colorScheme.primary
    val gpsColor = MaterialTheme.colorScheme.tertiary

    Column(modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (showDem) Text(stringResource(R.string.elevation_source_dem), color = demColor, style = MaterialTheme.typography.labelMedium)
            if (showGps) Text(stringResource(R.string.elevation_source_gps), color = gpsColor, style = MaterialTheme.typography.labelMedium)
            Text(
                text = stringResource(R.string.elevation_chart_range, Math.round(minValue), Math.round(maxValue)),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .padding(vertical = 4.dp),
        ) {
            fun series(selector: (ProfilePoint) -> Double?, color: Color) {
                val path = Path()
                var drawing = false
                for (p in points) {
                    val v = selector(p)
                    if (v == null) {
                        drawing = false
                        continue
                    }
                    val x = (p.distanceMeters / totalDistance * size.width).toFloat()
                    val y = (size.height - (v - minValue) / span * size.height).toFloat()
                    if (drawing) path.lineTo(x, y) else path.moveTo(x, y)
                    drawing = true
                }
                drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
            }
            drawLine(Color.Gray, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
            drawLine(Color.Gray, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 1.dp.toPx())
            if (showDem) series({ it.demElevation }, demColor)
            if (showGps) series({ it.gpsElevation }, gpsColor)
        }
        Text(
            text = stringResource(R.string.elevation_chart_distance, profile.totalDistanceMeters / 1000.0),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private const val MAX_CHART_POINTS = 600
