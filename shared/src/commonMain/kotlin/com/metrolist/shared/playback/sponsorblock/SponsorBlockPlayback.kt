package com.metrolist.shared.playback.sponsorblock

import com.metrolist.shared.model.SongItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

suspend fun observeSponsorBlockSkipping(
    currentSong: StateFlow<SongItem?>,
    currentPosition: StateFlow<Long>,
    duration: StateFlow<Long>,
    isPlaying: StateFlow<Boolean>,
    enabled: Flow<Boolean>,
    canSeek: () -> Boolean,
    seekTo: (Long) -> Unit,
    onSkipped: () -> Unit,
    client: SponsorBlockClient = SponsorBlockClient.shared,
) {
    combine(currentSong, enabled) { song, active -> song to active }
        .distinctUntilChanged()
        .collectLatest { (song, active) ->
            val segments = client.segments(song, active)
            if (segments.isEmpty()) return@collectLatest
            var pendingTarget: Long? = null
            combine(currentPosition, isPlaying) { position, playing -> position to playing }.collect { (position, playing) ->
                if (currentSong.value != song || !canSkipPodcastSegments(currentSong.value, active)) return@collect
                val target = segments.skipTarget(position, duration.value)
                if (target == null) pendingTarget = null
                if (playing && canSeek() && target != null && target != pendingTarget) {
                    pendingTarget = target
                    seekTo(target)
                    onSkipped()
                }
            }
        }
}

suspend fun observeSponsorBlockVideoSkipping(
    currentSong: StateFlow<SongItem?>,
    currentPosition: StateFlow<Long>,
    duration: StateFlow<Long>,
    isPlaying: StateFlow<Boolean>,
    enabled: Flow<Boolean>,
    categories: Flow<String>,
    canSeek: () -> Boolean,
    seekTo: (Long) -> Unit,
    onSkipped: (String) -> Unit,
    client: SponsorBlockClient = SponsorBlockClient.shared,
) {
    combine(currentSong, enabled, categories) { song, active, selected -> Triple(song, active, selected) }
        .distinctUntilChanged()
        .collectLatest { (song, active, selectedCategories) ->
            val selected = selectedCategories.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val segments = client.videoSegments(song, active, selected)
            if (segments.isEmpty()) return@collectLatest
            var pendingTarget: Long? = null
            combine(currentPosition, isPlaying) { position, playing -> position to playing }.collect { (position, playing) ->
                if (currentSong.value != song || !canSkipVideoSegments(currentSong.value, active)) return@collect
                val segment = segments.segmentAt(position, duration.value)
                val target = segment?.endMs
                if (target == null) pendingTarget = null
                if (playing && canSeek() && segment != null && target != null && target != pendingTarget) {
                    pendingTarget = target
                    seekTo(target)
                    onSkipped(segment.category)
                }
            }
        }
}
