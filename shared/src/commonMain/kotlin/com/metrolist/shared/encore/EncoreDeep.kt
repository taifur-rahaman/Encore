/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

private const val DAY_HOURS = 24

/** One bar of the listening timeline. [toDay] is included; [hour] is set when the bars are hours of one day. */
data class TimeBar(
    val fromDay: Long,
    val toDay: Long,
    val hour: Int?,
    val ms: Long,
    val plays: Int,
)

data class NamedStat(
    val name: String,
    val by: String,
    val plays: Int,
    val ms: Long,
    val art: String?,
    val songs: List<PlayedSong>,
)

data class DayPart(
    val name: String,
    val ms: Long,
    val top: SongStat?,
)

data class Milestone(
    val name: String,
    val now: Long,
    /** The last step reached and the day it happened. */
    val reached: Pair<Long, Long>?,
    val next: Long,
) {
    val progress: Float get() = (now.toFloat() / next).coerceIn(0f, 1f)
}

/** What a period holds beyond [ListeningReport]: when, how and from where the music was played. */
data class DeepReport(
    val activeDays: Int,
    val timeline: List<TimeBar>,
    /** Listening time for each hour of the week, Monday midnight first. */
    val week: List<Long>,
    val starts: Map<PlayReason, Int>,
    val ends: Map<PlayReason, Int>,
    val dayParts: List<DayPart>,
    /** Share of plays skipped at each hour, null where too little was played to say. */
    val skipHours: List<Float?>,
    val albums: List<NamedStat>,
    val playlists: List<NamedStat>,
    val sessions: List<Session>,
    val diary: List<PlayRecord>,
    val replayedMs: Long,
    val replayed: List<Pair<PlayedSong, Long>>,
    val pausedMs: Long,
    val longestPause: PlayRecord?,
    val skipAtMs: Long?,
    val phoneVolume: Float?,
    val pcVolume: Float?,
    val fast: Int,
    val lengths: List<Pair<String, Int>>,
    val newSongPlays: Int,
    val newArtists: Int,
    /** How many artists together fill half of the listening time. */
    val halfArtists: Int,
    val oncePlayed: Int,
    val decades: List<Pair<String, Long>>,
    val genres: List<Pair<String, Long>>,
)

object EncoreDeep {
    private val PARTS = listOf("Morning" to 5..11, "Afternoon" to 12..16, "Evening" to 17..20, "Night" to 21..28)

