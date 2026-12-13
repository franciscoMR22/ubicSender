package com.example.ubicsender.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecordingSessionTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun point(index: Int) = TrackPoint(
        latitude = 19.2 + index * 0.001,
        longitude = -98.7,
        altitudeMeters = 3000.0,
        timeMillis = 1_796_968_424_000L + index * 3000L,
        accuracyMeters = 5f,
    )

    private fun countOf(file: File, tag: String): Int =
        Regex("<$tag[ >]").findAll(file.readText()).count()

    @Test
    fun start_createsFileAndChangesStateToRecording() {
        val session = RecordingSession()
        val file = session.start(folder.root, "Prueba", 0L)
        assertNotNull(file)
        assertTrue(file!!.isFile)
        assertEquals(RecordingStatus.RECORDING, session.state.value.status)
        assertEquals("Prueba", session.state.value.name)
    }

    @Test
    fun start_whileRecording_isIgnored() {
        val session = RecordingSession()
        session.start(folder.root, "Uno", 0L)
        assertNull(session.start(folder.root, "Dos", 0L))
        assertEquals("Uno", session.state.value.name)
    }

    @Test
    fun actions_changeStateInOrder() {
        val session = RecordingSession()
        session.start(folder.root, "Prueba", 0L)
        session.pause()
        assertEquals(RecordingStatus.PAUSED, session.state.value.status)
        session.resume()
        assertEquals(RecordingStatus.RECORDING, session.state.value.status)
        session.stop()
        assertEquals(RecordingStatus.IDLE, session.state.value.status)
    }

    @Test
    fun pausedSession_doesNotRecordPoints() {
        val session = RecordingSession()
        val file = session.start(folder.root, "Prueba", 0L)!!
        session.addPoint(point(0))
        session.pause()
        session.addPoint(point(1))
        session.addPoint(point(2))
        assertEquals(1, session.state.value.pointCount)
        assertEquals(1, countOf(file, "trkpt"))
    }

    @Test
    fun pauseAndResume_writeTwoSegmentsAndKeepSeparateMapSegments() {
        val session = RecordingSession()
        val file = session.start(folder.root, "Prueba", 0L)!!
        session.addPoint(point(0))
        session.addPoint(point(1))
        session.pause()
        session.resume()
        session.addPoint(point(2))
        session.addPoint(point(3))
        assertEquals(2, countOf(file, "trkseg"))
        assertEquals(1, countOf(file, "trk"))
        assertEquals(listOf(2, 2), session.state.value.segments.map { it.size })
        assertEquals(4, session.state.value.pointCount)
    }

    @Test
    fun stop_closesFileAndIgnoresLaterPoints() {
        val session = RecordingSession()
        val file = session.start(folder.root, "Prueba", 0L)!!
        session.addPoint(point(0))
        session.stop()
        val sizeAfterStop = file.length()
        session.addPoint(point(1))
        assertEquals(sizeAfterStop, file.length())
        assertTrue(session.state.value.segments.isEmpty())
    }

    @Test
    fun start_withUnwritableDirectory_reportsCreateFailure() {
        val blocker = folder.newFile("no-es-carpeta")
        val session = RecordingSession()
        assertNull(session.start(File(blocker, "sub"), "Prueba", 0L))
        assertEquals(RecordingStatus.IDLE, session.state.value.status)
        assertEquals(RecordingError.FILE_CREATE_FAILED, session.state.value.error)
    }

    @Test
    fun clearError_removesRecordedError() {
        val session = RecordingSession()
        session.fail(RecordingError.PERMISSION_DENIED)
        assertEquals(RecordingError.PERMISSION_DENIED, session.state.value.error)
        session.clearError()
        assertNull(session.state.value.error)
    }

    @Test
    fun sameName_createsDistinctFiles() {
        val first = RecordingSession().apply { start(folder.root, "Izta", 0L) }.state.value.file
        val second = RecordingSession().apply { start(folder.root, "Izta", 0L) }.state.value.file
        assertEquals("Izta.gpx", first!!.name)
        assertEquals("Izta_2.gpx", second!!.name)
    }
}
