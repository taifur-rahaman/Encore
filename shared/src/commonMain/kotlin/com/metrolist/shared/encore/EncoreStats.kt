/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
const val DAY_MS = 24 * HOUR

/** The day a play started on, as the listener's own clock showed it. */
val PlayRecord.localStart: Long get() = start + offsetMin * MINUTE
val PlayRecord.day: Long get() = localStart.floorDiv(DAY_MS)
val PlayRecord.hour: Int get() = (localStart.mod(DAY_MS) / HOUR).toInt()
val PlayRecord.artist: String get() = song.artists.firstOrNull()?.name.orEmpty()
val PlayRecord.onPhone: Boolean get() = platform == "android"

/** How far into the song this play got, from 0 to 1, or null when the length is unknown. */
val PlayRecord.reached: Float?
    get() {
        val length = song.durationMs?.takeIf { it > 0 } ?: return null
        val furthest = maxOf(heard.maxOfOrNull { it.to } ?: 0L, endPos ?: 0L)
        return (furthest.toFloat() / length).coerceIn(0f, 1f)
    }
val PlayRecord.finished: Boolean get() = endReason == PlayReason.FINISHED || (reached ?: 0f) >= 0.95f
val PlayRecord.skipped: Boolean
    get() = !finished && (endReason == PlayReason.NEXT || endReason == PlayReason.PREVIOUS || endReason == PlayReason.PICKED)

data class SongStat(
    val song: PlayedSong,
    val plays: Int,
    val ms: Long,
    val finished: Int,
    val skipped: Int,
    val first: PlayRecord,
    val last: PlayRecord,
)

data class ArtistStat(
    val name: String,
    val plays: Int,
    val ms: Long,
    val art: String?,
    /** Listening time in each of the last twelve months, oldest first. */
    val months: List<Long>,
)

data class SongPair(
    val first: PlayedSong,
    val second: PlayedSong,
    val times: Int,
)

data class Session(
    val start: PlayRecord,
    val ms: Long,
    val plays: Int,
)

data class Obsession(
    val song: PlayedSong,
    val plays: Int,
    val fromDay: Long,
    val toDay: Long,
)

data class HotMoment(
    val song: PlayedSong,
    val atMs: Long,
    val times: Int,
)

data class ListeningReport(
    val plays: Int,
    val ms: Long,
    val songs: List<SongStat>,
    val artists: List<ArtistStat>,
    val albums: List<Pair<String, Long>>,
    val phoneHours: List<Long>,
    val pcHours: List<Long>,
    val weekdays: List<Long>,
    val finished: Int,
    val skipped: Int,
    /** Share of plays still going at each twentieth of the song. */
    val staying: List<Float>,
    val pairs: List<SongPair>,
    val sessions: List<Session>,
    val pickedShare: Float,
    val repeats: Int,
    val pauses: Int,
    val seeks: Int,
    val shuffled: Int,
    val discoveries: List<SongStat>,
) {
    val nightShare: Float
        get() {
            val hours = phoneHours.zip(pcHours) { a, b -> a + b }
            val total = hours.sum()
            return if (total == 0L) 0f else (hours.subList(21, 24).sum() + hours.subList(0, 4).sum()).toFloat() / total
        }
}

/** Facts that need the whole history, whatever period is on screen. */
data class LifetimeReport(
    val dayMs: Map<Long, Long>,
    val longestStreak: Int,
    val streakFrom: Long?,
    val currentStreak: Int,
    val forgotten: List<SongStat>,
    val neverSkipped: List<SongStat>,
    val rising: List<SongStat>,
    val obsession: Obsession?,
    val busiestDay: Pair<Long, Int>?,
    val sameSongInADay: Triple<PlayedSong, Int, Long>?,
    val latestNight: PlayRecord?,
    val fastestSkip: PlayRecord?,
    val longestSession: Session?,
    val hotMoment: HotMoment?,
    val totalPlays: Int,
    val nextMilestone: Int,
)

