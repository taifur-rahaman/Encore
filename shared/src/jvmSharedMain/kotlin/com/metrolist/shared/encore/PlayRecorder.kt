/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import kotlin.math.abs

data class PlayDevice(
    val id: String,
    val name: String,
    val platform: String,
)

/**
 * Turns player signals into [PlayRecord]s. Every play is kept, however short, because a two-second skip is a
 * fact too. During a crossfade the outgoing song stays open as the tail while the next one is current.
 */
class PlayRecorder(
    private val device: PlayDevice,
    private val sink: Sink,
    private val monoMs: () -> Long,
    private val wallMs: () -> Long,
    private val offsetMin: (Long) -> Int,
    private val newId: () -> String,
) {
    interface Sink {
        /** Replaces the crash-safe copy of the plays still running. */
        fun checkpoint(open: List<PlayRecord>)

        /** Stores a play that is over. */
        fun finished(record: PlayRecord)

        /** The song waiting on pause, so another device can offer to continue it; null once it moves on. */
        fun paused(record: PlayRecord?) = Unit
    }

    private inner class Session(
        var song: PlayedSong,
        val reason: PlayReason,
        val queueTitle: String?,
        val playlistId: String?,
    ) {
        val id = newId()
        // A song restored at launch may wait for hours, so its play starts when it is first heard.
        var start = wallMs()
        var playing = false
        var buffering = false
        var stateSince = monoMs()
        var playedMs = 0L
        var pausedMs = 0L
        var pauses = 0
        val heard = mutableListOf<Heard>()
        val seeks = mutableListOf<Seek>()
        var segmentFrom: Long? = null
        var lastPos: Long? = null
        var lastPosAt = 0L
        var last: PlayerSample? = null
        var everPlayed = false

        fun settle() {
            val now = monoMs()
            val spent = (now - stateSince).coerceAtLeast(0L)
            if (playing) playedMs += spent else if (everPlayed && !buffering) pausedMs += spent
            stateSince = now
        }

        fun setPlaying(
            value: Boolean,
            waiting: Boolean,
        ) {
            if (playing == value && buffering == waiting) return
            settle()
            if (!value && !waiting && everPlayed && (playing || buffering)) pauses++
            playing = value
            buffering = waiting
            if (value && !everPlayed) {
                everPlayed = true
                start = wallMs()
            }
        }

        fun sample(sample: PlayerSample) {
            val now = monoMs()
            val pos = sample.positionMs.coerceAtLeast(0L)
            val previous = lastPos
            if (previous == null) {
                segmentFrom = pos
            } else {
                val elapsed = now - lastPosAt
                val expected = if (playing) (elapsed * sample.speed).toLong() else 0L
                val moved = pos - previous
                // The player's clock may stall or catch up a little; a jump beyond that is a seek.
                val jumped = moved < -SEEK_TOLERANCE_MS || moved > expected + SEEK_TOLERANCE_MS
                if (jumped) {
                    closeSegment(previous)
                    if (seeks.size < MAX_DETAILS) seeks += Seek(previous, pos)
                    segmentFrom = pos
                }
            }
            lastPos = pos
            lastPosAt = now
            last = sample
        }

        private fun closeSegment(at: Long) {
            val from = segmentFrom ?: return
            if (at - from >= MIN_HEARD_MS && heard.size < MAX_DETAILS) heard += Heard(from, at)
            segmentFrom = null
        }

        fun record(
            endReason: PlayReason,
            closing: Boolean,
        ): PlayRecord {
            settle()
            val pos = lastPos
            val from = segmentFrom
            val segments = if (pos != null && from != null && pos - from >= MIN_HEARD_MS) heard + Heard(from, pos) else heard.toList()
            val duration = last?.durationMs?.takeIf { it > 0 } ?: song.durationMs
            val atEnd = pos != null && duration != null && abs(duration - pos) <= END_TOLERANCE_MS
            return PlayRecord(
                id = id,
                device = device.id,
                deviceName = device.name,
                platform = device.platform,
                start = start,
                end = wallMs(),
                offsetMin = offsetMin(start),
                song = song.copy(durationMs = duration),
                playedMs = playedMs,
                heard = segments,
                seeks = seeks.toList(),
                pauses = pauses,
                pausedMs = pausedMs,
                startReason = reason,
                endReason =
                    when {
                        !closing -> PlayReason.INTERRUPTED
                        endReason == PlayReason.AUTO || endReason == PlayReason.REPEAT || endReason == PlayReason.UNKNOWN ->
                            if (atEnd) PlayReason.FINISHED else PlayReason.UNKNOWN
                        else -> endReason
                    },
                endPos = pos,
                queueTitle = queueTitle,
                playlistId = playlistId,
                volume = last?.volume,
                speed = last?.speed,
                shuffle = last?.shuffle,
                repeat = last?.repeat,
            )
        }
    }

    private var current: Session? = null
    private var tail: Session? = null
    private var hint: PlayReason? = null
    private var hintAt = 0L
    private var paused = false
    private var checkpointAt = 0L

    /** The user pressed something; the next change of song carries this reason. */
    @Synchronized
    fun hint(reason: PlayReason) {
        hint = reason
        hintAt = monoMs()
    }

    private fun takeHint(): PlayReason? = hint?.takeIf { monoMs() - hintAt <= HINT_VALID_MS }.also { hint = null }

    /** Starts [next], or nothing when null. [fadingOut] keeps the outgoing song open until [tailEnded]. */
    @Synchronized
    fun switchTo(
        next: PlayedSong?,
        playing: Boolean,
        queueTitle: String? = null,
        playlistId: String? = null,
        fadingOut: Boolean = false,
    ) {
        val given = takeHint()
        val outgoing = current
        val repeated = outgoing != null && outgoing.song.id == next?.id
        // A song swapped for another version before it was heard hands its reason on.
        val why = given ?: outgoing?.takeIf { !it.everPlayed }?.reason ?: if (repeated) PlayReason.REPEAT else if (outgoing != null) PlayReason.AUTO else PlayReason.UNKNOWN
        if (outgoing != null) {
            if (fadingOut && next != null) {
                tailEnded()
                tail = outgoing
            } else {
                finish(outgoing, if (next == null && given == null) PlayReason.STOPPED else why)
            }
        }
        // Clearing the player before a new pick must not use up the pick.
        if (next == null) hint = given
        current = null
        if (next != null && !paused) {
            current = Session(next, why, queueTitle, playlistId).also { it.setPlaying(playing, false) }
        }
        checkpoint()
    }

    @Synchronized
    fun tailEnded() {
        val session = tail ?: return
        tail = null
        // The player reports positions for the current song only, so the fade's own seconds are added here.
        val last = session.last
        val pos = session.lastPos
        if (session.playing && last != null && pos != null) {
            val faded = pos + ((monoMs() - session.lastPosAt) * last.speed).toLong()
            session.sample(last.copy(positionMs = if (last.durationMs > 0) faded.coerceAtMost(maxOf(pos, last.durationMs)) else faded))
        }
        finish(session, PlayReason.AUTO)
        checkpoint()
    }

    @Synchronized
    fun setPlaying(
        playing: Boolean,
        buffering: Boolean = false,
    ) {
        val session = current ?: return
        if (session.playing == playing && session.buffering == buffering) return
        session.setPlaying(playing, buffering)
        if (playing) {
            sink.paused(null)
        } else if (!buffering && session.everPlayed) {
            checkpoint()
            sink.paused(session.record(PlayReason.INTERRUPTED, closing = false))
        }
    }

    /** Later, better details for the song that is playing. */
    @Synchronized
    fun describe(song: PlayedSong) {
        current?.takeIf { it.song.id == song.id }?.song = song
    }

    @Synchronized
    fun sample(sample: PlayerSample) {
        val session = current ?: return
        if (sample.songId != session.song.id) return
        session.sample(sample)
        if (monoMs() - checkpointAt >= CHECKPOINT_MS) checkpoint()
    }

    /** While history is paused nothing is kept, including the play that was running. */
    @Synchronized
    fun setHistoryPaused(value: Boolean) {
        if (paused == value) return
        paused = value
        if (value) {
            current = null
            tail = null
            checkpoint()
            sink.paused(null)
        }
    }

    /** Another device took over, or playback reporting is off: this device's play ends here. */
    @Synchronized
    fun stop(reason: PlayReason = PlayReason.STOPPED) {
        tailEnded()
        current?.let { finish(it, reason) }
        current = null
        checkpoint()
    }

    private fun finish(
        session: Session,
        reason: PlayReason,
    ) {
        sink.paused(null)
        // A song that was only loaded, never played, is not a play.
        if (session.everPlayed) sink.finished(session.record(reason, closing = true))
    }

    private fun checkpoint() {
        checkpointAt = monoMs()
        sink.checkpoint(listOfNotNull(tail, current).filter { it.everPlayed }.map { it.record(PlayReason.INTERRUPTED, closing = false) })
    }

    companion object {
        private const val SEEK_TOLERANCE_MS = 1_500L
        private const val END_TOLERANCE_MS = 3_000L
        private const val MIN_HEARD_MS = 250L
        private const val HINT_VALID_MS = 15_000L
        private const val CHECKPOINT_MS = 15_000L
        private const val MAX_DETAILS = 200
    }
}
