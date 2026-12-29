/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneOffset

/** The folder shared between devices. Syncthing carries it; each device writes only files with its own id. */
interface PlayFolder {
    fun names(): List<String>

    fun size(name: String): Long

    fun read(name: String): String

    /** Replaces [name] with [source]. */
    fun put(
        name: String,
        source: File,
    )
}

class DirectoryPlayFolder(
    private val directory: File,
) : PlayFolder {
    override fun names(): List<String> = directory.list()?.toList().orEmpty()

    override fun size(name: String): Long = File(directory, name).length()

    override fun read(name: String): String = File(directory, name).readText()

    override fun put(
        name: String,
        source: File,
    ) {
        directory.mkdirs()
        // Syncthing ignores this prefix, so it never sends half a file.
        val temporary = File(directory, ".syncthing.$name.tmp")
        source.copyTo(temporary, overwrite = true)
        Files.move(temporary.toPath(), File(directory, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/**
 * This device's plays, one JSON line each in monthly files, plus everything received from other devices.
 * [directory] is private to the app and always written first; the shared folder is a copy of it.
 */
class PlayLog(
    private val directory: File,
    private val deviceId: String,
) : PlayRecorder.Sink {
    private val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = false
        }
    private val own = File(directory, "own")
    private val received = File(directory, "received")
    private val open = File(directory, "open.jsonl")
    private val ownLyrics = File(directory, "lyrics/own")
    private val receivedLyrics = File(directory, "lyrics/received")

    init {
        listOf(own, received, ownLyrics, receivedLyrics).forEach(File::mkdirs)
        recover()
    }

    /** Plays that were running when the app was killed end at their last checkpoint. */
    private fun recover() {
        if (!open.exists()) return
        val known = own.listFiles().orEmpty().flatMapTo(hashSetOf()) { file -> parse(file.readText()).map { it.id } }
        parse(open.readText()).filter { it.id !in known }.forEach(::append)
        open.delete()
    }

    @Synchronized
    override fun checkpoint(open: List<PlayRecord>) {
        if (open.isEmpty()) {
            this.open.delete()
            return
        }
        val temporary = File(directory, "open.tmp")
        temporary.writeText(open.joinToString("") { json.encodeToString(PlayRecord.serializer(), it) + "\n" })
        Files.move(temporary.toPath(), this.open.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    @Synchronized
    override fun finished(record: PlayRecord) = append(record)

    private fun append(record: PlayRecord) = appendLine(File(own, fileName(record)), json.encodeToString(PlayRecord.serializer(), record))

    private fun appendLine(
        file: File,
        line: String,
    ) {
        // A line cut off by a crash must not swallow the next one.
        val broken = file.length() > 0 && file.reader().use { it.readText() }.last() != '\n'
        FileOutputStream(file, true).use {
            it.write(((if (broken) "\n" else "") + line + "\n").encodeToByteArray())
            it.fd.sync()
        }
    }

    private fun fileName(record: PlayRecord): String {
        val month = Instant.ofEpochMilli(record.start).atOffset(ZoneOffset.UTC)
        return "plays-$deviceId-%04d-%02d.jsonl".format(java.util.Locale.ROOT, month.year, month.monthValue)
    }

    data class SyncResult(
        val sent: Int,
        val received: Int,
        /** Songs waiting on pause on other devices. */
        val paused: List<PlayRecord> = emptyList(),
        val receivedLyrics: Int = 0,
        /** The other devices that use this folder. */
        val devices: List<SeenDevice> = emptyList(),
    )

    /** Copies this device's changed months out and the other devices' changed months in. */
    @Synchronized
    fun sync(folder: PlayFolder): SyncResult {
        val names = folder.names().toSet()
        val sent = send(folder, names, own) + send(folder, names, ownLyrics)
        val taken = take(folder, names.filter { NAME.matches(it) && !it.startsWith("plays-$deviceId-") }, received)
        val lyrics = take(folder, names.filter { LYRICS.matches(it) && it != lyricsName }, receivedLyrics)
        val paused = names.filter { it.startsWith("now-") && it != nowName }.flatMap { runCatching { parse(folder.read(it)) }.getOrDefault(emptyList()) }
        val devices =
            names.filter { DEVICE.matches(it) && it != deviceName }.mapNotNull {
                runCatching { json.decodeFromString(SeenDevice.serializer(), folder.read(it)) }.getOrNull()
            }
        return SyncResult(sent, taken, paused, lyrics, devices)
    }

    private fun send(
        folder: PlayFolder,
        names: Set<String>,
        from: File,
    ): Int =
        from.listFiles().orEmpty().count { file ->
            (file.name !in names || folder.size(file.name) != file.length()).also { if (it) folder.put(file.name, file) }
        }

    private fun take(
        folder: PlayFolder,
        names: List<String>,
        into: File,
    ): Int {
        var taken = 0
        names.forEach { name ->
            val target = File(into, name)
            if (folder.size(name) != target.length()) {
                val text = folder.read(name)
                // A shorter copy is a file still arriving; what is already here stays.
                if (text.encodeToByteArray().size >= target.length()) {
                    val temporary = File(directory, "received.tmp")
                    temporary.writeText(text)
                    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    taken++
                }
            }
        }
        return taken
    }

    private val nowName = "now-$deviceId.jsonl"
    private val lyricsName = "lyrics-$deviceId.jsonl"
    private val deviceName = "device-$deviceId.json"

    /** Lets the other devices show that this one is connected. */
    @Synchronized
    fun announce(
        folder: PlayFolder,
        device: SeenDevice,
    ) {
        val file = File(directory, "device.json")
        file.writeText(json.encodeToString(SeenDevice.serializer(), device))
        folder.put(deviceName, file)
    }

    @Synchronized
    fun addLyrics(lyrics: WrittenLyrics) = appendLine(File(ownLyrics, lyricsName), json.encodeToString(WrittenLyrics.serializer(), lyrics))

    @Synchronized
    fun lyrics(): List<WrittenLyrics> =
        (ownLyrics.listFiles().orEmpty().toList() + receivedLyrics.listFiles().orEmpty()).flatMap { file ->
            file.readLines().filter { it.isNotBlank() }.mapNotNull { runCatching { json.decodeFromString(WrittenLyrics.serializer(), it) }.getOrNull() }
        }

    /** Tells the other devices which song waits here. It is not a play yet, so it stays out of the log. */
    @Synchronized
    fun publishPaused(
        folder: PlayFolder,
        record: PlayRecord?,
    ) {
        if (record == null && nowName !in folder.names()) return
        val file = File(directory, "now.jsonl")
        file.writeText(record?.let { json.encodeToString(PlayRecord.serializer(), it) + "\n" }.orEmpty())
        folder.put(nowName, file)
    }

    /** Every play of every device, oldest first, each once. */
    @Synchronized
    fun all(): List<PlayRecord> =
        (own.listFiles().orEmpty().toList() + received.listFiles().orEmpty())
            .flatMap { parse(it.readText()) }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.start }, { it.id }))

    /** Skips lines that are cut off or unreadable instead of losing the file. */
    private fun parse(text: String): List<PlayRecord> =
        text.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
            runCatching { json.decodeFromString(PlayRecord.serializer(), line) }.getOrNull()
        }.toList()

    private companion object {
        val NAME = Regex("""plays-[A-Za-z0-9]+-\d{4}-\d{2}\.jsonl""")
        val LYRICS = Regex("""lyrics-[A-Za-z0-9]+\.jsonl""")
        val DEVICE = Regex("""device-[A-Za-z0-9]+\.json""")
    }
}
