package com.example.data.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin audio DSP preprocessing pipeline applied to 16 kHz mono float PCM
 * before Whisper log-Mel spectrogram extraction:
 * 1) DC offset removal
 * 2) 1st-order high-pass filter (~80 Hz cutoff) to eliminate low-end hum & mic rumble
 * 3) Smooth per-sample attack/release noise gate (no harsh 20 ms stepping that chops consonants)
 * 4) Bounded RMS Automatic Gain Control (AGC) + peak limiter for distant/quiet recitations
 */
object AudioPreprocessor {

    private const val SAMPLE_RATE = 16_000f
    private const val HPF_ALPHA = 0.9695f // ~80 Hz high-pass at 16,000 Hz sample rate
    private const val TARGET_RMS = 0.10f  // ~ -20 dBFS clean speech level for Whisper
    private const val MAX_GAIN = 5.0f
    private const val MIN_ACTIVE_RMS = 0.008f // below this is ambient silence; don't amplify
    private const val GATE_THRESHOLD = 0.008f
    private const val GATE_FLOOR = 0.45f     // gentle attenuation keeps soft consonants (س، ص، ث، ه، ح) intact
    private const val PEAK_LIMIT = 0.95f

    // Smooth envelope coefficients (~5 ms attack, ~120 ms release at 16 kHz)
    private val ATTACK_COEFF = exp(-1.0 / (0.005 * SAMPLE_RATE)).toFloat()
    private val RELEASE_COEFF = exp(-1.0 / (0.120 * SAMPLE_RATE)).toFloat()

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

        // 4) Ambient-only segment: attenuate gently and never amplify background hiss
        if (activeCount == 0) {
            return FloatArray(n) { i -> (filtered[i] * 0.40f).coerceIn(-PEAK_LIMIT, PEAK_LIMIT) }
        }

        val activeRms = sqrt(activeEnergySum / activeCount).toFloat()
        val rawGain = (TARGET_RMS / max(activeRms, MIN_ACTIVE_RMS)).coerceIn(0.6f, MAX_GAIN)
        val safePeakGain = if (peakAbs > 1e-4f) (PEAK_LIMIT / peakAbs) else 1f
        val gain = min(rawGain, safePeakGain)

        // 5) Smooth per-sample envelope follower + soft gate + AGC + limiter (zero step discontinuities)
        val out = FloatArray(n)
        var env = 0f
        var smoothedGate = 1f
        val envAttack = exp(-1.0 / (0.005 * SAMPLE_RATE)).toFloat()
        val envRelease = exp(-1.0 / (0.080 * SAMPLE_RATE)).toFloat()
        val gateRise = 1f - ATTACK_COEFF
        val gateFall = 1f - RELEASE_COEFF

        for (i in 0 until n) {
            val x = filtered[i]
            val a = abs(x)
            env = if (a > env) {
                envAttack * env + (1f - envAttack) * a
            } else {
                envRelease * env + (1f - envRelease) * a
            }
            val targetGate = if (env < GATE_THRESHOLD) {
                (env / GATE_THRESHOLD).coerceIn(GATE_FLOOR, 1f)
            } else {
                1f
            }
            smoothedGate += if (targetGate > smoothedGate) {
                gateRise * (targetGate - smoothedGate)
            } else {
                gateFall * (targetGate - smoothedGate)
            }
            out[i] = (x * gain * smoothedGate).coerceIn(-PEAK_LIMIT, PEAK_LIMIT)
        }

        return out
    }
}
