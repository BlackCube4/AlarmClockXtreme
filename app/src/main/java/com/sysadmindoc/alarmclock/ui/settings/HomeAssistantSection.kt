// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.sysadmindoc.alarmclock.R
import com.sysadmindoc.alarmclock.integration.homeassistant.EntityReading
import com.sysadmindoc.alarmclock.integration.homeassistant.UnreachableKind
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantClient
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantSettings
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantStore
import com.sysadmindoc.alarmclock.integration.homeassistant.HomeAssistantUrl
import com.sysadmindoc.alarmclock.ui.components.AppTextButton
import com.sysadmindoc.alarmclock.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
internal fun HomeAssistantSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by remember { HomeAssistantStore.settings(context) }
        .collectAsState(initial = HomeAssistantSettings())
    var testResult by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }

    fun save(transform: (HomeAssistantSettings) -> HomeAssistantSettings) {
        testResult = ""
        scope.launch { HomeAssistantStore.update(context, transform) }
    }

    SettingsGroup(
        title = stringResource(R.string.bc4_ha_title),
        description = stringResource(R.string.bc4_ha_description)
    ) {
        BufferedSettingsTextField(
            value = settings.baseUrl,
            onCommit = { value -> save { it.copy(baseUrl = value) } },
            label = { Text(stringResource(R.string.bc4_ha_url)) },
            placeholder = { Text(stringResource(R.string.bc4_ha_url_placeholder)) },
            isError = settings.baseUrl.isNotBlank() && !HomeAssistantUrl.isAllowed(settings.baseUrl),
            supportingText = { Text(stringResource(R.string.bc4_ha_url_https_only)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        BufferedSettingsTextField(
            value = settings.token,
            onCommit = { value -> save { it.copy(token = value) } },
            label = { Text(stringResource(R.string.bc4_ha_token)) },
            supportingText = { Text(stringResource(R.string.bc4_ha_token_hint)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        BufferedSettingsTextField(
            value = settings.bedEntityId,
            onCommit = { value -> save { it.copy(bedEntityId = value) } },
            label = { Text(stringResource(R.string.bc4_ha_entity)) },
            placeholder = { Text(stringResource(R.string.bc4_ha_entity_placeholder)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        BufferedSettingsTextField(
            value = settings.requiredEmptySeconds.toString(),
            onCommit = { value ->
                value.trim().toIntOrNull()?.let { seconds -> save { it.copy(requiredEmptySeconds = seconds) } }
            },
            transformInput = { input -> input.filter(Char::isDigit).take(3) },
            label = { Text(stringResource(R.string.bc4_ha_empty_seconds)) },
            supportingText = {
                Text(
                    stringResource(
                        R.string.bc4_ha_empty_seconds_hint,
                        HomeAssistantSettings.MIN_EMPTY_SECONDS,
                        HomeAssistantSettings.MAX_EMPTY_SECONDS
                    )
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        AppTextButton(
            enabled = !testing,
            onClick = {
                if (!settings.isConfigured) {
                    testResult = context.getString(R.string.bc4_ha_test_incomplete)
                    return@AppTextButton
                }
                testing = true
                testResult = context.getString(R.string.bc4_ha_testing)
                scope.launch {
                    val reading = HomeAssistantClient().readState(HomeAssistantStore.current(context))
                    testResult = when (reading) {
                        is EntityReading.State -> when (reading.state.lowercase()) {
                            "on" -> context.getString(R.string.bc4_ha_test_occupied)
                            "off" -> context.getString(R.string.bc4_ha_test_empty)
                            else -> context.getString(R.string.bc4_ha_test_state, reading.state)
                        }
                        EntityReading.Unauthorized -> context.getString(R.string.bc4_ha_test_unauthorized)
                        EntityReading.NotFound -> context.getString(R.string.bc4_ha_test_not_found)
                        is EntityReading.Unreachable -> {
                            val what = context.getString(
                                when (reading.kind) {
                                    UnreachableKind.NETWORK -> R.string.bc4_ha_unreachable_network
                                    UnreachableKind.HTTPS_REQUIRED -> R.string.bc4_ha_unreachable_https
                                    UnreachableKind.BAD_RESPONSE -> R.string.bc4_ha_unreachable_response
                                    UnreachableKind.INVALID_URL -> R.string.bc4_ha_unreachable_url
                                }
                            )
                            if (reading.detail.isBlank()) what
                            else context.getString(R.string.bc4_ha_test_unreachable, what, reading.detail)
                        }
                    }
                    testing = false
                }
            }
        ) {
            Text(stringResource(if (testing) R.string.bc4_ha_testing else R.string.bc4_ha_test))
        }
        if (testResult.isNotBlank()) {
            Text(
                text = testResult,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
