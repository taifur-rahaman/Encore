/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

/** What stood out in one week of listening. A part that the week cannot support is null rather than padded. */
data class WeekFacts(
    val from: Long,
    val to: Long,
    val plays: Int,
    val ms: Long,
    val songs: List<SongStat>,
    val top: SongStat,
    val artist: ArtistStat?,
    /** One song played at least five times on a single day. */
    val stuck: Triple<PlayedSong, Int, Long>?,
    /** The latest play between ten in the evening and six in the morning. */
    val latest: PlayRecord?,
    /** Songs heard for the first time. Null while the log is too young to tell. */
    val firsts: List<SongStat>?,
    /** Listening time in the week before, when the log covers it. */
    val before: Long?,
)

object EncoreWeek {
    /** Fewer plays than this are not a week worth telling. */
    const val ENOUGH = 5

    /** The Sunday that [day] belongs to. Day 0 was a Thursday. */
    fun sunday(day: Long): Long = day - (day + 4).mod(7L)

    fun last(
        all: List<PlayRecord>,
        today: Long,
    ): WeekFacts? = sunday(today).let { of(all, it - 7, it - 1) }

    fun soFar(
        all: List<PlayRecord>,
        today: Long,
    ): WeekFacts? = of(all, sunday(today), today)

    fun of(
        all: List<PlayRecord>,
        from: Long,
        to: Long,
    ): WeekFacts? {
        val plays = all.filter { it.day in from..to }
        if (plays.size < ENOUGH) return null
        val songs = EncoreStats.songs(plays).sortedWith(compareByDescending<SongStat> { it.plays }.thenByDescending { it.ms })
        val begins = all.minOf { it.day }
        val known = all.filter { it.day < from }.mapTo(hashSetOf()) { it.song.id }
        return WeekFacts(
            from = from,
            to = to,
            plays = plays.size,
            ms = plays.sumOf { it.playedMs },
            songs = songs,
            top = songs.first(),
            artist = EncoreStats.report(plays, from, to, to).artists.firstOrNull(),
            stuck =
                plays
                    .groupBy { it.song.id to it.day }
                    .values
                    .maxByOrNull { it.size }
                    ?.takeIf { it.size >= 5 }
                    ?.let { Triple(it.last().song, it.size, it.last().day) },
            // A night runs until six, so 4 am counts as later than 11 pm.
            latest = plays.filter { it.hour < 6 || it.hour >= 22 }.maxByOrNull { (it.localStart - 6 * 3_600_000L).mod(DAY_MS) },
            // With less than a week of history before it, nearly everything would count as new.
            firsts = songs.filter { it.song.id !in known }.takeIf { begins <= from - 7 && it.isNotEmpty() },
            before = all.filter { it.day in (from - 7) until from }.sumOf { it.playedMs }.takeIf { begins <= from - 7 && it > 0 },
        )
    }
}
