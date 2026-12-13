package com.example.ubicsender.recording

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ubicsender.R
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun RecordingPanel(canStart: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by RecordingStore.session.state.collectAsState()
    val selected by SavedRecordings.selected.collectAsState()

    val settingsStore = remember { NameSettingsStore(context) }
    var nameSettings by remember { mutableStateOf(settingsStore.load()) }
    var showStartDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showListDialog by remember { mutableStateOf(false) }
    var pendingName by remember { mutableStateOf("") }
    var backgroundAllowed by remember { mutableStateOf(BackgroundExecution.isAllowed(context)) }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                backgroundAllowed = BackgroundExecution.isAllowed(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // El resultado de la solicitud no condiciona el inicio: sin el permiso de notificaciones, el
    // servicio continúa en ejecución sin mostrar la notificación.
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { RecordingService.start(context, pendingName) }

    fun begin(name: String) {
        pendingName = name
        val needsRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsRequest) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            RecordingService.start(context, name)
        }
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = when (state.status) {
                    RecordingStatus.IDLE -> stringResource(R.string.recording_status_idle)
                    RecordingStatus.RECORDING ->
                        stringResource(R.string.recording_status_recording, state.name.orEmpty(), state.pointCount)

                    RecordingStatus.PAUSED ->
                        stringResource(R.string.recording_status_paused, state.name.orEmpty(), state.pointCount)
                },
                style = MaterialTheme.typography.titleSmall,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state.status) {
                    RecordingStatus.IDLE -> Button(
                        onClick = { showStartDialog = true },
                        enabled = canStart,
                    ) { Text(stringResource(R.string.recording_action_start)) }

                    RecordingStatus.RECORDING -> {
                        Button(onClick = { RecordingService.pause(context) }) {
                            Text(stringResource(R.string.recording_action_pause))
                        }
                        Button(onClick = { RecordingService.stop(context) }) {
                            Text(stringResource(R.string.recording_action_stop))
                        }
                    }

                    RecordingStatus.PAUSED -> {
                        Button(onClick = { RecordingService.resume(context) }) {
                            Text(stringResource(R.string.recording_action_resume))
                        }
                        Button(onClick = { RecordingService.stop(context) }) {
                            Text(stringResource(R.string.recording_action_stop))
                        }
                    }
                }
                TextButton(onClick = { showListDialog = true }) {
                    Text(stringResource(R.string.recording_action_saved))
                }
            }

            selected?.let { file ->
                Text(
                    text = stringResource(R.string.recording_selected, file.nameWithoutExtension),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            state.error?.let { error ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            when (error) {
                                RecordingError.FILE_CREATE_FAILED -> R.string.recording_error_create
                                RecordingError.FILE_WRITE_FAILED -> R.string.recording_error_write
                                RecordingError.PERMISSION_DENIED -> R.string.recording_error_permission
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { RecordingStore.session.clearError() }) {
                        Text(stringResource(R.string.action_accept))
                    }
                }
            }

            if (backgroundAllowed) {
                Text(
                    text = stringResource(R.string.background_allowed),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text(
                    text = stringResource(R.string.background_rejected),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = { BackgroundExecution.openExemptionSettings(context) }) {
                    Text(stringResource(R.string.background_action))
                }
            }
        }
    }

    if (showStartDialog) {
        StartDialog(
            settings = nameSettings,
            onConfirm = { name ->
                showStartDialog = false
                begin(name)
            },
            onOpenSettings = { showSettingsDialog = true },
            onDismiss = { showStartDialog = false },
        )
    }

    if (showSettingsDialog) {
        NameSettingsDialog(
            settings = nameSettings,
            onSave = { updated ->
                settingsStore.save(updated)
                nameSettings = updated
                showSettingsDialog = false
            },
            onDismiss = { showSettingsDialog = false },
        )
    }

    if (showListDialog) {
        SavedRecordingsDialog(
            selected = selected,
            refreshKey = state.status,
            onSelect = { SavedRecordings.select(it) },
            onDismiss = { showListDialog = false },
        )
    }
}

@Composable
private fun StartDialog(
    settings: NameSettings,
    onConfirm: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    val generic = remember(settings) { settings.genericName(System.currentTimeMillis()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.start_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.start_dialog_name_label)) },
                    placeholder = { Text(generic) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.start_dialog_hint, generic),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.start_dialog_settings))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(stringResource(R.string.recording_action_start)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun NameSettingsDialog(
    settings: NameSettings,
    onSave: (NameSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var pattern by remember { mutableStateOf(settings.pattern) }
    var useDeviceZone by remember { mutableStateOf(settings.zoneId == null) }
    var zoneText by remember { mutableStateOf(settings.zoneId.orEmpty()) }

    val patternValid = RecordingNames.isValidPattern(pattern)
    val zoneValid = useDeviceZone || RecordingNames.isValidZoneId(zoneText.trim())
    val candidate = if (patternValid && zoneValid) {
        NameSettings(pattern = pattern, zoneId = if (useDeviceZone) null else zoneText.trim())
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text(stringResource(R.string.settings_pattern_label)) },
                    isError = !patternValid,
                    supportingText = { if (!patternValid) Text(stringResource(R.string.settings_pattern_invalid)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.settings_use_device_zone),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = useDeviceZone, onCheckedChange = { useDeviceZone = it })
                }
                if (!useDeviceZone) {
                    OutlinedTextField(
                        value = zoneText,
                        onValueChange = { zoneText = it },
                        label = { Text(stringResource(R.string.settings_zone_label)) },
                        isError = !zoneValid,
                        supportingText = { if (!zoneValid) Text(stringResource(R.string.settings_zone_invalid)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                candidate?.let {
                    Text(
                        text = stringResource(
                            R.string.settings_preview,
                            it.genericName(System.currentTimeMillis()),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { candidate?.let(onSave) }, enabled = candidate != null) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** La lista se vuelve a leer al abrirse y cuando cambia [refreshKey]. */
@Composable
private fun SavedRecordingsDialog(
    selected: File?,
    refreshKey: Any,
    onSelect: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val directory = remember { SavedRecordings.directory(context) }
    val files = remember(refreshKey) { directory?.let { SavedRecordings.list(it) }.orEmpty() }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.saved_dialog_title)) },
        text = {
            when {
                directory == null -> Text(stringResource(R.string.error_storage_detail))

                files.isEmpty() -> Text(stringResource(R.string.saved_dialog_empty, directory.absolutePath))

                else -> LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(files, key = { it.absolutePath }) { file ->
                        val isSelected = file.absolutePath == selected?.absolutePath
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(file) }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                text = if (isSelected) {
                                    stringResource(R.string.saved_dialog_item_selected, file.nameWithoutExtension)
                                } else {
                                    file.nameWithoutExtension
                                },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = dateFormat.format(Date(file.lastModified())),
                                style = MaterialTheme.typography.bodySmall,
                            )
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
