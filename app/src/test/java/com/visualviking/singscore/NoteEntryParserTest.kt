package com.visualviking.singscore

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteEntryParserTest {
    @Test
    fun parsesUpperAndLowerOctavesAndAccidentals() {
        val notes = NoteEntryParser.parse("C d E# f♯ G b♭ A")
        assertEquals(7, notes.size)
        assertEquals('C', notes[0].letter)
        assertEquals(true, notes[0].upperOctave)
        assertEquals(false, notes[1].upperOctave)
        assertEquals(1, notes[2].accidental)
        assertEquals(1, notes[3].accidental)
        assertEquals(-1, notes[5].accidental)
    }

    @Test
    fun acceptsLineBreaksAndCommaSeparators() {
        assertEquals(4, NoteEntryParser.parse("C D\ne, f").size)
    }

    @Test
    fun reportsInvalidTokens() {
        assertEquals(listOf("H", "D4"), NoteEntryParser.invalidTokens("C H D4 F#"))
    }
}
