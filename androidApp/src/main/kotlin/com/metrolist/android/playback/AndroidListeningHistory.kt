package com.metrolist.android.playback

import android.os.SystemClock
import androidx.compose.runtime.snapshotFlow
import com.metrolist.shared.cast.CastState
import com.metrolist.shared.encore.EncoreLoop
import com.metrolist.shared.encore.PlayReason
import com.metrolist.shared.encore.PlayRecorder
import com.metrolist.shared.encore.PlayerSample
import com.metrolist.shared.encore.toPlayedSong
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playback.ListeningHistoryClock
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AndroidListeningHistory(
    private val player: AndroidPlaybackPlayer,
    private val castState: StateFlow<CastState>,
    private val scope: CoroutineScope,
    private val recordPlay: suspend (SongItem, Long) -> Unit,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
    private val writerScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    // Encore's own log keeps every play, including the short ones dropped below.
    private val plays: PlayRecorder? = null,
    private val repeat: () -> String = { "off" },
) {
    private var pendingWrite: Job? = null
    private var listeningSongId: String? = null
    private var lastListeningSong: SongItem? = null
    private var listeningClock = ListeningHistoryClock(nowMs)

    // The outgoing song keeps its own session while it fades out under the promoted track.
    private var tailSong: SongItem? = null
    private var tailClock: ListeningHistoryClock? = null
    private var listeningIsPlaying: Boolean = false
    private var continuedRequestId: Long? = null

    private val reportingEnabledState = MutableStateFlow(true)
    val reportingEnabled = reportingEnabledState.asStateFlow()

    @Volatile
    var enabled = true
        private set

    // Device Connect toggles reporting off the main thread, so no toggle can land on a clock mid-handoff.
    @Synchronized
    fun setEnabled(value: Boolean) {
        if (enabled == value) return
        enabled = value
        reportingEnabledState.value = value
        if (!value) {
            plays?.stop()
            tailSong = null
            tailClock = null
            listeningSongId = null
            lastListeningSong = null
            listeningClock.reset()
            listeningIsPlaying = false
        } else {
            val song = player.currentSong.value
            listeningSongId = song?.id
            lastListeningSong = song
            listeningClock.reset()
            listeningIsPlaying = isPlaybackActive(player, castState)
            plays?.switchTo(song?.toPlayedSong(), listeningIsPlaying, song?.queueSourceTitle, song?.queuePlaylistId)
            listeningClock.update(listeningIsPlaying, Settings.shared.pauseListenHistory)
        }
    }

    fun start() {
        scope.launch {
            snapshotFlow { Settings.shared.pauseListenHistory }.collect(::onHistoryPausedChanged)
        }
        scope.launch {
            observeAndroidScrobbles(
                player,
                castState,
                continuesPlayback = { it != null && it == continuedRequestId },
                onState = ::onPlaybackState,
            )
        }
        scope.launch {
            player.fadingOutSongId.collect(::onFadingOutSongChanged)
        }
        scope.launch {
            while (true) {
                delay(500)
                samplePlay()
            }
        }
    }

    // A route change that reissues the current song keeps its session, so one play is not recorded twice.
    fun continueSessionOnRequest(requestId: Long) {
        continuedRequestId = requestId
    }

    @Synchronized
    internal fun onPlaybackState(
        song: SongItem?,
        playing: Boolean,
        newPlayback: Boolean,
    ) {
        if (!enabled) return
        if (newPlayback || song?.id != listeningSongId) {
            val outgoing = lastListeningSong
            var fadingOut = false
            val tailPlayedMs = outgoing?.takeIf { tailSong == null }?.let { player.fadingOutPlayedSampler(it.id) }
            if (outgoing != null && tailPlayedMs != null) {
                fadingOut = true
                tailSong = outgoing
                // The wall clock stops where the player reading starts, so no interval is counted twice.
                tailClock = listeningClock.also { it.followPlayed(tailPlayedMs) }
                listeningClock = ListeningHistoryClock(nowMs)
                listeningIsPlaying = false
            } else {
                finishSession()
            }
            lastListeningSong = song
            listeningSongId = song?.id
            plays?.switchTo(song?.toPlayedSong(), playing = false, song?.queueSourceTitle, song?.queuePlaylistId, fadingOut)
        } else if (song != null && song != lastListeningSong) {
            plays?.describe(song.toPlayedSong())
        }
        plays?.setPlaying(playing, buffering = !playing && player.wantsPlayback)
        listeningIsPlaying = playing
        listeningClock.update(playing, Settings.shared.pauseListenHistory)
    }

    @Synchronized
    internal fun onHistoryPausedChanged(paused: Boolean) {
        plays?.setHistoryPaused(paused)
        listeningClock.update(enabled && listeningIsPlaying, paused)
        tailClock?.setHistoryPaused(paused)
    }

    @Synchronized
    private fun onFadingOutSongChanged(songId: String?) {
        if (songId != tailSong?.id) finishTailSession()
    }

    private fun finishTailSession() {
        val song = tailSong ?: return
        plays?.tailEnded()
        val playTime = tailClock?.elapsedMs() ?: 0L
        tailSong = null
        tailClock = null
        recordIfQualified(song, playTime)
    }

    private fun finishSession() {
        val song = lastListeningSong
        val playTime = listeningClock.elapsedMs()
        lastListeningSong = null
        listeningSongId = null
        listeningClock.reset()
        listeningIsPlaying = false
        recordIfQualified(song, playTime)
    }

    private fun recordIfQualified(
        song: SongItem?,
        playTime: Long,
    ) {
        if (song != null && enabled && !Settings.shared.pauseListenHistory && playTime >= Settings.shared.historyDuration * 1000L) {
            val previousWrite = pendingWrite
            pendingWrite =
                writerScope.launch {
                    previousWrite?.join()
                    recordLocalPlayIfQualified(song, playTime)
                }
        }
    }

    @Synchronized
    fun flush(): Job? {
        plays?.stop(PlayReason.CLOSED)
        finishTailSession()
        finishSession()
        val write = pendingWrite
        if (write == null) writerScope.cancel() else write.invokeOnCompletion { writerScope.cancel() }
        return write
    }

    private fun samplePlay() {
        if (!enabled) return
        val songId = listeningSongId ?: return
        val cast = castState.value
        // Between songs the player still reports the previous position.
        if (!cast.isConnected && (player.currentSong.value?.id != songId || player.queueRequestPending.value)) return
        val position = if (cast.isConnected) cast.positionMs else player.getRealtimePositionMs()
        EncoreLoop.check(songId, position)?.let { if (!cast.isConnected) player.seekTo(it) }
        plays?.sample(
            PlayerSample(
                songId = songId,
                positionMs = position,
                durationMs = if (cast.isConnected) cast.durationMs else player.duration.value,
                speed = if (cast.isConnected) 1f else player.playbackSpeed.value,
                volume = player.volume.value,
                shuffle = player.shuffleEnabled.value,
                repeat = repeat(),
            ),
        )
    }

    private suspend fun recordLocalPlayIfQualified(
        song: SongItem,
        playTimeMs: Long,
    ) {
        Logger.i(REPORTING_TAG, "local-history attempt")
        try {
            withContext(Dispatchers.IO) {
                recordPlay(song, playTimeMs)
            }
            Logger.i(REPORTING_TAG, "local-history outcome=success")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Logger.w(REPORTING_TAG, "local-history outcome=failure type=${error::class.simpleName}")
        }
    }
}
