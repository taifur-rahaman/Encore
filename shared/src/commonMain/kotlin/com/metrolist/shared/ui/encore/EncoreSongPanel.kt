/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.metrolist.shared.encore.EncoreLoop
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.PlayReason
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.day
import com.metrolist.shared.encore.finished
import com.metrolist.shared.encore.hour
import com.metrolist.shared.encore.onPhone
import com.metrolist.shared.encore.skipped
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.ui.playback.LocalPlaybackController

/** Opens the story of the song that is playing. Sits in a corner of the record's square. */
@Composable
fun EncoreSongButton(
    song: PlayedSong?,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    if (song == null) return
    var open by remember(song.id) { mutableStateOf(false) }
    val loop by EncoreLoop.part.collectAsState()
    if (open) {
        EncoreSongDialog(song) { open = false }
    }
    Row(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (loop?.songId == song.id) color else color.copy(alpha = 0.1f))
            .clickable(role = Role.Button) { open = true }
            .semantics { contentDescription = "This song and you" }
            .padding(size * 0.31f),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val ink = if (loop?.songId == song.id) { if (color.luminance() > 0.5f) Color.Black else Color.White } else color
        listOf(0.5f, 1f, 0.7f).forEach { Box(Modifier.weight(1f).fillMaxHeight(it).background(ink, RoundedCornerShape(2.dp))) }
    }
}

/** Everything known about one song: its history, its replay shape and the part to loop. */
@Composable
fun EncoreSongDialog(
    song: PlayedSong,
    onDismiss: () -> Unit,
) {
    val controller = LocalPlaybackController.current
    val state by controller.state.collectAsState()
    val all by EncoreStore.plays.collectAsState()
    val loop by EncoreLoop.part.collectAsState()
    val own = remember(all, song.id) { all.filter { it.song.id == song.id }.sortedBy { it.start } }
    val heat = rememberReplayHeat(song.id)
    val hot = remember(all, song.id) { EncoreStats.hotMoment(song, all) }
    val length = own.lastOrNull()?.song?.durationMs ?: song.durationMs ?: 0L
    val playing = state.currentSong?.id == song.id

    fun loopAround(share: Float) {
        val middle = (share * length).toLong()
        val from = (middle - 10_000).coerceAtLeast(0)
        EncoreLoop.part.value = EncoreLoop.Part(song.id, from, (middle + 20_000).coerceAtMost(length - 1_000).coerceAtLeast(from + 5_000))
        if (playing) controller.seekTo(from)
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(EncoreColors.Card)
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                EncoreArt(song.art, Modifier.size(96.dp).clip(RoundedCornerShape(18.dp)))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.headlineSmall, color = EncoreColors.Ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(song.artists.joinToString { it.name }, style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (own.isEmpty()) {
                Text("This is your first time with this song. Its story starts when this play ends.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
            } else {
                heat?.let {
                    HeatStrip(it, EncoreColors.Tungsten, onPick = { share -> if (playing) controller.seekTo((share * length).toLong()) })
                    Text(
                        hot?.let { "Your part starts at ${songTime(it.atMs)}, heard ${it.times} times." }
                            ?: "Taller means you heard that part more. Select a spot to jump there.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EncoreColors.Ink,
                    )
                }
                val best = own.groupingBy { it.day }.eachCount().maxBy { it.value }
                val gap = own.zipWithNext { a, b -> b.day - a.day }.maxOrNull() ?: 0
                val hour = own.groupingBy { it.hour }.eachCount().maxBy { it.value }.key
                val rank = remember(all, song.id) { EncoreStats.songs(all).indexOfFirst { it.song.id == song.id } + 1 }
                Fact("Plays", own.size.toString())
                Fact("Time together", duration(own.sumOf { it.playedMs }))
                Fact("Finished", percent(own.count { it.finished }.toFloat() / own.size))
                Fact("Skipped", count(own.count { it.skipped }, "time"))
                Fact("Repeated straight away", count(own.count { it.startReason == PlayReason.REPEAT }, "time"))
                Fact("First recorded", "${dayName(own.first().day)}, ${clockTime(own.first())}")
                own.first().queueTitle?.let { Fact("Found in", it) }
                Fact("Best day", "${count(best.value, "play")}, ${dayName(best.key)}")
                if (gap > 1) Fact("Longest gap", "$gap days")
                Fact("Usual hour", hourName(hour))
                Fact("Phone and PC", "${own.count { it.onPhone }} and ${own.count { !it.onPhone }} plays")
                Fact("Rank by time", "Number $rank")
            }
            song.artists.firstOrNull()?.let { AboutArtist(it, onDismiss) }
            if (length > 30_000) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (loop?.songId == song.id) {
                        Play("Stop looping") { EncoreLoop.part.value = null }
                    } else if (playing) {
                        Play(if (hot != null) "Loop my part" else "Loop from here") {
                            loopAround(hot?.let { it.atMs.toFloat() / length } ?: (controller.currentPositionMs().toFloat() / length))
                        }
                    } else {
                        Play("Play it") { controller.playQueue(listOf(song.toSongItem())) }
                    }
                    Chip("Close", false, onDismiss)
                }
            } else {
                Chip("Close", false, onDismiss)
            }
        }
    }
}
