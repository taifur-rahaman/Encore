/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.encore.ReleaseKind
import com.metrolist.shared.encore.groupByArtist
import com.metrolist.shared.encore.releaseKindOf
import com.metrolist.shared.encore.releaseKinds
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.HistoryEntryUi
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem

enum class HistoryCategory(
    val label: String,
) {
    ARTISTS("By artist"),
    ALBUMS("Albums"),
    SINGLES("Singles & EPs"),
    OTHER("Other songs"),
    MOST_PLAYED("Most played"),
    PHONE("On phone"),
    PC("On PC"),
    YOUTUBE("From YouTube"),
    ;

    /** These list each song once, with its number of plays. */
    val countsPlays: Boolean get() = this in setOf(ARTISTS, ALBUMS, SINGLES, OTHER, MOST_PLAYED)
}

/** One line of a categorised list: a heading or an item. */
internal sealed interface CategoryRow<out T> {
    val key: String

    data class Artist(
        val name: String,
        val songs: Int,
        override val key: String,
    ) : CategoryRow<Nothing>

    data class Heading(
        val title: String,
        override val key: String,
    ) : CategoryRow<Nothing>

    data class Entry<T>(
        val item: T,
        val first: Boolean,
        val last: Boolean,
        override val key: String,
    ) : CategoryRow<T>
}

internal class SongPlays(
    val latest: HistoryEntryUi,
    val ids: Set<String>,
)

/** Plays of the same song right after each other, taken together. */
internal fun repeats(entries: List<HistoryEntryUi>): List<SongPlays> {
    val out = mutableListOf<MutableList<HistoryEntryUi>>()
    entries.forEach { entry -> if (out.lastOrNull()?.last()?.songId == entry.songId) out.last() += entry else out += mutableListOf(entry) }
    return out.map { run -> SongPlays(run.first(), run.mapTo(mutableSetOf(), HistoryEntryUi::id)) }
}

private fun HistoryEntryUi.mainArtist() = artists.substringBefore(", ").trim().ifEmpty { "Unknown artist" }

private fun <T> entries(
    items: List<T>,
    id: (T) -> String,
) = items.mapIndexed { index, item -> CategoryRow.Entry(item, index == 0, index == items.lastIndex, "entry_${id(item)}") }

internal fun historyRows(
    entries: List<HistoryEntryUi>,
    category: HistoryCategory,
): List<CategoryRow<SongPlays>> {
    val songs =
        entries.groupBy(HistoryEntryUi::songId).values.map { plays ->
            SongPlays(plays.maxBy(HistoryEntryUi::playedAt), plays.mapTo(mutableSetOf(), HistoryEntryUi::id))
        }
    val id = { it: SongPlays -> it.latest.id }
    val artist = { it: SongPlays -> it.latest.mainArtist() }
    val release = { it: SongPlays -> it.latest.album }
    val kind = releaseKinds(songs, artist, release, { it.latest.title })
    return when (category) {
        HistoryCategory.ARTISTS -> artistRows(songs, artist, release, kind, id)

        HistoryCategory.ALBUMS ->
            songs
                .filter { kind(it) == ReleaseKind.ALBUM }
                .groupBy { artist(it).lowercase() to release(it)?.trim()?.lowercase() }
                .values
                .sortedBy { release(it.first())?.lowercase() }
                .flatMap { album ->
                    val first = album.first()
                    listOf(CategoryRow.Heading("${release(first)} · ${artist(first)}", "album_${artist(first)}_${release(first)}".lowercase())) +
                        entries(album, id)
                }

        HistoryCategory.SINGLES -> entries(songs.filter { kind(it) == ReleaseKind.SINGLE }, id)
        HistoryCategory.OTHER -> entries(songs.filter { kind(it) == ReleaseKind.OTHER }, id)
        HistoryCategory.MOST_PLAYED -> entries(songs.sortedByDescending { it.ids.size }, id)
        else -> emptyList()
    }
}

internal fun <T> artistRows(
    items: List<T>,
    artist: (T) -> String,
    release: (T) -> String?,
    kind: (T) -> ReleaseKind,
    id: (T) -> String,
): List<CategoryRow<T>> =
    groupByArtist(items, artist, release, kind).flatMap { own ->
        val key = own.artist.lowercase()
        listOf(CategoryRow.Artist(own.artist, own.releases.sumOf { it.items.size }, "artist_$key")) +
            own.releases.flatMap { part ->
                val title = if (part.kind == ReleaseKind.ALBUM) "Album · ${part.title}" else part.title
                listOf(CategoryRow.Heading(title, "part_${key}_${part.kind}_${part.title}".lowercase())) + entries(part.items, id)
            }
    }

private fun YTItem.releaseName(): String? =
    when (this) {
        is AlbumItem -> title
        is SongItem -> album?.name
        else -> null
    }

internal fun YTItem.leadArtist() =
    when (this) {
        is AlbumItem -> artists
        is SongItem -> artists
        else -> emptyList()
    }.firstOrNull { it.name.isNotBlank() }

private fun YTItem.leadArtistName(): String = leadArtist()?.name ?: "Unknown artist"

/** An album says itself what it is; its songs follow it. */
private fun YTItem.knownKind(): ReleaseKind? =
    (this as? AlbumItem)?.let { releaseKindOf(it.type) ?: it.songCount?.let { count -> if (count == 1) ReleaseKind.SINGLE else ReleaseKind.ALBUM } }

internal fun libraryReleaseKinds(items: List<YTItem>): (YTItem) -> ReleaseKind =
    releaseKinds(items, YTItem::leadArtistName, YTItem::releaseName, YTItem::title, YTItem::knownKind)

internal fun libraryArtistRows(items: List<YTItem>): List<CategoryRow<YTItem>> =
    artistRows(items, YTItem::leadArtistName, YTItem::releaseName, libraryReleaseKinds(items)) { "${it::class.simpleName}_${it.id}" }

@Composable
internal fun ArtistHeading(
    row: CategoryRow.Artist,
    modifier: Modifier = Modifier,
    count: String = if (row.songs == 1) "1 song" else "${row.songs} songs",
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Open artist", onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            .padding(top = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            row.name,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(count, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft)
    }
}

@Composable
internal fun ReleaseHeading(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = EncoreColors.Soft,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
    )
}
