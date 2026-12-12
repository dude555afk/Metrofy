package com.metrolist.android.playback.alarm
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
class MusicAlarmRescheduleReceiver:BroadcastReceiver(){
 override fun onReceive(c:Context,i:Intent?){when(i?.action){Intent.ACTION_LOCKED_BOOT_COMPLETED,Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,Intent.ACTION_MY_PACKAGE_REPLACED->{val p=goAsync();CoroutineScope(Dispatchers.IO).launch{try{MusicAlarmScheduler.scheduleFromPreferences(c)}finally{p.finish()}}}}}
}
