package com.example.ubicsender.elevation

import com.example.ubicsender.recording.GpxWriter
import com.example.ubicsender.recording.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrackProfileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val noDem = ElevationModel { null }

    private fun point(lat: Double, ele: Double?, lon: Double = -98.7) =
        TrackPoint(lat, lon, ele, timeMillis = 1_796_968_424_000L, accuracyMeters = 5f)

    // --- Desnivel acumulado ---

    @Test
    fun gain_requiresAtLeastTwoElevations() {
        assertNull(ElevationGainCalculator.calculate(emptyList()))
        assertNull(ElevationGainCalculator.calculate(listOf(100.0)))
    }

    @Test
    fun gain_ignoresVariationsNotExceedingThreshold() {
        val noise = listOf(100.0, 103.0, 99.0, 104.0, 100.0, 105.0, 100.0)
        val gain = ElevationGainCalculator.calculate(noise)!!
        assertEquals(0.0, gain.ascent, 0.0)
        assertEquals(0.0, gain.descent, 0.0)
    }

    @Test
    fun gain_sumsClimbsAndDescentsBeyondThreshold() {
        // 100 -> 106 (+6); 106 -> 101 (-5, no supera 5); 101 -> 100 (-6 respecto de 106).
        val gain = ElevationGainCalculator.calculate(listOf(100.0, 103.0, 104.0, 106.0, 101.0, 100.0))!!
        assertEquals(6.0, gain.ascent, 1e-9)
        assertEquals(6.0, gain.descent, 1e-9)
    }

    @Test
    fun gain_slowSteadyClimbIsCountedOnceChangeAccumulates() {
        val climb = (0..100).map { it.toDouble() }
        val gain = ElevationGainCalculator.calculate(climb)!!
        assertEquals(96.0, gain.ascent, 1e-9)
        assertEquals(0.0, gain.descent, 1e-9)
    }

    @Test
    fun gain_exactlyAtThresholdIsNotCounted() {
        val gain = ElevationGainCalculator.calculate(listOf(100.0, 105.0, 100.0))!!
        assertEquals(0.0, gain.ascent, 0.0)
        assertEquals(0.0, gain.descent, 0.0)
    }

    // --- Perfil ---

    @Test
    fun distance_matchesKnownValue() {
        // Un minuto de arco de latitud mide cerca de 1852 m.
        assertEquals(1852.0, TrackProfileBuilder.distanceMeters(19.0, -98.0, 19.0 + 1.0 / 60.0, -98.0), 5.0)
        assertEquals(0.0, TrackProfileBuilder.distanceMeters(19.0, -98.0, 19.0, -98.0), 0.0)
    }

    @Test
    fun build_accumulatesDistanceAndDoesNotJoinSegments() {
        val segments = listOf(
            listOf(point(19.000, 3000.0), point(19.001, 3010.0)),
            listOf(point(19.500, 3020.0), point(19.501, 3040.0)),
        )
        val profile = TrackProfileBuilder.build(segments, noDem)
        assertEquals(4, profile.points.size)
        val step = TrackProfileBuilder.distanceMeters(19.000, -98.7, 19.001, -98.7)
        assertEquals(0.0, profile.points[0].distanceMeters, 0.0)
        assertEquals(step, profile.points[1].distanceMeters, 1e-6)
        assertEquals("El salto entre segmentos no suma distancia", step, profile.points[2].distanceMeters, 1e-6)
        assertEquals(step * 2, profile.totalDistanceMeters, 1e-6)
    }

    @Test
    fun build_withoutDem_hasGpsGainOnly() {
        val segments = listOf(listOf(point(19.0, 3000.0), point(19.001, 3020.0), point(19.002, 3010.0)))
        val profile = TrackProfileBuilder.build(segments, noDem)
        assertNull(profile.demGain)
        assertEquals(20.0, profile.gpsGain!!.ascent, 1e-9)
        assertEquals(10.0, profile.gpsGain!!.descent, 1e-9)
        assertTrue(profile.points.all { it.demElevation == null })
    }

    @Test
    fun build_usesDemModelForDemSeries() {
        val model = ElevationModel { null }
        val segments = listOf(listOf(point(19.0, null), point(19.001, null)))
        val profile = TrackProfileBuilder.build(segments, model)
        assertNull(profile.gpsGain)
        assertNull(profile.demGain)
        assertEquals(2, profile.points.size)
    }

    @Test
    fun downsample_keepsEndpointsAndLimit() {
        val points = (0..9999).map { ProfilePoint(it.toDouble(), 3000.0, 3000.0) }
        val reduced = TrackProfileBuilder.downsample(points, 600)
        assertEquals(600, reduced.size)
        assertEquals(0.0, reduced.first().distanceMeters, 0.0)
        assertEquals(9999.0, reduced.last().distanceMeters, 0.0)
        assertEquals(points.take(10), TrackProfileBuilder.downsample(points.take(10), 600))
    }

    // --- Lectura de GPX ---

    @Test
    fun gpxReader_readsFileWrittenByRecorder() {
        val file = folder.newFile("recorrido.gpx")
        GpxWriter(file, "Ida & vuelta", 1_796_968_424_000L).use { writer ->
            writer.addPoint(TrackPoint(19.2106, -98.7365, 2950.5, 1_796_968_424_000L, 4.0f))
            writer.addPoint(TrackPoint(19.2110, -98.7365, null, 1_796_968_427_000L, 5.0f))
            writer.endSegment()
            writer.addPoint(TrackPoint(19.2200, -98.7300, 3001.0, 1_796_968_500_000L, null))
        }
        val segments = GpxReader.read(file)
        assertEquals(listOf(2, 1), segments.map { it.size })
        val first = segments[0][0]
        assertEquals(19.2106, first.latitude, 1e-7)
        assertEquals(-98.7365, first.longitude, 1e-7)
        assertEquals(2950.5, first.altitudeMeters!!, 1e-2)
        assertEquals(1_796_968_424_000L, first.timeMillis)
        assertNull(segments[0][1].altitudeMeters)
        assertEquals(3001.0, segments[1][0].altitudeMeters!!, 1e-9)
    }

    @Test
    fun gpxReader_skipsPointsWithInvalidCoordinates() {
        val xml = """
            <gpx version="1.1"><trk><trkseg>
              <trkpt lat="19.2" lon="-98.7"><ele>3000</ele></trkpt>
              <trkpt lat="abc" lon="-98.7"><ele>3001</ele></trkpt>
              <trkpt lat="95" lon="-98.7"><ele>3002</ele></trkpt>
              <trkpt lat="19.3" lon="-98.8"/>
            </trkseg></trk></gpx>
        """.trimIndent()
        val segments = GpxReader.readText(xml)
        assertEquals(1, segments.size)
        assertEquals(2, segments[0].size)
        assertNotNull(segments[0][1])
        assertNull(segments[0][1].altitudeMeters)
    }

    @Test
    fun gpxReader_invalidXml_throwsFormatException() {
        assertThrows(GpxFormatException::class.java) { GpxReader.readText("esto <no es xml") }
    }

    @Test
    fun gpxReader_gpxWithoutTrackSegments_returnsEmpty() {
        assertTrue(GpxReader.readText("<gpx version=\"1.1\"><metadata/></gpx>").isEmpty())
    }
}
