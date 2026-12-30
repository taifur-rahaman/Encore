/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.encore.EncoreMood.LeaveOut
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EncoreWeekTest {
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
            song = PlayedSong(id, id, listOf(PlayedArtist("artist $id")), durationMs = 200_000), playedMs = heard, heard = listOf(Heard(0, heard)), endReason = end, endPos = heard,
        )
    }

    // 3 January 2027 is a Sunday.
    private val sunday = 20_821L

    @Test fun weeksRunFromSundayToSaturday() {
        assertEquals(EncoreStats.CivilDate(2027, 1, 3), EncoreStats.date(sunday))
        for (day in sunday..sunday + 6) assertEquals(sunday, EncoreWeek.sunday(day))
        assertEquals(sunday - 7, EncoreWeek.sunday(sunday - 1))
    }

    @Test fun lastWeekStaysTheSameAllWeekLong() {
        val plays = List(6) { play("a", sunday - 2) } + List(9) { play("b", sunday) }
        val onSunday = assertNotNull(EncoreWeek.last(plays, sunday))
        assertEquals(onSunday, EncoreWeek.last(plays, sunday + 6))
        assertEquals(sunday - 7 to sunday - 1, onSunday.from to onSunday.to)
        assertEquals("a", onSunday.top.song.id)
        assertEquals(Triple("a", 6, sunday - 2), onSunday.stuck?.let { Triple(it.first.id, it.second, it.third) })
        assertEquals("b", EncoreWeek.soFar(plays, sunday)?.top?.song?.id)
    }

    @Test fun aYoungLogMakesNoClaimsAboutBefore() {
        val young = assertNotNull(EncoreWeek.last(List(5) { play("a", sunday - 3) }, sunday))
        assertNull(young.firsts)
        assertNull(young.before)
        val older = List(5) { play("old", sunday - 14) } + List(5) { play("old", sunday - 3) } + play("new", sunday - 3)
        val week = assertNotNull(EncoreWeek.last(older, sunday))
        assertEquals(listOf("new"), week.firsts?.map { it.song.id })
        assertEquals(1_000_000L, week.before)
    }

    @Test fun aQuietWeekHasNoStory() = assertNull(EncoreWeek.last(List(4) { play("a", sunday - 1) }, sunday))

    @Test fun fourInTheMorningIsLaterThanEleven() {
        val plays = List(4) { play("day", sunday - 1) } + play("eleven", sunday - 2, 23) + play("four", sunday - 3, 4)
        assertEquals("four", EncoreWeek.last(plays, sunday)?.latest?.song?.id)
        assertNull(EncoreWeek.last(List(5) { play("day", sunday - 1, 21) }, sunday)?.latest)
    }

    @Test fun sentencesAreUnderstood() {
        assertEquals(EncoreMood.Wish("slow bangla songs", "bangla", LeaveOut.LATELY), EncoreMood.read("Slow Bangla songs I haven’t heard lately"))
        assertEquals(EncoreMood.Wish("dance bangla songs", "bangla", LeaveOut.NOTHING), EncoreMood.read("play me something happy bangla"))
        assertEquals(EncoreMood.Wish("বাংলা বৃষ্টির গান", "bangla", LeaveOut.NOTHING), EncoreMood.read("বৃষ্টির গান"))
        assertEquals(EncoreMood.Wish("romantic hindi songs", "hindi", LeaveOut.EVER), EncoreMood.read("romantic hindi songs I've never heard"))
        assertEquals(EncoreMood.Wish("calm instrumental for study", null, LeaveOut.NOTHING), EncoreMood.read("calm instrumental for study"))
        assertEquals(EncoreMood.Wish("", null, LeaveOut.LATELY), EncoreMood.read("songs i haven't heard in a while"))
    }

    private fun song(
        id: String,
        artist: String = id,
        seconds: Long? = 200,
        title: String = id,
    ) = SongItem(id = id, title = title, thumbnail = null, artists = listOf(ArtistTiny(null, artist)), album = null, duration = seconds)

    @Test fun choosingLeavesOutWhatWasAsked() {
        val today = 100L
        val plays = listOf(play("recent", 95), play("old", 50), play("bad", 40, end = PlayReason.NEXT), play("bad", 41, end = PlayReason.NEXT))
        val found = listOf("recent", "old", "bad", "fresh").map { song(it) }

        fun ids(leaveOut: LeaveOut) = EncoreMood.choose(EncoreMood.Wish("slow songs", null, leaveOut), found, plays, today).map { it.id }
        assertEquals(listOf("recent", "old", "fresh"), ids(LeaveOut.NOTHING))
        assertEquals(listOf("old", "fresh"), ids(LeaveOut.LATELY))
        assertEquals(listOf("fresh"), ids(LeaveOut.EVER))
    }

    @Test fun choosingKeepsSingleSongsFromManyArtists() {
        val found = List(5) { song("s$it", "same") } + song("long", seconds = 3_000) + song("mix", title = "Top 30 Bangla Songs") + song("day", title = "Happy Birthday to you") + song("ok")
        assertEquals(listOf("s0", "s1", "s2", "ok"), EncoreMood.choose(EncoreMood.Wish("bangla songs", "bangla", LeaveOut.NOTHING), found, emptyList(), 100).map { it.id })
    }

    @Test fun playlistsMustNameTheLanguage() {
        val wish = EncoreMood.read("sad bangla songs")
        assertFalse(EncoreMood.fits(wish, "90s Bollywood Sad Songs"))
        assertTrue(EncoreMood.fits(wish, "Best Bengali Sad Song"))
    }
}
