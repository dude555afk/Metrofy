package com.metrolist.android.playback.alarm
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.metrolist.android.playback.MusicService
class MusicAlarmReceiver:BroadcastReceiver(){
 override fun onReceive(c:Context,i:Intent?){if(i?.action!=ACTION_TRIGGER_ALARM)return;ContextCompat.startForegroundService(c,Intent(c,MusicService::class.java).setAction(MusicService.ACTION_ALARM_TRIGGER).putExtra(MusicService.EXTRA_ALARM_ID,i.getStringExtra(MusicService.EXTRA_ALARM_ID).orEmpty()).putExtra(MusicService.EXTRA_ALARM_PLAYLIST_ID,i.getStringExtra(MusicService.EXTRA_ALARM_PLAYLIST_ID).orEmpty()).putExtra(MusicService.EXTRA_ALARM_RANDOM_SONG,i.getBooleanExtra(MusicService.EXTRA_ALARM_RANDOM_SONG,false)))}
 companion object{const val ACTION_TRIGGER_ALARM="com.metrolist.music.action.TRIGGER_ALARM"}
}
