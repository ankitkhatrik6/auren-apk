package com.auren.music.journey

import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyLocationSample

/**
 * Pure, testable arrival detector using accuracy-aware proximity thresholds and consecutive
 * confirmation readings so GPS jitter never triggers a premature arrival prompt.
 */
class ArrivalDetector(
    private val destinationLat: Double,
    private val destinationLon: Double,
    private val baseRadiusMeters: Double = 65.0,
    private val maxRadiusMeters: Double = 140.0,
    private val maxAcceptableAccuracyMeters: Float = 95f,
    private val requiredConsecutiveHits: Int = 2,
) {
    private var consecutiveHits: Int = 0
    private var hasTriggeredArrival: Boolean = false

    data class Evaluation(
        val distanceMeters: Double,
        val thresholdMeters: Double,
        val isReliableFix: Boolean,
        val arrivalTriggeredNow: Boolean,
        val consecutiveHits: Int,
    )

    fun evaluate(sample: JourneyLocationSample): Evaluation {
        val distance = JourneyGeoMath.distanceMeters(
            sample.lat,
            sample.lon,
            destinationLat,
            destinationLon,
        )
        val accuracy = sample.accuracyMeters.coerceAtLeast(0f).toDouble()
        val threshold = (accuracy * 1.4).coerceIn(baseRadiusMeters, maxRadiusMeters)
        val isReliable = sample.accuracyMeters <= 0f || sample.accuracyMeters <= maxAcceptableAccuracyMeters

        if (!isReliable || hasTriggeredArrival) {
            if (!isReliable) consecutiveHits = 0
            return Evaluation(
                distanceMeters = distance,
                thresholdMeters = threshold,
                isReliableFix = isReliable,
                arrivalTriggeredNow = false,
                consecutiveHits = consecutiveHits,
            )
        }

        if (distance <= threshold) {
            consecutiveHits++
        } else {
            consecutiveHits = 0
        }

        val triggeredNow = consecutiveHits >= requiredConsecutiveHits
        if (triggeredNow) {
            hasTriggeredArrival = true
        }
        return Evaluation(
            distanceMeters = distance,
            thresholdMeters = threshold,
            isReliableFix = true,
            arrivalTriggeredNow = triggeredNow,
            consecutiveHits = consecutiveHits,
        )
    }

    fun dismissAndKeepTracking() {
        // Keep tracking without re-firing immediately unless the user leaves and re-enters later.
        consecutiveHits = 0
    }

    fun reset() {
        consecutiveHits = 0
        hasTriggeredArrival = false
    }
}
