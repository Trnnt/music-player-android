package com.example.data

import android.content.Context

/**
 * Persisted user settings (v1.9.0). Every toggle here is wired to real
 * behaviour — no decorative switches:
 *  - explicitFilter: OnlineMusicService drops explicit tracks from
 *    search/trending/artist results.
 *  - dataSaver: streaming quality forced to 96k + list artwork at 50px.
 *  - reduceMotion: Living Canvas stops animating (still artwork).
 *  - haptics: song-row / settings taps vibrate lightly.
 *  - wifiOnlyDownloads: downloads refuse to start on mobile data.
 */
object AppSettings {
    private const val PREFS = "muzik_app_settings"
    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun explicitFilter(c: Context) = prefs(c).getBoolean("explicit_filter", false)
    fun setExplicitFilter(c: Context, v: Boolean) = prefs(c).edit().putBoolean("explicit_filter", v).apply()

    fun dataSaver(c: Context) = prefs(c).getBoolean("data_saver", false)
    fun setDataSaver(c: Context, v: Boolean) = prefs(c).edit().putBoolean("data_saver", v).apply()

    fun reduceMotion(c: Context) = prefs(c).getBoolean("reduce_motion", false)
    fun setReduceMotion(c: Context, v: Boolean) = prefs(c).edit().putBoolean("reduce_motion", v).apply()

    fun haptics(c: Context) = prefs(c).getBoolean("haptics", true)
    fun setHaptics(c: Context, v: Boolean) = prefs(c).edit().putBoolean("haptics", v).apply()

    fun wifiOnlyDownloads(c: Context) = prefs(c).getBoolean("wifi_only_downloads", false)
    fun setWifiOnlyDownloads(c: Context, v: Boolean) =
        prefs(c).edit().putBoolean("wifi_only_downloads", v).apply()
}
