/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import com.metrolist.shared.encore.by
import com.metrolist.shared.encore.PlayedArtist
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.metrolist.shared.encore.DeepReport
import com.metrolist.shared.encore.EncoreDeep
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.LifetimeReport
import com.metrolist.shared.encore.ListeningReport
import com.metrolist.shared.encore.Milestone
import com.metrolist.shared.encore.NamedStat
import com.metrolist.shared.encore.PlayReason
import com.metrolist.shared.encore.PlayRecord
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.SongStat
import com.metrolist.shared.encore.TimeBar
import com.metrolist.shared.encore.artist
import com.metrolist.shared.encore.day
import com.metrolist.shared.encore.finished
import com.metrolist.shared.encore.hour
import com.metrolist.shared.encore.onPhone
import com.metrolist.shared.encore.reached
import com.metrolist.shared.encore.skipped
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.ui.playback.LocalPlaybackController

private const val MORE = 25

/** The period in numbers, each with how far it moved from the period before. */
@Composable
internal fun Numbers(
    now: ListeningReport,
    before: ListeningReport,
    deep: DeepReport,
    life: LifetimeReport,
    wide: Boolean,
) {
    fun change(
        value: Long,
        old: Long,
    ): String? =
        when {
            before.plays == 0 || old == 0L -> null
            value == old -> "Same as before"
            else -> "${percent(kotlin.math.abs(value - old).toFloat() / old)} ${if (value > old) "up" else "down"}"
        }

    val perDay = if (deep.activeDays == 0) 0 else now.ms / deep.activeDays
    val tiles =
        listOf(
            Triple("Listened", duration(now.ms), change(now.ms, before.ms)),
            Triple("Plays", now.plays.toString(), change(now.plays.toLong(), before.plays.toLong())),
            Triple("Songs", now.songs.size.toString(), change(now.songs.size.toLong(), before.songs.size.toLong())),
            Triple("Artists", now.artists.size.toString(), change(now.artists.size.toLong(), before.artists.size.toLong())),
            Triple("Albums", deep.albums.size.toString(), change(deep.albums.size.toLong(), before.albums.size.toLong())),
            Triple("Days with music", deep.activeDays.toString(), "${duration(perDay)} on such a day"),
            Triple("New songs", now.discoveries.size.toString(), "${count(deep.newArtists, "new artist")}"),
            Triple("Heard to the end", percent(ratio(now.finished, now.plays)), "${count(now.skipped, "skip")}"),
            Triple("Sessions", now.sessions.size.toString(), deep.sessions.firstOrNull()?.let { "Longest ${duration(it.ms)}" }),
            Triple("Replayed", duration(deep.replayedMs), "Parts heard again"),
            Triple("On pause", duration(deep.pausedMs), count(now.pauses, "pause")),
            Triple("Streak", count(life.currentStreak, "day"), "Best ${count(life.longestStreak, "day")}"),
        )
    EncoreCard("The numbers", if (before.plays == 0) "This period" else "This period, compared with the one before it", Modifier.fillMaxWidth()) {
        tiles.chunked(if (wide) 4 else 2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (name, value, note) ->
                    Column(Modifier.weight(1f).background(EncoreColors.Raised, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft, maxLines = 1)
                        Text(value, style = if (wide) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(note.orEmpty(), style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

internal fun ratio(
    part: Int,
    whole: Int,
): Float = if (whole == 0) 0f else part.toFloat() / whole

private fun name(bar: TimeBar): String =
    when {
        bar.hour != null -> hourName(bar.hour)
        bar.fromDay == bar.toDay -> dayName(bar.fromDay)
        bar.toDay - bar.fromDay < 7 -> "${dayName(bar.fromDay)} to ${dayName(bar.toDay)}"
        else -> EncoreStats.date(bar.fromDay).let { "${monthName(it.month)} ${it.year}" }
    }

@Composable
internal fun TimelineCard(
    bars: List<TimeBar>,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    if (bars.isEmpty()) return
    val best = bars.maxBy { it.ms }
    val top = best.ms.coerceAtLeast(1)
    var shown by remember(bars) { mutableStateOf<Int?>(null) }
    val step =
        when {
            bars[0].hour != null -> "Each hour"
            bars.last().fromDay == bars.last().toDay -> "Each day"
            bars.size > 1 && bars[bars.size / 2].let { it.toDay - it.fromDay } < 7 -> "Each week"
            else -> "Each month"
        }
    EncoreCard("Listening over time", "$step. The most was ${duration(best.ms)}, ${name(best)}.", modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .semantics { contentDescription = "Listening over time, most ${duration(best.ms)}" }
                .inspect { point, area -> shown = point?.let { (it.x / area.width * bars.size).toInt().coerceIn(bars.indices) } },
        ) {
            for (line in 0..2) drawLine(EncoreColors.Line, Offset(0f, size.height * line / 2), Offset(size.width, size.height * line / 2), 1.dp.toPx())
            val slot = size.width / bars.size
            val gap = (slot * 0.18f).coerceAtMost(6.dp.toPx())
            bars.forEachIndexed { index, bar ->
                if (bar.ms <= 0) return@forEachIndexed
                val tall = (size.height * bar.ms / top).coerceAtLeast(3f)
                val color = if (shown == index) EncoreColors.Tungsten else EncoreColors.Phone
                drawRoundRect(color, Offset(index * slot + gap / 2, size.height - tall), Size(slot - gap, tall), CornerRadius(4.dp.toPx()))
            }
        }
        Axis(name(bars.first()), name(bars.last()))
        val bar = shown?.let { bars[it] }
        Caption(if (bar == null) "Touch or point at a bar to read it" else "${name(bar)}: ${duration(bar.ms)}, ${count(bar.plays, "play")}")
    }
}

/** Every hour of the week, brighter where more music played. */
@Composable
internal fun WeekGridCard(
    week: List<Long>,
    modifier: Modifier,
) {
    val top = week.max().coerceAtLeast(1)
    var shown by remember(week) { mutableStateOf<Int?>(null) }
    val best = week.indexOf(week.max())
    val names = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    fun slot(index: Int) = "${names[index / 24]}, ${hourName(index % 24)}"
    EncoreCard("Your week, hour by hour", "Your strongest hour is ${slot(best)}", modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(32.dp).height(210.dp)) {
                names.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { Text(it.take(3), style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1) } }
            }
            Canvas(
                Modifier
                    .weight(1f)
                    .height(210.dp)
                    .semantics { contentDescription = "Listening for each hour of the week. Strongest ${slot(best)}." }
                    .inspect { point, area ->
                        shown = point?.let { (it.y / area.height * 7).toInt().coerceIn(0, 6) * 24 + (it.x / area.width * 24).toInt().coerceIn(0, 23) }
                    },
            ) {
                val wide = size.width / 24
                val tall = size.height / 7
                val gap = 2.dp.toPx()
                week.forEachIndexed { index, ms ->
                    val level = if (ms == 0L) 0 else 1 + (ms * 3.99f / top).toInt().coerceIn(0, 3)
                    val color = if (shown == index) EncoreColors.Tungsten else EncoreColors.Heat[level]
                    drawRoundRect(color, Offset(index % 24 * wide + gap / 2, index / 24 * tall + gap / 2), Size(wide - gap, tall - gap), CornerRadius(3.dp.toPx()))
                }
            }
        }
        Box(Modifier.padding(start = 40.dp)) { Axis("Midnight", "6 am", "Noon", "6 pm", "11 pm") }
        Caption((shown ?: best).let { "${slot(it)}: ${duration(week[it])}" })
    }
}

@Composable
internal fun SkipHoursCard(
    deep: DeepReport,
    modifier: Modifier,
) {
    var shown by remember(deep) { mutableStateOf<Int?>(null) }
    val known = deep.skipHours.withIndex().filter { it.value != null }
    EncoreCard("When you are picky", "Share of plays you skip at each hour", modifier) {
        if (known.isEmpty()) {
            Text("An hour needs three plays before it can say something.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
            return@EncoreCard
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .semantics { contentDescription = "Share of plays skipped for each hour" }
                .inspect { point, area -> shown = point?.let { (it.x / area.width * 24).toInt().coerceIn(0, 23) } },
        ) {
            for (line in 0..2) drawLine(EncoreColors.Line, Offset(0f, size.height * line / 2), Offset(size.width, size.height * line / 2), 1.dp.toPx())
            val slot = size.width / 24
            val gap = 3.dp.toPx()
            deep.skipHours.forEachIndexed { hour, share ->
                if (share == null) return@forEachIndexed
                val tall = (size.height * share).coerceAtLeast(3f)
                drawRoundRect(if (shown == hour) EncoreColors.Tungsten else EncoreColors.Phone, Offset(hour * slot + gap / 2, size.height - tall), Size(slot - gap, tall), CornerRadius(4.dp.toPx()))
            }
        }
        Axis("Midnight", "6 am", "Noon", "6 pm", "11 pm")
        val picky = known.maxBy { it.value!! }
        val hour = shown ?: picky.index
        Caption("${hourName(hour)}: " + (deep.skipHours[hour]?.let { "${percent(it)} skipped" } ?: "too few plays to say"))
    }
}

/** Named parts of a whole, largest first unless [sorted] is off. */
@Composable
internal fun ShareCard(
    title: String,
    subtitle: String,
    parts: List<Pair<String, Long>>,
    modifier: Modifier,
    sorted: Boolean = true,
    value: (Long) -> String = { it.toString() },
) {
    val total = parts.sumOf { it.second }
    EncoreCard(title, subtitle, modifier) {
        if (total == 0L) Text("Nothing to show for this period.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        (if (sorted) parts.sortedByDescending { it.second } else parts).filter { it.second > 0 }.take(8).forEach { (name, amount) ->
            RankRow(name, null, "${percent(amount.toFloat() / total)}, ${value(amount)}", amount.toFloat() / total)
        }
    }
}

@Composable
private fun RankRow(
    name: String,
    by: String?,
    value: String,
    share: Float,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft, maxLines = 1)
        }
        by?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Bar(share)
    }
}

