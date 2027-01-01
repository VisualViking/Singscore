package com.visualviking.singscore

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Native port of SingScore 0.30's YIN-style pitch detector and short-window
 * stabilizer. Kept independent of Android audio/UI APIs so it can be tested.
 */
data class PitchEstimate(
    val frequencyHz: Double?,
    val confidence: Double,
    val rms: Double
)

data class StablePitch(
    val midi: Double,
    val nearestMidi: Int,
    val noteName: String,
    val cents: Double
)

class PitchDetector(
    private val rmsThreshold: Double = 0.012,
    private val yinThreshold: Double = 0.20,
    private val filterWindowMs: Long = 160L
) {
    private data class TimedPitch(val midi: Double, val timeMs: Long)

    private val pitchWindow = ArrayDeque<TimedPitch>()
    private var displayedMidi: Double? = null
    private var candidateNote: Int? = null
    private var candidateSince = 0L
    private var candidateCount = 0

    fun detect(samples: FloatArray, sampleRate: Int): PitchEstimate {
        if (samples.isEmpty() || sampleRate <= 0) return PitchEstimate(null, 0.0, 0.0)

        var sumSquares = 0.0
        for (sample in samples) sumSquares += sample.toDouble() * sample.toDouble()
        val rms = sqrt(sumSquares / samples.size)
        if (rms < rmsThreshold) return PitchEstimate(null, 0.0, rms)

        val size = samples.size
        val minLag = max(2, sampleRate / 1000)
        val maxLag = min(sampleRate / 55, size / 2)
        if (maxLag <= minLag) return PitchEstimate(null, 0.0, rms)

        val cmnd = DoubleArray(maxLag + 1)
        var running = 0.0
        for (lag in 1..maxLag) {
            var difference = 0.0
            val limit = size - maxLag
            for (i in 0 until limit) {
                val delta = samples[i].toDouble() - samples[i + lag].toDouble()
                difference += delta * delta
            }
            running += difference
            if (lag >= minLag) {
                cmnd[lag] = if (running > 0.0) difference * lag / running else 1.0
            }
        }

        var chosen = -1
        var lag = minLag
        while (lag < maxLag) {
            if (cmnd[lag] < yinThreshold) {
                while (lag + 1 <= maxLag && cmnd[lag + 1] < cmnd[lag]) lag++
                chosen = lag
                break
            }
            lag++
        }

        if (chosen < 0) {
            var best = Double.POSITIVE_INFINITY
            for (candidate in minLag..maxLag) {
                if (cmnd[candidate] < best) {
                    best = cmnd[candidate]
                    chosen = candidate
                }
            }
        }

        if (chosen < 0 || !cmnd[chosen].isFinite()) {
            return PitchEstimate(null, 0.0, rms)
        }

        val left = if (chosen > minLag) cmnd[chosen - 1] else cmnd[chosen]
        val middle = cmnd[chosen]
        val right = if (chosen < maxLag) cmnd[chosen + 1] else cmnd[chosen]
        val denominator = 2.0 * (2.0 * middle - left - right)
        val shift = if (denominator != 0.0) (right - left) / denominator else 0.0
        val period = chosen + shift
        if (period <= 0.0) return PitchEstimate(null, 0.0, rms)

        val confidence = (1.0 - middle).coerceIn(0.0, 1.0)
        return PitchEstimate(sampleRate / period, confidence, rms)
    }

    fun stabilize(frequencyHz: Double, nowMs: Long): StablePitch? {
        if (frequencyHz <= 0.0 || !frequencyHz.isFinite()) return null
        val rawMidi = frequencyToMidi(frequencyHz)
        pitchWindow.addLast(TimedPitch(rawMidi, nowMs))
        while (pitchWindow.isNotEmpty() && nowMs - pitchWindow.first().timeMs > filterWindowMs) {
            pitchWindow.removeFirst()
        }

        val filteredMidi = median(pitchWindow.map { it.midi })
        val filteredNote = filteredMidi.roundToInt()
        val shown = displayedMidi

        if (shown == null) {
            displayedMidi = filteredMidi
            candidateNote = null
            candidateCount = 0
        } else if (filteredNote != shown.roundToInt()) {
            if (candidateNote != filteredNote) {
                candidateNote = filteredNote
                candidateSince = nowMs
                candidateCount = 1
            } else {
                candidateCount++
            }
            if (candidateCount >= 3 && nowMs - candidateSince >= 45L) {
                displayedMidi = filteredMidi
                candidateNote = null
                candidateCount = 0
            }
        } else {
            candidateNote = null
            candidateCount = 0
            displayedMidi = shown * 0.35 + filteredMidi * 0.65
        }

        val stable = displayedMidi ?: return null
        val nearest = stable.roundToInt()
        return StablePitch(
            midi = stable,
            nearestMidi = nearest,
            noteName = midiToName(nearest),
            cents = (stable - nearest) * 100.0
        )
    }

    fun reset() {
        pitchWindow.clear()
        displayedMidi = null
        candidateNote = null
        candidateSince = 0L
        candidateCount = 0
    }

    companion object {
        private val noteNames = listOf(
            "C", "C♯", "D", "D♯", "E", "F",
            "F♯", "G", "G♯", "A", "A♯", "B"
        )

        fun frequencyToMidi(frequencyHz: Double): Double =
            69.0 + 12.0 * (ln(frequencyHz / 440.0) / ln(2.0))

        fun midiToFrequency(midi: Double): Double =
            440.0 * Math.pow(2.0, (midi - 69.0) / 12.0)

        fun midiToName(midi: Int): String {
            val pitchClass = ((midi % 12) + 12) % 12
            val octave = Math.floorDiv(midi, 12) - 1
            return noteNames[pitchClass] + octave
        }

        /** Octave-independent matching while preserving the accidental. */
        fun samePitchClass(actualMidi: Int, targetMidi: Int): Boolean =
            ((actualMidi % 12) + 12) % 12 == ((targetMidi % 12) + 12) % 12

        private fun median(values: List<Double>): Double {
            val sorted = values.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[middle]
            else (sorted[middle - 1] + sorted[middle]) / 2.0
        }
    }
}
