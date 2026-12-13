package com.example.ubicsender.map

import com.example.ubicsender.dem.DemFiles
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import java.net.URI

/**
 * Capas de curvas de nivel:
 * - Regional, con equidistancia de 200 m, de zoom 7 a zoom 12: una fuente y una capa por cada estado
 *   importado, cargadas desde `regional.geojson`.
 * - De detalle, con equidistancia de 20 m, desde zoom 13: una sola fuente y una sola capa, cuyo
 *   contenido son las curvas de las teselas visibles (véase [DetailContours]).
 */
object ContourLayer {

    private const val REGIONAL_SOURCE_PREFIX = "ubic-contours-regional:"
    private const val REGIONAL_LAYER_PREFIX = "ubic-contours-regional-line:"
    private const val DETAIL_SOURCE_ID = "ubic-contours-detail"
    private const val DETAIL_LAYER_ID = "ubic-contours-detail-line"

    const val REGIONAL_MIN_ZOOM = 7f

    /** Zoom desde el cual se muestran las curvas de detalle; las regionales dejan de mostrarse en este zoom. */
    const val DETAIL_MIN_ZOOM = 13f

    const val EMPTY_COLLECTION = "{\"type\":\"FeatureCollection\",\"features\":[]}"

    private const val LINE_COLOR = "#8B5A2B"
    private const val LINE_OPACITY = 0.7f
    private const val REGIONAL_LINE_WIDTH = 1.1f
    private const val DETAIL_LINE_WIDTH = 0.9f

    /**
     * Agrega la fuente y la capa regional de cada carpeta de [stateDirs] y la fuente y la capa de detalle.
     * Si la fuente regional de un estado ya existe, la recarga con el contenido actual del archivo.
     * Aplica la visibilidad [visible] a todas las capas.
     */
    fun ensure(style: Style, stateDirs: List<File>, visible: Boolean) {
        for (stateDir in stateDirs) {
            // MapLibre exige el esquema con tres barras (`file:///ruta`); `File.toURI()` genera una sola.
            val uri = URI.create("file://${DemFiles.regionalFile(stateDir).absolutePath}")
            val sourceId = REGIONAL_SOURCE_PREFIX + stateDir.name
            val existing = style.getSourceAs<GeoJsonSource>(sourceId)
            if (existing != null) {
                existing.setUri(uri)
            } else {
                style.addSource(GeoJsonSource(sourceId, uri))
                val layer = LineLayer(REGIONAL_LAYER_PREFIX + stateDir.name, sourceId).withProperties(
                    PropertyFactory.lineColor(LINE_COLOR),
                    PropertyFactory.lineOpacity(LINE_OPACITY),
                    PropertyFactory.lineWidth(REGIONAL_LINE_WIDTH),
                )
                layer.setMinZoom(REGIONAL_MIN_ZOOM)
                layer.setMaxZoom(DETAIL_MIN_ZOOM)
                addBelowRoute(style, layer)
            }
        }

        if (style.getSource(DETAIL_SOURCE_ID) == null) {
            style.addSource(GeoJsonSource(DETAIL_SOURCE_ID, EMPTY_COLLECTION))
            val layer = LineLayer(DETAIL_LAYER_ID, DETAIL_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(LINE_COLOR),
                PropertyFactory.lineOpacity(LINE_OPACITY),
                PropertyFactory.lineWidth(DETAIL_LINE_WIDTH),
            )
            layer.setMinZoom(DETAIL_MIN_ZOOM)
            addBelowRoute(style, layer)
        }
        setVisible(style, visible)
    }

    /** No hace nada si la fuente de detalle no existe. */
    fun setDetail(style: Style, geoJson: String) {
        style.getSourceAs<GeoJsonSource>(DETAIL_SOURCE_ID)?.setGeoJson(geoJson)
    }

    fun setVisible(style: Style, visible: Boolean) {
        val visibility = PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE)
        for (layer in style.layers) {
            if (layer.id.startsWith(REGIONAL_LAYER_PREFIX) || layer.id == DETAIL_LAYER_ID) {
                layer.setProperties(visibility)
            }
        }
    }

    /** Inserta la capa por debajo de la ruta calculada, si existe, para que las curvas no la cubran. */
    private fun addBelowRoute(style: Style, layer: LineLayer) {
        if (style.getLayer(RouteLine.LAYER_ID) != null) {
            style.addLayerBelow(layer, RouteLine.LAYER_ID)
        } else {
            style.addLayer(layer)
        }
    }
}