    fun report(
        all: List<PlayRecord>,
        fromDay: Long,
        toDay: Long,
        phone: Boolean? = null,
    ): DeepReport {
        val plays = all.filter { it.day in fromDay..toDay && (phone == null || it.onPhone == phone) }
        val songs = EncoreStats.songs(plays)
        val week = LongArray(7 * DAY_HOURS)
        val hourPlays = IntArray(DAY_HOURS)
        val hourSkips = IntArray(DAY_HOURS)
        plays.forEach {
            week[(it.day + 3).mod(7L).toInt() * DAY_HOURS + it.hour] += it.playedMs
            hourPlays[it.hour]++
            if (it.skipped) hourSkips[it.hour]++
        }
        val firstSong = all.groupBy { it.song.id }.mapValues { (_, own) -> own.minOf { it.day } }
        val firstArtist = all.filter { it.artist.isNotBlank() }.groupBy { it.artist }.mapValues { (_, own) -> own.minOf { it.day } }
        val total = plays.sumOf { it.playedMs }
        val skips = plays.filter { it.skipped }.map { it.playedMs }.sorted()
        return DeepReport(
            activeDays = plays.distinctBy { it.day }.size,
            timeline = timeline(plays, fromDay, toDay),
            week = week.toList(),
            starts = plays.groupingBy { it.startReason }.eachCount(),
            // How far it got says more than the player's own word, so a song heard to its end is finished.
            ends = plays.groupingBy { if (it.finished) PlayReason.FINISHED else it.endReason }.eachCount(),
            dayParts =
                PARTS.map { (name, hours) ->
                    val own = plays.filter { it.hour in hours || it.hour + DAY_HOURS in hours }
                    DayPart(name, own.sumOf { it.playedMs }, EncoreStats.songs(own).firstOrNull())
                },
            skipHours = List(DAY_HOURS) { if (hourPlays[it] < 3) null else hourSkips[it].toFloat() / hourPlays[it] },
            albums = named(plays.filter { it.song.album != null }) { it.song.album!! },
            playlists = named(plays.filter { !it.queueTitle.isNullOrBlank() }) { it.queueTitle!! },
            sessions = EncoreStats.sessions(plays).sortedByDescending { it.ms },
            diary = plays.sortedByDescending { it.start },
            replayedMs = plays.sumOf { replayed(it) },
            replayed =
                plays
                    .groupBy { it.song.id }
                    .values
                    .map { own -> own.last().song to own.sumOf { replayed(it) } }
                    .filter { it.second >= 1_000 }
                    .sortedByDescending { it.second },
            pausedMs = plays.sumOf { it.pausedMs },
            longestPause = plays.filter { it.pausedMs > 0 }.maxByOrNull { it.pausedMs },
            skipAtMs = skips.getOrNull(skips.size / 2),
            phoneVolume = volume(plays.filter { it.onPhone }),
            pcVolume = volume(plays.filter { !it.onPhone }),
            fast = plays.count { (it.speed ?: 1f) !in 0.99f..1.01f },
            lengths = lengths(plays),
            newSongPlays = plays.count { firstSong.getValue(it.song.id) in fromDay..toDay },
            newArtists = plays.map { it.artist }.distinct().count { (firstArtist[it] ?: return@count false) in fromDay..toDay },
            halfArtists = half(plays.filter { it.artist.isNotBlank() }.groupBy { it.artist }.values.map { own -> own.sumOf { it.playedMs } }, total),
            oncePlayed = songs.count { it.plays == 1 },
            decades =
                plays
                    .filter { it.song.year != null }
                    .groupBy { it.song.year!! / 10 * 10 }
                    .map { (decade, own) -> "${decade}s" to own.sumOf { it.playedMs } }
                    .sortedByDescending { it.second },
            genres =
                plays
                    .filter { !it.song.genre.isNullOrBlank() }
                    .groupBy { it.song.genre!! }
                    .map { (genre, own) -> genre to own.sumOf { it.playedMs } }
                    .sortedByDescending { it.second },
        )
    }

    /** Hours for one day, then days, weeks or months, whichever keeps the bars readable. */
    fun timeline(
        plays: List<PlayRecord>,
        fromDay: Long,
        toDay: Long,
    ): List<TimeBar> {
        if (plays.isEmpty()) return emptyList()
        if (fromDay == toDay) {
            val hours = plays.groupBy { it.hour }
            return List(DAY_HOURS) { hour -> bar(hours[hour].orEmpty(), fromDay, toDay, hour) }
        }
        val from = maxOf(fromDay, minOf(plays.minOf { it.day }, toDay - 6))
        val span = toDay - from + 1
        val step = if (span <= 45) 1L else if (span <= 200) 7L else 0L
        if (step > 0) {
            val bars = ((span + step - 1) / step).toInt()
            val groups = plays.groupBy { ((toDay - it.day) / step).toInt() }
            return List(bars) { index ->
                val back = bars - 1 - index
                bar(groups[back].orEmpty(), maxOf(from, toDay - back * step - step + 1), toDay - back * step, null)
            }
        }
        val groups = plays.groupBy { month(it.day) }
        val days = (from..toDay).groupBy { month(it) }
        return days.keys.sorted().map { key -> bar(groups[key].orEmpty(), days.getValue(key).first(), days.getValue(key).last(), null) }
    }

    private fun bar(
        plays: List<PlayRecord>,
        from: Long,
        to: Long,
        hour: Int?,
    ) = TimeBar(from, to, hour, plays.sumOf { it.playedMs }, plays.size)

    private fun month(day: Long): Int = EncoreStats.date(day).let { it.year * 12 + it.month }

    private fun named(
        plays: List<PlayRecord>,
        name: (PlayRecord) -> String,
    ): List<NamedStat> =
        plays
            .groupBy(name)
            .map { (title, own) ->
                val latest = own.maxBy { it.start }
                NamedStat(title, latest.artist, own.size, own.sumOf { it.playedMs }, latest.song.art, EncoreStats.songs(own).map { it.song })
            }.sortedWith(compareByDescending<NamedStat> { it.ms }.thenBy { it.name })

