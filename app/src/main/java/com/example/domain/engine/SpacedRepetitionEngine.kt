package com.example.domain.engine

import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.MistakeType
import com.example.domain.model.RecallGrade
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Transparent, configurable parameters for the Hifz Coach spaced repetition scheduler.
 * Intervals and thresholds can be tuned later without changing persistence or UI layers.
 */
data class SpacedRepetitionConfig(
    val initialEaseFactor: Float = 2.5f,
    val minEaseFactor: Float = 1.3f,
    val maxEaseFactor: Float = 3.2f,
    val firstSuccessIntervalDays: Int = 1,
    val secondSuccessIntervalDays: Int = 3,
    val thirdSuccessIntervalDays: Int = 7,
    val maxIntervalDays: Int = 90,
    val hardIntervalMultiplier: Float = 1.2f,
    val easyIntervalMultiplier: Float = 1.35f,
    val weakConfidenceThreshold: Float = 0.55f,
    val weakFailureRatioThreshold: Float = 0.35f
)

data class SpacedRepetitionOutcome(
    val updatedStatus: MemorizationStatus,
    val reviewCount: Int,
    val successfulReps: Int,
    val failedAttempts: Int,
    val easeFactor: Float,
    val confidence: Float,
    val intervalDays: Int,
    val isWeak: Boolean,
    val lastMistakeType: MistakeType,
    val lastReviewedAtMillis: Long,
    val nextReviewAtMillis: Long
)

/**
 * Pure, deterministic spaced repetition engine inspired by SM-2 with explicit Hifz adjustments:
 * - Textual recall mistakes reset the interval to 1 day and mark the verse weak when repeated.
 * - Uncertain pronunciation assessments lower confidence gently WITHOUT treating them as textual failures.
 */
class SpacedRepetitionEngine(
    val config: SpacedRepetitionConfig = SpacedRepetitionConfig()
) {
    private val dayMillis = 24L * 60L * 60L * 1000L

    fun scheduleNext(
        previous: MemorizationEntry?,
        grade: RecallGrade,
        mistakeType: MistakeType = if (grade == RecallGrade.FORGOT) MistakeType.TEXTUAL_RECALL_ERROR else MistakeType.NONE,
        nowMillis: Long = System.currentTimeMillis()
    ): SpacedRepetitionOutcome {
        val prevReviews = previous?.reviewCount ?: 0
        val prevSuccess = previous?.successfulReps ?: 0
        val prevFail = previous?.failedAttempts ?: 0
        val prevEase = previous?.easeFactor ?: config.initialEaseFactor
        val prevInterval = previous?.intervalDays ?: 0
        val prevConfidence = previous?.confidence ?: 0.45f

        val isTextualFailure = grade == RecallGrade.FORGOT || mistakeType == MistakeType.TEXTUAL_RECALL_ERROR
        val isUncertainPronunciation = mistakeType == MistakeType.UNCERTAIN_PRONUNCIATION

        val newSuccess: Int
        val newFail: Int
        val newEase: Float
        val newInterval: Int
        val newConfidence: Float
        val newStatus: MemorizationStatus

        when {
            isTextualFailure -> {
                newSuccess = prevSuccess
                newFail = prevFail + 1
                newEase = max(config.minEaseFactor, prevEase - 0.2f)
                newInterval = 1
                newConfidence = max(0.05f, prevConfidence - 0.28f)
                newStatus = MemorizationStatus.NEEDS_REVIEW
            }
            grade == RecallGrade.HARD -> {
                newSuccess = prevSuccess + 1
                newFail = prevFail
                newEase = max(config.minEaseFactor, prevEase - 0.08f)
                newInterval = when {
                    prevInterval <= 0 -> config.firstSuccessIntervalDays
                    else -> min(config.maxIntervalDays, max(1, (prevInterval * config.hardIntervalMultiplier).roundToInt()))
                }
                val bonus = if (isUncertainPronunciation) 0.02f else 0.08f
                newConfidence = min(0.95f, prevConfidence + bonus)
                newStatus = if (newConfidence >= 0.6f && !isUncertainPronunciation) {
                    MemorizationStatus.MEMORIZED
                } else {
                    MemorizationStatus.LEARNING
                }
            }
            grade == RecallGrade.GOOD -> {
                newSuccess = prevSuccess + 1
                newFail = prevFail
                newEase = prevEase
                newInterval = computeGoodInterval(prevSuccess, prevInterval, newEase)
                val bonus = if (isUncertainPronunciation) 0.06f else 0.16f
                newConfidence = min(1.0f, prevConfidence + bonus)
                newStatus = if (isUncertainPronunciation && newConfidence < 0.7f) {
                    MemorizationStatus.LEARNING
                } else {
                    MemorizationStatus.MEMORIZED
                }
            }
            else -> { // EASY
                newSuccess = prevSuccess + 1
                newFail = prevFail
                newEase = min(config.maxEaseFactor, prevEase + 0.12f)
                val baseInterval = computeGoodInterval(prevSuccess, prevInterval, newEase)
                newInterval = min(config.maxIntervalDays, max(2, (baseInterval * config.easyIntervalMultiplier).roundToInt()))
                val bonus = if (isUncertainPronunciation) 0.10f else 0.24f
                newConfidence = min(1.0f, prevConfidence + bonus)
                newStatus = MemorizationStatus.MEMORIZED
            }
        }

        val totalAttempts = newSuccess + newFail
        val failureRatio = if (totalAttempts > 0) newFail.toFloat() / totalAttempts.toFloat() else 0f
        val isWeak = newStatus == MemorizationStatus.NEEDS_REVIEW ||
            newConfidence < config.weakConfidenceThreshold ||
            (totalAttempts >= 2 && failureRatio >= config.weakFailureRatioThreshold)

        return SpacedRepetitionOutcome(
            updatedStatus = newStatus,
            reviewCount = prevReviews + 1,
            successfulReps = newSuccess,
            failedAttempts = newFail,
            easeFactor = newEase,
            confidence = newConfidence,
            intervalDays = newInterval,
            isWeak = isWeak,
            lastMistakeType = mistakeType,
            lastReviewedAtMillis = nowMillis,
            nextReviewAtMillis = nowMillis + (newInterval * dayMillis)
        )
    }

    private fun computeGoodInterval(prevSuccess: Int, prevInterval: Int, ease: Float): Int {
        return when {
            prevSuccess == 0 -> config.firstSuccessIntervalDays
            prevSuccess == 1 -> config.secondSuccessIntervalDays
            prevSuccess == 2 -> config.thirdSuccessIntervalDays
            else -> min(config.maxIntervalDays, max(prevInterval + 1, (prevInterval * ease).roundToInt()))
        }
    }

    fun explainNextScheduleTr(outcome: SpacedRepetitionOutcome): String {
        val confidencePct = (outcome.confidence * 100f).roundToInt()
        val weaknessNote = if (outcome.isWeak) " • Zayıf ayet olarak işaretlendi" else ""
        return "Sonraki tekrar: ${outcome.intervalDays} gün sonra • Güven: %$confidencePct$weaknessNote"
    }
}
