package com.example.ubicsender.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException

enum class RecordingStatus { IDLE, RECORDING, PAUSED }

enum class RecordingError {
    /** No se pudo crear el archivo GPX. */
    FILE_CREATE_FAILED,

    /** No se pudo escribir un punto en el archivo GPX; la grabación se detuvo. */
    FILE_WRITE_FAILED,

    /** El permiso de ubicación precisa no está concedido. */
    PERMISSION_DENIED,
}

/**
 * Estado observable de la grabación.
 *
 * @property name nombre del recorrido en curso, o `null` si no hay grabación.
 * @property file archivo GPX del recorrido en curso, o `null` si no hay grabación.
 * @property segments vértices del recorrido en curso, agrupados por segmento.
 * @property pointCount cantidad de puntos escritos en el recorrido en curso.
 * @property error última falla de la grabación, o `null`.
 */
data class RecordingState(
    val status: RecordingStatus = RecordingStatus.IDLE,
    val name: String? = null,
    val file: File? = null,
    val segments: List<List<LonLat>> = emptyList(),
    val pointCount: Int = 0,
    val error: RecordingError? = null,
)

/**
 * Coordina el escritor GPX y el estado observable. No depende de Android. No es seguro entre hilos:
 * todas las llamadas deben hacerse desde un único hilo.
 */
class RecordingSession(initial: RecordingState = RecordingState()) {

    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<RecordingState> = mutableState.asStateFlow()

    private var writer: GpxWriter? = null
    private var newSegmentPending = true

    /**
     * Inicia una grabación: crea el archivo GPX en [directory] a partir de [name] y pasa al estado
     * [RecordingStatus.RECORDING].
     *
     * @return el archivo creado, o `null` si ya hay una grabación en curso o si no se pudo crear el
     * archivo (en ese caso el estado queda con [RecordingError.FILE_CREATE_FAILED]).
     */
    fun start(directory: File, name: String, nowMillis: Long): File? {
        if (mutableState.value.status != RecordingStatus.IDLE) return null
        return try {
            if (!directory.exists() && !directory.mkdirs()) throw IOException("No se pudo crear la carpeta de recorridos")
            val file = RecordingNames.uniqueGpxFile(directory, RecordingNames.fileBaseName(name))
            writer = GpxWriter(file, name, nowMillis)
            newSegmentPending = true
            mutableState.value = RecordingState(
                status = RecordingStatus.RECORDING,
                name = name,
                file = file,
            )
            file
        } catch (_: IOException) {
            writer = null
            mutableState.value = RecordingState(error = RecordingError.FILE_CREATE_FAILED)
            null
        }
    }

    /**
     * Escribe [point] en el archivo y lo agrega a la línea del mapa. Se ignora si el estado no es
     * [RecordingStatus.RECORDING]. Si la escritura falla, detiene la grabación y registra
     * [RecordingError.FILE_WRITE_FAILED].
     */
    fun addPoint(point: TrackPoint) {
        val current = mutableState.value
        if (current.status != RecordingStatus.RECORDING) return
        try {
            writer?.addPoint(point)
        } catch (_: IOException) {
            closeWriter()
            mutableState.value = RecordingState(error = RecordingError.FILE_WRITE_FAILED)
            return
        }
        val vertex = LonLat(point.longitude, point.latitude)
        val segments = if (newSegmentPending || current.segments.isEmpty()) {
            current.segments + listOf(listOf(vertex))
        } else {
            current.segments.dropLast(1) + listOf(current.segments.last() + vertex)
        }
        newSegmentPending = false
        mutableState.value = current.copy(segments = segments, pointCount = current.pointCount + 1)
    }

    fun pause() {
        val current = mutableState.value
        if (current.status != RecordingStatus.RECORDING) return
        writer?.endSegment()
        newSegmentPending = true
        mutableState.value = current.copy(status = RecordingStatus.PAUSED)
    }

    fun resume() {
        val current = mutableState.value
        if (current.status != RecordingStatus.PAUSED) return
        mutableState.value = current.copy(status = RecordingStatus.RECORDING)
    }

    fun stop() {
        if (mutableState.value.status == RecordingStatus.IDLE) return
        closeWriter()
        mutableState.value = RecordingState()
    }

    /** Cierra el archivo y deja el estado en [RecordingStatus.IDLE] con [error] registrado. */
    fun fail(error: RecordingError) {
        closeWriter()
        mutableState.value = RecordingState(error = error)
    }

    fun clearError() {
        val current = mutableState.value
        if (current.error != null) mutableState.value = current.copy(error = null)
    }

    private fun closeWriter() {
        try {
            writer?.close()
        } catch (_: IOException) {
            // El archivo ya contiene un GPX válido tras el último punto escrito.
        }
        writer = null
    }
}

/** Sesión de grabación única de la aplicación, compartida por el servicio y la interfaz. */
object RecordingStore {
    val session = RecordingSession()
}
