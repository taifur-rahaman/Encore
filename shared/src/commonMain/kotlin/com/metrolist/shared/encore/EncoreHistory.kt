/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.deleteHistoryEntries
import com.metrolist.shared.db.entities.HistoryProvenance
import com.metrolist.shared.db.history
import com.metrolist.shared.db.recordHistoryPlay
import com.metrolist.shared.db.withDatabaseTransaction

/** 29 December 2026, 00:00 in Dhaka: the user asked for history to begin here. A fixed moment, never "today". */
const val HISTORY_START = 1_798_480_800_000L

private const val FROM_DEVICE = "DEVICE_"

/** Removes what the History page holds from before [since]. The YouTube account itself is left alone. */
suspend fun MusicDatabase.forgetHistoryBefore(since: Long = HISTORY_START) =
    deleteHistoryEntries(history().filter { it.playedAt < since }.mapTo(mutableSetOf()) { it.id })

/**
 * Adds the plays of the other devices to the History page, by the same rules as this device's own. Each is added once:
 * its note stays behind when the user deletes the entry, so the next round does not bring it back.
 */
suspend fun MusicDatabase.addPlaysOfOtherDevices(
    plays: List<PlayRecord>,
    ownDevice: String,
    minimumMs: Long,
    since: Long = HISTORY_START,
) {
    for (play in plays) {
        if (play.device == ownDevice || play.start < since || play.song.local || play.playedMs < minimumMs) continue
        val note = "encore:${play.id}"
        withDatabaseTransaction {
            if (dao().historyProvenance(note, 0) != null) return@withDatabaseTransaction
            val id =
                recordHistoryPlay(
                    play.song.toSongItem(),
                    playedAt = play.end,
                    source = FROM_DEVICE + play.platform.uppercase(),
                    playTimeMs = play.playedMs,
                    utcOffsetMinutes = play.offsetMin,
                )
            dao().insert(HistoryProvenance(note, 0, play.song.id, play.end, null, id))
        }
    }
}

/** Where a History entry was played, in a word. */
fun historyDevice(source: String): String? =
    when (source) {
        "YOUTUBE" -> "YouTube"
        "LOCAL" -> deviceWord(EncoreStore.platform)
        else -> if (source.startsWith(FROM_DEVICE)) deviceWord(source.removePrefix(FROM_DEVICE)) else null
    }

private fun deviceWord(platform: String): String? =
    when (platform.lowercase()) {
        "" -> null
        "android" -> "Phone"
        else -> "PC"
    }
