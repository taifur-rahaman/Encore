/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.history
import com.metrolist.shared.db.syncYouTubeHistory
import com.metrolist.shared.deviceconnect.getDefaultDeviceName
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * One device's recorder, log and sync, kept off the player's thread. [folder] is asked for on every round, so choosing
 * another one needs no restart; [folderName] is how the screens call it.
 */
class EncoreLog(
    private val directory: File,
    deviceName: String,
    platform: String,
    private val folder: () -> PlayFolder?,
    private val folderName: () -> String?,
) {
    // One thread keeps disk work in order.
    private val disk = Executors.newSingleThreadScheduledExecutor { Thread(it, "EncoreLog").apply { isDaemon = true } }
    private val device: PlayDevice

    init {
        directory.mkdirs()
        val file = File(directory, "device-id")
        val id =
            file.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
                ?: UUID.randomUUID().toString().replace("-", "").take(12).also(file::writeText)
        device = PlayDevice(id, deviceName, platform)
        EncoreStore.deviceId = id
        EncoreStore.platform = platform
    }

    private val log by lazy { PlayLog(directory, device.id) }

    // Starts true: the last run may have ended with a song on pause.
    @Volatile
    private var waiting = true

    val recorder =
        PlayRecorder(
            device = device,
            sink =
                object : PlayRecorder.Sink {
                    override fun checkpoint(open: List<PlayRecord>) = onDisk { log.checkpoint(open) }

                    override fun finished(record: PlayRecord) =
                        onDisk {
                            log.finished(record)
                            // Read in full: a song that comes back from another device can only be joined from its separate parts.
                            EncoreStore.plays.value = kept()
                            // The app may be gone before the next round.
                            if (record.endReason == PlayReason.CLOSED || record.endReason == PlayReason.STOPPED) sync()
                        }

                    override fun paused(record: PlayRecord?) {
                        if (record == null && !waiting) return
                        waiting = record != null
                        onDisk { folder()?.let { log.publishPaused(it, record) } }
                    }
                },
            monoMs = { System.nanoTime() / 1_000_000L },
            wallMs = System::currentTimeMillis,
            offsetMin = { ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(it)).totalSeconds / 60 },
            newId = { UUID.randomUUID().toString() },
        )

    fun start() {
        onDisk {
            EncoreStore.plays.value = kept()
            EncoreLyrics.publish(log.lyrics())
        }
        disk.scheduleWithFixedDelay({ runCatching(::sync) }, 0, 60, TimeUnit.SECONDS)
    }

    private fun kept() = joinMoved(log.all().filter { it.start >= HISTORY_START })

    fun syncSoon() =
        onDisk {
            announced = 0
            sync()
        }

    /** Keeps lyrics written on this device and sends them on. */
    fun addLyrics(lyrics: WrittenLyrics) =
        onDisk {
            log.addLyrics(lyrics)
            EncoreLyrics.publish(log.lyrics())
            sync()
        }

    private var announced = 0L
    private var announcedName = ""

    private fun sync() {
        val target = folder()
        EncoreStore.syncChecked.value = true
        if (target == null) {
            EncoreStore.sync.value = SyncStatus()
            return
        }
        runCatching {
            val now = System.currentTimeMillis()
            // Often enough to look alive, rarely enough not to keep Syncthing busy.
            val name = Settings.shared.deviceConnectDeviceName.ifBlank { getDefaultDeviceName() }
            if (now - announced > ANNOUNCE_EVERY_MS || name != announcedName) {
                log.announce(target, SeenDevice(device.id, name, device.platform, now))
                announcedName = name
                announced = now
            }
            log.sync(target)
        }.onSuccess {
                if (it.receivedLyrics > 0) EncoreLyrics.publish(log.lyrics())
                EncoreStore.devices.value = it.devices.sortedByDescending { device -> device.at }
                if (it.received > 0) EncoreStore.plays.value = kept()
                EncoreStore.paused.value = it.paused
                EncoreStore.sync.value = SyncStatus(folderName(), System.currentTimeMillis())
            }.onFailure {
                Logger.w("EncoreLog", "Sync failed: ${it::class.simpleName}")
                EncoreStore.sync.value =
                    EncoreStore.sync.value.copy(folder = folderName(), error = "Could not reach the sync folder. Your plays are safe on this device.")
            }
    }

    /** Fetches the signed-in account's history every half hour. Without a sign-in this only reads what is stored. */
    fun followYouTube(
        scope: CoroutineScope,
        database: () -> MusicDatabase,
    ) {
        scope.launch(Dispatchers.IO) {
            runCatching { database().forgetHistoryBefore() }.onFailure { Logger.w("EncoreLog", "Clearing old history failed: ${it::class.simpleName}") }
            val seen = hashSetOf<String>()
            EncoreStore.plays.collect { plays ->
                runCatching {
                    val fresh = plays.filter { it.id !in seen }
                    database().addPlaysOfOtherDevices(fresh, device.id, (Settings.shared.historyDuration * 1000).toLong())
                    fresh.mapTo(seen) { it.id }
                }.onFailure { Logger.w("EncoreLog", "Adding plays to History failed: ${it::class.simpleName}") }
            }
        }
        scope.launch(Dispatchers.IO) {
            delay(20_000)
            while (true) {
                runCatching {
                    runCatching { database().syncYouTubeHistory() }.onFailure { Logger.w("EncoreLog", "YouTube history failed: ${it::class.simpleName}") }
                    val zone = ZoneId.systemDefault()
                    val remote =
                        database().history().filter { it.source == "YOUTUBE" }.map {
                            YouTubePlay(it.songId, it.title, it.artists, Instant.ofEpochMilli(it.playedAt).atZone(zone).toLocalDate().toEpochDay(), it.thumbnailUrl)
                        }
                    EncoreStore.youtube.value = EncoreStore.unmatched(remote, EncoreStore.plays.value)
                }.onFailure { Logger.w("EncoreLog", "Reading YouTube plays failed: ${it::class.simpleName}") }
                delay(30 * 60_000L)
            }
        }
    }

    private fun onDisk(work: () -> Unit) {
        runCatching {
            disk.execute {
                runCatching(work).onFailure { Logger.w("EncoreLog", "Play log write failed: ${it::class.simpleName}") }
            }
        }
    }

    /** Writes everything out before the app exits. */
    fun close() {
        onDisk(::sync)
        disk.shutdown()
        disk.awaitTermination(5, TimeUnit.SECONDS)
    }

    private companion object {
        const val ANNOUNCE_EVERY_MS = 10 * 60_000L
    }
}
