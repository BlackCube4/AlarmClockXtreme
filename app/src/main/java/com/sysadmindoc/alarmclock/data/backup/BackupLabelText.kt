// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.data.backup

import android.content.Context
import com.sysadmindoc.alarmclock.R

/**
 * BlackCube4: the backup checks build their warning lines in English, and tests rely on
 * that. The settings screen shows them through here, in the app language.
 */
object BackupLabelText {
    private val fixed = mapOf(
        "Webhook signing secret" to R.string.bc4i_bk_webhook_secret,
        "Philips Hue API key" to R.string.bc4i_bk_hue_key,
        "Google Routes API key" to R.string.bc4i_bk_routes_key,
        "Webhook endpoint URL" to R.string.bc4i_bk_webhook_url,
        "Philips Hue bridge details and API key" to R.string.bc4i_bk_hue_details,
        "IKEA DIRIGERA hub address and lights" to R.string.bc4i_bk_dirigera_details,
        "Custom news feed URL" to R.string.bc4i_bk_custom_feed,
        "Saved weather location" to R.string.bc4i_bk_weather_location,
        "Internet radio stream URLs" to R.string.bc4i_bk_radio_urls,
        "Device-local ringtone or image URIs" to R.string.bc4i_bk_local_uris,
        "Wi-Fi, location, or guardian contact details" to R.string.bc4i_bk_private_details,
        "NFC or barcode challenge values" to R.string.bc4i_bk_challenge_values
    )

    private val prefixed = listOf(
        "Guardian contact on an alarm: " to R.string.bc4i_bk_guardian_contact,
        "Webhook endpoint " to R.string.bc4i_bk_webhook_endpoint,
        "Philips Hue bridge " to R.string.bc4i_bk_hue_bridge,
        "IKEA DIRIGERA hub " to R.string.bc4i_bk_dirigera_hub,
        "News feed " to R.string.bc4i_bk_news_feed
    )

    fun localize(context: Context, label: String): String {
        fixed[label]?.let { return context.getString(it) }
        prefixed.firstOrNull { (prefix, _) -> label.startsWith(prefix) }?.let { (prefix, res) ->
            return context.getString(res, label.removePrefix(prefix))
        }
        return label
    }
}
