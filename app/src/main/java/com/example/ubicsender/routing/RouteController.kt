package com.example.ubicsender.routing

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

sealed interface RouteUiState {
    data object Idle : RouteUiState

    data object Calculating : RouteUiState

    data class Done(val result: RouteResult) : RouteUiState

    data class MissingFiles(val missing: RouteFiles.Missing) : RouteUiState

    data class Failed(val error: RouteError) : RouteUiState
}

/**
 * El cálculo se inicia solo al invocar [calculate]. Cambiar el origen o el destino descarta la ruta
 * mostrada, salvo que haya un cálculo en curso.
 */
@Stable
class RouteController(
    private val context: Context,
    private val mapasDir: File,
    private val scope: CoroutineScope,
) {
    var origin by mutableStateOf<RoutePoint?>(null)
        private set

    var destination by mutableStateOf<RoutePoint?>(null)
        private set

    var state by mutableStateOf<RouteUiState>(RouteUiState.Idle)
        private set

    val result: RouteResult? get() = (state as? RouteUiState.Done)?.result

    fun chooseOrigin(point: RoutePoint) {
        origin = point
        discardRoute()
    }

    fun chooseDestination(point: RoutePoint) {
        destination = point
        discardRoute()
    }

    fun clear() {
        origin = null
        destination = null
        state = RouteUiState.Idle
    }

    /**
     * Inicia el cálculo en [scope]. No hace nada si falta el origen o el destino, o si ya hay un cálculo
     * en curso. Si faltan archivos del motor de rutas, el estado pasa a [RouteUiState.MissingFiles] y
     * no se invoca el motor.
     */
    fun calculate() {
        val from = origin ?: return
        val to = destination ?: return
        if (state == RouteUiState.Calculating) return

        val missing = RouteFiles.missing(mapasDir)
        if (missing.any) {
            state = RouteUiState.MissingFiles(missing)
            return
        }
        state = RouteUiState.Calculating
        scope.launch {
            state = when (val outcome = RouteEngine.calculate(context, mapasDir, from, to)) {
                is RouteOutcome.Success -> RouteUiState.Done(outcome.result)
                is RouteOutcome.Failure -> RouteUiState.Failed(outcome.error)
            }
        }
    }

    private fun discardRoute() {
        if (state != RouteUiState.Calculating) state = RouteUiState.Idle
    }
}

@Composable
fun rememberRouteController(mapasDir: File): RouteController {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember(mapasDir) { RouteController(context, mapasDir, scope) }
}
