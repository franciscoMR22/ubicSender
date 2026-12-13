package com.example.ubicsender.elevation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Opciones de la función de elevación elegidas por el usuario. Se conservan mientras la aplicación está abierta. */
object ElevationSettings {

    private val mutableContoursVisible = MutableStateFlow(true)
    private val mutableSource = MutableStateFlow(ElevationSource.BOTH)

    val contoursVisible: StateFlow<Boolean> = mutableContoursVisible.asStateFlow()

    /** Fuente de altitud de la posición actual, del perfil y del desnivel. */
    val source: StateFlow<ElevationSource> = mutableSource.asStateFlow()

    fun setContoursVisible(visible: Boolean) {
        mutableContoursVisible.value = visible
    }

    fun setSource(source: ElevationSource) {
        mutableSource.value = source
    }
}

/** Resultado de consultar la altitud de un punto tocado en el mapa. */
sealed interface TapResult {
    /** Altitud del DEM en el punto, en metros. */
    data class Altitude(val meters: Double) : TapResult

    /** El punto está fuera del área del DEM. */
    data object OutsideDem : TapResult

    /** Aún no se importó el DEM: no hay teselas de elevación. */
    data object DemNotImported : TapResult
}

object ElevationLookup {

    /** [demImported] indica si las teselas de elevación existen en el dispositivo. */
    fun resolve(model: ElevationModel, demImported: Boolean, longitude: Double, latitude: Double): TapResult {
        if (!demImported) return TapResult.DemNotImported
        val meters = model.altitudeAt(longitude, latitude) ?: return TapResult.OutsideDem
        return TapResult.Altitude(meters)
    }
}
