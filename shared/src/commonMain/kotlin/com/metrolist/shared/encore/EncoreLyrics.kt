/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.model.LyricsWithProvider
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

/** Lyrics the PC wrote by listening. One line in `lyrics-<device>.jsonl`; for the same song the newest counts. */
@Serializable
data class WrittenLyrics(
    val song: String,
    val title: String,
    val lrc: String,
    val at: Long,
)

/**
 * Lyrics of our own, kept out of the lyrics table: they only fill in while no lyrics source has the song, so real
 * lyrics replace them as soon as a source has some.
 */
object EncoreLyrics {
    /** Stands where a source's name does, and is shown as it is. */
    const val PROVIDER = "Written by your PC"

    val written = MutableStateFlow<Map<String, WrittenLyrics>>(emptyMap())

    /** Songs whose lyrics have just come in, so an open lyrics page can show them. */
    val arrived = MutableSharedFlow<String>(extraBufferCapacity = 64)

    fun find(songId: String): LyricsWithProvider? = written.value[songId]?.let { LyricsWithProvider(it.lrc, PROVIDER) }

    fun publish(all: List<WrittenLyrics>) {
        val next = all.sortedBy { it.at }.associateBy { it.song }
        val new = next.filter { (id, lyrics) -> written.value[id] != lyrics }.keys
        written.value = next
        new.forEach(arrived::tryEmit)
    }

    /** "Lyrics provided by" reads wrong in front of our own. */
    fun credit(
        provider: String,
        providedBy: String,
    ): String =
        when (provider) {
            PROVIDER -> "$PROVIDER, so some words may be wrong"
            EncoreWebLyrics.PROVIDER -> "Found online, as written by listeners"
            else -> providedBy
        }
}
