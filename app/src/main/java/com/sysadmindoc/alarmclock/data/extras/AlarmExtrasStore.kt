// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.data.extras

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.alarmExtrasDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alarm_extras"
)

/**
 * Per-alarm options this fork adds, kept out of the alarm table so the fork
 * needs no Room migration. Not part of backups or shared alarms.
 */
object AlarmExtrasStore {
    private const val HEADPHONES_ONLY_PREFIX = "headphones_only_"
    private fun headphonesOnlyKey(alarmId: Long) = booleanPreferencesKey("$HEADPHONES_ONLY_PREFIX$alarmId")

    /** Ring only on headphones: no sound from the phone speaker, vibration when none are connected. */
    suspend fun headphonesOnly(context: Context, alarmId: Long): Boolean {
        if (alarmId <= 0L) return false
        return context.applicationContext.alarmExtrasDataStore.data.first()[headphonesOnlyKey(alarmId)] == true
    }

    /** Ids of all alarms with "headphones only", for the warning in the alarm list. */
    fun headphonesOnlyIds(context: Context): Flow<Set<Long>> =
        context.applicationContext.alarmExtrasDataStore.data.map { prefs ->
            prefs.asMap().keys
                .filter { prefs[it] == true }
                .mapNotNull { it.name.removePrefix(HEADPHONES_ONLY_PREFIX).takeIf { _ -> it.name.startsWith(HEADPHONES_ONLY_PREFIX) }?.toLongOrNull() }
                .toSet()
        }

    suspend fun setHeadphonesOnly(context: Context, alarmId: Long, enabled: Boolean) {
        if (alarmId <= 0L) return
        context.applicationContext.alarmExtrasDataStore.edit { prefs ->
            if (enabled) prefs[headphonesOnlyKey(alarmId)] = true
            else prefs.remove(headphonesOnlyKey(alarmId))
        }
    }
}
