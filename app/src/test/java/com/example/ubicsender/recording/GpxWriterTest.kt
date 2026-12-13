package com.example.ubicsender.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class GpxWriterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun parse(file: File): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        return factory.newDocumentBuilder().parse(file)
    }

    private fun point(index: Int, altitude: Double? = 2900.5, accuracy: Float? = 4.25f) = TrackPoint(
        latitude = 19.2106 + index * 0.0001,
        longitude = -98.7365,
        altitudeMeters = altitude,
        timeMillis = 1_796_968_424_000L + index * 3000L,
        accuracyMeters = accuracy,
    )

    @Test
    fun newFile_isValidGpxWithoutPoints() {
        val file = folder.newFile("a.gpx")
        GpxWriter(file, "Prueba", 1_796_968_424_000L).use { }
        val doc = parse(file)
        val root = doc.documentElement
        assertEquals("gpx", root.localName)
        assertEquals("1.1", root.getAttribute("version"))
        assertEquals(1, doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trk").length)
        assertEquals(0, doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkpt").length)
    }

    @Test
    fun point_containsLatLonEleTimeAndAccuracy() {
        val file = folder.newFile("b.gpx")
        GpxWriter(file, "Prueba", 0L).use { it.addPoint(point(0)) }
        val doc = parse(file)
        val trkpt = doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkpt").item(0) as Element
        assertEquals(19.2106, trkpt.getAttribute("lat").toDouble(), 1e-9)
        assertEquals(-98.7365, trkpt.getAttribute("lon").toDouble(), 1e-9)
        assertEquals("2900.50", trkpt.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "ele").item(0).textContent)
        assertEquals(
            "2026-12-11T05:53:44.000Z",
            trkpt.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "time").item(0).textContent,
        )
        assertEquals("4.3", trkpt.getElementsByTagNameNS(GpxWriter.UBIC_NAMESPACE, "accuracy").item(0).textContent)
    }

    @Test
    fun point_omitsEleAndAccuracyWhenUnavailable() {
        val file = folder.newFile("c.gpx")
        GpxWriter(file, "Prueba", 0L).use { it.addPoint(point(0, altitude = null, accuracy = null)) }
        val doc = parse(file)
        assertEquals(0, doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "ele").length)
        assertEquals(0, doc.getElementsByTagNameNS(GpxWriter.UBIC_NAMESPACE, "accuracy").length)
        assertEquals(1, doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkpt").length)
    }

    @Test
    fun file_isValidAfterEveryPointWithoutClosing() {
        val file = folder.newFile("d.gpx")
        val writer = GpxWriter(file, "Prueba", 0L)
        for (i in 0 until 3) {
            writer.addPoint(point(i))
            val doc = parse(file)
            assertEquals(i + 1, doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkpt").length)
        }
        writer.close()
    }

    @Test
    fun pauseAndResume_createSecondSegmentInSameTrack() {
        val file = folder.newFile("e.gpx")
        GpxWriter(file, "Prueba", 0L).use { writer ->
            writer.addPoint(point(0))
            writer.addPoint(point(1))
            writer.endSegment()
            writer.addPoint(point(2))
        }
        val doc = parse(file)
        assertEquals(1, doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trk").length)
        val segments = doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkseg")
        assertEquals(2, segments.length)
        assertEquals(2, (segments.item(0) as Element).getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkpt").length)
        assertEquals(1, (segments.item(1) as Element).getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkpt").length)
    }

    @Test
    fun endSegmentWithoutFollowingPoints_doesNotCreateEmptySegment() {
        val file = folder.newFile("f.gpx")
        GpxWriter(file, "Prueba", 0L).use { writer ->
            writer.addPoint(point(0))
            writer.endSegment()
        }
        assertEquals(1, parse(file).getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trkseg").length)
    }

    @Test
    fun name_isEscaped() {
        val file = folder.newFile("g.gpx")
        GpxWriter(file, "Ida & vuelta <\"Izta\">", 0L).use { }
        val doc = parse(file)
        val trk = doc.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "trk").item(0) as Element
        assertEquals(
            "Ida & vuelta <\"Izta\">",
            trk.getElementsByTagNameNS(GpxWriter.GPX_NAMESPACE, "name").item(0).textContent,
        )
    }

    @Test
    fun existingFile_isReplaced() {
        val file = folder.newFile("h.gpx")
        file.writeText("x".repeat(10_000))
        GpxWriter(file, "Prueba", 0L).use { }
        assertTrue(file.length() < 10_000)
        parse(file)
    }
}
