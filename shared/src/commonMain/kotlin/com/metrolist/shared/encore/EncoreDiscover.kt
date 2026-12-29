/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.ArtistItem
import com.metrolist.shared.viewmodels.LastFmArtistCache
import com.metrolist.shared.viewmodels.artistCatalogTitles
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Every play this artist is on, as the main name or a guest. Older plays may carry a name only. */
fun List<PlayRecord>.by(
    id: String?,
    name: String,
): List<PlayRecord> = filter { play -> play.song.artists.any { if (id != null && it.id != null) it.id == id else it.name.equals(name, ignoreCase = true) } }

/** A mix built from the listener's own plays. */
data class Mix(
    val title: String,
    val line: String,
    val songs: List<PlayedSong>,
    /** Songs whose YouTube radio supplies the unheard ones. */
    val seeds: List<PlayedSong> = emptyList(),
    val covers: List<PlayedSong> = songs,
)

object EncoreMixes {
    /** One unheard song after every [KNOWN] familiar ones. */
    private const val KNOWN = 2

    fun of(
        all: List<PlayRecord>,
        today: Long,
    ): List<Mix> {
        val month = EncoreStats.songs(all.filter { it.day > today - 30 }).filter { it.finished > 0 && it.skipped <= it.finished }
        val loved = EncoreStats.songs(all).filter { it.finished >= 2 && it.skipped * 2 <= it.finished }
        val result = mutableListOf<Mix>()
        val familiar = (month.map { it.song } + loved.map { it.song }).distinctBy { it.id }.take(30)
        if (familiar.size >= 3) result += Mix("Smart shuffle", "Songs you love, with new ones mixed in", familiar, familiar.take(3), familiar.reversed())
        val repeat = month.filter { it.plays >= 3 }.sortedByDescending { it.plays }.take(30).map { it.song }
        if (repeat.size >= 5) result += Mix("On repeat", "What you kept playing this month", repeat)
        EncorePlaylist.entries.forEach { playlist ->
            val songs = playlist.songs(all, today)
            if (songs.size >= EncorePlaylist.ENOUGH) result += Mix(playlist.title, playlist.line, songs)
        }
        all
            .filter { it.artist.isNotBlank() }
            .groupBy { it.artist }
            .map { (name, own) -> name to EncoreStats.songs(own).filter { it.finished > 0 && it.skipped <= it.finished }.map { it.song } }
            .filter { it.second.isNotEmpty() }
            .sortedByDescending { (name, _) -> all.filter { it.artist == name }.sumOf { it.playedMs } }
            .take(6)
            .forEach { (name, songs) -> result += Mix("$name mix", if (songs.size >= 3) "Your favourites, then more like them" else "Starts with ${songs.first().title}", songs.take(20), songs.take(1)) }
        return result
    }

    /** Puts one song from [fresh] after every two from [known]. Nothing already played counts as fresh. */
    fun blend(
        known: List<SongItem>,
        fresh: List<SongItem>,
        played: Set<String>,
    ): List<SongItem> {
        val ids = known.mapTo(mutableSetOf()) { it.id }
        val unheard = fresh.filter { it.id !in played && ids.add(it.id) }.iterator()
        return buildList {
            known.forEachIndexed { index, song ->
                add(song)
                if (index % KNOWN == KNOWN - 1 && unheard.hasNext()) add(unheard.next())
            }
            while (unheard.hasNext() && size < 60) add(unheard.next())
        }
    }
}

/** What Encore asks YouTube about the artists in the play log. Slow and rare on purpose: it runs on the listener's account. */
object EncoreDiscover {
    @Serializable
    private data class Saved(
        val day: Long = 0,
        val albums: List<AlbumItem> = emptyList(),
    )

    private const val ARTISTS = 8
    private val json = Json { ignoreUnknownKeys = true }
    private val known = mutableMapOf<String, ArtistItem>()

    val releases = MutableStateFlow<List<AlbumItem>>(emptyList())

    /** Name, picture, audience and biography, asked once per start. */
    suspend fun artist(id: String): ArtistItem? =
        known[id] ?: try {
            val sections = GlobalYouTube.repository.getArtist(id).sections
            (sections["header"]?.firstOrNull() as? ArtistItem)?.let { artist ->
                val cache = LastFmArtistCache.shared
                var asked = true
                try {
                    cache.refresh(id, artist.title, artistCatalogTitles(sections))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    asked = false
                }
                val bio = ArtistBio.best(artist.description, cache.get(id)?.summary) ?: ArtistBio.facts(id, artist.title, sections)
                artist.copy(description = bio).also { if (asked) known[id] = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    /** This year's latest release from each of the most played artists, looked up once a day. */
    suspend fun refreshReleases(
        plays: List<PlayRecord>,
        today: Long,
    ) {
        val saved = runCatching { json.decodeFromString<Saved>(Settings.shared.encoreReleasesJson) }.getOrDefault(Saved())
        releases.value = saved.albums
        if (saved.day == today) return
        val ids =
            plays
                .filter { it.day > today - 180 }
                .mapNotNull { play -> play.song.artists.firstOrNull()?.id?.let { it to play.playedMs } }
                .groupBy({ it.first }, { it.second })
                .entries
                .sortedByDescending { it.value.sum() }
                .take(ARTISTS)
                .map { it.key }
        if (ids.isEmpty()) return
        val now = EncoreStats.date(today)
        var answered = false
        val found = mutableListOf<AlbumItem>()
        for (id in ids) {
            try {
                val page = GlobalYouTube.repository.getArtist(id)
                answered = true
                page.sections["latest_release"]
                    ?.filterIsInstance<AlbumItem>()
                    ?.filterTo(found) { album ->
                        val year = album.year?.toIntOrNull()
                        // In January and February last year's releases are still new.
                        album.isNew || (year != null && year >= now.year - if (now.month <= 2) 1 else 0)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // One artist that fails must not hide the others.
            }
        }
        if (!answered) return
        releases.value = found.distinctBy { it.id }
        Settings.shared.encoreReleasesJson = json.encodeToString(Saved(today, releases.value))
    }

    suspend fun queue(
        mix: Mix,
        played: Set<String>,
    ): List<SongItem> {
        val own = mix.songs.map { it.toSongItem() }
        if (mix.seeds.isEmpty()) return own
        val fresh =
            mix.seeds.map { seed ->
                try {
                    GlobalYouTube.repository.startRadio(seed.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
        // Take turns, so one seed does not fill the whole mix.
        val turns = (0 until (fresh.maxOfOrNull { it.size } ?: 0)).flatMap { index -> fresh.mapNotNull { it.getOrNull(index) } }
        return EncoreMixes.blend(own.shuffled(), turns, played)
    }
}
