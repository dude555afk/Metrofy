package com.metrolist.android.spotify

import android.content.Context

object SpotifySurfacePreferences {
    private const val FILE = "spotify_surface_preferences"
    private const val HOME = "use_spotify_home"
    private const val SEARCH = "use_spotify_search"
    private const val LIBRARY = "use_spotify_library"

    fun isHomeEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(HOME, false)

    fun setHomeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(HOME, enabled).apply()
    }

    fun isSearchEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(SEARCH, false)

    fun setSearchEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(SEARCH, enabled).apply()
    }
    fun isLibraryEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(LIBRARY, false)

    fun setLibraryEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(LIBRARY, enabled).apply()
    }
}

