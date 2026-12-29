/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import kotlin.math.abs

private const val MOVE_GAP_MS = 20_000L
private const val MOVE_JUMP_MS = 8_000L

/**
 * A song moved to another device halfway leaves a record on each. They count as one play: the second carries on, soon
 * and at the same spot, where the first stopped. [plays] are oldest first.
 */
fun joinMoved(plays: List<PlayRecord>): List<PlayRecord> {
    val joined = mutableListOf<PlayRecord>()
    // The device each kept play was last heard on.
    val lastOn = mutableListOf<String>()
    plays.forEach { play ->
        val at =
            (joined.lastIndex downTo maxOf(0, joined.size - 4)).firstOrNull { index ->
                val before = joined[index]
                val left = before.endPos
                val from = play.heard.firstOrNull()?.from
                before.song.id == play.song.id && lastOn[index] != play.device && left != null && from != null &&
                    before.endReason != PlayReason.FINISHED && abs(play.start - before.end) <= MOVE_GAP_MS && abs(from - left) <= MOVE_JUMP_MS
            }
        if (at == null) {
            joined += play
            lastOn += play.device
        } else {
            val before = joined[at]
            joined[at] =
                before.copy(
                    end = maxOf(before.end, play.end),
                    playedMs = before.playedMs + play.playedMs,
                    heard = before.heard + play.heard,
                    seeks = before.seeks + play.seeks,
                    pauses = before.pauses + play.pauses,
                    pausedMs = before.pausedMs + play.pausedMs,
                    endReason = play.endReason,
                    endPos = play.endPos,
                )
            lastOn[at] = play.device
        }
    }
    return joined
}
