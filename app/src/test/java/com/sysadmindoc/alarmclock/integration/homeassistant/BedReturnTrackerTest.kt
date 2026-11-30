// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.integration.homeassistant

import org.junit.Assert.assertEquals
import org.junit.Test

class BedReturnTrackerTest {

    private val tracker = BedReturnTracker(backInBedMillis = 60_000L, fallbackAfterMillis = 120_000L)

    @Test
    fun `a minute in bed rings again`() {
        assertEquals(BedReturnOutcome.WATCHING, tracker.observe(BedObservation.OCCUPIED, 0L))
        assertEquals(BedReturnOutcome.WATCHING, tracker.observe(BedObservation.OCCUPIED, 59_000L))
        assertEquals(BedReturnOutcome.BACK_IN_BED, tracker.observe(BedObservation.OCCUPIED, 60_000L))
    }

    @Test
    fun `getting up in between restarts the minute`() {
        tracker.observe(BedObservation.OCCUPIED, 0L)
        tracker.observe(BedObservation.EMPTY, 30_000L)
        assertEquals(BedReturnOutcome.WATCHING, tracker.observe(BedObservation.OCCUPIED, 40_000L))
        assertEquals(BedReturnOutcome.WATCHING, tracker.observe(BedObservation.OCCUPIED, 90_000L))
        assertEquals(BedReturnOutcome.BACK_IN_BED, tracker.observe(BedObservation.OCCUPIED, 100_000L))
    }

    @Test
    fun `an offline sensor never counts as back in bed`() {
        assertEquals(BedReturnOutcome.WATCHING, tracker.observe(BedObservation.UNKNOWN, 0L))
        assertEquals(BedReturnOutcome.WATCHING, tracker.observe(BedObservation.UNREACHABLE, 119_000L))
        assertEquals(BedReturnOutcome.FALLBACK, tracker.observe(BedObservation.UNREACHABLE, 120_000L))
    }

    @Test
    fun `a good answer resets the offline count`() {
        tracker.observe(BedObservation.UNREACHABLE, 0L)
        tracker.observe(BedObservation.EMPTY, 100_000L)
        assertEquals(BedReturnOutcome.WATCHING, tracker.observe(BedObservation.UNREACHABLE, 150_000L))
    }

    @Test
    fun `wrong token or entity falls back at once`() {
        assertEquals(BedReturnOutcome.FALLBACK, tracker.observe(BedObservation.MISCONFIGURED, 0L))
    }
}
