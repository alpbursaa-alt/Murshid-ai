package com.example.data.engine

/**
 * Pure, testable Voice Activity Detection (VAD) boundary helper for Quran recitation.
 * Cuts segments cleanly at natural pause (waqf) boundaries rather than mid-word timers.
 */
class VadSegmentDecider(
    private val speechThresholdDb: Double = 38.0,
    private val minSpeechDurationMs: Long = 1_400L,
    private val trailingSilenceToCutMs: Long = 1_150L,
    private val maxSegmentDurationMs: Long = 15_000L
) {
    private var accumulatedSpeechMs: Long = 0L
    private var trailingSilenceMs: Long = 0L
    private var totalSegmentMs: Long = 0L

    fun onFrame(db: Double, frameDurationMs: Long): Boolean {
        val safeDelta = frameDurationMs.coerceAtLeast(0L)
        totalSegmentMs += safeDelta

        if (db >= speechThresholdDb) {
            accumulatedSpeechMs += safeDelta
            trailingSilenceMs = 0L
        } else {
            trailingSilenceMs += safeDelta
        }

        val cutOnPause = accumulatedSpeechMs >= minSpeechDurationMs &&
            trailingSilenceMs >= trailingSilenceToCutMs
        val cutOnMaxLength = totalSegmentMs >= maxSegmentDurationMs

        return cutOnPause || cutOnMaxLength
    }

    fun hasMeaningfulSpeech(): Boolean = accumulatedSpeechMs >= 600L

    fun reset() {
        accumulatedSpeechMs = 0L
        trailingSilenceMs = 0L
        totalSegmentMs = 0L
    }
}
