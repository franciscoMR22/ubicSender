package com.example.ubicsender.map

import android.graphics.Color
import com.example.ubicsender.recording.TrackPoint
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

class SavedTrackSources(val line: GeoJsonSource, val markers: GeoJsonSource)

/**
 * Recorrido guardado: línea, marcador de inicio, marcador de fin y un marcador por cada pausa, ubicado
 * en el último punto grabado antes de la pausa.
 */
object SavedTrack {

    private const val LINE_SOURCE_ID = "ubic-saved-track"
    const val LINE_LAYER_ID = "ubic-saved-track-line"
    private const val MARKERS_SOURCE_ID = "ubic-saved-track-markers"
    const val MARKERS_LAYER_ID = "ubic-saved-track-markers-circle"

    private const val KIND_PROPERTY = "kind"
    private const val KIND_START = "start"
    private const val KIND_END = "end"
    private const val KIND_PAUSE = "pause"

    private const val LINE_COLOR = "#7B1FA2"
    private const val LINE_WIDTH = 4f
    private const val START_COLOR = "#2E7D32"
    private const val END_COLOR = "#212121"
    private const val PAUSE_COLOR = "#F9A825"
    private const val MARKER_STROKE_COLOR = "#FFFFFF"
    private const val MARKER_RADIUS = 7f
    private const val MARKER_STROKE_WIDTH = 2f

    /** Relleno, en dp, del ajuste de la cámara; deja libres los bordes y los paneles de la pantalla. */
    private const val FIT_PADDING_SIDE_DP = 32
    private const val FIT_PADDING_TOP_DP = 120
    private const val FIT_PADDING_BOTTOM_DP = 220

    fun addTo(style: Style): SavedTrackSources {
        val line = GeoJsonSource(LINE_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
        val markers = GeoJsonSource(MARKERS_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
        style.addSource(line)
        style.addSource(markers)
        style.addLayer(
            LineLayer(LINE_LAYER_ID, LINE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(LINE_COLOR),
                PropertyFactory.lineWidth(LINE_WIDTH),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        style.addLayer(
            CircleLayer(MARKERS_LAYER_ID, MARKERS_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(MARKER_RADIUS),
                PropertyFactory.circleColor(
                    Expression.match(
                        Expression.get(KIND_PROPERTY),
                        Expression.color(Color.parseColor(PAUSE_COLOR)),
                        Expression.stop(KIND_START, Expression.color(Color.parseColor(START_COLOR))),
                        Expression.stop(KIND_END, Expression.color(Color.parseColor(END_COLOR))),
                    ),
                ),
                PropertyFactory.circleStrokeColor(MARKER_STROKE_COLOR),
                PropertyFactory.circleStrokeWidth(MARKER_STROKE_WIDTH),
            ),
        )
        return SavedTrackSources(line, markers)
    }

    /** Cada elemento de [segments] corresponde a un `trkseg`. Sin puntos, la línea y los marcadores se ocultan. */
    fun update(sources: SavedTrackSources, segments: List<List<TrackPoint>>) {
        val nonEmpty = segments.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) {
            sources.line.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
            sources.markers.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
            return
        }

        val lines = nonEmpty
            .filter { it.size >= 2 }
            .map { segment -> segment.map { Point.fromLngLat(it.longitude, it.latitude) } }
        if (lines.isEmpty()) {
            sources.line.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
        } else {
            sources.line.setGeoJson(Feature.fromGeometry(MultiLineString.fromLngLats(lines)))
        }

        val features = ArrayList<Feature>()
        for (index in 0 until nonEmpty.lastIndex) {
            features.add(marker(nonEmpty[index].last(), KIND_PAUSE))
        }
        features.add(marker(nonEmpty.first().first(), KIND_START))
        features.add(marker(nonEmpty.last().last(), KIND_END))
        sources.markers.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    /**
     * Ajusta la cámara de [map] para encuadrar [segments] completos. Con todos los puntos en una misma
     * coordenada centra el mapa en ella con [MapDefaults.TARGET_ZOOM]. Sin puntos no hace nada.
     *
     * @param density densidad de pantalla, para convertir el relleno de dp a pixeles.
     */
    fun fitCamera(map: MapLibreMap, segments: List<List<TrackPoint>>, density: Float) {
        val points = segments.flatten()
        if (points.isEmpty()) return

        val west = points.minOf { it.longitude }
        val east = points.maxOf { it.longitude }
        val south = points.minOf { it.latitude }
        val north = points.maxOf { it.latitude }

        if (west == east && south == north) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(south, west), MapDefaults.TARGET_ZOOM))
            return
        }
        val bounds = LatLngBounds.from(north, east, south, west)
        map.animateCamera(
            CameraUpdateFactory.newLatLngBounds(
                bounds,
                (FIT_PADDING_SIDE_DP * density).toInt(),
                (FIT_PADDING_TOP_DP * density).toInt(),
                (FIT_PADDING_SIDE_DP * density).toInt(),
                (FIT_PADDING_BOTTOM_DP * density).toInt(),
            ),
        )
    }

    private fun marker(point: TrackPoint, kind: String): Feature =
        Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude)).also {
            it.addStringProperty(KIND_PROPERTY, kind)
        }
}
