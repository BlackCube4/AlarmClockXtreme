// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.integration.homeassistant

enum class BedReturnOutcome {
    WATCHING,
    /** Occupied without a break for the set time: ring again. */
    BACK_IN_BED,
    /** No usable answer for too long, or the setup is wrong: use the "I'm awake" check instead. */
    FALLBACK
}

/**
 * Decides, after a must alarm stopped, whether you went back to bed.
 *
 * - Occupied has to last without a break for [backInBedMillis], so sitting on
 *   the edge of the bed for a moment does not ring the alarm again.
 * - Unlike [BedExitTracker], an offline sensor does not count as occupied
 *   here: that would ring the alarm in the kitchen whenever the ESP drops.
 *   It hands over to the upstream "I'm awake" prompt instead, which rings
 *   again unless confirmed, so an offline sensor still never lets you sleep on.
 */
class BedReturnTracker(
    private val backInBedMillis: Long = DEFAULT_BACK_IN_BED_MILLIS,
    private val fallbackAfterMillis: Long = DEFAULT_FALLBACK_MILLIS
) {
    private var occupiedSince: Long? = null
    private var unusableSince: Long? = null

    fun observe(observation: BedObservation, nowMillis: Long): BedReturnOutcome {
        when (observation) {
            BedObservation.OCCUPIED -> {
                if (occupiedSince == null) occupiedSince = nowMillis
                unusableSince = null
            }
            BedObservation.EMPTY -> {
                occupiedSince = null
                unusableSince = null
            }
            BedObservation.UNKNOWN, BedObservation.UNREACHABLE, BedObservation.MISCONFIGURED -> {
                occupiedSince = null
                if (unusableSince == null) unusableSince = nowMillis
            }
        }
        return when {
            observation == BedObservation.MISCONFIGURED -> BedReturnOutcome.FALLBACK
            occupiedSince?.let { nowMillis - it >= backInBedMillis } == true -> BedReturnOutcome.BACK_IN_BED
            unusableSince?.let { nowMillis - it >= fallbackAfterMillis } == true -> BedReturnOutcome.FALLBACK
            else -> BedReturnOutcome.WATCHING
        }
    }

    companion object {
        const val DEFAULT_BACK_IN_BED_MILLIS = 60_000L
        const val DEFAULT_FALLBACK_MILLIS = 120_000L
        const val POLL_INTERVAL_MILLIS = 5_000L

        /** How long after a must alarm stops the bed is watched. */
        const val WATCH_WINDOW_MILLIS = 30 * 60_000L

        /** One worker run stays below WorkManager's 10 minute limit; the next run continues. */
        const val MAX_RUN_MILLIS = 8 * 60_000L

        /** Re-rings per alarm through the bed watch. Upstream's prompt allows 3. */
        const val MAX_REFIRES = 6
    }
}
