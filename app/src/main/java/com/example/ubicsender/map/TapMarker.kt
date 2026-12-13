package com.example.ubicsender.map

import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

object TapMarker {

    private const val SOURCE_ID = "ubic-tap"
    private const val LAYER_ID = "ubic-tap-circle"

    private const val FILL_COLOR = "#D93025"
    private const val STROKE_COLOR = "#FFFFFF"
    private const val RADIUS = 9f
    private const val STROKE_WIDTH = 3f

    fun addTo(style: Style): GeoJsonSource {
        val source = GeoJsonSource(SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
        style.addSource(source)
        style.addLayer(
            CircleLayer(LAYER_ID, SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(RADIUS),
                PropertyFactory.circleColor(FILL_COLOR),
                PropertyFactory.circleStrokeColor(STROKE_COLOR),
                PropertyFactory.circleStrokeWidth(STROKE_WIDTH),
            ),
        )
        return source
    }

    /** Un punto nulo oculta el marcador. No modifica la cámara. */
    fun update(source: GeoJsonSource, point: LatLng?) {
        if (point == null) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
        } else {
            source.setGeoJson(Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude)))
        }
    }
}
