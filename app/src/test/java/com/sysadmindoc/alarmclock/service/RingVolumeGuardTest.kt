// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.service

import android.view.KeyEvent
import com.sysadmindoc.alarmclock.integration.homeassistant.WakePriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingVolumeGuardTest {

    private class FakeVolume(var index: Int, private val maxIndex: Int = 16) : StreamVolumeAccess {
        override fun get(stream: Int) = index
        override fun max(stream: Int) = maxIndex
        override fun set(stream: Int, index: Int) { this.index = index }
    }

    @Test
    fun niceHasNoMinimum() {
        assertNull(RingVolumePolicy.minimum(WakePriority.NICE, 16, 16))
        assertNull(RingVolumePolicy.minimum(null, 16, 16))
    }

    @Test
    fun shouldStopsAtHalf() {
        val volume = FakeVolume(16)
        val guard = RingVolumeGuard(WakePriority.SHOULD, 4, volume)
        volume.index = 9
        assertFalse(guard.enforce())
        assertEquals(9, volume.index)
        volume.index = 3
        assertTrue(guard.enforce())
        assertEquals(8, volume.index)
    }

    @Test
    fun shouldNeverRaisesAboveTheStartLevel() {
        val volume = FakeVolume(5)
        val guard = RingVolumeGuard(WakePriority.SHOULD, 4, volume)
        volume.index = 2
        assertTrue(guard.enforce())
        assertEquals(5, volume.index)
    }

    @Test
    fun mustRevertsAnyLowering() {
        // This morning's case: 16, then eight presses down to 8.
        val volume = FakeVolume(16)
        val guard = RingVolumeGuard(WakePriority.MUST, 4, volume)
        volume.index = 15
        assertTrue(guard.enforce())
        assertEquals(16, volume.index)
    }

    @Test
    fun ownChangesMoveTheReference() {
        val volume = FakeVolume(16)
        val guard = RingVolumeGuard(WakePriority.MUST, 4, volume)
        guard.setOwn(12)
        assertFalse(guard.enforce())
        assertEquals(12, volume.index)
        guard.setOwn(16)
        volume.index = 12
        assertTrue(guard.enforce())
        assertEquals(16, volume.index)
    }

    @Test
    fun turningUpRaisesTheReference() {
        val volume = FakeVolume(10)
        val guard = RingVolumeGuard(WakePriority.MUST, 4, volume)
        volume.index = 14
        assertFalse(guard.enforce())
        volume.index = 10
        assertTrue(guard.enforce())
        assertEquals(14, volume.index)
    }

    @Test
    fun keysPerPriority() {
        val must = RingVolumeGuard(WakePriority.MUST, 4, FakeVolume(16))
        assertTrue(must.blocksKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(must.blocksKey(KeyEvent.KEYCODE_VOLUME_UP))

        val volume = FakeVolume(10)
        val should = RingVolumeGuard(WakePriority.SHOULD, 4, volume)
        assertFalse(should.blocksKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(should.blocksKey(KeyEvent.KEYCODE_VOLUME_UP))
        volume.index = 8
        assertTrue(should.blocksKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(should.blocksKey(KeyEvent.KEYCODE_HEADSETHOOK))
    }
}
