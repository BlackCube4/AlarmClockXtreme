// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.ui.alarmedit

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sysadmindoc.alarmclock.R
import com.sysadmindoc.alarmclock.integration.homeassistant.WakePriority
import com.sysadmindoc.alarmclock.ui.components.AppSectionTitle
import com.sysadmindoc.alarmclock.ui.components.AppSurfaceCard
import com.sysadmindoc.alarmclock.ui.components.appSwitchColors
import com.sysadmindoc.alarmclock.ui.theme.SnoozeYellow
import com.sysadmindoc.alarmclock.ui.theme.TextSecondary

/** "Headphones only" for quiet places like a train: no sound from the speaker, vibration as fallback. */
internal fun LazyListScope.headphonesOnlySection(
    editorPage: AlarmEditorPage,
    state: AlarmEditUiState,
    onToggle: (Boolean) -> Unit
) {
    if (editorPage != AlarmEditorPage.SOUND) return
    item(key = "bc4-headphones-only") {
        AppSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            AppSectionTitle(
                title = stringResource(R.string.bc4_headphones_title),
                description = stringResource(R.string.bc4_headphones_description)
            )
            SettingsRow(
                label = stringResource(R.string.bc4_headphones_toggle),
                trailing = {
                    Switch(
                        checked = state.headphonesOnly,
                        onCheckedChange = onToggle,
                        colors = appSwitchColors()
                    )
                }
            )
            if (state.headphonesOnly) {
                Text(
                    text = stringResource(R.string.bc4_headphones_behaviour),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (WakePriority.fromWireName(state.wakePriority) == WakePriority.MUST) {
                    Text(
                        text = stringResource(R.string.bc4_headphones_must_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = SnoozeYellow,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
