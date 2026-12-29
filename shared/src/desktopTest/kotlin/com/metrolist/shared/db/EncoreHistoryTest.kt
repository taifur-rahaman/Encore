package com.metrolist.shared.db

import com.metrolist.shared.api.YouTubeHistoryEntry
import com.metrolist.shared.encore.HISTORY_START
import com.metrolist.shared.encore.PlayRecord
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.addPlaysOfOtherDevices
import com.metrolist.shared.encore.forgetHistoryBefore
import com.metrolist.shared.encore.historyDevice
import com.metrolist.shared.model.SongItem
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class EncoreHistoryTest {
    private fun song(id: String) = SongItem(id, id, null, emptyList(), null)

    private fun play(
        id: String,
        start: Long = HISTORY_START + 1_000,
        playedMs: Long = 60_000,
        device: String = "phone",
    ) = PlayRecord(
        id = id,
        device = device,
        deviceName = "Phone",
        platform = "android",
        start = start,
        end = start + playedMs,
        offsetMin = 360,
        song = PlayedSong("song-$id", "Song"),
        playedMs = playedMs,
    )

    private fun withDatabase(test: suspend (MusicDatabase) -> Unit) =
        runBlocking {
            val database = getDesktopDatabaseBuilder(Files.createTempDirectory("encore-history").resolve("music.db").toFile()).build()
            try {
                test(database)
            } finally {
                database.close()
            }
        }

    @Test
    fun historyStartsAtMidnightInDhaka() =
        assertEquals(ZonedDateTime.parse("2026-12-29T00:00+06:00").toInstant().toEpochMilli(), HISTORY_START)

    @Test
    fun onlyEntriesBeforeTheStartAreForgotten() =
        withDatabase { database ->
            database.recordHistoryPlay(song("old"), HISTORY_START - 1, playTimeMs = 60_000)
            database.recordHistoryPlay(song("old-youtube"), HISTORY_START - 86_400_000, "YOUTUBE", "token")
            database.recordHistoryPlay(song("edge"), HISTORY_START, "YOUTUBE", "token-2")
            database.recordHistoryPlay(song("new"), HISTORY_START + 1, playTimeMs = 60_000)
            repeat(2) { database.forgetHistoryBefore() }
            assertEquals(setOf("edge", "new"), database.history().map { it.songId }.toSet())
        }

    @Test
    fun youTubeCannotBringOldEntriesBack() {
        fun entry(startMs: Long?) = YouTubeHistoryEntry(song("s$startMs"), "", null) to startMs?.let { RemoteHistoryDate(it, "") }
        val kept = listOf(entry(HISTORY_START), entry(HISTORY_START - 1), entry(null)).sinceHistoryStart()
        assertEquals(listOf(HISTORY_START, null), kept.map { it.second?.startMs })
    }

    @Test
    fun playsOfOtherDevicesAreAddedOnceAndStayDeleted() =
        withDatabase { database ->
            val plays =
                listOf(
                    play("a"),
                    play("short", playedMs = 5_000),
                    play("old", start = HISTORY_START - 1),
                    play("mine", device = "pc"),
                )
            repeat(2) { database.addPlaysOfOtherDevices(plays, "pc", 30_000) }
            val row = database.history().single()
            assertEquals("song-a", row.songId)
            assertEquals(HISTORY_START + 61_000, row.playedAt)
            assertEquals("Phone", historyDevice(row.source))
            assertEquals(listOf("song-a"), database.recentVisibleHistory(10).map { it.songId })

            database.deleteHistoryEntries(setOf(row.id))
            database.addPlaysOfOtherDevices(plays, "pc", 30_000)
            assertEquals(0, database.history().size)
        }
}
