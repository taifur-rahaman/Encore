package com.metrolist.shared.encore

import kotlin.test.Test
import kotlin.test.assertEquals

class EncoreMovedTest {
    private fun play(
        id: String,
        device: String,
        start: Long,
        from: Long,
        to: Long,
        end: PlayReason = PlayReason.STOPPED,
        song: String = "song",
    ) = PlayRecord(
        id = id, device = device, deviceName = device, platform = "windows", start = start, end = start + to - from, offsetMin = 0,
        song = PlayedSong(song, song, durationMs = 200_000), playedMs = to - from, heard = listOf(Heard(from, to)),
        startReason = PlayReason.PICKED, endReason = end, endPos = to,
    )

    @Test
    fun aSongMovedThereAndBackIsOnePlay() {
        val joined =
            joinMoved(
                listOf(
                    play("a", "phone", 0, 0, 60_000),
                    play("b", "pc", 62_000, 61_000, 120_000),
                    play("c", "phone", 123_000, 121_000, 200_000, PlayReason.FINISHED),
                ),
            ).single()
        assertEquals("a", joined.id)
        assertEquals(60_000L + 59_000 + 79_000, joined.playedMs)
        assertEquals(PlayReason.FINISHED, joined.endReason)
        assertEquals(3, joined.heard.size)
    }

    /** Taken from the logs of a phone and a PC that passed two songs back and forth. */
    @Test
    fun realMovesCountOnceEvenWhenTheClocksOverlap() {
        fun part(id: String, device: String, start: Long, end: Long, from: Long, to: Long, song: String, reason: PlayReason) =
            play(id, device, start * 1000, from * 1000, to * 1000, reason, song).copy(end = end * 1000)
        val joined =
            joinMoved(
                listOf(
                    part("a", "phone", 55, 69, 125, 138, "lovein", PlayReason.STOPPED),
                    part("b", "pc", 75, 108, 139, 163, "lovein", PlayReason.STOPPED),
                    part("c", "phone", 109, 422, 163, 475, "lovein", PlayReason.FINISHED),
                    part("d", "phone", 422, 450, 0, 25, "iconic", PlayReason.STOPPED),
                    part("e", "pc", 449, 499, 25, 75, "iconic", PlayReason.STOPPED),
                ),
            )
        assertEquals(listOf("a", "d"), joined.map { it.id })
        assertEquals(PlayReason.FINISHED, joined.first().endReason)
        assertEquals(75_000L, joined.last().playedMs)
    }

    @Test
    fun otherPlaysStaySeparate() {
        val first = play("a", "phone", 0, 0, 60_000)
        // From the start again, much later, another song, the same device, and after the end.
        assertEquals(2, joinMoved(listOf(first, play("b", "pc", 62_000, 0, 9_000))).size)
        assertEquals(2, joinMoved(listOf(first, play("b", "pc", 600_000, 60_000, 90_000))).size)
        assertEquals(2, joinMoved(listOf(first, play("b", "pc", 62_000, 60_000, 90_000, song = "other"))).size)
        assertEquals(2, joinMoved(listOf(first, play("b", "phone", 62_000, 60_000, 90_000))).size)
        assertEquals(2, joinMoved(listOf(first.copy(endReason = PlayReason.FINISHED), play("b", "pc", 62_000, 60_000, 90_000))).size)
    }
}
