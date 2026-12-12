package com.metrolist.android.playback.alarm
import android.content.Context
import android.os.Build
import com.metrolist.shared.settings.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class MusicAlarmEntry(val id:String,val enabled:Boolean,val hour:Int,val minute:Int,val playlistId:String,val randomSong:Boolean,val nextTriggerAt:Long=-1L)
object MusicAlarmStore{
 private const val PREFS="alarm_store";private const val ENTRIES="alarm_entries"
 fun load(context:Context):List<MusicAlarmEntry>{
  val raw=deviceContext(context).getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(ENTRIES,null).orEmpty()
  if(raw.isNotBlank())parse(raw)?.let{return it}
  val p=Settings.shared;val parsed=p.alarmEntries.takeIf{it.isNotBlank()}?.let(::parse)
  val result=parsed?:if(p.alarmPlaylistId.isNotBlank())listOf(MusicAlarmEntry("legacy-main-alarm",p.alarmEnabled,p.alarmHour.coerceIn(0,23),p.alarmMinute.coerceIn(0,59),p.alarmPlaylistId,p.alarmRandomSong,p.alarmNextTriggerAt))else emptyList()
  if(result.isNotEmpty())saveProtected(context,result);return result
 }
 fun loadBlocking(context:Context)=load(context)
 fun save(context:Context,entries:List<MusicAlarmEntry>){
  val p=Settings.shared;p.alarmEntries=serialize(entries);val first=entries.firstOrNull()
  p.alarmEnabled=first?.enabled?:false;p.alarmHour=first?.hour?:7;p.alarmMinute=first?.minute?:0
  p.alarmPlaylistId=first?.playlistId.orEmpty();p.alarmRandomSong=first?.randomSong?:false
  p.alarmNextTriggerAt=entries.filter{it.enabled}.mapNotNull{it.nextTriggerAt.takeIf{t->t>0L}}.minOrNull()?:-1L
  saveProtected(context,entries)
 }
 fun saveBlocking(context:Context,entries:List<MusicAlarmEntry>)=save(context,entries)
 fun createEmpty()=MusicAlarmEntry(UUID.randomUUID().toString(),true,7,0,"",false)
 private fun serialize(entries:List<MusicAlarmEntry>)=JSONArray().apply{entries.forEach{a->put(JSONObject().put("id",a.id).put("enabled",a.enabled).put("hour",a.hour).put("minute",a.minute).put("playlistId",a.playlistId).put("randomSong",a.randomSong).put("nextTriggerAt",a.nextTriggerAt))}}.toString()
 private fun parse(raw:String):List<MusicAlarmEntry>?{val a=runCatching{JSONArray(raw)}.getOrNull()?:return null;return buildList{for(i in 0 until a.length()){val v=a.optJSONObject(i)?:continue;add(MusicAlarmEntry(v.optString("id").ifBlank{UUID.randomUUID().toString()},v.optBoolean("enabled",true),v.optInt("hour",7).coerceIn(0,23),v.optInt("minute",0).coerceIn(0,59),v.optString("playlistId"),v.optBoolean("randomSong",false),v.optLong("nextTriggerAt",-1L)))}}}
 private fun saveProtected(c:Context,e:List<MusicAlarmEntry>){deviceContext(c).getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(ENTRIES,serialize(e)).apply()}
 private fun deviceContext(c:Context)=if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.N)c.createDeviceProtectedStorageContext()else c
}
