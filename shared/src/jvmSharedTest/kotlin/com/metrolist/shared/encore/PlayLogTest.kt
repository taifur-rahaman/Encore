package com.metrolist.shared.encore

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayLogTest {
    private val root = Files.createTempDirectory("encore").toFile()
    private var now = 1_798_000_000_000L
    private var ids = 0

    @AfterTest fun clean() { root.deleteRecursively() }

    private inner class Device(val name: String) {
        val log = PlayLog(File(root, name), name)
        var waiting: PlayRecord? = null
        private val sink =
            object : PlayRecorder.Sink by log {
                override fun paused(record: PlayRecord?) {
                    waiting = record
                }
            }
        val recorder = PlayRecorder(PlayDevice(name, name, "test"), sink, { now }, { now }, { 360 }, { "$name-${ids++}" })
        var pos = 0L

        fun start(id: String, duration: Long = 200_000, fading: Boolean = false) {
            recorder.switchTo(PlayedSong(id, "Song $id", durationMs = duration), true, fadingOut = fading)
            pos = 0
            tick(id, duration)
        }

        fun tick(id: String, duration: Long = 200_000) = recorder.sample(PlayerSample(id, pos, duration))

        fun play(id: String, ms: Long, duration: Long = 200_000) {
            repeat((ms / 500).toInt()) { now += 500; pos += 500; tick(id, duration) }
        }
    }

    private val folder = DirectoryPlayFolder(File(root, "shared"))

    @Test fun skipPauseSeekAndFinishAreRecorded() {
        val d = Device("pc")
        d.start("a"); d.play("a", 5_000)
        d.recorder.hint(PlayReason.NEXT)
        d.start("b"); d.play("b", 10_000)
        d.recorder.setPlaying(false); now += 7_000; d.tick("b"); d.recorder.setPlaying(true)
        d.play("b", 10_000)
        d.pos = 170_000; d.tick("b"); d.play("b", 30_000)
        d.start("c"); d.recorder.stop()
        val (a, b) = d.log.all()
        assertEquals(PlayReason.NEXT, a.endReason); assertEquals(5_000, a.playedMs)
        assertEquals(PlayReason.NEXT, b.startReason); assertEquals(PlayReason.FINISHED, b.endReason)
        assertEquals(50_000, b.playedMs); assertEquals(1, b.pauses); assertEquals(7_000, b.pausedMs)
        assertEquals(listOf(Seek(20_000, 170_000)), b.seeks)
        assertEquals(listOf(Heard(0, 20_000), Heard(170_000, 200_000)), b.heard)
    }

    @Test fun repeatIsASecondPlay() {
        val d = Device("pc")
        d.start("a", 30_000); d.play("a", 30_000, 30_000); d.start("a", 30_000); d.play("a", 30_000, 30_000); d.recorder.stop()
        val all = d.log.all()
        assertEquals(2, all.size); assertEquals(PlayReason.REPEAT, all[1].startReason); assertEquals(PlayReason.FINISHED, all[0].endReason)
        assertTrue(all.all { it.seeks.isEmpty() })
    }

    @Test fun crossfadeKeepsBothSongs() {
        val d = Device("pc")
        d.start("a", 65_000); d.play("a", 60_000, 65_000); d.start("b", fading = true); d.play("b", 5_000); d.recorder.tailEnded(); d.play("b", 5_000); d.recorder.stop()
        val all = d.log.all().associateBy { it.song.id }
        assertEquals(65_000, all.getValue("a").playedMs); assertEquals(PlayReason.FINISHED, all.getValue("a").endReason); assertEquals(listOf(Heard(0, 65_000)), all.getValue("a").heard); assertEquals(10_000, all.getValue("b").playedMs)
    }

    @Test fun killedAppKeepsThePlayOnce() {
        val d = Device("pc")
        d.start("a"); d.play("a", 60_000)
        val again = PlayLog(File(root, "pc"), "pc").all()
        assertEquals(1, again.size); assertEquals(PlayReason.INTERRUPTED, again[0].endReason); assertTrue(again[0].playedMs >= 45_000)
        assertEquals(1, PlayLog(File(root, "pc"), "pc").all().size)
    }

    @Test fun aPausedSongIsOfferedElsewhereUntilItMovesOn() {
        val pc = Device("pc")
        val phone = Device("phone")
        phone.start("a"); phone.play("a", 60_000)
        phone.recorder.setPlaying(false)
        phone.log.publishPaused(folder, phone.waiting)
        val offered = pc.log.sync(folder).paused.single()
        assertEquals("a", offered.song.id); assertEquals(0, pc.log.all().size)
        assertEquals("a", EncoreStats.handoff(listOf(offered), "pc", offered.end + 1_000)?.song?.id)
        phone.recorder.setPlaying(true)
        phone.log.publishPaused(folder, phone.waiting)
        assertEquals(0, pc.log.sync(folder).paused.size)
    }

    @Test fun aPickKeepsItsReasonWhenThePlayerSwapsTheSong() {
        val d = Device("phone")
        d.recorder.hint(PlayReason.PICKED)
        d.recorder.switchTo(PlayedSong("video", "video"), false)
        d.start("album"); d.play("album", 5_000)
        d.recorder.hint(PlayReason.PICKED); d.recorder.switchTo(null, false)
        d.start("b"); d.play("b", 5_000); d.recorder.stop()
        assertEquals(listOf("album", "b"), d.log.all().map { it.song.id })
        assertEquals(listOf(PlayReason.PICKED, PlayReason.PICKED), d.log.all().map { it.startReason })
    }

    @Test fun pausedHistoryKeepsNothing() {
        val d = Device("pc")
        d.start("a"); d.play("a", 20_000); d.recorder.setHistoryPaused(true); d.play("a", 20_000); d.start("b"); d.recorder.stop()
        assertTrue(d.log.all().isEmpty())
    }

    @Test fun loadedButNeverPlayedIsNotAPlay() {
        val d = Device("pc")
        d.recorder.switchTo(PlayedSong("a", "a"), false); now += 5_000; d.recorder.stop()
        assertTrue(d.log.all().isEmpty())
    }

    @Test fun aRestoredSongStartsWhenItIsFirstHeard() {
        val d = Device("pc")
        d.recorder.switchTo(PlayedSong("a", "a"), false); now += 3_600_000; val heard = now
        d.recorder.setPlaying(true); d.play("a", 5_000); d.recorder.stop()
        assertEquals(heard, d.log.all().single().start); assertEquals(0, d.log.all().single().pausedMs)
    }

    @Test fun twoDevicesMeetWithoutLossOrDoubles() {
        val pc = Device("pc"); val phone = Device("phone")
        pc.start("a"); pc.play("a", 40_000); pc.recorder.stop()
        phone.start("a"); phone.play("a", 30_000); phone.recorder.stop()
        repeat(3) { pc.log.sync(folder); phone.log.sync(folder) }
        assertEquals(2, pc.log.all().size); assertEquals(pc.log.all(), phone.log.all())
        assertEquals(PlayLog.SyncResult(0, 0), pc.log.sync(folder))
        phone.start("b"); phone.play("b", 10_000); phone.recorder.stop()
        phone.log.sync(folder); pc.log.sync(folder)
        assertEquals(3, pc.log.all().size)
    }

    @Test fun lyricsAndDevicesReachTheOtherSideAndStayOutOfThePlays() {
        val pc = Device("pc"); val phone = Device("phone")
        pc.log.addLyrics(WrittenLyrics("a", "Song a", "[00:01.00]আমি", 1)); pc.log.addLyrics(WrittenLyrics("a", "Song a", "[00:01.00]আমি অঙ্ক", 2))
        pc.log.announce(folder, SeenDevice("pc", "Desk", "windows", 5)); pc.log.sync(folder)
        val first = phone.log.sync(folder)
        assertEquals(1, first.receivedLyrics); assertEquals(listOf("Desk"), first.devices.map { it.name })
        assertEquals(0, phone.log.sync(folder).receivedLyrics)
        assertEquals(pc.log.lyrics(), phone.log.lyrics()); assertTrue(phone.log.all().isEmpty())
        assertTrue(pc.log.sync(folder).devices.isEmpty())
        EncoreLyrics.publish(phone.log.lyrics())
        assertEquals("[00:01.00]আমি অঙ্ক", EncoreLyrics.find("a")?.lyrics); EncoreLyrics.publish(emptyList())
    }

    @Test fun cutOffFileHealsLater() {
        val pc = Device("pc"); val phone = Device("phone")
        repeat(3) { phone.start("s$it"); phone.play("s$it", 10_000) }
        phone.recorder.stop(); phone.log.sync(folder)
        val file = File(root, "shared").listFiles()!!.single(); val whole = file.readBytes()
        file.writeBytes(whole.copyOf(whole.size - 40)); pc.log.sync(folder)
        assertEquals(2, pc.log.all().size)
        file.writeBytes(whole); pc.log.sync(folder)
        assertEquals(3, pc.log.all().size)
        file.writeBytes(whole.copyOf(20)); pc.log.sync(folder)
        assertEquals(3, pc.log.all().size)
    }
}
