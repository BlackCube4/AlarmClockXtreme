// SPDX-License-Identifier: MIT
// Copyright (c) 2026 BlackCube4
package com.sysadmindoc.alarmclock.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import com.sysadmindoc.alarmclock.MainActivity
import com.sysadmindoc.alarmclock.R
import com.sysadmindoc.alarmclock.data.preferences.AppSettings
import com.sysadmindoc.alarmclock.data.preferences.PreferencesManager
import com.sysadmindoc.alarmclock.data.remote.WeatherCodes
import com.sysadmindoc.alarmclock.data.remote.WeatherResponse
import com.sysadmindoc.alarmclock.data.repository.AlarmRepository
import com.sysadmindoc.alarmclock.data.repository.WeatherRepository
import com.sysadmindoc.alarmclock.util.LocationHelper
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Big clock like a phone's stock widget: time and date tick on their own (TextClock),
 * weather, next alarm and bedtime below. Tapping anywhere opens the app.
 */
class ClockWeatherWidgetReceiver : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ClockWidgets.ACTION_TICK) {
            ClockWidgets.requestUpdate(context, goAsync())
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ClockWidgets.requestUpdate(context, goAsync())
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        ClockWidgets.requestUpdate(context, goAsync())
    }

    override fun onDisabled(context: Context) = ClockWidgets.requestUpdate(context, goAsync())
}

/** One row, 4x1: time on the left, weather and date, next alarm and bedtime on the right. */
class ClockCompactWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ClockWidgets.requestUpdate(context, goAsync())
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        ClockWidgets.requestUpdate(context, goAsync())
    }

    override fun onDisabled(context: Context) = ClockWidgets.requestUpdate(context, goAsync())
}

/**
 * Only the time, sized to the widget. TextClock ticks by itself, so the views are set once;
 * the system redraws them on resize and the tap opens the app.
 */
class ClockOnlyWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.bc4_widget_clock_only)
        views.setOnClickPendingIntent(R.id.bc4_clock_only_root, ClockWidgets.openAppIntent(context))
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}

/** What both clock widgets show besides time and date. */
internal data class ClockWidgetData(
    val temperature: String?,
    val weatherDescription: String,
    @DrawableRes val weatherIcon: Int,
    /** Time left until bedtime, after bedtime until the alarm; the icon says which. */
    val countdown: String?,
    @DrawableRes val countdownIcon: Int,
    /** The same as a sentence, for TalkBack. */
    val countdownDescription: String?
)

