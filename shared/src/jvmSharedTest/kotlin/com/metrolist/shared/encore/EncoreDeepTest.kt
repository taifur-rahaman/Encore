package com.metrolist.shared.encore

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EncoreDeepTest {
    private val day0 = 20_800L // Sunday 13 December 2026
    private var ids = 0

    private fun play(
        song: String, day: Long = day0, hour: Int = 12, sec: Int = 200, end: PlayReason = PlayReason.FINISHED, start: PlayReason = PlayReason.AUTO,
        phone: Boolean = false, heard: List<Heard> = listOf(Heard(0, sec * 1000L)), queue: String? = null, volume: Float? = null, paused: Long = 0,
    ): PlayRecord {
        val at = day * DAY_MS + (hour - 6) * 3_600_000L
        return PlayRecord(
            id = "p${ids++}", device = if (phone) "ph" else "pc", deviceName = "", platform = if (phone) "android" else "windows",
            start = at, end = at + sec * 1000L, offsetMin = 360,
            song = PlayedSong(song, "Song $song", listOf(PlayedArtist("Artist ${song.first()}")), album = "Album ${song.first()}", durationMs = 200_000),
            playedMs = sec * 1000L, heard = heard, startReason = start, endReason = end, endPos = sec * 1000L, queueTitle = queue, volume = volume, pausedMs = paused,
        )
    }

    @Test fun theWeekGridAndDayPartsFollowTheClock() {
        val r = EncoreDeep.report(listOf(play("a", hour = 23), play("b", day0 + 1, hour = 2), play("b", day0 + 1, hour = 8)), day0, day0 + 1)
        assertEquals(200_000, r.week[6 * 24 + 23]); assertEquals(200_000, r.week[2]); assertEquals(600_000, r.week.sum())
        assertEquals(listOf(200_000L, 0L, 0L, 400_000L), r.dayParts.map { it.ms }); assertEquals("b", r.dayParts[0].top?.song?.id); assertNull(r.dayParts[1].top)
        assertEquals(2, r.activeDays)
    }

    @Test fun theTimelineLosesNothingAtAnyScale() {
        val all = (0L..700L step 7).map { play("a", day0 - it) }
        for (span in listOf(1L, 7L, 30L, 90L, 365L, 100_000L)) {
            val own = all.filter { it.day > day0 - span }
            val bars = EncoreDeep.report(all, day0 - span + 1, day0).timeline
            assertEquals(own.size, bars.sumOf { it.plays }, "span $span"); assertEquals(own.sumOf { it.playedMs }, bars.sumOf { it.ms })
            assertTrue(bars.size in 7..45, "span $span has ${bars.size} bars"); assertEquals(day0, bars.last().toDay)
            bars.zipWithNext { a, b -> if (span > 1) assertEquals(a.toDay + 1, b.fromDay) }
        }
    }

    @Test fun startsEndsAndSkips() {
        val all = listOf(play("a", start = PlayReason.PICKED), play("b", sec = 10, end = PlayReason.NEXT), play("c", sec = 30, end = PlayReason.NEXT), play("d", sec = 198, end = PlayReason.NEXT))
        val r = EncoreDeep.report(all, day0, day0)
        assertEquals(1, r.starts[PlayReason.PICKED]); assertEquals(2, r.ends[PlayReason.FINISHED]); assertEquals(2, r.ends[PlayReason.NEXT])
        assertEquals(0.5f, r.skipHours[12]); assertNull(r.skipHours[3]); assertEquals(30_000, r.skipAtMs); assertEquals(4, r.oncePlayed)
    }

    @Test fun replayedTimeCountsOnlySecondHearings() {
        assertEquals(0, EncoreDeep.replayed(play("a", heard = listOf(Heard(0, 50_000), Heard(60_000, 90_000)))))
        assertEquals(30_000, EncoreDeep.replayed(play("a", heard = listOf(Heard(0, 100_000), Heard(80_000, 90_000), Heard(80_000, 100_000)))))
    }

    @Test fun albumsPlaylistsVolumeAndHalf() {
        val all = listOf(play("a", queue = "Night", volume = 0.2f), play("a", queue = "Night", volume = 0.4f, sec = 100, end = PlayReason.NEXT), play("b", queue = "Gym", phone = true, paused = 5_000), play("c"))
        val r = EncoreDeep.report(all, day0, day0)
        assertEquals("Night", r.playlists[0].name); assertEquals(2, r.playlists[0].plays); assertEquals("Album a", r.albums[0].name)
        assertEquals(0.2667f, r.pcVolume!!, 0.001f); assertNull(r.phoneVolume); assertEquals(2, r.halfArtists); assertEquals("b", r.longestPause?.song?.id)
        assertEquals(1, EncoreDeep.report(all, day0, day0, phone = true).diary.size)
    }

    @Test fun milestonesRememberTheirDay() {
        val all = (0L..11L).map { play("s$it", day0 - 20 + it) }
        val m = EncoreDeep.milestones(all).associateBy { it.name }
        assertEquals(10L to day0 - 11, m.getValue("Plays").reached); assertEquals(50, m.getValue("Plays").next)
        assertEquals(7L to day0 - 14, m.getValue("Days in a row").reached); assertEquals(12, m.getValue("Days in a row").now)
        assertNull(m.getValue("Hours of music").reached); assertEquals(0, EncoreDeep.milestones(emptyList())[0].now)
    }

    @Test fun onThisDayPutsTheSameDateFirst() {
        val all = listOf(play("a", day0 - 30), play("b", day0 - 365), play("c", day0), play("d", day0 - 3))
        assertEquals(listOf("b", "a"), EncoreDeep.onThisDay(all, day0).map { it.second[0].song.id })
    }

    @Test fun anEmptyHistoryIsFine() {
        val r = EncoreDeep.report(emptyList(), day0 - 30, day0)
        assertEquals(0, r.activeDays); assertTrue(r.timeline.isEmpty()); assertEquals(0, r.halfArtists); assertNull(r.skipAtMs)
    }
}
