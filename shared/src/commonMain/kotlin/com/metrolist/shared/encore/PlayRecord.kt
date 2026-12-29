/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import kotlinx.serialization.Serializable

/** Why a play started or ended. Only what the player saw is stored; anything else stays [UNKNOWN]. */
@Serializable
enum class PlayReason { UNKNOWN, FINISHED, NEXT, PREVIOUS, PICKED, AUTO, REPEAT, STOPPED, CLOSED, INTERRUPTED }

/** Tells the play log on the device that makes the sound why its song is about to change, also when another one asked. */
object RemoteSelection {
    var listener: ((PlayReason) -> Unit)? = null
}

@Serializable
data class PlayedArtist(
    val name: String,
    val id: String? = null,
)

@Serializable
data class PlayedSong(
    val id: String,
    val title: String,
    val artists: List<PlayedArtist> = emptyList(),
    val album: String? = null,
    val albumId: String? = null,
    val durationMs: Long? = null,
    val year: Int? = null,
    val genre: String? = null,
    val art: String? = null,
    val video: Boolean = false,
    val local: Boolean = false,
)

/** A stretch of the song that was heard, in song time. */
@Serializable
data class Heard(
    val from: Long,
    val to: Long,
)

@Serializable
data class Seek(
    val from: Long,
    val to: Long,
)

/** One play on one device. A line of the play log; [id] is unique across devices, so importing twice is harmless. */
@Serializable
data class PlayRecord(
    val v: Int = 1,
    val id: String,
    val device: String,
    val deviceName: String,
    val platform: String,
    /** UTC epoch milliseconds, and the device's offset at that moment. */
    val start: Long,
    val end: Long,
    val offsetMin: Int,
    val song: PlayedSong,
    /** Real time spent playing, without pauses and buffering. */
    val playedMs: Long,
    val heard: List<Heard> = emptyList(),
    val seeks: List<Seek> = emptyList(),
    val pauses: Int = 0,
    val pausedMs: Long = 0,
    val startReason: PlayReason = PlayReason.UNKNOWN,
    val endReason: PlayReason = PlayReason.UNKNOWN,
    val endPos: Long? = null,
    val queueTitle: String? = null,
    val playlistId: String? = null,
    val volume: Float? = null,
    val speed: Float? = null,
    val shuffle: Boolean? = null,
    val repeat: String? = null,
)

/** What the player looked like at one moment. */
data class PlayerSample(
    val songId: String?,
    val positionMs: Long,
    val durationMs: Long,
    val speed: Float = 1f,
    val volume: Float? = null,
    val shuffle: Boolean? = null,
    val repeat: String? = null,
)
