package com.metrolist.android.playback.alarm
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.metrolist.android.playback.MusicService
import java.util.Calendar
object MusicAlarmScheduler{
 fun scheduleFromPreferences(c:Context){val a=MusicAlarmStore.loadBlocking(c);if(a.none{it.enabled&&it.playlistId.isNotBlank()})return;scheduleAll(c,a)}
 fun scheduleAll(c:Context,alarms:List<MusicAlarmEntry>){
  val m=c.getSystemService(AlarmManager::class.java)?:return
  (MusicAlarmStore.loadBlocking(c).map{it.id}+alarms.map{it.id}).distinct().forEach{cancel(c,it)}
  val updated=alarms.map{a->if(!a.enabled||a.playlistId.isBlank())a.copy(nextTriggerAt=-1L)else{val at=next(a.hour,a.minute);val pi=pending(c,a);if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S&&!m.canScheduleExactAlarms())m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)else m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);a.copy(nextTriggerAt=at)}}
  MusicAlarmStore.saveBlocking(c,updated)
 }
 fun cancel(c:Context,id:String){val m=c.getSystemService(AlarmManager::class.java)?:return;m.cancel(pending(c,id));m.cancel(legacy(c,id))}
 private fun pending(c:Context,a:MusicAlarmEntry):PendingIntent{val i=Intent(c,MusicService::class.java).setAction(MusicService.ACTION_ALARM_TRIGGER).putExtra(MusicService.EXTRA_ALARM_ID,a.id).putExtra(MusicService.EXTRA_ALARM_PLAYLIST_ID,a.playlistId).putExtra(MusicService.EXTRA_ALARM_RANDOM_SONG,a.randomSong);return PendingIntent.getForegroundService(c,a.id.hashCode() and Int.MAX_VALUE,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)}
 private fun pending(c:Context,id:String):PendingIntent{val i=Intent(c,MusicService::class.java).setAction(MusicService.ACTION_ALARM_TRIGGER).putExtra(MusicService.EXTRA_ALARM_ID,id);return PendingIntent.getForegroundService(c,id.hashCode() and Int.MAX_VALUE,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)}
 private fun legacy(c:Context,id:String):PendingIntent{val i=Intent(c,MusicAlarmReceiver::class.java).setAction(MusicAlarmReceiver.ACTION_TRIGGER_ALARM).putExtra(MusicService.EXTRA_ALARM_ID,id);return PendingIntent.getBroadcast(c,id.hashCode() and Int.MAX_VALUE,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)}
 private fun next(h:Int,mn:Int):Long{val c=Calendar.getInstance().apply{set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0);set(Calendar.HOUR_OF_DAY,h);set(Calendar.MINUTE,mn)};if(c.timeInMillis<=System.currentTimeMillis())c.add(Calendar.DAY_OF_YEAR,1);return c.timeInMillis}
}
