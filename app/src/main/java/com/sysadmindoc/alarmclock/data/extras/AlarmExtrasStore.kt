// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.data.extras

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.alarmExtrasDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alarm_extras"
)

/**
 * Per-alarm options this fork adds, kept out of the alarm table so the fork
 * needs no Room migration. Not part of backups or shared alarms.
 */
object AlarmExtrasStore {
    private fun headphonesOnlyKey(alarmId: Long) = booleanPreferencesKey("headphones_only_$alarmId")

    /** Ring only on headphones: no sound from the phone speaker, vibration when none are connected. */
    suspend fun headphonesOnly(context: Context, alarmId: Long): Boolean {
        if (alarmId <= 0L) return false
        return context.applicationContext.alarmExtrasDataStore.data.first()[headphonesOnlyKey(alarmId)] == true
    }

    suspend fun setHeadphonesOnly(context: Context, alarmId: Long, enabled: Boolean) {
        if (alarmId <= 0L) return
        context.applicationContext.alarmExtrasDataStore.edit { prefs ->
            if (enabled) prefs[headphonesOnlyKey(alarmId)] = true
            else prefs.remove(headphonesOnlyKey(alarmId))
        }
    }
}
