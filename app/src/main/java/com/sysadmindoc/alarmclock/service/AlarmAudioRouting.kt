// Modified by BlackCube4, 2026
package com.sysadmindoc.alarmclock.service

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.AudioAttributes as Media3AudioAttributes

/**
 * Alarm playback must be classified as system alarm audio, not media audio.
 * Android 17's hearing-aid routing is user/system managed for alarms, so ACX
 * deliberately sets AudioAttributes.USAGE_ALARM and, by default, does not force
 * a preferred output device from app code. The one exception is the explicit
 * "use phone speakers" opt-in, which forces the built-in speaker so a connected
 * wired/BT headset can't silently swallow the alarm — see [shouldForceBuiltInSpeaker].
 */
object AlarmAudioRouting {
    // BlackCube4: headphonesOnly plays as media. Android sends alarm audio to the speaker as
    // well when headphones are connected; media goes to the headphones only.
    fun alarmMusicAttributes(headphonesOnly: Boolean = false): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (headphonesOnly) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    fun alarmSonificationAttributes(headphonesOnly: Boolean = false): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (headphonesOnly) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun media3AlarmMusicAttributes(headphonesOnly: Boolean = false): Media3AudioAttributes = Media3AudioAttributes.Builder()
        .setUsage(if (headphonesOnly) C.USAGE_MEDIA else C.USAGE_ALARM)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    fun media3AlarmSonificationAttributes(headphonesOnly: Boolean = false): Media3AudioAttributes = Media3AudioAttributes.Builder()
        .setUsage(if (headphonesOnly) C.USAGE_MEDIA else C.USAGE_ALARM)
        .setContentType(C.AUDIO_CONTENT_TYPE_SONIFICATION)
        .build()

    /** BlackCube4: outputs that only the wearer hears. */
    fun isPrivateListeningType(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID -> true
        else -> false
    }

    fun headphoneOutput(audioManager: AudioManager): AudioDeviceInfo? =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { isPrivateListeningType(it.type) }

    fun isSystemManagedHearingAidLikeType(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLE_HEADSET -> true
        else -> false
    }

    /**
     * When the user has opted into "use phone speakers", force alarm audio to
     * the built-in speaker so a connected wired/BT headset can't swallow the
     * alarm and leave a heavy sleeper in silence. Deliberately does NOT override
     * system-managed hearing-aid / BLE routing (accessibility), matching the
     * default no-force philosophy above for those device classes.
     */
    fun shouldForceBuiltInSpeaker(usePhoneSpeakers: Boolean, outputDeviceTypes: List<Int>): Boolean =
        usePhoneSpeakers && outputDeviceTypes.none { isSystemManagedHearingAidLikeType(it) }

    fun builtInSpeaker(audioManager: AudioManager): AudioDeviceInfo? =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

    /**
     * How many playback streams other than our own alarm are running.
     *
     * Used to tell whether handing an alarm to Spotify actually produced sound:
     * sample once before the launch, once after the timeout, and a rise means
     * something started.
     *
     * Deliberately counts every usage except [AudioAttributes.USAGE_ALARM]
     * rather than looking for [AudioAttributes.USAGE_MEDIA]. Android hands out
     * an anonymised copy of another app's playback configuration to callers
     * without MODIFY_AUDIO_ROUTING, and the usage does not reliably survive
     * that, so a USAGE_MEDIA test can miss Spotify entirely and drop the
     * fallback tone on top of music that is already playing.
     */
    fun otherAppPlaybackStreams(audioManager: AudioManager): Int = runCatching {
        audioManager.activePlaybackConfigurations.count {
            it.audioAttributes.usage != AudioAttributes.USAGE_ALARM
        }
    }.getOrDefault(if (audioManager.isMusicActive) 1 else 0)
}
