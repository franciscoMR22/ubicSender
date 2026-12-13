package com.example.ubicsender.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.TimeZone

class RecordingNamesTest {

    @get:Rule
    val folder = TemporaryFolder()

    // Instante UTC: 2026-12-10T23:53:44Z.
    private val instant = 1_796_946_824_000L

    @Test
    fun genericName_usesDefaultPatternInGivenZone() {
        val name = RecordingNames.genericName(
            instant,
            RecordingNames.DEFAULT_PATTERN,
            TimeZone.getTimeZone("America/Mexico_City"),
        )
        assertEquals("10-12-2026_17-53-44", name)
    }

    @Test
    fun genericName_respectsCustomPatternAndZone() {
        val name = RecordingNames.genericName(instant, "yyyyMMdd-HHmm", TimeZone.getTimeZone("UTC"))
        assertEquals("20261210-2353", name)
    }

    @Test
    fun isValidPattern_rejectsBlankAndInvalidLetters() {
        assertTrue(RecordingNames.isValidPattern("dd-MM-yyyy_HH-mm-ss"))
        assertFalse(RecordingNames.isValidPattern(""))
        assertFalse(RecordingNames.isValidPattern("   "))
        assertFalse(RecordingNames.isValidPattern("bbbb-ññ"))
    }

    @Test
    fun isValidZoneId_acceptsKnownAndRejectsUnknown() {
        assertTrue(RecordingNames.isValidZoneId("America/Mexico_City"))
        assertFalse(RecordingNames.isValidZoneId("Mexico/Inexistente"))
    }

    @Test
    fun fileBaseName_replacesForbiddenCharacters() {
        assertEquals("Ida_vuelta_Izta_", RecordingNames.fileBaseName("Ida/vuelta:Izta?"))
        assertEquals("Izta", RecordingNames.fileBaseName("  Izta. "))
    }

    @Test
    fun fileBaseName_fallsBackWhenEmpty() {
        assertEquals("recorrido", RecordingNames.fileBaseName("   "))
        assertEquals("recorrido", RecordingNames.fileBaseName("..."))
    }

    @Test
    fun uniqueGpxFile_addsSuffixWhenFileExists() {
        assertEquals("a.gpx", RecordingNames.uniqueGpxFile(folder.root, "a").name)
        folder.newFile("a.gpx")
        assertEquals("a_2.gpx", RecordingNames.uniqueGpxFile(folder.root, "a").name)
        folder.newFile("a_2.gpx")
        assertEquals("a_3.gpx", RecordingNames.uniqueGpxFile(folder.root, "a").name)
    }
}
