package com.metrolist.android.spotify
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Mirrors Metrofy main's Spotify defaults and emits live preference changes. */
object SpotifySurfacePreferences {
 private const val FILE="spotify_surface_preferences"
 private const val ENABLED="enable_spotify"
 private const val CANVAS="enable_spotify_canvas"
 private const val SEARCH="use_spotify_search"
 private const val HOME="use_spotify_home"
 private const val HOME_ONLY="spotify_home_only"
 private val enabledState=MutableStateFlow(false)
 private val canvasState=MutableStateFlow(true)
 private val searchState=MutableStateFlow(false)
 private val homeState=MutableStateFlow(false)
 private val homeOnlyState=MutableStateFlow(false)
 private var preferences:SharedPreferences?=null
 private val listener=SharedPreferences.OnSharedPreferenceChangeListener { p,k -> sync(p,k) }
 @Synchronized private fun observe(c:Context) {
  val p=c.applicationContext.getSharedPreferences(FILE,Context.MODE_PRIVATE)
  if(preferences===p)return
  preferences?.unregisterOnSharedPreferenceChangeListener(listener)
  preferences=p; sync(p,null); p.registerOnSharedPreferenceChangeListener(listener)
 }
 private fun sync(p:SharedPreferences,k:String?) {
  if(k==null||k==ENABLED)enabledState.value=p.getBoolean(ENABLED,false)
  if(k==null||k==CANVAS)canvasState.value=p.getBoolean(CANVAS,true)
  if(k==null||k==SEARCH)searchState.value=p.getBoolean(SEARCH,false)
  if(k==null||k==HOME)homeState.value=p.getBoolean(HOME,false)
  if(k==null||k==HOME_ONLY)homeOnlyState.value=p.getBoolean(HOME_ONLY,false)
 }
 fun enabled(c:Context):StateFlow<Boolean>{observe(c);return enabledState.asStateFlow()}
 fun canvasEnabled(c:Context):StateFlow<Boolean>{observe(c);return canvasState.asStateFlow()}
 fun searchEnabled(c:Context):StateFlow<Boolean>{observe(c);return searchState.asStateFlow()}
 fun homeEnabled(c:Context):StateFlow<Boolean>{observe(c);return homeState.asStateFlow()}
 fun homeOnlyEnabled(c:Context):StateFlow<Boolean>{observe(c);return homeOnlyState.asStateFlow()}
 private fun set(c:Context,k:String,v:Boolean){observe(c);val p=c.applicationContext.getSharedPreferences(FILE,Context.MODE_PRIVATE);p.edit().putBoolean(k,v).apply();sync(p,k)}
 fun setEnabled(c:Context,v:Boolean)=set(c,ENABLED,v)
 fun setCanvasEnabled(c:Context,v:Boolean)=set(c,CANVAS,v)
 fun setSearchEnabled(c:Context,v:Boolean)=set(c,SEARCH,v)
 fun setHomeEnabled(c:Context,v:Boolean)=set(c,HOME,v)
 fun setHomeOnlyEnabled(c:Context,v:Boolean)=set(c,HOME_ONLY,v)
}
