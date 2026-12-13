package com.example.ubicsender.dem

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface DemImportUiState {
    data object Idle : DemImportUiState

    data class Running(val stage: DemImportStage, val fraction: Float) : DemImportUiState

    data class Done(val result: DemImportResult.Success) : DemImportUiState

    data class Failed(val failure: DemImportResult.Failure) : DemImportUiState
}

/**
 * Ejecuta la importación del DEM en segundo plano y publica su estado. La importación continúa si la
 * pantalla se recrea, porque no depende del ciclo de vida de la interfaz.
 */
object DemImportController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutableState = MutableStateFlow<DemImportUiState>(DemImportUiState.Idle)

    val state: StateFlow<DemImportUiState> = mutableState.asStateFlow()

    /** Inicia la importación de [tiff] sobre [mapasDir]. No hace nada si ya hay una importación en curso. */
    fun start(mapasDir: File, tiff: File) {
        val started = synchronized(this) {
            if (mutableState.value is DemImportUiState.Running) {
                false
            } else {
                mutableState.value = DemImportUiState.Running(DemImportStage.READING, 0f)
                true
            }
        }
        if (!started) return

        scope.launch {
            val job = coroutineContext[Job]
            val result = DemImporter().import(
                mapasDir = mapasDir,
                tiff = tiff,
                onProgress = { stage, fraction -> mutableState.value = DemImportUiState.Running(stage, fraction) },
                isCancelled = { job?.isActive == false },
            )
            mutableState.value = when (result) {
                is DemImportResult.Success -> DemImportUiState.Done(result)
                is DemImportResult.Failure -> DemImportUiState.Failed(result)
                DemImportResult.Cancelled -> DemImportUiState.Idle
            }
        }
    }

    /** Descarta el resultado o la falla mostrados y vuelve al estado inicial. No actúa durante una importación en curso. */
    fun dismiss() {
        if (mutableState.value !is DemImportUiState.Running) {
            mutableState.value = DemImportUiState.Idle
        }
    }
}
