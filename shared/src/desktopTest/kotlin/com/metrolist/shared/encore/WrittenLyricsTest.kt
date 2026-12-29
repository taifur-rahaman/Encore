package com.metrolist.shared.encore

import com.metrolist.shared.api.lyrics.LyricsFetcher
import com.metrolist.shared.api.lyrics.LyricsTranslationClient
import com.metrolist.shared.db.getDesktopDatabaseBuilder
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsWithProvider
import com.metrolist.shared.repository.LyricsRepository
import com.metrolist.shared.settings.Settings
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WrittenLyricsTest {
    private val lrc = "[00:01.00]আমি অঙ্ক জানি না ভালো\n[00:04.00]রাতের বেয়ে হিসেবে কালো"

    @Test fun oursFillInAfterAMissAndGiveWayToASource() =
        runBlocking {
            val folder = Files.createTempDirectory("written-lyrics").toFile()
            Settings.replaceSharedForTest(Settings(MapSettings()))
            val client = HttpClient(MockEngine { error("No translation expected") })
            val database = getDesktopDatabaseBuilder(folder.resolve("library.db")).build()
            var source: List<LyricsWithProvider> = emptyList()
            var clock = 1_000_000_000_000L
            val fetcher =
                object : LyricsFetcher {
                    override suspend fun getLyrics(
                        title: String,
                        artist: String,
                        duration: Long?,
                        album: String?,
                        videoId: String?,
                        provider: LyricsProvider,
                        isVideoContext: Boolean,
                        singleAttempt: Boolean,
                    ): LyricsWithProvider? = source.firstOrNull()
                }
            val lyrics = LyricsRepository(fetcher, LyricsTranslationClient(client), database.dao(), nowMs = { clock }, isOnline = { true })
            val from = listOf(LyricsProvider.LRCLIB)
            suspend fun get() = lyrics.getLyrics("s", "Song", "Singer", 200_000, preferredProviders = from)
            suspend fun miss() = lyrics.getCachedLyricsMissExpiry("s", "Song", "Singer", 200_000, preferredProviders = from)
            try {
                EncoreLyrics.publish(emptyList())
                assertNull(get()); assertNotNull(miss())
                EncoreLyrics.publish(listOf(WrittenLyrics("s", "Song", lrc, 1)))
                assertNull(miss()); assertEquals(EncoreLyrics.PROVIDER, get()?.provider)
                assertEquals(lrc, lyrics.getCachedLyrics("s", from)?.lyrics)
                assertNull(lyrics.getLyrics("s", "Other", "Query", null, preferredProviders = from, ignoreVideoIdentity = true))
                source = listOf(LyricsWithProvider("[00:01.00]The real line\n[00:05.00]And another one", "LrcLib"))
                clock += 60 * 24 * 60 * 60_000L
                assertEquals("LrcLib", get()?.provider); assertEquals("LrcLib", lyrics.getCachedLyrics("s", from)?.provider)
            } finally {
                EncoreLyrics.publish(emptyList()); database.close(); client.close(); folder.deleteRecursively()
            }
        }
}
