package com.example.ubicsender.map

import com.example.ubicsender.routing.RoutePoint
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

object RouteLine {

    private const val SOURCE_ID = "ubic-route"
    const val LAYER_ID = "ubic-route-line"

    private const val LINE_COLOR = "#1E6FD9"
    private const val LINE_WIDTH = 5f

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

    /** Con menos de dos vértices, la línea se oculta. */
    fun update(source: GeoJsonSource, shape: List<RoutePoint>) {
        if (shape.size < 2) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
        } else {
            val points = shape.map { Point.fromLngLat(it.longitude, it.latitude) }
            source.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(points)))
        }
    }
}
