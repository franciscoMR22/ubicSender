package com.example.ubicsender.recording

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Recorridos guardados en `getExternalFilesDir/recorridos` y recorrido seleccionado. */
object SavedRecordings {

    private const val RECORDINGS_DIR = "recorridos"

    private val mutableSelected = MutableStateFlow<File?>(null)

    /** `null` si no hay ningún recorrido seleccionado. */
    val selected: StateFlow<File?> = mutableSelected.asStateFlow()

    /** Crea la carpeta si no existe. Devuelve `null` cuando no hay almacenamiento externo. */
    fun directory(context: Context): File? {
        val base = context.getExternalFilesDir(null) ?: return null
        val dir = File(base, RECORDINGS_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /** Ordenados del más reciente al más antiguo según su fecha de modificación. */
    fun list(directory: File): List<File> =
        directory.listFiles { file ->
            file.isFile && file.extension.equals(RecordingNames.GPX_EXTENSION, ignoreCase = true)
        }.orEmpty().sortedByDescending { it.lastModified() }

    fun select(file: File) {
        mutableSelected.value = file
    }
}