private enum class SongOrder(
    val label: String,
) {
    TIME("Time"),
    PLAYS("Plays"),
    FINISHED("Most finished"),
    SKIPPED("Most skipped"),
    RECENT("Last played"),
    OLDEST("Known longest"),
}

/** Every song of the period, in the order the listener asks for. */
@Composable
internal fun SongRanking(now: ListeningReport) {
    val controller = LocalPlaybackController.current
    var order by rememberSaveable { mutableStateOf(SongOrder.TIME) }
    var limit by rememberSaveable { mutableIntStateOf(MORE) }
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    val songs =
        remember(now, order) {
            when (order) {
                SongOrder.TIME -> now.songs
                SongOrder.PLAYS -> now.songs.sortedByDescending { it.plays }
                SongOrder.FINISHED -> now.songs.filter { it.finished > 0 }.sortedByDescending { it.finished }
                SongOrder.SKIPPED -> now.songs.filter { it.skipped > 0 }.sortedByDescending { it.skipped }
                SongOrder.RECENT -> now.songs.sortedByDescending { it.last.start }
                SongOrder.OLDEST -> now.songs.sortedBy { it.first.start }
            }
        }

    fun amount(stat: SongStat): Long =
        when (order) {
            SongOrder.PLAYS -> stat.plays.toLong()
            SongOrder.FINISHED -> stat.finished.toLong()
            SongOrder.SKIPPED -> stat.skipped.toLong()
            else -> stat.ms
        }

    fun words(stat: SongStat): String =
        when (order) {
            SongOrder.TIME -> "${duration(stat.ms)}, ${count(stat.plays, "play")}"
            SongOrder.PLAYS -> count(stat.plays, "play")
            SongOrder.FINISHED -> "${stat.finished} of ${count(stat.plays, "play")}"
            SongOrder.SKIPPED -> "${stat.skipped} of ${count(stat.plays, "play")}"
            SongOrder.RECENT -> dayName(stat.last.day)
            SongOrder.OLDEST -> "Since ${dayName(stat.first.day)}"
        }
    EncoreCard("All your songs", "${count(now.songs.size, "song")}. Select one to see its story.", Modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SongOrder.entries.forEach { Chip(it.label, it == order) { order = it } }
        }
        if (songs.isEmpty()) Text("No song fits this yet.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        val top = songs.maxOfOrNull(::amount)?.coerceAtLeast(1) ?: 1
        songs.take(limit).forEachIndexed { index, stat ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", Modifier.width(40.dp), style = MaterialTheme.typography.titleMedium, color = EncoreColors.Soft, maxLines = 1)
                SongRow(stat.song, words(stat), amount(stat).toFloat() / top) { open = stat.song }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (songs.isNotEmpty()) Play("Play in this order") { controller.playQueue(songs.take(100).map { it.song.toSongItem() }, queueTitle = "Encore: ${order.label}") }
            if (songs.size > limit) Chip("Show ${minOf(MORE, songs.size - limit)} more", false) { limit += MORE }
        }
    }
}

