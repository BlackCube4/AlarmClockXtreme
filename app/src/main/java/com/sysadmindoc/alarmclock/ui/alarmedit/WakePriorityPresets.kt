// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.ui.alarmedit

import com.sysadmindoc.alarmclock.integration.homeassistant.WakePriority
import com.sysadmindoc.alarmclock.ui.alarmfiring.challenges.ChallengeType

/**
 * Applies the settings a wake priority stands for. Fields the priority does
 * not care about stay as they are, and every field can still be edited after.
 *
 * - Would be nice: a normal alarm. Home Assistant opens lights and blinds.
 * - Should: plus a dismiss step (the saved barcode, else a math problem).
 * - Must: plus "Leave the bed", no snooze, and the bed watch after dismiss
 *   that rings again while you are back in bed (see WakeConfirmWorker).
 *
 * Each level resets what a higher one changed, so stepping down from must
 * gives a plain alarm again. [bedExitAvailable] adds the "Leave the bed" step
 * only when Home Assistant is set up; without it the step would fall back to
 * a math problem at ring time anyway.
 */
internal fun AlarmEditUiState.withWakePriority(
    priority: WakePriority?,
    bedExitAvailable: Boolean
): AlarmEditUiState {
    val dismissStep = if (barcodeValue.isNotBlank()) ChallengeType.BARCODE_SCAN else ChallengeType.MATH_MEDIUM
    return when (priority ?: WakePriority.NICE) {
        WakePriority.NICE -> copy(
            wakePriority = WakePriority.NICE.wireName,
            volume = 80,
            gradualVolumeSeconds = 60,
            snoozeEnabled = true,
            maxSnoozeCount = 3,
            challengeType = ChallengeType.NONE.name,
            challengeChain = "",
            wakeConfirmEnabled = false
        )
        WakePriority.SHOULD -> copy(
            wakePriority = WakePriority.SHOULD.wireName,
            volume = 90,
            gradualVolumeSeconds = 60,
            snoozeEnabled = true,
            maxSnoozeCount = 2,
            challengeType = dismissStep.name,
            challengeChain = "",
            wakeConfirmEnabled = false
        )
        WakePriority.MUST -> copy(
            wakePriority = WakePriority.MUST.wireName,
            volume = 100,
            overrideSystemVolume = true,
            gradualVolumeSeconds = 30,
            snoozeEnabled = false,
            challengeType = dismissStep.name,
            challengeChain = if (bedExitAvailable) {
                listOf(dismissStep.name, ChallengeType.BED_EXIT.name).joinToString(",")
            } else {
                ""
            },
            // With Home Assistant this is the bed watch, without it the
            // upstream "I'm awake" check. Both ring again.
            wakeConfirmEnabled = true,
            wakeConfirmDelayMinutes = 1,
            backupSoundEnabled = true,
            // A headphone or volume key must not end a must alarm half asleep.
            // The phone speaker is forced at ring time in AlarmService.
            hardwareButtonAction = "NONE"
        )
    }
}