object EncoreStats {
    const val HEAT_BUCKETS = 120
    private const val SESSION_GAP = 30 * MINUTE
    private const val PAIR_GAP = 10 * MINUTE

    fun songs(plays: List<PlayRecord>): List<SongStat> =
        plays
            .groupBy { it.song.id }
            .map { (_, own) ->
                val latest = own.maxBy { it.start }
                SongStat(
                    song = latest.song,
                    plays = own.size,
                    ms = own.sumOf { it.playedMs },
                    finished = own.count { it.finished },
                    skipped = own.count { it.skipped },
                    first = own.minBy { it.start },
                    last = latest,
                )
            }.sortedWith(compareByDescending<SongStat> { it.ms }.thenBy { it.song.title })

    fun sessions(plays: List<PlayRecord>): List<Session> {
        val result = mutableListOf<Session>()
        var first: PlayRecord? = null
        var end = 0L
        var ms = 0L
        var count = 0
        for (play in plays.sortedBy { it.start }) {
            val opening = first
            if (opening == null || play.start - end > SESSION_GAP) {
                if (opening != null) result += Session(opening, ms, count)
                first = play
                ms = 0
                count = 0
                end = 0
            }
            ms += play.playedMs
            count++
            end = maxOf(end, play.end)
        }
        first?.let { result += Session(it, ms, count) }
        return result
    }

    /** [today] is the listener's current day; artist months count back from it. */
    fun report(
        all: List<PlayRecord>,
        fromDay: Long,
        toDay: Long,
        today: Long,
        phone: Boolean? = null,
    ): ListeningReport {
        val plays = all.filter { it.day in fromDay..toDay && (phone == null || it.onPhone == phone) }
        val phoneHours = LongArray(24)
        val pcHours = LongArray(24)
        val weekdays = LongArray(7)
        plays.forEach {
            (if (it.onPhone) phoneHours else pcHours)[it.hour] += it.playedMs
            weekdays[(it.day + 3).mod(7L).toInt()] += it.playedMs // Day 0 was a Thursday; Monday comes first.
        }
        val thisMonth = monthIndex(today)
        val artistMonths = mutableMapOf<String, LongArray>()
        all.forEach {
            val back = thisMonth - monthIndex(it.day)
            if (back in 0..11) artistMonths.getOrPut(it.artist) { LongArray(12) }[(11 - back).toInt()] += it.playedMs
        }
        val reached = plays.mapNotNull { it.reached?.let { share -> if (it.finished) 1f else share } }
        val ordered = plays.sortedBy { it.start }
        val firstPlays = all.groupBy { it.song.id }.mapValues { (_, own) -> own.minOf { it.day } }
        val songs = songs(plays)
        val known = plays.count { it.startReason != PlayReason.UNKNOWN }
        return ListeningReport(
            plays = plays.size,
            ms = plays.sumOf { it.playedMs },
            songs = songs,
            artists =
                plays
                    .filter { it.artist.isNotBlank() }
                    .groupBy { it.artist }
                    .map { (name, own) ->
                        ArtistStat(
                            name,
                            own.size,
                            own.sumOf { it.playedMs },
                            own.maxBy { it.start }.song.art,
                            artistMonths[name]?.toList() ?: List(12) { 0L },
                        )
                    }.sortedWith(compareByDescending<ArtistStat> { it.ms }.thenBy { it.name }),
            albums =
                plays
                    .filter { it.song.album != null }
                    .groupBy { it.song.album!! }
                    .map { (name, own) -> name to own.sumOf { it.playedMs } }
                    .sortedByDescending { it.second },
            phoneHours = phoneHours.toList(),
            pcHours = pcHours.toList(),
            weekdays = weekdays.toList(),
            finished = plays.count { it.finished },
            skipped = plays.count { it.skipped },
            staying = List(21) { step -> if (reached.isEmpty()) 0f else reached.count { it >= step / 20f }.toFloat() / reached.size },
            pairs =
                ordered
                    .groupBy { it.device }
                    .values
                    .flatMap { own -> own.zipWithNext() }
                    .filter { (a, b) -> a.song.id != b.song.id && b.start - a.end in -MINUTE..PAIR_GAP && !a.skipped && !b.skipped }
                    .groupBy { (a, b) -> a.song.id to b.song.id }
                    .values
                    .filter { it.size >= 2 }
                    .map { SongPair(it.last().first.song, it.last().second.song, it.size) }
                    .sortedByDescending { it.times },
            sessions = sessions(plays),
            pickedShare = if (known == 0) 0f else plays.count { it.startReason == PlayReason.PICKED }.toFloat() / known,
            repeats = plays.count { it.startReason == PlayReason.REPEAT },
            pauses = plays.sumOf { it.pauses },
            seeks = plays.sumOf { it.seeks.size },
            shuffled = plays.count { it.shuffle == true },
            discoveries = songs.filter { firstPlays.getValue(it.song.id) in fromDay..toDay },
        )
    }

