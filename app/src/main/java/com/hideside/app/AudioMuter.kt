package com.hideside.app

import android.content.Context
import android.media.AudioManager
import android.util.Log

/**
 * Mutes media sound while a cover is up, so videos playing under it can't be heard.
 *
 * Instagram has no API for this, so we mute the phone's media stream and unmute it when the
 * cover goes away. We only ever unmute what we muted ourselves: if media was already muted, we
 * leave it alone. The "we muted it" flag is saved, so if the service is killed while muted, the
 * next start puts the sound back.
 */
class AudioMuter(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val state = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)

    private var mutedByUs: Boolean
        get() = state.getBoolean(KEY_MUTED_BY_US, false)
        set(value) = state.edit().putBoolean(KEY_MUTED_BY_US, value).apply()

    fun setMuted(mute: Boolean) {
        try {
            if (mute && !mutedByUs) {
                if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) return // user already muted
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                mutedByUs = true
            } else if (!mute && mutedByUs) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                mutedByUs = false
            }
        } catch (e: Exception) {
            Log.w("HideSide", "mute change failed", e)
        }
    }

    private companion object {
        const val STATE_PREFS = "hideside_state" // separate file: doesn't wake the settings listener
        const val KEY_MUTED_BY_US = "muted_by_us"
    }
}
