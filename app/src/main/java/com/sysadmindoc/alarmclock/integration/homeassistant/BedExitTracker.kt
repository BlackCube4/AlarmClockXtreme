// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.integration.homeassistant

enum class BedObservation {
    OCCUPIED,
    EMPTY,
    /** The sensor itself is unavailable or unknown in Home Assistant. */
    UNKNOWN,
    /** Home Assistant could not be reached. */
    UNREACHABLE,
    /** Wrong token or entity: retrying will not help. */
    MISCONFIGURED
}

enum class BedExitOutcome { WAITING, DONE, FALLBACK }

data class BedExitProgress(
    val outcome: BedExitOutcome,
    val emptySeconds: Int,
    val requiredSeconds: Int,
    val last: BedObservation,
    /** Seconds until the step turns into a math problem; null while the sensor answers. */
    val fallbackInSeconds: Int? = null
)

/**
 * Decides when the bed counts as left.
 *
 * - The bed has to read empty without a break for [requiredEmptyMillis].
 *   Anything else (occupied, sensor unknown, HA unreachable) restarts that
 *   count, so an offline sensor can never dismiss the alarm.
 * - When the answer stays unusable for [fallbackAfterMillis], or the setup is
 *   wrong, the caller swaps in a challenge that works offline instead of
 *   keeping the alarm stuck.
 */
class BedExitTracker(
    private val requiredEmptyMillis: Long,
    private val fallbackAfterMillis: Long = DEFAULT_FALLBACK_MILLIS
) {
    private var emptySince: Long? = null
    private var unusableSince: Long? = null

    fun observe(observation: BedObservation, nowMillis: Long): BedExitProgress {
        when (observation) {
            BedObservation.EMPTY -> {
                if (emptySince == null) emptySince = nowMillis
                unusableSince = null
            }
            BedObservation.OCCUPIED -> {
                emptySince = null
                unusableSince = null
            }
            BedObservation.UNKNOWN, BedObservation.UNREACHABLE, BedObservation.MISCONFIGURED -> {
                emptySince = null
                if (unusableSince == null) unusableSince = nowMillis
            }
        }
        val emptyMillis = emptySince?.let { nowMillis - it } ?: 0L
        val outcome = when {
            observation == BedObservation.MISCONFIGURED -> BedExitOutcome.FALLBACK
            emptyMillis >= requiredEmptyMillis -> BedExitOutcome.DONE
            unusableSince?.let { nowMillis - it >= fallbackAfterMillis } == true -> BedExitOutcome.FALLBACK
            else -> BedExitOutcome.WAITING
        }
        return BedExitProgress(
            outcome = outcome,
            emptySeconds = (emptyMillis / 1000L).toInt(),
            requiredSeconds = (requiredEmptyMillis / 1000L).toInt(),
            last = observation,
            fallbackInSeconds = unusableSince?.let { since ->
                ((fallbackAfterMillis - (nowMillis - since) + 999L) / 1000L).coerceAtLeast(0L).toInt()
            }
        )
    }

    companion object {
        const val DEFAULT_FALLBACK_MILLIS = 30_000L
        const val POLL_INTERVAL_MILLIS = 2_000L
    }
}
