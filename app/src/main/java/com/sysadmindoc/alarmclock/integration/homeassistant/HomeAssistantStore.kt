// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.integration.homeassistant

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** How hard an alarm tries to get you up. Sent to Home Assistant with every webhook. */
enum class WakePriority(val wireName: String) {
    NICE("nice"),
    SHOULD("should"),
    MUST("must");

    companion object {
        fun fromWireName(name: String?): WakePriority? =
            entries.firstOrNull { it.wireName == name?.trim()?.lowercase() }
    }
}

data class HomeAssistantSettings(
    val baseUrl: String = "",
    val token: String = "",
    val bedEntityId: String = "",
    val requiredEmptySeconds: Int = DEFAULT_EMPTY_SECONDS
) {
    val isConfigured: Boolean
        get() = HomeAssistantUrl.isAllowed(baseUrl) &&
            token.isNotBlank() &&
            HomeAssistantEntityId.isValid(bedEntityId)

    companion object {
        const val DEFAULT_EMPTY_SECONDS = 60
        const val MIN_EMPTY_SECONDS = 10
        const val MAX_EMPTY_SECONDS = 600
        const val MAX_TOKEN_CHARS = 512
    }
}

object HomeAssistantUrl {
    /**
     * HTTPS only, like the app's webhooks: the token must never travel in
     * clear text, and the app does not enable cleartext traffic.
     */
    fun isAllowed(raw: String): Boolean {
        val url = raw.trim().toHttpUrlOrNull() ?: return false
        return url.isHttps && url.host.isNotBlank()
    }

    /** Drops a trailing slash and anything after the host's base path that HA does not need. */
    fun normalize(raw: String): String = raw.trim().trimEnd('/')
}

object HomeAssistantEntityId {
    private val PATTERN = Regex("^[a-z_]+\\.[a-z0-9_]+$")
    fun isValid(raw: String): Boolean = PATTERN.matches(raw.trim())
}

private val Context.homeAssistantDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "home_assistant"
)

/**
 * Settings for the Home Assistant bed check and the per-alarm wake priority.
 *
 * Kept in its own DataStore instead of the alarm table so this fork never
 * needs a Room migration that could collide with upstream's numbering.
 * Neither is part of backups or shared alarms.
 */
object HomeAssistantStore {
    private val BASE_URL = stringPreferencesKey("base_url")
    private val TOKEN = stringPreferencesKey("token")
    private val BED_ENTITY = stringPreferencesKey("bed_entity_id")
    private val EMPTY_SECONDS = intPreferencesKey("required_empty_seconds")
    private fun priorityKey(alarmId: Long) = stringPreferencesKey("priority_$alarmId")

    fun settings(context: Context): Flow<HomeAssistantSettings> =
        context.applicationContext.homeAssistantDataStore.data.map { it.toSettings() }

    suspend fun current(context: Context): HomeAssistantSettings = settings(context).first()

    suspend fun update(context: Context, transform: (HomeAssistantSettings) -> HomeAssistantSettings) {
        context.applicationContext.homeAssistantDataStore.edit { prefs ->
            val next = transform(prefs.toSettings())
            prefs[BASE_URL] = HomeAssistantUrl.normalize(next.baseUrl)
            prefs[TOKEN] = next.token.trim().take(HomeAssistantSettings.MAX_TOKEN_CHARS)
            prefs[BED_ENTITY] = next.bedEntityId.trim()
            prefs[EMPTY_SECONDS] = next.requiredEmptySeconds.coerceIn(
                HomeAssistantSettings.MIN_EMPTY_SECONDS,
                HomeAssistantSettings.MAX_EMPTY_SECONDS
            )
        }
    }

    suspend fun priority(context: Context, alarmId: Long): WakePriority? {
        if (alarmId <= 0L) return null
        val prefs = context.applicationContext.homeAssistantDataStore.data.first()
        return WakePriority.fromWireName(prefs[priorityKey(alarmId)])
    }

    suspend fun setPriority(context: Context, alarmId: Long, priority: WakePriority?) {
        if (alarmId <= 0L) return
        context.applicationContext.homeAssistantDataStore.edit { prefs ->
            if (priority == null) prefs.remove(priorityKey(alarmId))
            else prefs[priorityKey(alarmId)] = priority.wireName
        }
    }

    private fun Preferences.toSettings() = HomeAssistantSettings(
        baseUrl = this[BASE_URL] ?: "",
        token = this[TOKEN] ?: "",
        bedEntityId = this[BED_ENTITY] ?: "",
        requiredEmptySeconds = this[EMPTY_SECONDS] ?: HomeAssistantSettings.DEFAULT_EMPTY_SECONDS
    )
}