    /** Song time heard a second time or more within one play. */
    fun replayed(play: PlayRecord): Long {
        var covered = 0L
        var end = Long.MIN_VALUE
        play.heard.sortedBy { it.from }.forEach {
            val from = maxOf(it.from, end)
            if (it.to > from) {
                covered += it.to - from
                end = it.to
            }
        }
        return (play.heard.sumOf { it.to - it.from } - covered).coerceAtLeast(0)
    }

    /** Average volume, weighted by time. */
    private fun volume(plays: List<PlayRecord>): Float? {
        val known = plays.filter { it.volume != null && it.playedMs > 0 }
        val ms = known.sumOf { it.playedMs }
        return if (ms == 0L) null else (known.sumOf { it.volume!!.toDouble() * it.playedMs } / ms).toFloat()
    }

    private fun lengths(plays: List<PlayRecord>): List<Pair<String, Int>> {
        val minutes = plays.mapNotNull { it.song.durationMs?.takeIf { ms -> ms > 0 } }.map { it / 60_000f }
        if (minutes.isEmpty()) return emptyList()
        return listOf(
            "Under 2 minutes" to minutes.count { it < 2 },
            "2 to 3 minutes" to minutes.count { it >= 2 && it < 3 },
            "3 to 4 minutes" to minutes.count { it >= 3 && it < 4 },
            "4 to 6 minutes" to minutes.count { it >= 4 && it < 6 },
            "6 minutes or more" to minutes.count { it >= 6 },
        )
    }

    private fun half(
        times: List<Long>,
        total: Long,
    ): Int {
        var sum = 0L
        times.sortedDescending().forEachIndexed { index, ms ->
            sum += ms
            if (sum * 2 >= total) return index + 1
        }
        return times.size
    }

    /** Steps in plays, hours, songs, artists and days in a row, with the day each was reached. */
    fun milestones(all: List<PlayRecord>): List<Milestone> {
        val ordered = all.sortedBy { it.start }
        val songs = hashSetOf<String>()
        val artists = hashSetOf<String>()
        var ms = 0L
        var run = 0L
        var lastDay: Long? = null
        val counters = listOf("Plays", "Hours of music", "Different songs", "Different artists", "Days in a row")
        val steps =
            listOf(
                listOf(10L, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000, 25_000, 50_000, 100_000),
                listOf(1L, 5, 10, 24, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000),
                listOf(10L, 25, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000),
                listOf(5L, 10, 25, 50, 100, 250, 500, 1_000, 2_500),
                listOf(3L, 7, 14, 30, 60, 100, 200, 365, 730, 1_095),
            )
        val now = LongArray(counters.size)
        val best = LongArray(counters.size)
        val reached = arrayOfNulls<Pair<Long, Long>>(counters.size)
        ordered.forEachIndexed { index, play ->
            songs += play.song.id
            if (play.artist.isNotBlank()) artists += play.artist
            ms += play.playedMs
            val previous = lastDay
            if (previous == null || play.day != previous) run = if (previous != null && play.day == previous + 1) run + 1 else 1
            lastDay = play.day
            now[0] = index + 1L
            now[1] = ms / 3_600_000
            now[2] = songs.size.toLong()
            now[3] = artists.size.toLong()
            now[4] = run
            for (counter in now.indices) {
                if (now[counter] <= best[counter]) continue
                steps[counter].lastOrNull { it in best[counter] + 1..now[counter] }?.let { reached[counter] = it to play.day }
                best[counter] = now[counter]
            }
        }
        return counters.mapIndexed { index, name ->
            Milestone(name, best[index], reached[index], steps[index].firstOrNull { it > best[index] } ?: (best[index] * 2))
        }
    }

    /** Plays from the same date in earlier years, or the same day of earlier months in the first year. */
    fun onThisDay(
        all: List<PlayRecord>,
        today: Long,
    ): List<Pair<Long, List<SongStat>>> {
        val date = EncoreStats.date(today)
        return all
            .filter { it.day < today && EncoreStats.date(it.day).day == date.day }
            .groupBy { it.day }
            .entries
            .sortedWith(compareByDescending<Map.Entry<Long, List<PlayRecord>>> { EncoreStats.date(it.key).month == date.month }.thenByDescending { it.key })
            .take(4)
            .map { (day, own) -> day to EncoreStats.songs(own).take(3) }
    }
}
