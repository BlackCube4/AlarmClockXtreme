// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.service

import android.view.KeyEvent
import com.sysadmindoc.alarmclock.integration.homeassistant.WakePriority

/** Stream volume access, so the guard can be tested without an AudioManager. */
interface StreamVolumeAccess {
    fun get(stream: Int): Int
    fun max(stream: Int): Int
    fun set(stream: Int, index: Int)
}

/** How far a ringing alarm may be turned down, per wake priority. */
object RingVolumePolicy {
    /**
     * Lowest allowed stream index, or null when the volume is free.
     *
     * - Nice: free.
     * - Should: down to half the maximum, never above the level the ring started at.
     * - Must: not below the level the ring started at.
     */
    fun minimum(priority: WakePriority?, maxIndex: Int, referenceIndex: Int): Int? = when (priority) {
        WakePriority.MUST -> referenceIndex
        WakePriority.SHOULD -> minOf((maxIndex + 1) / 2, referenceIndex)
        WakePriority.NICE, null -> null
    }
}

/**
 * Holds one ringing alarm at its allowed volume.
 *
 * The reference is the level this app set for the ring, or anything higher it
 * was turned up to since. Every volume change the app makes itself goes through
 * [setOwn], so the guard never fights the app's own ramp or escalation.
 */
class RingVolumeGuard(
    val priority: WakePriority,
    val stream: Int,
    private val volume: StreamVolumeAccess
) {
    private var reference = volume.get(stream)

    @Synchronized
    fun setOwn(index: Int) {
        reference = index
        runCatching { volume.set(stream, index) }
    }

    /** Pushes the volume back up when it went below the allowed minimum. True when it did. */
    @Synchronized
    fun enforce(): Boolean {
        val current = runCatching { volume.get(stream) }.getOrNull() ?: return false
        if (current >= reference) {
            reference = current
            return false
        }
        val min = RingVolumePolicy.minimum(priority, volume.max(stream), reference) ?: return false
        if (current >= min) return false
        runCatching { volume.set(stream, min) }
        return true
    }

    /** True when the ringing screen should swallow this key instead of changing the volume. */
    @Synchronized
    fun blocksKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> priority == WakePriority.MUST
        KeyEvent.KEYCODE_VOLUME_DOWN -> {
            val min = RingVolumePolicy.minimum(priority, volume.max(stream), reference)
            min != null && volume.get(stream) <= min
        }
        KeyEvent.KEYCODE_VOLUME_MUTE -> priority != WakePriority.NICE
        else -> false
    }
}