internal object ClockWidgets {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun weatherRepository(): WeatherRepository
        fun alarmRepository(): AlarmRepository
        fun preferencesManager(): PreferencesManager
    }

    const val ACTION_TICK = "com.sysadmindoc.alarmclock.widget.CLOCK_TICK"
    private const val TAG = "ClockWidgets"
    private const val FETCH_TIMEOUT_MILLIS = 8_000L
    private const val FETCH_RETRY_MILLIS = 15 * 60_000L
    private const val COMPACT_TIME_MIN_WIDTH_DP = 230

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastFetchAttempt = 0L

    private val receivers = listOf(
        ClockWeatherWidgetReceiver::class.java to ::bigViews,
        ClockCompactWidgetReceiver::class.java to ::compactViews
    )

    /**
     * Redraws every placed clock widget, then books the next redraw for the next full
     * minute so the countdowns stay current. The tick is a non-waking alarm: with the
     * screen off it waits until the phone wakes anyway.
     */
    fun requestUpdate(
        context: Context,
        pending: android.content.BroadcastReceiver.PendingResult? = null
    ) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                val manager = AppWidgetManager.getInstance(appContext)
                val placed = receivers.map { (cls, build) ->
                    manager.getAppWidgetIds(ComponentName(appContext, cls)) to build
                }.filter { it.first.isNotEmpty() }
                if (placed.isEmpty()) {
                    cancelTick(appContext)
                    return@launch
                }
                val data = load(appContext)
                placed.forEach { (ids, build) ->
                    ids.forEach { id ->
                        // Portrait width in dp; 0 when the launcher does not say.
                        val widthDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                        manager.updateAppWidget(id, build(appContext, data, widthDp))
                    }
                }
                scheduleTick(appContext)
            } catch (e: Exception) {
                Log.w(TAG, "Widget update failed", e)
            } finally {
                pending?.finish()
            }
        }
    }

    private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ClockWeatherWidgetReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun scheduleTick(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val nextMinute = now - now % 60_000L + 60_000L + 500L
        runCatching {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
            ) {
                alarmManager.setExact(AlarmManager.RTC, nextMinute, tickIntent(context))
            } else {
                alarmManager.setWindow(AlarmManager.RTC, nextMinute, 30_000L, tickIntent(context))
            }
        }
    }

    private fun cancelTick(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(context))
    }

    private suspend fun load(context: Context): ClockWidgetData {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        val settings = entry.preferencesManager().getCurrentSettings()
        val weather = runCatching { weather(context, entry, settings) }
            .onFailure { Log.w(TAG, "Weather failed", it) }
            .getOrNull()
        val code = weather?.current?.weatherCode
        val alarmTrigger = runCatching { entry.alarmRepository().getNextAlarm() }.getOrNull()
            ?.nextTriggerTime
            ?.takeIf { it > System.currentTimeMillis() }
        val bedtimeLeft = millisUntilBedtime(settings, alarmTrigger)
        // Only the duration is shown, the moon or alarm icon says what it counts down to.
        val (left, countdownIcon, sentence) = when {
            bedtimeLeft != null && bedtimeLeft > 0 ->
                Triple(duration(context, bedtimeLeft), R.drawable.bc4_ic_widget_bed, R.string.bc4_widget_bed_in)
            alarmTrigger != null ->
                Triple(duration(context, alarmTrigger - System.currentTimeMillis()), R.drawable.bc4_ic_widget_alarm, R.string.bc4_widget_alarm_in)
            else -> Triple(null, 0, 0)
        }
        return ClockWidgetData(
            temperature = weather?.current?.temperature?.let { "${it.roundToInt()}°" },
            weatherDescription = code?.let { context.getString(WeatherCodes.describeRes(it)) }.orEmpty(),
            weatherIcon = iconFor(code),
            countdown = left,
            countdownIcon = countdownIcon,
            countdownDescription = left?.let { context.getString(sentence, it) }
        )
    }

    fun bigViews(context: Context, data: ClockWidgetData, widthDp: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.bc4_widget_clock_weather)
        setDateFormat(context, views, R.id.bc4_clock_date, "EEEEdMMMM")
        if (data.temperature != null) {
            views.setTextViewText(
                R.id.bc4_clock_weather,
                context.getString(R.string.bc4_widget_weather, data.temperature, data.weatherDescription).trim()
            )
            views.setTextViewCompoundDrawablesRelative(R.id.bc4_clock_weather, data.weatherIcon, 0, 0, 0)
        } else {
            views.setTextViewText(R.id.bc4_clock_weather, context.getString(R.string.bc4_widget_weather_no_location))
            views.setTextViewCompoundDrawablesRelative(R.id.bc4_clock_weather, 0, 0, 0, 0)
        }
        setLine(views, R.id.bc4_clock_countdown, data.countdown, data.countdownIcon, data.countdownDescription)
        views.setOnClickPendingIntent(R.id.bc4_clock_root, openApp(context))
        return views
    }

    fun compactViews(context: Context, data: ClockWidgetData, widthDp: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.bc4_widget_clock_compact)
        // Narrower than about three cells: drop the big time, the status bar shows it anyway.
        val showTime = widthDp == 0 || widthDp >= COMPACT_TIME_MIN_WIDTH_DP
        views.setViewVisibility(R.id.bc4_compact_time, if (showTime) View.VISIBLE else View.GONE)
        views.setInt(R.id.bc4_compact_info, "setGravity", if (showTime) android.view.Gravity.END else android.view.Gravity.CENTER)
        setDateFormat(context, views, R.id.bc4_compact_date, "MMMdEEE")
        if (data.temperature != null) {
            views.setViewVisibility(R.id.bc4_compact_weather_row, View.VISIBLE)
            views.setTextViewText(R.id.bc4_compact_temperature, data.temperature)
            views.setImageViewResource(R.id.bc4_compact_weather_icon, data.weatherIcon)
            views.setContentDescription(R.id.bc4_compact_weather_row, data.weatherDescription)
        } else {
            views.setViewVisibility(R.id.bc4_compact_weather_row, View.GONE)
        }
        setLine(views, R.id.bc4_compact_countdown, data.countdown, data.countdownIcon, data.countdownDescription)
        views.setOnClickPendingIntent(R.id.bc4_compact_root, openApp(context))
        return views
    }

    private fun setDateFormat(context: Context, views: RemoteViews, id: Int, skeleton: String) {
        val pattern = DateFormat.getBestDateTimePattern(locale(context), skeleton)
        views.setCharSequence(id, "setFormat12Hour", pattern)
        views.setCharSequence(id, "setFormat24Hour", pattern)
    }

    private fun setLine(views: RemoteViews, id: Int, text: String?, @DrawableRes icon: Int, description: String?) {
        if (text == null) {
            views.setViewVisibility(id, View.GONE)
            return
        }
        views.setViewVisibility(id, View.VISIBLE)
        views.setTextViewText(id, text)
        views.setTextViewCompoundDrawablesRelative(id, icon, 0, 0, 0)
        views.setContentDescription(id, description)
    }

    fun openAppIntent(context: Context): PendingIntent = openApp(context)

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun locale(context: Context): Locale =
        context.resources.configuration.locales[0] ?: Locale.getDefault()

    @DrawableRes
    private fun iconFor(code: Int?): Int = when (code?.let(WeatherCodes::icon)) {
        "clear" -> R.drawable.bc4_ic_weather_clear
        "partly_cloudy" -> R.drawable.bc4_ic_weather_partly_cloudy
        "fog" -> R.drawable.bc4_ic_weather_fog
        "drizzle", "rain", "showers" -> R.drawable.bc4_ic_weather_rain
        "snow" -> R.drawable.bc4_ic_weather_snow
        "thunderstorm" -> R.drawable.bc4_ic_weather_thunder
        else -> R.drawable.bc4_ic_weather_cloudy
    }

    /**
     * Same location and unit the app's weather page uses. Falls back to the phone's last
     * known location when the app never saved one. Cached weather first; a network fetch
     * at most every 15 minutes, since the widget redraws every minute.
     */
    private suspend fun weather(context: Context, entry: WidgetEntryPoint, settings: AppSettings): WeatherResponse? {
        var lat = settings.lastKnownLatitude
        var lon = settings.lastKnownLongitude
        if (lat == 0.0 && lon == 0.0) {
            val here = LocationHelper.getLastKnownLocation(context)
            if (here == null) {
                Log.i(TAG, "No saved location and no last known location")
                return null
            }
            lat = here.latitude
            lon = here.longitude
        }
        val repository = entry.weatherRepository()
        repository.getCachedWeather(lat, lon)?.let { return it }
        val now = System.currentTimeMillis()
        if (now - lastFetchAttempt < FETCH_RETRY_MILLIS) return null
        lastFetchAttempt = now
        val celsius = settings.temperatureUnit.equals("celsius", ignoreCase = true)
        return withTimeoutOrNull(FETCH_TIMEOUT_MILLIS) {
            repository.getWeather(
                lat,
                lon,
                tempUnit = if (celsius) "celsius" else "fahrenheit",
                windUnit = if (celsius) "kmh" else "mph"
            ).onFailure { Log.w(TAG, "Weather fetch failed", it) }.getOrNull()?.response
        }
    }

    /**
     * The bedtime set under Bedtime if the reminder is on, else the next alarm minus the
     * sleep goal. Null when there is none before the next alarm within a day; negative
     * once it has passed.
     */
    private fun millisUntilBedtime(settings: AppSettings, alarmTrigger: Long?): Long? {
        val now = ZonedDateTime.now()
        val bedtime = if (settings.bedtimeEnabled) {
            var at = now.with(LocalTime.of(settings.bedtimeHour, settings.bedtimeMinute)).withSecond(0).withNano(0)
            // Within the last 8 hours counts as "bedtime has passed", else the next one.
            if (at.isBefore(now.minusHours(8))) at = at.plusDays(1)
            at
        } else {
            alarmTrigger ?: return null
            Instant.ofEpochMilli(alarmTrigger).atZone(ZoneId.systemDefault())
                .minusHours(settings.sleepGoalHours.toLong())
                .minusMinutes(settings.sleepGoalMinutes.toLong())
        }
        val bedMillis = bedtime.toInstant().toEpochMilli()
        if (alarmTrigger != null && bedMillis >= alarmTrigger) return null
        val left = bedMillis - now.toInstant().toEpochMilli()
        return left.takeIf { it <= 24 * 60 * 60_000L }
    }

    private fun duration(context: Context, millis: Long): String {
        val totalMinutes = ((millis + 59_999L) / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours > 0) {
            context.getString(R.string.bc4_widget_duration_hours_minutes, hours, minutes)
        } else {
            context.getString(R.string.bc4_widget_duration_minutes, minutes)
        }
    }
}
