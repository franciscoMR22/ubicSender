package com.example.ubicsender.routing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ubicsender.R
import java.io.File

@Composable
fun RouteButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier) {
        Text(stringResource(R.string.route_button))
    }
}

/**
 * No es modal, para poder tocar el mapa con el panel abierto.
 *
 * @param mapPoint último punto tocado en el mapa, o `null` si aún no se ha tocado ninguno.
 * @param currentPosition posición actual del usuario, o `null` si aún no hay ubicación.
 */
@Composable
fun RoutePanel(
    controller: RouteController,
    mapasDir: File,
    mapPoint: RoutePoint?,
    currentPosition: RoutePoint?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.route_title), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
            }

            PointRow(
                label = stringResource(R.string.route_origin),
                point = controller.origin,
            ) {
                TextButton(onClick = { mapPoint?.let(controller::chooseOrigin) }, enabled = mapPoint != null) {
                    Text(stringResource(R.string.route_use_map_point))
                }
                TextButton(
                    onClick = { currentPosition?.let(controller::chooseOrigin) },
                    enabled = currentPosition != null,
                ) {
                    Text(stringResource(R.string.route_use_current_position))
                }
            }
            PointRow(
                label = stringResource(R.string.route_destination),
                point = controller.destination,
            ) {
                TextButton(onClick = { mapPoint?.let(controller::chooseDestination) }, enabled = mapPoint != null) {
                    Text(stringResource(R.string.route_use_map_point))
                }
            }
            if (mapPoint == null) {
                Text(stringResource(R.string.route_map_point_missing), style = MaterialTheme.typography.bodySmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = controller::calculate,
                    enabled = controller.origin != null &&
                        controller.destination != null &&
                        controller.state != RouteUiState.Calculating,
                ) {
                    Text(stringResource(R.string.route_calculate))
                }
                TextButton(onClick = controller::clear) { Text(stringResource(R.string.route_clear)) }
            }

            when (val state = controller.state) {
                RouteUiState.Idle -> Unit
                RouteUiState.Calculating -> Text(stringResource(R.string.route_calculating))
                is RouteUiState.Done -> RouteSummary(state.result)
                is RouteUiState.MissingFiles -> MissingFilesMessage(state.missing, mapasDir)
                is RouteUiState.Failed -> FailureMessage(state.error)
            }
        }
    }
}

@Composable
private fun PointRow(label: String, point: RoutePoint?, actions: @Composable () -> Unit) {
    Column {
        Text(
            text = stringResource(
                R.string.route_point_value,
                label,
                point?.let { RouteFormat.coordinates(it) } ?: stringResource(R.string.route_point_undefined),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { actions() }
    }
}

@Composable
private fun RouteSummary(result: RouteResult) {
    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.route_distance, RouteFormat.distance(result.distanceKm)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.route_time, RouteFormat.duration(result.timeSeconds)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(
                R.string.route_ascent,
                result.ascentMeters?.let { RouteFormat.meters(it) } ?: stringResource(R.string.route_no_data),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(
                R.string.route_descent,
                result.descentMeters?.let { RouteFormat.meters(it) } ?: stringResource(R.string.route_no_data),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun MissingFilesMessage(missing: RouteFiles.Missing, mapasDir: File) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.route_error_files_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        if (missing.tar) {
            Text(
                stringResource(
                    R.string.route_error_tar_detail,
                    RouteFiles.TAR_NAME,
                    RouteFiles.valhallaDir(mapasDir).absolutePath,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (missing.elevation) {
            Text(
                stringResource(R.string.route_error_elevation_detail, RouteFiles.skadiDir(mapasDir).absolutePath),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(stringResource(R.string.route_error_files_action), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FailureMessage(error: RouteError) {
    val (titleRes, detailRes) = when (error) {
        RouteError.NO_ROUTE -> R.string.route_error_no_route_title to R.string.route_error_no_route_detail
        RouteError.ENGINE -> R.string.route_error_engine_title to R.string.route_error_engine_detail
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        Text(stringResource(detailRes), style = MaterialTheme.typography.bodyMedium)
    }
}
