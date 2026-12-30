/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.desktop.encore

import com.metrolist.shared.encore.EncoreWebLyrics
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.desktop.storage.SongCacheManager
import com.metrolist.shared.encore.EncoreLyrics
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.WrittenLyrics
import com.metrolist.shared.encore.toPlayedSong
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.repository.LyricsRepository
import com.metrolist.shared.utils.Logger
import com.metrolist.shared.youtube.playback.PlaybackNetworkStateStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.core.context.GlobalContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Writes Bangla lyrics for songs no source has, by listening to them on this PC (see `lyrics-writer`). Works through the
 * song playing now and then everything played lately on any device, so a song only heard on the phone gets its turn too.
 */
internal class LyricsWriter(
    private val directory: File,
    private val add: (WrittenLyrics) -> Unit,
) {
    @Serializable
    private data class Outcome(
        val result: String,
        val at: Long,
        val tries: Int = 1,
        val version: Int = VERSION,
    )

    private val json =
        Json {
            ignoreUnknownKeys = true
            // The version has to be stored even while it is the current one.
            encodeDefaults = true
        }
    private val program =
        File(
            System.getenv("ENCORE_LYRICS_WRITER")?.takeIf { it.isNotBlank() }
                ?: "${System.getenv("LOCALAPPDATA").orEmpty()}/Encore/lyrics-writer",
        )
    private val python = File(program, "venv/Scripts/python.exe")
    private val memory = File(directory, "lyrics/outcomes.json")
    private val outcomes: MutableMap<String, Outcome> by lazy {
        runCatching { json.decodeFromString<Map<String, Outcome>>(memory.readText()) }.getOrDefault(emptyMap()).toMutableMap()
    }

    @Volatile
    private var running: Process? = null

    fun start(scope: CoroutineScope) {
        if (!python.isFile) return
        scope.launch(Dispatchers.IO) {
            delay(START_AFTER_MS)
            while (true) {
                try {
                    next()?.let { handle(it) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Logger.w("LyricsWriter", "Lyrics were not written: ${error::class.simpleName}")
                }
                delay(BETWEEN_MS)
            }
        }
    }

    private fun next(): PlayedSong? {
        if (!PlaybackNetworkStateStore.current.connected) return null
        val now = System.currentTimeMillis()
        val lately = EncoreStore.plays.value.filter { now - it.start < LOOK_BACK_MS }.sortedByDescending { it.start }.map { it.song }
        return (listOfNotNull(PlayerState.currentTrack?.toPlayedSong()) + lately).distinctBy { it.id }.firstOrNull(::isDue)
    }

    private fun isDue(song: PlayedSong): Boolean {
        val length = song.durationMs ?: return false
        if (song.local || length !in 45_000L..900_000L || song.id in EncoreLyrics.written.value) return false
        val known = outcomes[song.id]?.takeIf { it.version == VERSION } ?: return true
        val waited = System.currentTimeMillis() - known.at
        return when (known.result) {
            BUSY -> waited > RETRY_BUSY_MS
            FAILED -> known.tries < 3 && waited > RETRY_FAILED_MS
            else -> false
        }
    }

    private suspend fun handle(song: PlayedSong) {
        val sourced =
            GlobalContext.get().get<LyricsRepository>().getLyrics(
                videoId = song.id,
                title = song.title,
                artist = song.artists.joinToString { it.name },
                duration = song.durationMs,
                album = song.album,
                isVideoContext = song.video,
            )
        // Words found online still need the times at which they are sung.
        if (sourced != null && sourced.provider != EncoreWebLyrics.PROVIDER) return remember(song, SOURCED)
        // Losing the connection halfway looks the same as no lyrics.
        if (!PlaybackNetworkStateStore.current.connected) return
        val audio = SongCacheManager.audioToListenTo(song.toSongItem()) ?: return remember(song, FAILED)
        val target = File.createTempFile("lyrics", ".json", directory)
        try {
            val code = listen(audio.file, target)
            Logger.i("LyricsWriter", "Writer finished with $code")
            when (code) {
                0 -> {
                    val lrc = json.parseToJsonElement(target.readText()).jsonObject.getValue("lrc").jsonPrimitive.content
                    add(WrittenLyrics(song.id, song.title, lrc, System.currentTimeMillis()))
                    remember(song, WRITTEN)
                }
                3 -> remember(song, NOT_BANGLA)
                4 -> remember(song, BUSY)
                else -> remember(song, FAILED)
            }
        } finally {
            target.delete()
            if (audio.temporary) audio.file.delete()
        }
    }

    private suspend fun listen(
        audio: File,
        target: File,
    ): Int {
        val process =
            ProcessBuilder(python.path, "-I", "-X", "utf8", File(program, "writer.py").path, audio.path, target.path)
                .directory(program)
                .redirectErrorStream(true)
                .redirectOutput(File(directory, "lyrics/last-run.log"))
                .start()
        running = process
        return try {
            if (runInterruptible { process.waitFor(LONGEST_RUN_MIN, TimeUnit.MINUTES) }) process.exitValue() else -1
        } finally {
            stop()
        }
    }

    /** Ends the writer with the app; the song is taken up again next time. */
    fun stop() {
        running?.let { process ->
            process.descendants().forEach { it.destroyForcibly() }
            process.destroyForcibly()
        }
        running = null
    }

    private fun remember(
        song: PlayedSong,
        result: String,
    ) {
        val tries = outcomes[song.id]?.takeIf { it.result == result && it.version == VERSION }?.tries ?: 0
        outcomes[song.id] = Outcome(result, System.currentTimeMillis(), tries + 1)
        memory.parentFile.mkdirs()
        memory.writeText(json.encodeToString(outcomes.toMap()))
    }

    private companion object {
        /** Raise this when the writer improves enough to try the songs it gave up on again. */
        const val VERSION = 1
        const val WRITTEN = "written"
        const val SOURCED = "sourced"
        const val NOT_BANGLA = "not-bangla"
        const val BUSY = "busy"
        const val FAILED = "failed"
        const val START_AFTER_MS = 25_000L
        const val BETWEEN_MS = 15_000L
        const val RETRY_BUSY_MS = 5 * 60_000L
        const val RETRY_FAILED_MS = 6 * 60 * 60_000L
        const val LOOK_BACK_MS = 60 * 24 * 60 * 60_000L
        const val LONGEST_RUN_MIN = 10L
    }
}