@Composable
internal fun ArtistRanking(
    now: ListeningReport,
    modifier: Modifier,
) {
    var byPlays by rememberSaveable { mutableStateOf(false) }
    var limit by rememberSaveable { mutableIntStateOf(10) }
    var open by remember { mutableStateOf<String?>(null) }
    open?.let { name -> ArtistDialog(name) { open = null } }
    val artists = remember(now, byPlays) { if (byPlays) now.artists.sortedByDescending { it.plays } else now.artists }
    EncoreCard("All your artists", "${count(now.artists.size, "artist")}. Select one to see your history together.", modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Time", !byPlays) { byPlays = false }
            Chip("Plays", byPlays) { byPlays = true }
        }
        val top = artists.maxOfOrNull { if (byPlays) it.plays.toLong() else it.ms }?.coerceAtLeast(1) ?: 1
        artists.take(limit).forEach { artist ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = artist.name },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EncoreArt(artist.art, Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)))
                RankRow(artist.name, null, "${count(artist.plays, "play")}, ${duration(artist.ms)}", (if (byPlays) artist.plays.toLong() else artist.ms).toFloat() / top)
            }
        }
        if (artists.size > limit) Chip("Show ${minOf(MORE, artists.size - limit)} more", false) { limit += MORE }
    }
}

