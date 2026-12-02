package com.hideside.app

import android.content.Context
import android.content.SharedPreferences

/** The user's toggles. Everything is on by default. */
class BlockPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun read() = BlockSettings(
        enabled = get(KEY_ENABLED),
        homeFeed = get(KEY_HOME_FEED),
        reelsTab = get(KEY_REELS_TAB),
        explore = get(KEY_EXPLORE),
        reelsElsewhere = get(KEY_REELS_ELSEWHERE),
        muteWhileHidden = get(KEY_MUTE),
    )

    fun get(key: String): Boolean = prefs.getBoolean(key, true)

    fun set(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    companion object {
        private const val NAME = "hideside"
        const val KEY_ENABLED = "enabled"
        const val KEY_HOME_FEED = "home_feed"
        const val KEY_REELS_TAB = "reels_tab"
        const val KEY_EXPLORE = "explore"
        const val KEY_REELS_ELSEWHERE = "reels_elsewhere"
        const val KEY_MUTE = "mute_while_hidden"
    }
}
