// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.ui.alarmedit

import com.sysadmindoc.alarmclock.integration.homeassistant.WakePriority
import com.sysadmindoc.alarmclock.service.WebhookEvent
import com.sysadmindoc.alarmclock.service.WebhookService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakePriorityPresetsTest {

    @Test
    fun `nice is a plain alarm without a dismiss step`() {
        val s = AlarmEditUiState().withWakePriority(WakePriority.NICE, bedExitAvailable = true)
        assertEquals("nice", s.wakePriority)
        assertEquals("NONE", s.challengeType)
        assertEquals("", s.challengeChain)
        assertTrue(s.snoozeEnabled)
        assertFalse(s.wakeConfirmEnabled)
    }

    @Test
    fun `no priority counts as nice`() {
        val s = AlarmEditUiState(challengeType = "SHAKE").withWakePriority(null, bedExitAvailable = true)
        assertEquals("nice", s.wakePriority)
        assertEquals("NONE", s.challengeType)
    }

    @Test
    fun `should uses math without a barcode and two snoozes`() {
        val s = AlarmEditUiState().withWakePriority(WakePriority.SHOULD, bedExitAvailable = true)
        assertEquals("MATH_MEDIUM", s.challengeType)
        assertEquals("", s.challengeChain)
        assertEquals(2, s.maxSnoozeCount)
        assertFalse(s.wakeConfirmEnabled)
    }

    @Test
    fun `should uses the barcode once one is saved`() {
        val s = AlarmEditUiState(barcodeValue = "4006381333931")
            .withWakePriority(WakePriority.SHOULD, bedExitAvailable = true)
        assertEquals("BARCODE_SCAN", s.challengeType)
    }

    @Test
    fun `must ends with the bed step and watches the bed`() {
        val s = AlarmEditUiState(barcodeValue = "4006381333931", hardwareButtonAction = "DISMISS")
            .withWakePriority(WakePriority.MUST, bedExitAvailable = true)
        assertEquals("NONE", s.hardwareButtonAction)
        assertEquals("BARCODE_SCAN,BED_EXIT", s.challengeChain)
        assertFalse(s.snoozeEnabled)
        assertEquals(100, s.volume)
        assertTrue(s.wakeConfirmEnabled)
        assertEquals(1, s.wakeConfirmDelayMinutes)
    }

    @Test
    fun `must without Home Assistant or barcode stays a single math step`() {
        val s = AlarmEditUiState().withWakePriority(WakePriority.MUST, bedExitAvailable = false)
        assertEquals("", s.challengeChain)
        assertEquals("MATH_MEDIUM", s.challengeType)
    }

    @Test
    fun `stepping down from must gives a plain alarm again`() {
        val s = AlarmEditUiState()
            .withWakePriority(WakePriority.MUST, bedExitAvailable = true)
            .withWakePriority(WakePriority.NICE, bedExitAvailable = true)
        assertEquals("", s.challengeChain)
        assertEquals("NONE", s.challengeType)
        assertTrue(s.snoozeEnabled)
        assertFalse(s.wakeConfirmEnabled)
    }

    @Test
    fun `presets leave headphones only alone`() {
        val s = AlarmEditUiState(headphonesOnly = true).withWakePriority(WakePriority.MUST, bedExitAvailable = false)
        assertTrue(s.headphonesOnly)
    }

    @Test
    fun `webhook payload carries the priority only when set`() {
        val with = WebhookService.buildPayloadJson(
            event = WebhookEvent.AlarmFired,
            alarmId = 7L,
            label = "",
            displayTime = "07:00",
            includeLabel = false,
            scheduledForMillis = null,
            fireId = null,
            priority = "must"
        )
        assertTrue(with.contains("\"priority\":\"must\""))
        val without = WebhookService.buildPayloadJson(
            event = WebhookEvent.AlarmFired,
            alarmId = 7L,
            label = "",
            displayTime = "07:00",
            includeLabel = false,
            scheduledForMillis = null,
            fireId = null
        )
        assertFalse(without.contains("priority"))
    }
}