@Composable
internal fun NamedCard(
    title: String,
    subtitle: String,
    stats: List<NamedStat>,
    modifier: Modifier,
    showBy: Boolean,
) {
    val controller = LocalPlaybackController.current
    var limit by rememberSaveable(title) { mutableIntStateOf(8) }
    EncoreCard(title, subtitle, modifier) {
        if (stats.isEmpty()) Text("Nothing to show for this period.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        val top = stats.firstOrNull()?.ms?.coerceAtLeast(1) ?: 1
        stats.take(limit).forEach { stat ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { controller.playQueue(stat.songs.map { it.toSongItem() }, queueTitle = stat.name) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EncoreArt(stat.art, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                RankRow(stat.name, stat.by.takeIf { showBy }, "${count(stat.plays, "play")}, ${duration(stat.ms)}", stat.ms.toFloat() / top)
            }
        }
        if (stats.size > limit) Chip("Show ${minOf(MORE, stats.size - limit)} more", false) { limit += MORE }
    }
}

@Composable
internal fun FocusCard(
    now: ListeningReport,
    deep: DeepReport,
    modifier: Modifier,
) {
    val total = now.ms.coerceAtLeast(1)
    EncoreCard("How wide you listen", "A few favourites, or a bit of everything", modifier) {
        now.artists.firstOrNull()?.let { Fact("Top artist", "${it.name}, ${percent(it.ms.toFloat() / total)} of the time") }
        now.songs.firstOrNull()?.let { Fact("Top song", "${it.song.title}, ${percent(it.ms.toFloat() / total)}") }
        Fact("Your five biggest artists", percent(now.artists.take(5).sumOf { it.ms }.toFloat() / total))
        Fact("Half your time goes to", count(deep.halfArtists, "artist"))
        Fact("Songs per artist", ratio(now.songs.size, now.artists.size).let { "${(it * 10 + 0.5f).toInt() / 10f}" })
        Fact("Songs played only once", "${deep.oncePlayed} of ${now.songs.size}")
        Fact("Plays of songs new to you", percent(ratio(deep.newSongPlays, now.plays)))
        Fact("Artists new to you", deep.newArtists.toString())
    }
}

@Composable
internal fun DayPartsCard(
    deep: DeepReport,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    EncoreCard("A song for every part of the day", "What you play most in each", modifier) {
        val total = deep.dayParts.sumOf { it.ms }.coerceAtLeast(1)
        deep.dayParts.forEach { part ->
            Text("${part.name}, ${percent(part.ms.toFloat() / total)} of your listening", style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft)
            val top = part.top
            if (top == null) {
                Text("No music at this time yet.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
            } else {
                SongRow(top.song, count(top.plays, "play"), null) { open = top.song }
            }
        }
    }
}

@Composable
internal fun ReplayedCard(
    deep: DeepReport,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    EncoreCard("Parts you went back for", "Song time heard again within one play", modifier) {
        if (deep.replayed.isEmpty()) Text("Jump back to a part you love and the song appears here.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        val top = deep.replayed.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
        deep.replayed.take(8).forEach { (song, ms) -> SongRow(song, duration(ms), ms.toFloat() / top) { open = song } }
    }
}

@Composable
internal fun SessionsCard(
    deep: DeepReport,
    modifier: Modifier,
) {
    var limit by rememberSaveable { mutableIntStateOf(8) }
    EncoreCard("Longest sittings", "Music with no break over half an hour", modifier) {
        val top = deep.sessions.firstOrNull()?.ms?.coerceAtLeast(1) ?: 1
        deep.sessions.take(limit).forEach {
            RankRow("${dayName(it.start.day)}, from ${clockTime(it.start)}", "Opened with ${it.start.song.title}", "${duration(it.ms)}, ${count(it.plays, "play")}", it.ms.toFloat() / top)
        }
        if (deep.sessions.size > limit) Chip("Show more", false) { limit += MORE }
    }
}

private fun startWords(reason: PlayReason): String =
    when (reason) {
        PlayReason.PICKED -> "You picked it"
        PlayReason.AUTO -> "It came up next"
        PlayReason.NEXT -> "You skipped to it"
        PlayReason.PREVIOUS -> "You went back to it"
        PlayReason.REPEAT -> "It repeated"
        else -> "Not known"
    }

private fun endWords(reason: PlayReason): String =
    when (reason) {
        PlayReason.FINISHED -> "Heard to the end"
        PlayReason.NEXT -> "Skipped"
        PlayReason.PREVIOUS -> "You went back"
        PlayReason.PICKED -> "You picked another song"
        PlayReason.STOPPED, PlayReason.CLOSED -> "You stopped the music"
        PlayReason.INTERRUPTED -> "Cut off"
        else -> "Not known"
    }

@Composable
internal fun StartsCard(
    deep: DeepReport,
    modifier: Modifier,
) = ShareCard("How songs start", "Who chose the music", words(deep.starts, ::startWords), modifier) { count(it.toInt(), "play") }

@Composable
internal fun EndsCard(
    deep: DeepReport,
    modifier: Modifier,
) = ShareCard("How songs end", "What happened to each play", words(deep.ends, ::endWords), modifier) { count(it.toInt(), "play") }

private fun words(
    counts: Map<PlayReason, Int>,
    word: (PlayReason) -> String,
) = counts.entries.groupBy { word(it.key) }.map { (name, own) -> name to own.sumOf { it.value }.toLong() }

@Composable
internal fun HabitsCard(
    now: ListeningReport,
    deep: DeepReport,
    modifier: Modifier,
) {
    EncoreCard("Small habits", "Things only your own player can know", modifier) {
        deep.skipAtMs?.let { Fact("A skip usually comes after", duration(it)) }
        Fact("Pauses for every ten songs", "${(ratio(now.pauses, now.plays) * 100 + 0.5f).toInt() / 10f}")
        Fact("Time on pause", duration(deep.pausedMs))
        deep.longestPause?.let { Fact("Longest pause", "${duration(it.pausedMs)}, in ${it.song.title}") }
        Fact("Jumps inside a song", now.seeks.toString())
        Fact("Song parts heard again", duration(deep.replayedMs))
        deep.phoneVolume?.let { Fact("Usual volume on the phone", percent(it)) }
        deep.pcVolume?.let { Fact("Usual volume on the PC", percent(it)) }
        Fact("Played faster or slower", count(deep.fast, "play"))
    }
}

/** One line of the diary: what played, when, where and how it went. */
@Composable
internal fun DiaryRow(
    play: PlayRecord,
    onOpen: (PlayedSong) -> Unit,
) {
    val heard = play.reached?.let { if (play.finished) "Heard to the end" else "${endWords(play.endReason)} at ${percent(it)}" } ?: endWords(play.endReason)
    val details =
        listOfNotNull(
            heard,
            startWords(play.startReason).takeIf { play.startReason != PlayReason.UNKNOWN },
            play.pauses.takeIf { it > 0 }?.let { count(it, "pause") },
            play.seeks.size.takeIf { it > 0 }?.let { count(it, "jump") },
            play.queueTitle?.takeIf { it.isNotBlank() }?.let { "From $it" },
        )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(EncoreColors.Card).clickable { onOpen(play.song) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        EncoreArt(play.song.art, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f)) {
            Text(play.song.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(play.artist, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(details.joinToString(". "), style = MaterialTheme.typography.bodySmall, color = if (play.skipped) EncoreColors.Tungsten else EncoreColors.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(clockTime(play), style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Ink, maxLines = 1)
            Text("${duration(play.playedMs)}, ${if (play.onPhone) "phone" else "PC"}", style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1)
        }
    }
}

@Composable
internal fun MilestonesCard(
    milestones: List<Milestone>,
    modifier: Modifier,
) {
    EncoreCard("Milestones", "All time, phone and PC", modifier) {
        milestones.forEach { step ->
            RankRow(step.name, step.reached?.let { (value, day) -> "Reached $value on ${dayName(day)}" } ?: "The first step is ${step.next}", "${step.now} of ${step.next}", step.progress)
        }
    }
}

@Composable
internal fun OnThisDayCard(
    days: List<Pair<Long, List<SongStat>>>,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    EncoreCard("On this day", "What you played on this date before", modifier) {
        if (days.isEmpty()) Text("Come back next month. Today is being remembered.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        days.forEach { (day, songs) ->
            Text("${dayName(day)} ${EncoreStats.date(day).year}", style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft)
            songs.forEach { stat -> SongRow(stat.song, count(stat.plays, "play"), null) { open = stat.song } }
        }
    }
}

/** Where this year is heading at the pace so far. */
@Composable
internal fun PaceCard(
    all: List<PlayRecord>,
    today: Long,
    modifier: Modifier,
) {
    val year = EncoreStats.date(today).year
    val own = remember(all, year) { all.filter { EncoreStats.date(it.day).year == year } }
    if (own.isEmpty()) return
    val firstDay = generateSequence(today) { it - 1 }.first { EncoreStats.date(it - 1).year != year }
    val since = maxOf(firstDay, own.minOf { it.day })
    val days = today - since + 1
    val left = 365 - (today - firstDay + 1)
    val ms = own.sumOf { it.playedMs }
    EncoreCard("$year so far", "Counted since ${dayName(since)}", modifier) {
        Fact("Time listened", duration(ms))
        Fact("Plays", own.size.toString())
        Fact("Average for each day", duration(ms / days))
        Fact("That is", "${(ms / 8_640_000f + 0.5f).toInt() / 10f} full days of music")
        if (left > 0 && days >= 7) Fact("On course for", "${duration(ms + ms / days * left)} by the end of the year")
        EncoreStats.songs(own).firstOrNull()?.let { Fact("Song of the year", it.song.title) }
        own.filter { it.artist.isNotBlank() }.groupBy { it.artist }.maxByOrNull { (_, plays) -> plays.sumOf { it.playedMs } }?.let { Fact("Artist of the year", it.key) }
    }
}

/** Everything between the listener and one artist. */
@Composable
internal fun ArtistDialog(
    name: String,
    id: String? = null,
    linkToPage: Boolean = true,
    onDismiss: () -> Unit,
) {
    val controller = LocalPlaybackController.current
    val all by EncoreStore.plays.collectAsState()
    val artistId = remember(all, name, id) { id ?: all.firstNotNullOfOrNull { play -> play.song.artists.firstOrNull { it.name == name }?.id } }
    val own = remember(all, name, artistId) { all.by(artistId, name).sortedBy { it.start } }
    if (own.isEmpty()) return
    val today = remember { today() }
    val songs = remember(own) { EncoreStats.songs(own) }
    val bars = remember(own) { EncoreDeep.timeline(own, today - 364, today) }
    val rank = remember(all, name) { all.groupBy { it.artist }.entries.sortedByDescending { (_, plays) -> plays.sumOf { it.playedMs } }.indexOfFirst { it.key == name } + 1 }
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(EncoreColors.Card)
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                EncoreArt(own.last().song.art, Modifier.size(96.dp).clip(RoundedCornerShape(48.dp)))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.headlineSmall, color = EncoreColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${count(own.size, "play")}, ${duration(own.sumOf { it.playedMs })}", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Soft)
                }
            }
            if (linkToPage) artistId?.let { AboutArtist(PlayedArtist(name, it), onDismiss) }
            if (rank > 0) Fact("Rank by time", "Number $rank")
            Fact("First heard", "${dayName(own.first().day)}, with ${own.first().song.title}")
            Fact("Last heard", dayName(own.last().day))
            Fact("Different songs", songs.size.toString())
            Fact("Heard to the end", percent(ratio(own.count { it.finished }, own.size)))
            Fact("Usual hour", hourName(own.groupingBy { it.hour }.eachCount().maxBy { it.value }.key))
            own.groupingBy { it.day }.eachCount().maxBy { it.value }.let { Fact("Best day", "${count(it.value, "play")}, ${dayName(it.key)}") }
            TimelineCard(bars)
            songs.take(10).forEach { stat -> SongRow(stat.song, "${count(stat.plays, "play")}, ${duration(stat.ms)}", stat.ms.toFloat() / songs.first().ms.coerceAtLeast(1)) { open = stat.song } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Play("Play your favourites") { controller.playQueue(songs.map { it.song.toSongItem() }, queueTitle = name) }
                Chip("Close", false, onDismiss)
            }
        }
    }
}
