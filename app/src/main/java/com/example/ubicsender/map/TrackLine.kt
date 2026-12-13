package com.example.ubicsender.map

import com.example.ubicsender.recording.LonLat
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

object TrackLine {

    private const val SOURCE_ID = "ubic-track"
    const val LAYER_ID = "ubic-track-line"

    private const val LINE_COLOR = "#E8431A"
    private const val LINE_WIDTH = 4f

    fun addTo(style: Style): GeoJsonSource {
        val source = GeoJsonSource(SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
        style.addSource(source)
        style.addLayer(
            LineLayer(LAYER_ID, SOURCE_ID).withProperties(
                PropertyFactory.lineColor(LINE_COLOR),
                PropertyFactory.lineWidth(LINE_WIDTH),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        return source
    }

    /**
     * Los segmentos de un solo punto no se dibujan; si ninguno tiene al menos dos puntos, la línea
     * se oculta.
     */
    fun update(source: GeoJsonSource, segments: List<List<LonLat>>) {
        val lines = segments
            .filter { it.size >= 2 }
            .map { segment -> segment.map { Point.fromLngLat(it.longitude, it.latitude) } }
        if (lines.isEmpty()) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
        } else {
            source.setGeoJson(Feature.fromGeometry(MultiLineString.fromLngLats(lines)))
        }
    }
}
