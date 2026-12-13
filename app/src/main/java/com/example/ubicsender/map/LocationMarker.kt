package com.example.ubicsender.map

import android.location.Location
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.maps.Style
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

object LocationMarker {

    private const val SOURCE_ID = "ubic-location"
    private const val LAYER_ID = "ubic-location-circle"

    private const val FILL_COLOR = "#1A73E8"
    private const val STROKE_COLOR = "#FFFFFF"
    private const val RADIUS = 8f
    private const val STROKE_WIDTH = 2f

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

    /** Una ubicación nula oculta el marcador. No modifica la cámara. */
    fun update(source: GeoJsonSource, location: Location?) {
        if (location == null) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
        } else {
            source.setGeoJson(Feature.fromGeometry(Point.fromLngLat(location.longitude, location.latitude)))
        }
    }
}