    fun lifetime(
        all: List<PlayRecord>,
        today: Long,
    ): LifetimeReport {
        val songs = songs(all)
        val dayMs = all.groupBy { it.day }.mapValues { (_, own) -> own.sumOf { it.playedMs } }
        val days = dayMs.keys.sorted()
        var best = 0
        var bestFrom: Long? = null
        var run = 0
        var previous = Long.MIN_VALUE
        for (day in days) {
            run = if (previous != Long.MIN_VALUE && day == previous + 1) run + 1 else 1
            if (run > best) {
                best = run
                bestFrom = day - run + 1
            }
            previous = day
        }
        var current = 0
        // A day that has not had music yet does not break the streak until it is over.
        var day = if (today in dayMs) today else today - 1
        while (day in dayMs) {
            current++
            day--
        }
        val week = all.filter { it.day > today - 7 }.groupingBy { it.song.id }.eachCount()
        val weekBefore = all.filter { it.day in (today - 13)..(today - 7) }.groupingBy { it.song.id }.eachCount()
        return LifetimeReport(
            dayMs = dayMs,
            longestStreak = best,
            streakFrom = bestFrom,
            currentStreak = current,
            forgotten = songs.filter { it.plays >= 5 && it.finished * 2 >= it.plays && it.last.day < today - 30 },
            neverSkipped = songs.filter { it.plays >= 5 && it.skipped == 0 }.sortedByDescending { it.plays },
            rising =
                songs
                    .filter { (week[it.song.id] ?: 0) >= 3 && (week[it.song.id] ?: 0) > (weekBefore[it.song.id] ?: 0) }
                    .sortedByDescending { (week[it.song.id] ?: 0) - (weekBefore[it.song.id] ?: 0) },
            obsession = obsession(all),
            busiestDay = all.groupingBy { it.day }.eachCount().maxByOrNull { it.value }?.toPair(),
            sameSongInADay =
                all
                    .groupBy { it.song.id to it.day }
                    .values
                    .maxByOrNull { it.size }
                    ?.takeIf { it.size >= 2 }
                    ?.let { Triple(it.last().song, it.size, it.last().day) },
            // A night runs until six, so 4 am counts as later than 11 pm.
            latestNight = all.filter { it.hour < 6 || it.hour >= 20 }.maxByOrNull { (it.localStart - 6 * HOUR).mod(DAY_MS) },
            fastestSkip = all.filter { it.skipped && it.playedMs > 0 }.minByOrNull { it.playedMs },
            longestSession = sessions(all).maxByOrNull { it.ms },
            hotMoment = songs.take(40).mapNotNull { stat -> hotMoment(stat.song, all) }.maxByOrNull { it.times },
            totalPlays = all.size,
            nextMilestone = milestone(all.size),
        )
    }

    private fun milestone(plays: Int): Int {
        val steps = listOf(10, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000, 25_000, 50_000, 100_000)
        return steps.firstOrNull { it > plays } ?: ((plays / 100_000 + 1) * 100_000)
    }

