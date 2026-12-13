package com.example.ubicsender.dem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ubicsender.R
import java.io.File

/**
 * Botón que abre el diálogo de importación del DEM.
 *
 * @param mapasDir carpeta `mapas` del directorio externo de la aplicación.
 */
@Composable
fun DemImportButton(mapasDir: File, modifier: Modifier = Modifier) {
    var dialogOpen by remember { mutableStateOf(false) }

    Button(onClick = { dialogOpen = true }, modifier = modifier) {
        Text(stringResource(R.string.dem_action_import))
    }

    if (dialogOpen) {
        DemImportDialog(mapasDir = mapasDir, onDismiss = { dialogOpen = false })
    }
}

/** Diálogo de importación del DEM. La importación continúa en segundo plano si el diálogo se cierra. */
@Composable
private fun DemImportDialog(mapasDir: File, onDismiss: () -> Unit) {
    val state by DemImportController.state.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dem_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (val current = state) {
                    DemImportUiState.Idle -> TiffSections(mapasDir = mapasDir)

                    is DemImportUiState.Running -> {
                        Text(
                            text = stringResource(
                                R.string.dem_progress,
                                stringResource(stageLabel(current.stage)),
                                (current.fraction * 100).toInt().coerceIn(0, 100),
                            ),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        LinearProgressIndicator(progress = { current.fraction }, modifier = Modifier.fillMaxWidth())
                    }

                    is DemImportUiState.Done -> {
                        Text(
                            text = stringResource(
                                R.string.dem_done,
                                current.result.tiffName,
                                current.result.tileCount,
                                current.result.contourLineCount,
                                current.result.minElevation,
                                current.result.maxElevation,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { DemImportController.dismiss() }) {
                            Text(stringResource(R.string.action_accept))
                        }
                    }

                    is DemImportUiState.Failed -> {
                        val demDir = DemFiles.demDir(mapasDir)
                        Text(
                            text = stringResource(errorTitle(current.failure.error)),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = errorDetail(current.failure, demDir.absolutePath),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val failedTiff = current.failure.tiffName?.let { File(demDir, it) }
                        if (failedTiff != null && failedTiff.isFile) {
                            Button(onClick = { DemImportController.start(mapasDir, failedTiff) }) {
                                Text(stringResource(R.string.dem_action_retry))
                            }
                        }
                        TextButton(onClick = { DemImportController.dismiss() }) {
                            Text(stringResource(R.string.action_accept))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/**
 * Lista los TIFF de la carpeta del DEM separados en disponibles e importados. Un TIFF cuenta como importado
 * cuando existe el `regional.geojson` de la carpeta de curvas de su estado; solo los disponibles pueden
 * seleccionarse.
 */
@Composable
private fun TiffSections(mapasDir: File) {
    val demDir = DemFiles.demDir(mapasDir)
    var classified by remember { mutableStateOf(DemFiles.classifyTiffs(mapasDir, demDir)) }
    var selectedName by remember { mutableStateOf<String?>(null) }

    val (available, imported) = classified
    val selected = available.firstOrNull { it.name == selectedName }

    if (available.isEmpty() && imported.isEmpty()) {
        Text(
            text = stringResource(R.string.dem_error_no_tiff_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        Text(
            text = stringResource(R.string.dem_error_no_tiff_detail, demDir.absolutePath),
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        Text(text = stringResource(R.string.dem_section_available), style = MaterialTheme.typography.titleSmall)
        if (available.isEmpty()) {
            Text(
                text = stringResource(R.string.dem_none_available),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            for (tiff in available) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = tiff.name == selectedName, onClick = { selectedName = tiff.name })
                    Text(text = tiff.name, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Text(
            text = stringResource(R.string.dem_section_imported),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (imported.isEmpty()) {
            Text(
                text = stringResource(R.string.dem_none_imported),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            for (tiff in imported) {
                Text(text = tiff.name, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            enabled = selected != null,
            onClick = { selected?.let { DemImportController.start(mapasDir, it) } },
        ) {
            Text(stringResource(R.string.dem_action_start))
        }
        TextButton(onClick = { classified = DemFiles.classifyTiffs(mapasDir, demDir) }) {
            Text(stringResource(R.string.dem_action_refresh))
        }
    }
}

private fun stageLabel(stage: DemImportStage): Int = when (stage) {
    DemImportStage.READING -> R.string.dem_stage_reading
    DemImportStage.TILES -> R.string.dem_stage_tiles
    DemImportStage.CONTOURS -> R.string.dem_stage_contours
    DemImportStage.FINISHING -> R.string.dem_stage_finishing
}

private fun errorTitle(error: DemImportError): Int = when (error) {
    DemImportError.NO_TIFF -> R.string.dem_error_no_tiff_title
    DemImportError.UNREADABLE -> R.string.dem_error_unreadable_title
    DemImportError.WRITE_FAILED -> R.string.dem_error_write_title
}

@Composable
private fun errorDetail(failure: DemImportResult.Failure, demDir: String): String {
    val name = failure.tiffName.orEmpty()
    val technical = failure.detail.orEmpty()
    return when (failure.error) {
        DemImportError.NO_TIFF -> stringResource(R.string.dem_error_no_tiff_detail, demDir)
        DemImportError.UNREADABLE -> stringResource(R.string.dem_error_unreadable_detail, name, technical, demDir)
        DemImportError.WRITE_FAILED -> stringResource(R.string.dem_error_write_detail, technical)
    }
}
