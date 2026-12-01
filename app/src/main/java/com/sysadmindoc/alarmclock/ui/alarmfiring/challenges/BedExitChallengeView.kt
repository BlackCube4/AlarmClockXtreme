// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.ui.alarmfiring.challenges

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sysadmindoc.alarmclock.R
import com.sysadmindoc.alarmclock.integration.homeassistant.BedExitOutcome
import com.sysadmindoc.alarmclock.integration.homeassistant.BedExitProgress
import com.sysadmindoc.alarmclock.integration.homeassistant.BedExitTracker
import com.sysadmindoc.alarmclock.integration.homeassistant.BedObservation
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantClient
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantStore
import com.sysadmindoc.alarmclock.integration.homeassistant.toBedObservation
import com.sysadmindoc.alarmclock.ui.theme.AccentBlue
import com.sysadmindoc.alarmclock.ui.theme.DismissGreen
import com.sysadmindoc.alarmclock.ui.theme.SnoozeYellow
import com.sysadmindoc.alarmclock.ui.theme.TextSecondary
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.sysadmindoc.alarmclock.integration.homeassistant.EntityReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

private val readScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private const val READ_TIMEOUT_MILLIS = 10_000L

private fun hasNetwork(context: Context): Boolean = runCatching {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}.getOrDefault(true)

/**
 * Polls the Home Assistant bed sensor while this step is on screen. Calls
 * [onBedLeft] once the bed stayed empty long enough, or [onUnavailable] with
 * a reason when Home Assistant cannot answer, so the caller can swap in an
 * offline challenge.
 */
@Composable
fun BedExitChallengeView(
    challenge: Challenge.BedExitChallenge,
    onBedLeft: () -> Unit,
    onUnavailable: (String) -> Unit
) {
    val context = LocalContext.current
    val currentOnBedLeft by rememberUpdatedState(onBedLeft)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    var progress by remember(challenge) { mutableStateOf<BedExitProgress?>(null) }

    LaunchedEffect(challenge) {
        val settings = HomeAssistantStore.current(context)
        if (!settings.isConfigured) {
            currentOnUnavailable(context.getString(R.string.bc4_bed_exit_fallback_not_configured))
            return@LaunchedEffect
        }
        val tracker = BedExitTracker(requiredEmptyMillis = settings.requiredEmptySeconds * 1_000L)
        val client = HomeAssistantClient()
        while (isActive) {
            // The read runs apart from this loop: a DNS lookup without network can block its
            // thread far past OkHttp's timeouts, and the fallback must not wait for it.
            val observation = if (!hasNetwork(context)) {
                BedObservation.UNREACHABLE
            } else {
                val pending = readScope.async { client.readState(settings) }
                (withTimeoutOrNull(READ_TIMEOUT_MILLIS) { pending.await() }
                    ?: EntityReading.Unreachable("timeout")).toBedObservation()
            }
            val next = tracker.observe(observation, SystemClock.elapsedRealtime())
            progress = next
            when (next.outcome) {
                BedExitOutcome.DONE -> {
                    currentOnBedLeft()
                    return@LaunchedEffect
                }
                BedExitOutcome.FALLBACK -> {
                    currentOnUnavailable(
                        context.getString(
                            if (observation == BedObservation.MISCONFIGURED) {
                                R.string.bc4_bed_exit_fallback_misconfigured
                            } else {
                                R.string.bc4_bed_exit_fallback_unreachable
                            }
                        )
                    )
                    return@LaunchedEffect
                }
                BedExitOutcome.WAITING -> delay(BedExitTracker.POLL_INTERVAL_MILLIS)
            }
        }
    }

    val current = progress
    val outOfBed = current?.last == BedObservation.EMPTY
    val accent = when (current?.last) {
        BedObservation.EMPTY -> DismissGreen
        BedObservation.OCCUPIED, null -> AccentBlue
        else -> SnoozeYellow
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = if (outOfBed) Icons.AutoMirrored.Filled.DirectionsWalk else Icons.Filled.Bed,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(76.dp)
        )
        Text(
            text = when (current?.last) {
                null -> stringResource(R.string.bc4_bed_exit_checking)
                BedObservation.OCCUPIED -> stringResource(R.string.bc4_bed_exit_in_bed)
                BedObservation.EMPTY -> stringResource(
                    R.string.bc4_bed_exit_out_of_bed,
                    current.emptySeconds.coerceAtMost(current.requiredSeconds),
                    current.requiredSeconds
                )
                BedObservation.UNKNOWN -> stringResource(R.string.bc4_bed_exit_sensor_unknown)
                BedObservation.UNREACHABLE, BedObservation.MISCONFIGURED ->
                    stringResource(R.string.bc4_bed_exit_unreachable)
            },
            style = MaterialTheme.typography.titleMedium,
            color = accent,
            textAlign = TextAlign.Center
        )
        // Shows that the alarm will not keep asking for the sensor: a math problem is coming.
        current?.fallbackInSeconds?.let { seconds ->
            Text(
                text = stringResource(R.string.bc4_bed_exit_fallback_in, seconds),
                style = MaterialTheme.typography.bodyMedium,
                color = SnoozeYellow,
                textAlign = TextAlign.Center
            )
        }
        if (current != null && current.requiredSeconds > 0 && current.fallbackInSeconds == null) {
            LinearProgressIndicator(
                progress = {
                    (current.emptySeconds.toFloat() / current.requiredSeconds).coerceIn(0f, 1f)
                },
                color = DismissGreen,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text(
            text = stringResource(R.string.bc4_firing_bed_exit_support),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}
