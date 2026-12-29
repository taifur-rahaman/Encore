/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

/** Playlists the play log fills by itself. Nothing is saved: each one is counted afresh from the plays. */
enum class EncorePlaylist(
    val type: String,
    val title: String,
    val line: String,
    /** Shown while fewer than [ENOUGH] songs qualify. */
    val waiting: String,
) {
    NEVER_SKIPPED(
        "encore_never_skipped",
        "Never skipped",
        "Songs you always let play",
        "A song joins once you have played it three times without skipping it.",
    ),
    GONE_QUIET(
        "encore_gone_quiet",
        "Gone quiet",
        "Songs you loved and then left alone",
        "A song joins when you played it at least three times and then not at all for three weeks.",
    ),
    AFTER_MIDNIGHT(
        "encore_after_midnight",
        "After midnight",
        "What you play between midnight and 5 am",
        "A song joins once you have finished it between midnight and 5 am.",
    ),
    ;

    fun songs(
        all: List<PlayRecord>,
        today: Long,
    ): List<PlayedSong> =
        when (this) {
            NEVER_SKIPPED -> {
                EncoreStats.songs(all).filter { it.plays >= 3 && it.skipped == 0 && it.finished >= 2 }.sortedByDescending { it.plays }
            }

            GONE_QUIET -> {
                EncoreStats
                    .songs(all)
                    .filter { it.plays >= 3 && it.finished * 2 >= it.plays && it.last.day <= today - 21 }
                    .sortedByDescending { it.finished }
            }

            AFTER_MIDNIGHT -> {
                EncoreStats.songs(all.filter { it.hour < 5 }).filter { it.finished > 0 && it.skipped <= it.finished }.sortedByDescending { it.finished }
            }
        }.take(50).map { it.song }

    companion object {
        /** Fewer songs than this is not a playlist yet. */
        const val ENOUGH = 3

        fun of(type: String): EncorePlaylist? = entries.firstOrNull { it.type == type }
    }
}
