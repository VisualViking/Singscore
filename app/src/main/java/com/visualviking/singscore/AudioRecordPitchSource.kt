package com.visualviking.singscore

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.concurrent.thread

/**
 * Reads mono microphone PCM and sends pitch estimates from a dedicated worker.
 * Audio processing is intentionally kept off the Compose/UI thread.
 */
class AudioRecordPitchSource(
    private val sampleRate: Int = 44_100,
    private val frameSize: Int = 2_048,
    private val detector: PitchDetector = PitchDetector()
) {
    @Volatile
    private var running = false

    private var recorder: AudioRecord? = null
    private var worker: Thread? = null

    fun start(
        onEstimate: (PitchEstimate, Long) -> Unit,
        onError: (String) -> Unit
    ) {
        if (running) return

        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            onError("This device does not support the selected microphone format.")
            return
        }

        val bufferBytes = maxOf(minBuffer, frameSize * 2 * 2)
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
                    val count = audioRecord.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    if (count <= 0) continue
                    for (i in 0 until count) {
                        floats[i] = pcm[i] / 32768.0f
                    }
                    if (count == frameSize) {
                        val estimate = detector.detect(floats, sampleRate)
                        onEstimate(estimate, android.os.SystemClock.elapsedRealtime())
                    }
                }
            } catch (_: Exception) {
                if (running) onError("Microphone input stopped unexpectedly.")
            } finally {
                running = false
            }
        }
    }

    private fun createRecorder(bufferBytes: Int): AudioRecord? {
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        // UNPROCESSED is preferred to reduce device audio processing. Fall back
        // to MIC because some Android devices do not support UNPROCESSED input.
        val sources = intArrayOf(
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.MIC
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
        try {
            recorder?.stop()
        } catch (_: Exception) {
            // It may already have stopped.
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
            // Ignore release errors during shutdown.
        }
        recorder = null
        worker = null
        detector.reset()
    }
}
