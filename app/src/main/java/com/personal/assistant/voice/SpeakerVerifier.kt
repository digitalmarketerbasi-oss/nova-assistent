package com.personal.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight 100% offline Speaker Verification engine.
 *
 * Out of the box it extracts a normalized 24-band spectral/energy/ZCR voiceprint
 * so the app compiles and runs immediately with zero external model downloads.
 *
 * For production-grade accuracy (distinguishing similar voices even in noisy rooms),
 * replace [extractEmbedding] with Sherpa-ONNX's ECAPA-TDNN / Cam++ SpeakerEmbeddingExtractor.
 */
class SpeakerVerifier(private val repository: VoiceRepository) {

    companion object {
        const val SAMPLE_RATE = 16000
        private const val NUM_BANDS = 24
    }

    data class MatchResult(
        val profile: VoiceProfile?,
        val score: Float
    )

    @SuppressLint("MissingPermission")
    suspend fun recordSample(durationMs: Long = 3000L): ShortArray = withContext(Dispatchers.IO) {
        val totalSamples = (SAMPLE_RATE * durationMs / 1000L).toInt()
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf
        )

        val output = ShortArray(totalSamples)
        var offset = 0
        try {
            recorder.startRecording()
            val chunk = ShortArray(1024)
            while (offset < totalSamples) {
                val read = recorder.read(chunk, 0, minOf(chunk.size, totalSamples - offset))
                if (read > 0) {
                    System.arraycopy(chunk, 0, output, offset, read)
                    offset += read
                }
            }
        } finally {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }
        output
    }

    fun extractEmbedding(pcm: ShortArray): FloatArray {
        val frameSize = 512
        val hop = 256
        val bands = DoubleArray(NUM_BANDS)
        var zcrSum = 0.0
        var rmsSum = 0.0
        var frameCount = 0

        var start = 0
        while (start + frameSize <= pcm.size) {
            // Skip near-silent frames
            var energy = 0.0
            var zcr = 0
            for (i in 0 until frameSize) {
                val s = pcm[start + i] / 32768.0
                energy += s * s
                if (i > 0 && ((pcm[start + i] >= 0) != (pcm[start + i - 1] >= 0))) {
                    zcr++
                }
            }
            val rms = sqrt(energy / frameSize)
            if (rms > 0.015) {
                rmsSum += rms
                zcrSum += zcr.toDouble() / frameSize
                // Simple log-spaced Goertzel-like spectral band energies (100 Hz - 4000 Hz)
                for (b in 0 until NUM_BANDS) {
                    val freq = 100.0 + (b.toDouble() / (NUM_BANDS - 1)) * 3900.0
                    val omega = 2.0 * PI * freq / SAMPLE_RATE
                    var real = 0.0
                    var imag = 0.0
                    for (i in 0 until frameSize step 2) {
                        val w = 0.54 - 0.46 * cos(2.0 * PI * i / (frameSize - 1))
                        val s = (pcm[start + i] / 32768.0) * w
                        val angle = omega * i
                        real += s * cos(angle)
                        imag -= s * sin(angle)
                    }
                    val mag = sqrt(real * real + imag * imag) + 1e-6
                    bands[b] += log10(1.0 + mag)
                }
                frameCount++
            }
            start += hop
        }

        val vec = FloatArray(NUM_BANDS + 2)
        if (frameCount > 0) {
            for (b in 0 until NUM_BANDS) {
                vec[b] = (bands[b] / frameCount).toFloat()
            }
            vec[NUM_BANDS] = (zcrSum / frameCount).toFloat()
            vec[NUM_BANDS + 1] = (rmsSum / frameCount).toFloat()
        }
        return normalize(vec)
    }

    fun averageEmbeddings(samples: List<FloatArray>): FloatArray {
        if (samples.isEmpty()) return FloatArray(NUM_BANDS + 2)
        val dim = samples.first().size
        val avg = FloatArray(dim)
        for (s in samples) {
            for (i in 0 until dim) {
                avg[i] += s[i]
            }
        }
        for (i in 0 until dim) avg[i] /= samples.size.toFloat()
        return normalize(avg)
    }

    fun identifySpeaker(livePcm: ShortArray): MatchResult {
        val profiles = repository.getProfiles()
        if (profiles.isEmpty()) {
            // No voice enrolled yet: allow open mode until Owner enrolls their voice
            return MatchResult(null, 1.0f)
        }
        val liveVec = extractEmbedding(livePcm)
        val threshold = repository.threshold
        var bestProfile: VoiceProfile? = null
        var bestScore = -1f
        for (p in profiles) {
            val score = cosineSimilarity(liveVec, p.embedding)
            if (score > bestScore) {
                bestScore = score
                bestProfile = p
            }
        }
        return if (bestScore >= threshold) {
            MatchResult(bestProfile, bestScore)
        } else {
            MatchResult(null, bestScore)
        }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA * normB)
        return if (denom == 0f) 0f else dot / denom
    }

    private fun normalize(v: FloatArray): FloatArray {
        var norm = 0f
        for (x in v) norm += x * x
        val d = sqrt(norm)
        if (d == 0f) return v
        return FloatArray(v.size) { v[it] / d }
    }
}
