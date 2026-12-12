package com.metrolist.android.ui.screens.settings
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.metrolist.android.playback.alarm.*
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.Playlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable fun MusicAlarmSettingsScreen(onBack:()->Unit){
 val c=LocalContext.current;val db:MusicDatabase=koinInject();val playlists by db.dao().playlistsByNameAsc().collectAsState(initial=emptyList());val scope=rememberCoroutineScope()
 var alarms by remember{mutableStateOf(emptyList<MusicAlarmEntry>())};var editor by remember{mutableStateOf<MusicAlarmEntry?>(null)}
 suspend fun refresh(){alarms=withContext(Dispatchers.IO){MusicAlarmStore.load(c)}.sortedBy{it.hour*60+it.minute}}
 LaunchedEffect(Unit){refresh()}
 fun persist(change:(List<MusicAlarmEntry>)->List<MusicAlarmEntry>){scope.launch{val now=withContext(Dispatchers.IO){MusicAlarmStore.load(c)};withContext(Dispatchers.IO){MusicAlarmScheduler.scheduleAll(c,change(now))};refresh()}}
 val m=c.getSystemService(AlarmManager::class.java);val exactMissing=Build.VERSION.SDK_INT>=Build.VERSION_CODES.S&&m?.canScheduleExactAlarms()!=true
 Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick=onBack){Text("Back")};Text("Music Alarm",style=MaterialTheme.typography.titleLarge)}
  if(exactMissing)Card(onClick={runCatching{c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(Uri.parse("package:${c.packageName}"))) }},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Allow exact alarms");Text("Allow scheduled playback at the selected time.")}}
  Button(onClick={editor=MusicAlarmStore.createEmpty()},modifier=Modifier.fillMaxWidth()){Text("Add alarm")}
  LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){items(alarms,key={it.id}){a->Card(Modifier.fillMaxWidth()){Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("%02d:%02d".format(a.hour,a.minute),style=MaterialTheme.typography.titleLarge);Text(playlists.firstOrNull{it.id==a.playlistId}?.title?:"Select playlist");Text(if(a.randomSong)"Random song first" else "Playlist order",style=MaterialTheme.typography.bodySmall)};Switch(checked=a.enabled,onCheckedChange={v->persist{list->list.map{if(it.id==a.id)it.copy(enabled=v)else it}}});TextButton(onClick={editor=a}){Text("Edit")};TextButton(onClick={persist{list->list.filterNot{it.id==a.id}}}){Text("Delete")}}}}}
 }
 editor?.let{a->AlarmEditor(a,playlists,{editor=null},{updated->persist{list->list.filterNot{it.id==updated.id}+updated};editor=null})}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AlarmEditor(alarm:MusicAlarmEntry,playlists:List<Playlist>,onDismiss:()->Unit,onSave:(MusicAlarmEntry)->Unit){
 var hour by remember(alarm.id){mutableIntStateOf(alarm.hour)};var minute by remember(alarm.id){mutableIntStateOf(alarm.minute)};var enabled by remember(alarm.id){mutableStateOf(alarm.enabled)};var playlistId by remember(alarm.id){mutableStateOf(alarm.playlistId)};var random by remember(alarm.id){mutableStateOf(alarm.randomSong)}
 var timeOpen by remember{mutableStateOf(false)};var menuOpen by remember{mutableStateOf(false)};val time=rememberTimePickerState(initialHour=hour,initialMinute=minute,is24Hour=true)
 AlertDialog(onDismissRequest=onDismiss,title={Text(if(alarm.playlistId.isBlank())"New alarm" else "Edit alarm")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  OutlinedButton(onClick={timeOpen=!timeOpen},modifier=Modifier.fillMaxWidth()){Text("%02d:%02d".format(hour,minute))}
  if(timeOpen){TimePicker(state=time);TextButton(onClick={hour=time.hour;minute=time.minute;timeOpen=false}){Text("Set time")}}
  OutlinedButton(onClick={menuOpen=true},modifier=Modifier.fillMaxWidth()){Text(playlists.firstOrNull{it.id==playlistId}?.title?:"Choose playlist")}
  DropdownMenu(expanded=menuOpen,onDismissRequest={menuOpen=false}){playlists.forEach{p->DropdownMenuItem(text={Text(p.title)},onClick={playlistId=p.id;menuOpen=false})}}
  Row(verticalAlignment=Alignment.CenterVertically){Text("Enabled",Modifier.weight(1f));Switch(checked=enabled,onCheckedChange={enabled=it})}
  Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Random song");Text("Start with a random track from this playlist.",style=MaterialTheme.typography.bodySmall)};Switch(checked=random,onCheckedChange={random=it})}
 }},confirmButton={TextButton(enabled=playlists.any{it.id==playlistId},onClick={onSave(alarm.copy(enabled=enabled,hour=hour,minute=minute,playlistId=playlistId,randomSong=random,nextTriggerAt=-1L))}){Text("Save")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
