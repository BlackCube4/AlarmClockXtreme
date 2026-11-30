// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.sysadmindoc.alarmclock.ui.alarmedit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sysadmindoc.alarmclock.R
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantSettings
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantStore
import com.sysadmindoc.alarmclock.integration.homeassistant.WakePriority
import com.sysadmindoc.alarmclock.ui.components.AppFilterChip
import com.sysadmindoc.alarmclock.ui.components.AppSectionTitle
import com.sysadmindoc.alarmclock.ui.components.AppSurfaceCard
import com.sysadmindoc.alarmclock.ui.theme.SnoozeYellow
import com.sysadmindoc.alarmclock.ui.theme.TextSecondary

internal fun LazyListScope.wakePrioritySection(
    editorPage: AlarmEditorPage,
    state: AlarmEditUiState,
    onSelect: (WakePriority?, Boolean) -> Unit
) {
    if (editorPage != AlarmEditorPage.OVERVIEW) return
    item(key = "bc4-wake-priority") {
        WakePriorityCard(state = state, onSelect = onSelect)
    }
}

@Composable
private fun WakePriorityCard(
    state: AlarmEditUiState,
    onSelect: (WakePriority?, Boolean) -> Unit
) {
    val context = LocalContext.current
    val haSettings by remember { HomeAssistantStore.settings(context) }
        .collectAsState(initial = HomeAssistantSettings())
    // No stored priority is a plain alarm, which is what "would be nice" is.
    val selected = WakePriority.fromWireName(state.wakePriority) ?: WakePriority.NICE

    AppSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        AppSectionTitle(
            title = stringResource(R.string.bc4_priority_title),
            description = stringResource(R.string.bc4_priority_description)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            WakePriority.entries.forEach { priority ->
                AppFilterChip(
                    label = stringResource(priority.labelRes()),
                    selected = selected == priority,
                    onClick = { onSelect(priority, haSettings.isConfigured) }
                )
            }
        }
        Text(
            text = stringResource(selected.summaryRes()),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(top = 8.dp)
        )
        if (selected == WakePriority.MUST && !haSettings.isConfigured) {
            Text(
                text = stringResource(R.string.bc4_priority_must_no_ha),
                style = MaterialTheme.typography.bodySmall,
                color = SnoozeYellow,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

private fun WakePriority.labelRes(): Int = when (this) {
    WakePriority.NICE -> R.string.bc4_priority_nice
    WakePriority.SHOULD -> R.string.bc4_priority_should
    WakePriority.MUST -> R.string.bc4_priority_must
}

private fun WakePriority.summaryRes(): Int = when (this) {
    WakePriority.NICE -> R.string.bc4_priority_nice_summary
    WakePriority.SHOULD -> R.string.bc4_priority_should_summary
    WakePriority.MUST -> R.string.bc4_priority_must_summary
}
