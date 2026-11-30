// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.util

import android.text.format.DateFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Date formats in the order and wording of the app's language. Upstream wrote fixed
 * English patterns such as "EEE, MMM d", which read "Mo., Dez. 1" in German.
 */
object LocalizedDates {
    fun formatter(skeleton: String, locale: Locale = Locale.getDefault()): DateTimeFormatter {
        // Plain JVM unit tests stub android.text.format and return null: fall back to
        // upstream's English patterns there.
        val pattern = runCatching { DateFormat.getBestDateTimePattern(locale, skeleton) }.getOrNull()
            ?: FALLBACK[skeleton]
            ?: skeleton
        return DateTimeFormatter.ofPattern(pattern, locale)
    }

    private val FALLBACK = mapOf(
        "EEEEMMMMd" to "EEEE, MMMM d",
        "EEEEMMMd" to "EEEE, MMM d",
        "EEEMMMd" to "EEE, MMM d",
        "MMMd" to "MMM d",
        "j" to "h a"
    )
}
