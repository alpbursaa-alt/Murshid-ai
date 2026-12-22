package com.example.data.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin audio DSP preprocessing pipeline applied to 16 kHz mono float PCM
 * before Whisper log-Mel spectrogram extraction:
 * 1) DC offset removal
 * 2) 1st-order high-pass filter (~80 Hz cutoff) to eliminate low-end hum & mic rumble
 * 3) Soft RMS noise gate to attenuate quiet hiss without clipping word endings
 * 4) Bounded RMS Automatic Gain Control (AGC) + peak limiter for distant/quiet recitations
 */
object AudioPreprocessor {

    private const val HPF_ALPHA = 0.9695f // ~80 Hz high-pass at 16,000 Hz sample rate
    private const val TARGET_RMS = 0.12f  // ~ -18.4 dBFS optimal speech level for Whisper
    private const val MAX_GAIN = 6.0f
    private const val MIN_ACTIVE_RMS = 0.008f // below this is ambient silence; don't amplify
    private const val GATE_THRESHOLD = 0.012f
    private const val PEAK_LIMIT = 0.95f

    fun process(rawSamples: FloatArray): FloatArray {
        val n = rawSamples.size
        if (n == 0) return rawSamples

        // 1) Compute mean for DC offset removal
        var sum = 0.0
        for (i in 0 until n) sum += rawSamples[i]
        val mean = (sum / n).toFloat()

        // 2) DC removal + 1st-order high-pass filter
        val filtered = FloatArray(n)
        var prevIn = 0f
        var prevOut = 0f
        for (i in 0 until n) {
            val x = rawSamples[i] - mean
            val y = HPF_ALPHA * (prevOut + x - prevIn)
            filtered[i] = y
            prevIn = x
            prevOut = y
        }

        // 3) Measure active frame RMS (20 ms windows = 320 samples) so pauses don't skew AGC
        val windowSize = 320
        var activeEnergySum = 0.0
        var activeCount = 0
        var peakAbs = 0f
        var idx = 0
        while (idx < n) {
            val end = min(idx + windowSize, n)
            var winSumSq = 0.0
            for (j in idx until end) {
                val v = filtered[j]
                val a = abs(v)
                if (a > peakAbs) peakAbs = a
                winSumSq += v * v
            }
            val winRms = sqrt(winSumSq / (end - idx).coerceAtLeast(1)).toFloat()
            if (winRms >= MIN_ACTIVE_RMS) {
                activeEnergySum += winRms * winRms
                activeCount++
            }
            idx = end
        }

        // 4) Soft noise gate on ultra-quiet segments only
        if (activeCount == 0) {
            return FloatArray(n) { i -> (filtered[i] * 0.25f).coerceIn(-PEAK_LIMIT, PEAK_LIMIT) }
        }

        val activeRms = sqrt(activeEnergySum / activeCount).toFloat()
        val rawGain = (TARGET_RMS / max(activeRms, MIN_ACTIVE_RMS)).coerceIn(0.6f, MAX_GAIN)
        val safePeakGain = if (peakAbs > 1e-4f) (PEAK_LIMIT / peakAbs) else 1f
        val gain = min(rawGain, safePeakGain)

        // Apply soft gate per sample window + AGC gain + limiter
        val out = FloatArray(n)
        idx = 0
        while (idx < n) {
            val end = min(idx + windowSize, n)
            var winSumSq = 0.0
            for (j in idx until end) {
                val v = filtered[j]
                winSumSq += v * v
            }
            val winRms = sqrt(winSumSq / (end - idx).coerceAtLeast(1)).toFloat()
            val gateFactor = if (winRms < GATE_THRESHOLD) {
                (winRms / GATE_THRESHOLD).coerceIn(0.25f, 1f)
            } else {
                1f
            }
            val combinedGain = gain * gateFactor
            for (j in idx until end) {
                out[j] = (filtered[j] * combinedGain).coerceIn(-PEAK_LIMIT, PEAK_LIMIT)
            }
            idx = end
        }

        return out
    }
}