    /** The most plays one song had within four days, once that is at least eight. */
    private fun obsession(all: List<PlayRecord>): Obsession? =
        all
            .groupBy { it.song.id }
            .values
            .mapNotNull { own ->
                val days = own.map { it.day }.sorted()
                var from = 0
                var best: Obsession? = null
                days.forEachIndexed { to, day ->
                    while (day - days[from] > 3) from++
                    val count = to - from + 1
                    if (count >= 8 && count > (best?.plays ?: 0)) best = Obsession(own.last().song, count, days[from], day)
                }
                best
            }.maxByOrNull { it.plays }

    /** How often each part of the song was heard. Empty until the song has a play with a known length. */
    fun heat(
        songId: String,
        all: List<PlayRecord>,
    ): List<Int> {
        val own = all.filter { it.song.id == songId }
        val length = own.maxByOrNull { it.start }?.song?.durationMs?.takeIf { it > 0 } ?: return emptyList()
        val counts = IntArray(HEAT_BUCKETS)
        own.forEach { play ->
            play.heard.forEach { part ->
                // A bucket counts once its middle was heard, so touching an edge adds nothing.
                for (bucket in 0 until HEAT_BUCKETS) {
                    val middle = (bucket * 2L + 1) * length / (HEAT_BUCKETS * 2)
                    if (middle in part.from until part.to) counts[bucket]++
                }
            }
        }
        return if (counts.all { it == 0 }) emptyList() else counts.toList()
    }

    /** The part heard clearly more often than the rest of the song. */
    fun hotMoment(
        song: PlayedSong,
        all: List<PlayRecord>,
    ): HotMoment? {
        val heat = heat(song.id, all)
        val top = heat.maxOrNull() ?: return null
        if (top < 3 || top < heat.average() * 1.25) return null
        val length = all.filter { it.song.id == song.id }.maxBy { it.start }.song.durationMs ?: return null
        return HotMoment(song, heat.indexOf(top) * length / HEAT_BUCKETS, top)
    }

    /** Songs this listener tends to finish around [hour], best first. */
    fun setlist(
        all: List<PlayRecord>,
        hour: Int,
        limit: Int = 25,
    ): List<PlayedSong> =
        all
            .groupBy { it.song.id }
            .values
            .mapNotNull { own ->
                val near = own.filter { minOf((it.hour - hour).mod(24), (hour - it.hour).mod(24)) <= 2 }
                val score = near.count { it.finished } * 3 + own.count { it.finished } - own.count { it.skipped } * 2
                if (score <= 0) null else own.maxBy { it.start }.song to score
            }.sortedWith(compareByDescending<Pair<PlayedSong, Int>> { it.second }.thenBy { it.first.title })
            .take(limit)
            .map { it.first }

    /** The song another device left unfinished within the last twelve hours, unless this one played since. */
    fun handoff(
        all: List<PlayRecord>,
        thisDevice: String,
        nowMs: Long,
    ): PlayRecord? {
        val last = all.maxByOrNull { it.end } ?: return null
        val left = last.endReason in listOf(PlayReason.CLOSED, PlayReason.STOPPED, PlayReason.INTERRUPTED)
        return last.takeIf { it.device != thisDevice && left && !it.finished && (it.endPos ?: 0) > 10_000 && nowMs - it.end < 12 * HOUR }
    }

    data class CivilDate(
        val year: Int,
        val month: Int,
        val day: Int,
    )

    /** Days since 1970 to a calendar date. */
    fun date(epochDay: Long): CivilDate {
        val z = epochDay + 719_468
        val era = z.floorDiv(146_097L)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val month = if (mp < 10) mp + 3 else mp - 9
        return CivilDate((yoe + era * 400 + if (month <= 2) 1 else 0).toInt(), month.toInt(), (doy - (153 * mp + 2) / 5 + 1).toInt())
    }

    private fun monthIndex(day: Long): Long = date(day).let { it.year * 12L + it.month }
}
