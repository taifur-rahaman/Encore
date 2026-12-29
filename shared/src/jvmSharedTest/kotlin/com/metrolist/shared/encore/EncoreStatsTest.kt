package com.metrolist.shared.encore

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EncoreStatsTest {
    private val day0 = 20_800L // 13 December 2026
    private var ids = 0

    private fun play(
        song: String, day: Long = day0, hour: Int = 12, minute: Int = 0, sec: Int = 200, end: PlayReason = PlayReason.FINISHED,
        phone: Boolean = false, heard: List<Heard> = listOf(Heard(0, sec * 1000L)), endPos: Long = sec * 1000L, offset: Int = 360,
    ): PlayRecord {
        val start = day * DAY_MS + (hour * 60 + minute - offset) * 60_000L
        return PlayRecord(
            id = "p${ids++}", device = if (phone) "ph" else "pc", deviceName = "", platform = if (phone) "android" else "windows",
            start = start, end = start + sec * 1000L, offsetMin = offset,
            song = PlayedSong(song, "Song $song", listOf(PlayedArtist("Artist ${song.first()}")), durationMs = 200_000),
            playedMs = sec * 1000L, heard = heard, endReason = end, endPos = endPos,
        )
    }

    @Test fun datesAndHoursFollowTheListenersClock() {
        assertEquals(EncoreStats.CivilDate(2026, 12, 13), EncoreStats.date(day0))
        assertEquals(EncoreStats.CivilDate(2024, 2, 29), EncoreStats.date(19_782)); assertEquals(EncoreStats.CivilDate(1970, 1, 1), EncoreStats.date(0))
        val late = play("a", hour = 0, minute = 30); assertEquals(0, late.hour); assertEquals(day0, late.day)
    }

    @Test fun totalsHoursSkipsAndDevices() {
        val all = listOf(play("a", hour = 23, phone = true), play("a", hour = 23), play("b", hour = 9, sec = 10, end = PlayReason.NEXT))
        val r = EncoreStats.report(all, day0, day0, day0)
        assertEquals(3, r.plays); assertEquals(410_000, r.ms); assertEquals(1, r.skipped); assertEquals(2, r.finished)
        assertEquals(200_000, r.phoneHours[23]); assertEquals(200_000, r.pcHours[23]); assertEquals(10_000, r.pcHours[9])
        assertEquals(1f, r.staying[0]); assertEquals(2f / 3, r.staying[20]); assertEquals(410_000, r.weekdays[6]); assertEquals("a", r.songs[0].song.id)
        assertEquals(1, EncoreStats.report(all, day0, day0, day0, phone = true).plays); assertEquals(0, EncoreStats.report(all, day0 + 1, day0 + 1, day0).plays)
    }

    @Test fun streaksForgottenAndObsession() {
        val run = (0L..4L).map { play("a", day0 - 60 + it) }; val now = (0L..2L).map { play("b", day0 - 1 - it) }
        val craze = (0..8).map { play("c", day0 - 100, hour = 8, minute = it * 5) }
        val l = EncoreStats.lifetime(run + now + craze, day0)
        assertEquals(5, l.longestStreak); assertEquals(day0 - 60, l.streakFrom); assertEquals(3, l.currentStreak)
        assertEquals(setOf("a", "c"), l.forgotten.map { it.song.id }.toSet()); assertEquals("c", l.obsession?.song?.id); assertEquals(9, l.obsession?.plays)
        assertEquals(9, l.sameSongInADay?.second); assertEquals(50, l.nextMilestone)
    }

    @Test fun latestNightCountsSmallHoursAsLater() {
        val l = EncoreStats.lifetime(listOf(play("a", hour = 23), play("b", hour = 4, minute = 47), play("c", hour = 7)), day0)
        assertEquals("b", l.latestNight?.song?.id)
    }

    @Test fun heatFindsTheReplayedPart() {
        val all = (0..3).map { play("a", hour = it, heard = listOf(Heard(0, 200_000), Heard(100_000, 120_000), Heard(100_000, 120_000))) }
        val heat = EncoreStats.heat("a", all)
        assertEquals(EncoreStats.HEAT_BUCKETS, heat.size); assertEquals(4, heat[0]); assertEquals(12, heat[60]); assertEquals(4, heat[80])
        assertEquals(HotMoment(all[0].song, 100_000, 12), EncoreStats.hotMoment(all[0].song, all))
        assertTrue(EncoreStats.heat("zzz", all).isEmpty()); assertNull(EncoreStats.hotMoment(play("b").song, listOf(play("b"))))
    }

    @Test fun pairsSessionsAndSetlist() {
        val all = (0L..2L).flatMap { listOf(play("a", day0 - it, 22, 0), play("b", day0 - it, 22, 4), play("c", day0 - it, 8)) }
        val r = EncoreStats.report(all, day0 - 5, day0, day0)
        assertEquals(SongPair(all[0].song, all[1].song, 3), r.pairs.single()); assertEquals(6, r.sessions.size)
        assertEquals(setOf("a", "b"), EncoreStats.setlist(all, 23).take(2).map { it.id }.toSet())
    }

    @Test fun handoffOnlyFromAnotherDevice() {
        val left = play("a", phone = true, sec = 60, end = PlayReason.CLOSED, endPos = 60_000)
        assertEquals(left, EncoreStats.handoff(listOf(left), "pc", left.end + 1000)); assertNull(EncoreStats.handoff(listOf(left), "ph", left.end + 1000))
        assertNull(EncoreStats.handoff(listOf(left), "pc", left.end + DAY_MS))
    }

    @Test fun youTubePlaysAreNeverCountedTwice() {
        fun yt(id: String, day: Long) = YouTubePlay(id, id, "", day)
        val rest = EncoreStore.unmatched(listOf(yt("a", day0), yt("a", day0 + 1), yt("a", day0 + 9), yt("b", day0)), listOf(play("a", day0), play("a", day0)))
        assertEquals(listOf(yt("b", day0), yt("a", day0 + 9)), rest)
    }

    @Test fun loopJumpsBackAndEndsWithTheSong() {
        EncoreLoop.part.value = EncoreLoop.Part("a", 5_000, 9_000)
        assertNull(EncoreLoop.check("a", 8_000)); assertEquals(5_000, EncoreLoop.check("a", 9_100)); assertNull(EncoreLoop.check("b", 9_100)); assertNull(EncoreLoop.part.value)
    }
}
