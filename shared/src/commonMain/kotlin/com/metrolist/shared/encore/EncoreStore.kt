/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.isVideoSong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlin.math.abs

data class SyncStatus(
    /** Where logs are exchanged, in words; null until a folder is chosen. */
    val folder: String? = null,
    val lastSync: Long? = null,
    val error: String? = null,
)

/** Another device that trades logs with this one, and when it last did. */
@Serializable
data class SeenDevice(
    val id: String,
    val name: String,
    val platform: String,
    val at: Long,
)

/** A play YouTube reports that no device of ours recorded. It has a day and nothing more. */
data class YouTubePlay(
    val songId: String,
    val title: String,
    val artist: String,
    val day: Long,
    val art: String? = null,
)

/** What the screens read. Each platform fills it from its play log. */
object EncoreStore {
    val plays = MutableStateFlow<List<PlayRecord>>(emptyList())
    /** Songs waiting on pause on other devices. */
    val paused = MutableStateFlow<List<PlayRecord>>(emptyList())
    val youtube = MutableStateFlow<List<YouTubePlay>>(emptyList())
    val sync = MutableStateFlow(SyncStatus())
    val devices = MutableStateFlow<List<SeenDevice>>(emptyList())

    /** False until the first sync round has looked for a folder, so nothing asks for one too early. */
    val syncChecked = MutableStateFlow(false)
    var deviceId = ""
    var platform = ""

    /** Lets the user choose the Syncthing folder, where the platform needs that. */
    var pickFolder: (() -> Unit)? = null

    /** What the phone still needs so that Android leaves the music alone. Null when nothing is left to do. */
    class BackgroundStep(
        val title: String,
        val text: String,
        val button: String,
        val act: () -> Unit,
        val dismiss: () -> Unit,
    )

    val backgroundStep = MutableStateFlow<BackgroundStep?>(null)

    /** Opens an artist's or album's page, closing the player first where it covers the page. */
    var openArtist: ((String) -> Unit)? = null
    var openAlbum: ((String) -> Unit)? = null

    /**
     * YouTube plays left once every recorded play has claimed its own copy. YouTube's day can differ from ours by one
     * around midnight, so a neighbouring day matches too.
     */
    fun unmatched(
        remote: List<YouTubePlay>,
        recorded: List<PlayRecord>,
    ): List<YouTubePlay> {
        val left = recorded.groupBy { it.song.id }.mapValues { (_, own) -> own.map { it.day }.toMutableList() }
        return remote.sortedBy { it.day }.filter { play ->
            val days = left[play.songId] ?: return@filter true
            val match = days.filter { abs(it - play.day) <= 1 }.minByOrNull { abs(it - play.day) } ?: return@filter true
            days.remove(match)
            false
        }
    }
}

/** Repeats one part of a song. The platform's half-second position check asks [check] where to jump. */
object EncoreLoop {
    data class Part(
        val songId: String,
        val from: Long,
        val to: Long,
    )

    val part = MutableStateFlow<Part?>(null)

    fun check(
        songId: String?,
        positionMs: Long,
    ): Long? {
        val loop = part.value ?: return null
        if (songId != null && songId != loop.songId) {
            part.value = null
            return null
        }
        return loop.from.takeIf { songId != null && positionMs >= loop.to }
    }
}

fun PlayedSong.toSongItem() =
    SongItem(
        id = id,
        title = title,
        thumbnail = art,
        artists = artists.map { ArtistTiny(it.id, it.name) },
        album = album?.let { AlbumTiny(albumId, it) },
        duration = durationMs?.div(1000),
        year = year,
        genre = genre,
        isLocal = local,
    )

fun SongItem.toPlayedSong() =
    PlayedSong(
        id = id,
        title = title,
        artists = artists.map { PlayedArtist(it.name, it.id) },
        album = album?.name,
        albumId = album?.id,
        durationMs = duration?.takeIf { it > 0 }?.times(1000),
        year = year,
        genre = genre,
        art = thumbnail,
        video = isVideoSong,
        local = isLocal,
    )
