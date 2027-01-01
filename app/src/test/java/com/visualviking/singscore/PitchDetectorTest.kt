package com.visualviking.singscore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PitchDetectorTest {
    @Test
    fun concertAConvertsToMidi69() {
        assertEquals(69.0, PitchDetector.frequencyToMidi(440.0), 0.0001)
        assertEquals(440.0, PitchDetector.midiToFrequency(69.0), 0.0001)
    }

    @Test
    fun noteNamesIncludeSharpsAndOctaves() {
        assertEquals("A4", PitchDetector.midiToName(69))
        assertEquals("D♯4", PitchDetector.midiToName(63))
        assertEquals("C4", PitchDetector.midiToName(60))
    }

    @Test
    fun pitchClassMatchingIgnoresOctaveButNotAccidentals() {
        assertTrue(PitchDetector.samePitchClass(38, 62)) // D2 and D4
        assertFalse(PitchDetector.samePitchClass(63, 62)) // D-sharp is not D
        assertTrue(PitchDetector.samePitchClass(61, 73)) // C-sharp in different octaves
    }

    @Test
    fun detectorFindsSustained440HzTone() {
        val sampleRate = 44_100
        val samples = FloatArray(2048) { index ->
            (0.2 * kotlin.math.sin(2.0 * Math.PI * 440.0 * index / sampleRate)).toFloat()
        }
        val result = PitchDetector().detect(samples, sampleRate)
        assertTrue(result.frequencyHz != null)
        assertEquals(440.0, result.frequencyHz!!, 3.0)
        assertTrue(result.confidence > 0.80)
    }

    @Test
    fun detectorFindsLowBassE2Tone() {
        val sampleRate = 44_100
        val frequency = 82.41
        val samples = FloatArray(2048) { index ->
            (0.2 * kotlin.math.sin(2.0 * Math.PI * frequency * index / sampleRate)).toFloat()
        }
        val result = PitchDetector().detect(samples, sampleRate)
        assertTrue(result.frequencyHz != null)
        assertEquals(frequency, result.frequencyHz!!, 2.0)
        assertTrue(result.confidence > 0.80)
    }

    @Test
    fun silenceIsRejected() {
        val result = PitchDetector().detect(FloatArray(2048), 44_100)
        assertEquals(null, result.frequencyHz)
        assertEquals(0.0, result.confidence, 0.0)
    }
}
