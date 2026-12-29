/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.encore.ArtistBio
import com.metrolist.shared.encore.EncoreDiscover
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.PlayedArtist
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.by
import com.metrolist.shared.encore.day
import com.metrolist.shared.encore.finished
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.monthly_audience_short
import com.metrolist.shared.model.ArtistItem
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.utils.monthlyAudienceText
import org.jetbrains.compose.resources.stringResource

/** The listener's own history with an artist, on that artist's page. Draws nothing before the first play. */
@Composable
internal fun ArtistAndYou(
    artistId: String,
    name: String,
    modifier: Modifier = Modifier,
) {
    val all by EncoreStore.plays.collectAsState()
    val own = remember(all, artistId, name) { all.by(artistId, name).sortedBy { it.start } }
    if (own.isEmpty()) return
    val controller = LocalPlaybackController.current
    val songs = remember(own) { EncoreStats.songs(own) }
    var story by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    if (story) ArtistDialog(name, artistId, linkToPage = false) { story = false }
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainerHigh).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("You and $name", style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
            Text("First heard ${dayName(own.first().day)}, with ${own.first().song.title}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Figure(own.size.toString(), if (own.size == 1) "play" else "plays", Modifier.weight(1f))
            Figure(duration(own.sumOf { it.playedMs }), "together", Modifier.weight(1.3f))
            Figure(percent(own.count { it.finished }.toFloat() / own.size), "finished", Modifier.weight(1f))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            songs.take(3).forEach { stat -> SongRow(stat.song, count(stat.plays, "play"), null) { open = stat.song } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Play("Play your favourites") { controller.playQueue(songs.map { it.song.toSongItem() }, queueTitle = name) }
            Chip("Full story", false) { story = true }
        }
    }
}

@Composable
private fun Figure(
    value: String,
    label: String,
    modifier: Modifier,
) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Who is singing: picture, audience and the first lines of their story. Opens the artist's page. */
@Composable
internal fun AboutArtist(
    artist: PlayedArtist,
    onLeave: () -> Unit,
) {
    val id = artist.id ?: return
    val openPage = EncoreStore.openArtist ?: return
    val found by produceState<ArtistItem?>(null, id) { value = EncoreDiscover.artist(id) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(EncoreColors.Raised)
            .clickable {
                onLeave()
                openPage(id)
            }.padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EncoreArt(found?.thumbnail, Modifier.size(56.dp).clip(CircleShape))
        Column(Modifier.weight(1f)) {
            Text(artist.name, style = MaterialTheme.typography.titleMedium, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val audience = found?.monthlyListeners?.let { monthlyAudienceText(it, stringResource(Res.string.monthly_audience_short)) }
            Text(audience ?: "See songs, albums and details", style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft)
            found?.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** What the artist has made: songs that play at a tap, then releases with their year, newest first. */
internal fun LazyListScope.artistWorks(
    id: String,
    name: String,
    sections: Map<String, List<YTItem>>,
) {
    val songs = ArtistBio.songs(sections).take(5)
    val releases = ArtistBio.releases(id, name, sections)
    if (songs.isNotEmpty()) {
        item(key = "works_songs", contentType = "works_title") { WorksTitle("Top songs") }
        items(songs, key = { "works_song_${it.id}" }, contentType = { "work" }) { song ->
            val controller = LocalPlaybackController.current
            Work(song.thumbnail, song.title, song.artists.joinToString { it.name }) {
                controller.playQueue(songs, songs.indexOf(song), name)
            }
        }
    }
    if (releases.isNotEmpty()) {
        item(key = "works_releases", contentType = "works_title") { WorksTitle("Albums and singles") }
        items(releases, key = { "works_release_${it.id}" }, contentType = { "work" }) { album ->
            Work(album.thumbnail, album.title, listOfNotNull(album.type, album.year).distinct().joinToString(", ")) {
                EncoreStore.openAlbum?.invoke(album.id)
            }
        }
    }
}

@Composable
private fun WorksTitle(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 16.dp).padding(top = 28.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun Work(
    cover: String?,
    title: String,
    line: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EncoreArt(cover, Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotBlank()) {
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
