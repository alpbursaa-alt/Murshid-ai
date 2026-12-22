package com.example.data.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure Kotlin implementation of OpenAI Whisper's exact log-Mel spectrogram extractor:
 * - 16 kHz mono float32 audio (padded/trimmed to 30 seconds = 480,000 samples)
 * - N_FFT = 400, HOP_LENGTH = 160, N_MELS = 80, N_FRAMES = 3000
 * - Periodic Hann window + exact 400-point DFT (computed via Bluestein's chirp-z FFT for speed)
 * - Slaney-normalized 80-bin Mel filterbank (exact librosa/Whisper formula)
 * - Dynamic range clamp (max - 8.0) and scale (x + 4.0) / 4.0
 *
 * Output shape: FloatArray of size 80 * 3000 in row-major order [melBin * 3000 + frameIdx].
 */
object WhisperMelSpectrogramExtractor {

    const val SAMPLE_RATE = 16_000
    const val N_FFT = 400
    const val HOP_LENGTH = 160
    const val N_MELS = 80
    const val CHUNK_LENGTH_SEC = 30
    const val N_SAMPLES = SAMPLE_RATE * CHUNK_LENGTH_SEC // 480_000
    const val N_FRAMES = N_SAMPLES / HOP_LENGTH // 3_000
    const val N_FREQ_BINS = N_FFT / 2 + 1 // 201
    private const val HALF_FFT = N_FFT / 2 // 200

    // Bluestein FFT length: smallest power of 2 >= 2 * N_FFT - 1 (799 -> 1024)
    private const val BLUESTEIN_N = 1024

    private val hannWindow: FloatArray by lazy {
        FloatArray(N_FFT) { n ->
            (0.5 * (1.0 - cos(2.0 * PI * n / N_FFT))).toFloat()
        }
    }

    private val melFilterbank: Array<FloatArray> by lazy {
        buildSlaneyMelFilterbank(
            sampleRate = SAMPLE_RATE,
            nFft = N_FFT,
            nMels = N_MELS,
            fMin = 0.0,
            fMax = SAMPLE_RATE / 2.0
        )
    }

    // Precomputed Bluestein chirp factors & FFT of chirp kernel for exact 400-pt DFT
    private val chirpRe: DoubleArray by lazy {
        DoubleArray(N_FFT) { n ->
            val angle = PI * ((n * n) % (2 * N_FFT)) / N_FFT.toDouble()
            cos(angle)
        }
    }
    private val chirpIm: DoubleArray by lazy {
        DoubleArray(N_FFT) { n ->
            val angle = -PI * ((n * n) % (2 * N_FFT)) / N_FFT.toDouble()
            sin(angle)
        }
    }
    private val chirpKernelFftRe: DoubleArray by lazy {
        val re = DoubleArray(BLUESTEIN_N)
        val im = DoubleArray(BLUESTEIN_N)
        re[0] = chirpRe[0]
        im[0] = -chirpIm[0]
        for (n in 1 until N_FFT) {
            re[n] = chirpRe[n]
            im[n] = -chirpIm[n]
            re[BLUESTEIN_N - n] = chirpRe[n]
            im[BLUESTEIN_N - n] = -chirpIm[n]
        }
        fftRadix2(re, im, inverse = false)
        re
    }
    private val chirpKernelFftIm: DoubleArray by lazy {
        val re = DoubleArray(BLUESTEIN_N)
        val im = DoubleArray(BLUESTEIN_N)
        re[0] = chirpRe[0]
        im[0] = -chirpIm[0]
        for (n in 1 until N_FFT) {
            re[n] = chirpRe[n]
            im[n] = -chirpIm[n]
            re[BLUESTEIN_N - n] = chirpRe[n]
            im[BLUESTEIN_N - n] = -chirpIm[n]
        }
        fftRadix2(re, im, inverse = false)
        im
    }

    private val twiddleCos: Array<DoubleArray> by lazy { precomputeTwiddles(cos = true) }
    private val twiddleSin: Array<DoubleArray> by lazy { precomputeTwiddles(cos = false) }

    fun pcm16LeToFloatArray(pcmBytes: ByteArray): FloatArray {
        val sampleCount = pcmBytes.size / 2
        val samples = FloatArray(sampleCount)
        for (i in 0 until sampleCount) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val shortVal = (hi shl 8) or lo
            samples[i] = (shortVal.toShort().toFloat() / 32768.0f).coerceIn(-1f, 1f)
        }
        return samples
    }

    /**
     * Computes Whisper's exact [1, 80, 3000] log-Mel spectrogram tensor.
     * For performance on mobile devices, STFT is only executed across frames that contain
     * actual audio energy; trailing silence frames are filled directly with the exact log floor.
     */
    fun extractLogMelFeatures(rawSamples: FloatArray): FloatArray {
        val actualSampleLen = min(rawSamples.size, N_SAMPLES)
        val output = FloatArray(N_MELS * N_FRAMES)

        // Exact number of active STFT frames covering actual audio + padding tail
        val activeFrames = min(N_FRAMES, ((actualSampleLen + HALF_FFT) / HOP_LENGTH) + 1)

        val workRe = DoubleArray(BLUESTEIN_N)
        val workIm = DoubleArray(BLUESTEIN_N)
        val magSq = FloatArray(N_FREQ_BINS)
        val logFloor = -10.0f // log10(1e-10)
        var globalMax = logFloor

        // Pre-fill entire buffer with log floor for exact match with zero-padded trailing seconds
        output.fill(logFloor)

        for (frame in 0 until activeFrames) {
            val center = frame * HOP_LENGTH
            workRe.fill(0.0)
            workIm.fill(0.0)

            for (n in 0 until N_FFT) {
                val rawIdx = center - HALF_FFT + n
                val sample = reflectSample(rawSamples, actualSampleLen, rawIdx)
                val windowed = (sample * hannWindow[n]).toDouble()
                workRe[n] = windowed * chirpRe[n]
                workIm[n] = windowed * chirpIm[n]
            }

            // Bluestein convolution => exact 400-point DFT
            fftRadix2(workRe, workIm, inverse = false)
            for (k in 0 until BLUESTEIN_N) {
                val aRe = workRe[k]
                val aIm = workIm[k]
                val bRe = chirpKernelFftRe[k]
                val bIm = chirpKernelFftIm[k]
                workRe[k] = aRe * bRe - aIm * bIm
                workIm[k] = aRe * bIm + aIm * bRe
            }
            fftRadix2(workRe, workIm, inverse = true)

            for (k in 0 until N_FREQ_BINS) {
                val outRe = workRe[k] * chirpRe[k] - workIm[k] * chirpIm[k]
                val outIm = workRe[k] * chirpIm[k] + workIm[k] * chirpRe[k]
                magSq[k] = (outRe * outRe + outIm * outIm).toFloat()
            }

            // Dot product with Slaney Mel filterbank
            for (m in 0 until N_MELS) {
                val filter = melFilterbank[m]
                var energy = 0f
                for (k in 0 until N_FREQ_BINS) {
                    val w = filter[k]
                    if (w != 0f) energy += w * magSq[k]
                }
                val logVal = log10(max(energy, 1e-10f))
                output[m * N_FRAMES + frame] = logVal
                if (logVal > globalMax) globalMax = logVal
            }
        }

        val clampFloor = globalMax - 8.0f
        for (i in output.indices) {
            val clamped = max(output[i], clampFloor)
            output[i] = (clamped + 4.0f) / 4.0f
        }
        return output
    }

    private fun reflectSample(samples: FloatArray, length: Int, index: Int): Float {
        if (length <= 0) return 0f
        if (index in 0 until length) return samples[index]
        if (index >= length) return 0f // Whisper pads trailing samples up to 30s with zeros
        // Reflect padding at start (index < 0)
        val reflected = -index
        return if (reflected < length) samples[reflected] else 0f
    }

    private fun hzToMelSlaney(freqHz: Double): Double {
        val fSp = 200.0 / 3.0
        var mel = freqHz / fSp
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fSp
        val logStep = ln(6.4) / 27.0
        if (freqHz >= minLogHz) {
            mel = minLogMel + ln(freqHz / minLogHz) / logStep
        }
        return mel
    }

    private fun melToHzSlaney(mel: Double): Double {
        val fSp = 200.0 / 3.0
        var freq = fSp * mel
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fSp
        val logStep = ln(6.4) / 27.0
        if (mel >= minLogMel) {
            freq = minLogHz * kotlin.math.exp(logStep * (mel - minLogMel))
        }
        return freq
    }

    private fun buildSlaneyMelFilterbank(
        sampleRate: Int,
        nFft: Int,
        nMels: Int,
        fMin: Double,
        fMax: Double
    ): Array<FloatArray> {
        val nFreqs = nFft / 2 + 1
        val fftFreqs = DoubleArray(nFreqs) { k -> (sampleRate.toDouble() / 2.0) * k / (nFreqs - 1) }

        val minMel = hzToMelSlaney(fMin)
        val maxMel = hzToMelSlaney(fMax)
        val melPoints = DoubleArray(nMels + 2) { i ->
            minMel + (maxMel - minMel) * i / (nMels + 1)
        }
        val hzPoints = DoubleArray(nMels + 2) { i -> melToHzSlaney(melPoints[i]) }

        return Array(nMels) { m ->
            val lower = hzPoints[m]
            val center = hzPoints[m + 1]
            val upper = hzPoints[m + 2]
            val enorm = 2.0 / (upper - lower)
            FloatArray(nFreqs) { k ->
                val f = fftFreqs[k]
                val upSlope = (f - lower) / (center - lower)
                val downSlope = (upper - f) / (upper - center)
                val tri = max(0.0, min(upSlope, downSlope))
                (tri * enorm).toFloat()
            }
        }
    }

    private fun precomputeTwiddles(cos: Boolean): Array<DoubleArray> {
        val stages = Integer.numberOfTrailingZeros(BLUESTEIN_N)
        return Array(stages) { s ->
            val half = 1 shl s
            val len = half shl 1
            DoubleArray(half) { k ->
                val angle = -2.0 * PI * k / len
                if (cos) cos(angle) else sin(angle)
            }
        }
    }

    private fun fftRadix2(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        val sign = if (inverse) -1.0 else 1.0
        var stage = 0
        var half = 1
        while (half < n) {
            val step = half shl 1
            val cosTable = twiddleCos[stage]
            val sinTable = twiddleSin[stage]
            var i = 0
            while (i < n) {
                for (k in 0 until half) {
                    val wRe = cosTable[k]
                    val wIm = sign * sinTable[k]
                    val evenIdx = i + k
                    val oddIdx = evenIdx + half
                    val tRe = wRe * re[oddIdx] - wIm * im[oddIdx]
                    val tIm = wRe * im[oddIdx] + wIm * re[oddIdx]
                    re[oddIdx] = re[evenIdx] - tRe
                    im[oddIdx] = im[evenIdx] - tIm
                    re[evenIdx] += tRe
                    im[evenIdx] += tIm
                }
                i += step
            }
            half = step
            stage++
        }

        if (inverse) {
            val invN = 1.0 / n.toDouble()
            for (i in 0 until n) {
                re[i] *= invN
                im[i] *= invN
            }
        }
    }
}
