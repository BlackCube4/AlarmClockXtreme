// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.integration.homeassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BedExitTrackerTest {

    private fun tracker() = BedExitTracker(requiredEmptyMillis = 60_000L, fallbackAfterMillis = 45_000L)

    @Test
    fun `bed empty long enough completes`() {
        val t = tracker()
        assertEquals(BedExitOutcome.WAITING, t.observe(BedObservation.EMPTY, 0L).outcome)
        assertEquals(BedExitOutcome.WAITING, t.observe(BedObservation.EMPTY, 59_000L).outcome)
        val done = t.observe(BedObservation.EMPTY, 60_000L)
        assertEquals(BedExitOutcome.DONE, done.outcome)
        assertEquals(60, done.emptySeconds)
    }

    @Test
    fun `lying down again restarts the count`() {
        val t = tracker()
        t.observe(BedObservation.EMPTY, 0L)
        t.observe(BedObservation.EMPTY, 50_000L)
        assertEquals(0, t.observe(BedObservation.OCCUPIED, 52_000L).emptySeconds)
        assertEquals(BedExitOutcome.WAITING, t.observe(BedObservation.EMPTY, 60_000L).outcome)
        assertEquals(BedExitOutcome.DONE, t.observe(BedObservation.EMPTY, 120_000L).outcome)
    }

    @Test
    fun `offline sensor never counts as empty`() {
        val t = tracker()
        t.observe(BedObservation.EMPTY, 0L)
        val p = t.observe(BedObservation.UNKNOWN, 61_000L)
        assertEquals(BedExitOutcome.WAITING, p.outcome)
        assertEquals(0, p.emptySeconds)
    }

    @Test
    fun `unusable answers for too long fall back`() {
        val t = tracker()
        assertEquals(BedExitOutcome.WAITING, t.observe(BedObservation.UNREACHABLE, 0L).outcome)
        assertEquals(BedExitOutcome.WAITING, t.observe(BedObservation.UNREACHABLE, 44_000L).outcome)
        assertEquals(BedExitOutcome.FALLBACK, t.observe(BedObservation.UNREACHABLE, 45_000L).outcome)
    }

    @Test
    fun `a good answer resets the fallback clock`() {
        val t = tracker()
        t.observe(BedObservation.UNREACHABLE, 0L)
        t.observe(BedObservation.OCCUPIED, 40_000L)
        assertEquals(BedExitOutcome.WAITING, t.observe(BedObservation.UNREACHABLE, 80_000L).outcome)
    }

    @Test
    fun `wrong token or entity falls back at once`() {
        assertEquals(BedExitOutcome.FALLBACK, tracker().observe(BedObservation.MISCONFIGURED, 0L).outcome)
    }

    @Test
    fun `entity readings map to bed observations`() {
        assertEquals(BedObservation.OCCUPIED, EntityReading.State("on").toBedObservation())
        assertEquals(BedObservation.EMPTY, EntityReading.State("off").toBedObservation())
        assertEquals(BedObservation.UNKNOWN, EntityReading.State("unavailable").toBedObservation())
        assertEquals(BedObservation.MISCONFIGURED, EntityReading.Unauthorized.toBedObservation())
        assertEquals(BedObservation.MISCONFIGURED, EntityReading.NotFound.toBedObservation())
        assertEquals(BedObservation.UNREACHABLE, EntityReading.Unreachable("timeout").toBedObservation())
    }

    @Test
    fun `state is read from the HA REST answer`() {
        assertEquals(
            "off",
            HomeAssistantClient.parseState(
                """{"entity_id":"binary_sensor.bed","state":"off","attributes":{"device_class":"occupancy"}}"""
            )
        )
        assertNull(HomeAssistantClient.parseState("not json"))
    }

    @Test
    fun `only https URLs and real entity ids are accepted`() {
        assertEquals(true, HomeAssistantUrl.isAllowed("https://example.duckdns.org"))
        assertEquals(false, HomeAssistantUrl.isAllowed("http://homeassistant.local:8123"))
        assertEquals(false, HomeAssistantUrl.isAllowed(""))
        assertEquals("https://ha.example.org", HomeAssistantUrl.normalize(" https://ha.example.org/ "))
        assertEquals(true, HomeAssistantEntityId.isValid("binary_sensor.lichterkette_bett_belegt_leicht"))
        assertEquals(false, HomeAssistantEntityId.isValid("binary_sensor.bed/../../api"))
        assertEquals(false, HomeAssistantEntityId.isValid("bed"))
    }

    @Test
    fun `priority wire names round trip`() {
        WakePriority.entries.forEach { assertEquals(it, WakePriority.fromWireName(it.wireName)) }
        assertEquals(WakePriority.MUST, WakePriority.fromWireName(" MUST "))
        assertNull(WakePriority.fromWireName(""))
        assertNull(WakePriority.fromWireName(null))
    }

    @Test
    fun `counts down to the fallback while the sensor is unusable`() {
        val t = tracker()
        assertEquals(null, t.observe(BedObservation.OCCUPIED, 0L).fallbackInSeconds)
        assertEquals(45, t.observe(BedObservation.UNREACHABLE, 1_000L).fallbackInSeconds)
        assertEquals(15, t.observe(BedObservation.UNREACHABLE, 31_000L).fallbackInSeconds)
        assertEquals(null, t.observe(BedObservation.EMPTY, 32_000L).fallbackInSeconds)
    }
}
