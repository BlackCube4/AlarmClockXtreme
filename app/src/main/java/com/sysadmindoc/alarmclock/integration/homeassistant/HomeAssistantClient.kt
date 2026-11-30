// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.integration.homeassistant

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** One answer from Home Assistant about an entity. */
enum class UnreachableKind { NETWORK, HTTPS_REQUIRED, BAD_RESPONSE, INVALID_URL }

sealed interface EntityReading {
    data class State(val state: String) : EntityReading
    data object Unauthorized : EntityReading
    data object NotFound : EntityReading
    /**
     * [kind] says what went wrong for the UI to word it; [detail] is the raw
     * technical part (exception message, HTTP code), never shown as a sentence.
     */
    data class Unreachable(
        val detail: String,
        val kind: UnreachableKind = UnreachableKind.NETWORK
    ) : EntityReading
}

/** Reads a single entity state over the Home Assistant REST API (GET /api/states/<entity>). */
class HomeAssistantClient(private val client: OkHttpClient = defaultClient) {

    suspend fun readState(settings: HomeAssistantSettings): EntityReading = withContext(Dispatchers.IO) {
        if (!HomeAssistantUrl.isAllowed(settings.baseUrl)) {
            return@withContext EntityReading.Unreachable("", UnreachableKind.HTTPS_REQUIRED)
        }
        val entity = settings.bedEntityId.trim()
        if (!HomeAssistantEntityId.isValid(entity)) return@withContext EntityReading.NotFound

        val request = Request.Builder()
            .url("${HomeAssistantUrl.normalize(settings.baseUrl)}/api/states/$entity")
            .header("Authorization", "Bearer ${settings.token.trim()}")
            .header("Accept", "application/json")
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 401 || response.code == 403 -> EntityReading.Unauthorized
                    response.code == 404 -> EntityReading.NotFound
                    !response.isSuccessful -> EntityReading.Unreachable("HTTP ${response.code}", UnreachableKind.BAD_RESPONSE)
                    else -> parseState(response.body.string())
                        ?.let { EntityReading.State(it) }
                        ?: EntityReading.Unreachable("", UnreachableKind.BAD_RESPONSE)
                }
            }
        } catch (e: IOException) {
            EntityReading.Unreachable(e.message ?: e.javaClass.simpleName)
        } catch (e: IllegalArgumentException) {
            EntityReading.Unreachable(e.message.orEmpty(), UnreachableKind.INVALID_URL)
        }
    }

    companion object {
        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .callTimeout(8, TimeUnit.SECONDS)
                .followRedirects(false)
                .build()
        }

        private val adapter by lazy {
            Moshi.Builder().build().adapter<Map<String, Any?>>(
                Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            )
        }

        internal fun parseState(json: String): String? = try {
            adapter.fromJson(json)?.get("state") as? String
        } catch (_: Exception) {
            null
        }
    }
}

/** Maps an HA state of a bed occupancy binary sensor to what the bed check needs. */
fun EntityReading.toBedObservation(): BedObservation = when (this) {
    is EntityReading.State -> when (state.lowercase()) {
        "on" -> BedObservation.OCCUPIED
        "off" -> BedObservation.EMPTY
        else -> BedObservation.UNKNOWN
    }
    EntityReading.Unauthorized, EntityReading.NotFound -> BedObservation.MISCONFIGURED
    is EntityReading.Unreachable -> BedObservation.UNREACHABLE
}
