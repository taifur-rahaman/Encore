/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EncorePlaylistTest {
    private var next = 0

    private fun play(
        id: String,
        day: Long,
        hour: Int = 12,
        end: PlayReason = PlayReason.FINISHED,
    ): PlayRecord {
        val start = day * DAY_MS + hour * 3_600_000L
        val heard = if (end == PlayReason.FINISHED) 200_000L else 20_000L
        return PlayRecord(
            id = "p${next++}", device = "d", deviceName = "d", platform = "windows", start = start, end = start + heard, offsetMin = 0,
            song = PlayedSong(id, id, emptyList(), durationMs = 200_000), playedMs = heard, heard = listOf(Heard(0, heard)), endReason = end, endPos = heard,
        )
    }

    private fun EncorePlaylist.ids(plays: List<PlayRecord>) = songs(plays, 100).map { it.id }

    @Test fun oneSkipKeepsASongOut() {
        val plays = List(3) { play("loved", 99) } + List(4) { play("mixed", 99) } + play("mixed", 99, end = PlayReason.NEXT) + List(2) { play("new", 99) }
        assertEquals(listOf("loved"), EncorePlaylist.NEVER_SKIPPED.ids(plays))
    }

    @Test fun aSongGoesQuietAfterThreeWeeks() {
        val plays = List(3) { play("left", 79) } + List(3) { play("recent", 80) } + List(3) { play("back", 50) } + play("back", 100)
        assertEquals(listOf("left"), EncorePlaylist.GONE_QUIET.ids(plays))
    }

    @Test fun midnightEndsAtFive() {
        val plays = listOf(play("one", 99, 0), play("four", 99, 4), play("five", 99, 5), play("late", 99, 23), play("skipped", 99, 2, PlayReason.NEXT))
        assertEquals(setOf("one", "four"), EncorePlaylist.AFTER_MIDNIGHT.ids(plays).toSet())
    }

    @Test fun otherPlaylistsAreLeftAlone() = assertNull(EncorePlaylist.of("liked"))
}
