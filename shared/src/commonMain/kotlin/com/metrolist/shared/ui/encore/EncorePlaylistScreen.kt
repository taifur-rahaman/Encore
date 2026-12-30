/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.encore.EncorePlaylist
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.ui.components.libraryCover
import com.metrolist.shared.ui.icons.EncoreGlyphs
import com.metrolist.shared.ui.navigation.ContentMaxWidth
import com.metrolist.shared.ui.playback.LocalPlaybackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

/** One self-building playlist. It opens before it has songs, to say what fills it. */
@Composable
fun EncorePlaylistScreen(
    playlist: EncorePlaylist,
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    val plays by EncoreStore.plays.collectAsState()
    val found by produceState<List<PlayedSong>?>(null, playlist, plays) { value = withContext(Dispatchers.Default) { playlist.songs(plays, today()) } }
    val songs = found ?: return
    val controller = LocalPlaybackController.current
    val scheme = MaterialTheme.colorScheme
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(Modifier.fillMaxSize().background(scheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = ContentMaxWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 8.dp, bottom = bottomInset + 32.dp),
        ) {
            item(key = "header") {
                Column(Modifier.padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    BareButton(EncoreGlyphs.ArrowBack, "Back", onBack, scheme.onSurface, 44.dp, 22.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        libraryCover(playlist.type)?.let {
                            Image(painterResource(it), null, Modifier.size(120.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(playlist.title, style = homeTitleStyle(true), color = scheme.onSurface)
                            Text(playlist.line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                            Text(count(songs.size, "song"), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    Text(playlist.waiting, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    if (songs.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Play("Play") { controller.playQueue(songs.map { it.toSongItem() }, queueTitle = playlist.title) }
                            Chip("Shuffle", false) { controller.playQueue(songs.shuffled().map { it.toSongItem() }, queueTitle = playlist.title) }
                        }
                    }
                }
            }
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { controller.playQueue(songs.map { it.toSongItem() }, index, playlist.title) }
                        .heightIn(min = 64.dp)
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EncoreArt(song.art, Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artists.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    song.durationMs?.let { Text(songTime(it), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                }
            }
        }
    }
}
