package com.visualviking.singscore

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.concurrent.thread

/** Captures mono microphone PCM and estimates pitch off the UI thread. */
class AudioRecordPitchSource(
    private val sampleRate: Int = 44_100,
    private val frameSize: Int = 2_048,
    private val detector: PitchDetector = PitchDetector()
) {
    @Volatile private var running = false
    @Volatile private var recorder: AudioRecord? = null
    private var worker: Thread? = null

    fun start(
        onEstimate: (PitchEstimate, StablePitch?, Long) -> Unit,
        onError: (String) -> Unit
    ) {
        if (running) return

        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            onError("This device does not support the selected microphone format.")
            return
        }

        val bufferBytes = maxOf(minBuffer, frameSize * 4)
        val audioRecord = createRecorder(bufferBytes)
        if (audioRecord == null || audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord?.release()
            onError("The microphone could not be initialized.")
            return
        }

        try {
            detector.reset()
            audioRecord.startRecording()
        } catch (_: Exception) {
            audioRecord.release()
            onError("The microphone could not be started.")
            return
        }

        recorder = audioRecord
        running = true
        worker = thread(name = "SingScoreAudio", isDaemon = true) {
            val pcm = ShortArray(frameSize)
            val floats = FloatArray(frameSize)
            try {
                while (running) {
                    var offset = 0
                    while (offset < frameSize && running) {
                        val count = audioRecord.read(
                            pcm, offset, frameSize - offset, AudioRecord.READ_BLOCKING
                        )
                        if (count < 0) throw IllegalStateException("AudioRecord read failed: " + count)
                        if (count > 0) offset += count
                    }
                    if (!running) break
                    for (i in 0 until frameSize) floats[i] = pcm[i] / 32768.0f

                    val now = android.os.SystemClock.elapsedRealtime()
                    val estimate = detector.detect(floats, sampleRate)
                    val stable = if (estimate.frequencyHz != null) {
                        detector.stabilize(estimate.frequencyHz, now)
                    } else {
                        detector.reset()
                        null
                    }
                    onEstimate(estimate, stable, now)
                }
            } catch (_: Exception) {
                if (running) onError("Microphone input stopped unexpectedly.")
            } finally {
                running = false
                try { audioRecord.release() } catch (_: Exception) { }
                if (recorder === audioRecord) recorder = null
            }
        }
    }

    private fun createRecorder(bufferBytes: Int): AudioRecord? {
        // Prefer the standard MIC route. Some devices initialize UNPROCESSED
        // successfully but provide a near-silent stream through that route.
        val sources = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.UNPROCESSED
        )
        for (source in sources) {
            try {
                val candidate = AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) return candidate
                candidate.release()
            } catch (_: Exception) {
                // Try the next supported input source.
            }
        }
        return null
    }

    fun stop() {
        running = false
        val active = recorder
        recorder = null
        try { active?.stop() } catch (_: Exception) { }
        try { active?.release() } catch (_: Exception) { }
        detector.reset()
        worker = null
    }
}
