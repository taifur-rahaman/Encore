/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.db.localUtcOffsetMinutes
import com.metrolist.shared.encore.DAY_MS
import com.metrolist.shared.encore.DeepReport
import com.metrolist.shared.encore.EncoreDeep
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.EncoreDeviceNames
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.LifetimeReport
import com.metrolist.shared.encore.ListeningReport
import com.metrolist.shared.encore.Milestone
import com.metrolist.shared.encore.PlayRecord
import com.metrolist.shared.encore.PlayedArtist
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.SongStat
import com.metrolist.shared.encore.day
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.ui.navigation.ContentMaxWidth
import com.metrolist.shared.ui.playback.LocalPlaybackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Clock

private enum class Period(
    val label: String,
    val days: Long,
) {
    DAY("Today", 1),
    WEEK("7 days", 7),
    MONTH("30 days", 30),
    QUARTER("90 days", 90),
    YEAR("Year", 365),
    ALL("All time", 100_000),
}

private enum class Chapter(
    val label: String,
) {
    OVERVIEW("Overview"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    TIME("Time"),
    HABITS("Habits"),
    DIARY("Diary"),
    RECORDS("Records"),
}

private class Reports(
    val deep: DeepReport,
    val milestones: List<Milestone>,
    val thisDay: List<Pair<Long, List<SongStat>>>,
    val now: ListeningReport,
    val before: ListeningReport,
    val life: LifetimeReport,
    val monthTotals: List<Long>,
)

internal fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

internal fun today(): Long = nowMs().let { (it + localUtcOffsetMinutes(it) * 60_000L).floorDiv(DAY_MS) }

/** Whether a row has room for its figures beside the name. Without it they go underneath. */
internal val LocalWide = staticCompositionLocalOf { false }

@Composable
fun EncoreStatsScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 24.dp,
    onBack: (() -> Unit)? = null,
    onOpenClassic: (() -> Unit)? = null,
    startChapter: Int = 0,
) {
    val plays by EncoreStore.plays.collectAsState()
    val sync by EncoreStore.sync.collectAsState()
    var chapter by rememberSaveable { mutableStateOf(Chapter.entries[startChapter]) }
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var diaryLimit by rememberSaveable { mutableIntStateOf(60) }
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    var device by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val today = remember(plays) { today() }
    val reports by produceState<Reports?>(null, plays, period, device, today) {
        value =
            withContext(Dispatchers.Default) {
                val from = today - period.days + 1
                Reports(
                    EncoreDeep.report(plays, from, today, device),
                    EncoreDeep.milestones(plays),
                    EncoreDeep.onThisDay(plays, today),
                    EncoreStats.report(plays, from, today, today, device),
                    EncoreStats.report(plays, from - period.days, from - 1, today, device),
                    EncoreStats.lifetime(plays, today),
                    monthTotals(plays, today),
                )
            }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(EncoreColors.Ground),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            // Very wide windows keep the page readable by centring it.
            val edge = if (wide) maxOf(28.dp, (maxWidth - ContentMaxWidth) / 2) else 14.dp
            CompositionLocalProvider(LocalWide provides wide) {
            LazyColumn(
                Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(start = edge, end = edge, top = 14.dp, bottom = bottomPadding + 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "chapters") {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        Chapter.entries.forEach { ChapterTab(it.label, it == chapter) { chapter = it } }
                    }
                }
                item(key = "filters") {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        onBack?.let { Chip("Back", false, it) }
                        Period.entries.forEach { Chip(it.label, it == period) { period = it } }
                        Chip("Phone", device == true) { device = if (device == true) null else true }
                        Chip("PC", device == false) { device = if (device == false) null else false }
                        onOpenClassic?.let { Chip("Song history", false, it) }
                    }
                }
                val pick = EncoreStore.pickFolder
                if (sync.folder == null && pick != null) {
                    item(key = "connect") {
                        ConnectCard(pick)
                    }
                }
                val ready = reports ?: return@LazyColumn
                if (chapter == Chapter.OVERVIEW) item(key = "hero") { Hero(ready.now, ready.before, period, wide) }
                if (chapter == Chapter.OVERVIEW) item(key = "week") { WeekInStats(today) }
                if (ready.now.plays == 0 && chapter != Chapter.OVERVIEW && chapter != Chapter.RECORDS) {
                    item(key = "nothing") {
                        EncoreCard("No plays in this period", "Choose a longer period above, or play something. It shows up here as soon as it ends.", Modifier.fillMaxWidth()) {}
                    }
                } else {
                    when (chapter) {
                        Chapter.OVERVIEW -> if (ready.now.plays > 0) overview(ready, today, wide)
                        Chapter.SONGS -> songs(ready, wide)
                        Chapter.ARTISTS -> artists(ready, today, wide)
                        Chapter.TIME -> time(ready, today, wide)
                        Chapter.HABITS -> habits(ready, wide)
                        Chapter.DIARY -> diary(ready.deep.diary, diaryLimit, { diaryLimit += 60 }) { open = it }
                        Chapter.RECORDS -> records(ready, plays, today, wide)
                    }
                }
                if (chapter == Chapter.OVERVIEW) {
                    item(key = "youtube") { YouTubeCard(today - period.days + 1) }
                    item(key = "devices") { DevicesCard(ready.now) }
                }
            }
            }
        }
    }
}

private fun monthTotals(
    plays: List<PlayRecord>,
    today: Long,
): List<Long> {
    val current = EncoreStats.date(today).let { it.year * 12 + it.month }
    val totals = LongArray(12)
    plays.forEach { play ->
        val back = current - EncoreStats.date(play.day).let { it.year * 12 + it.month }
        if (back in 0..11) totals[11 - back] += play.playedMs
    }
    return totals.toList()
}

private fun LazyListScope.overview(
    reports: Reports,
    today: Long,
    wide: Boolean,
) {
    val now = reports.now
    item(key = "numbers") { Numbers(now, reports.before, reports.deep, reports.life, wide) }
    item(key = "timeline") { TimelineCard(reports.deep.timeline) }
    pair("top", wide, 1.6f, { TopSongs(now, it) }, { EncoreCard("Your day, as a clock", "Longer means more listening", it) { ClockChart(now) } })
    item(key = "stories") { Stories(now, reports.life, wide) }
    item(key = "calendar") { Calendar(reports.life, today, wide) }
}

private fun LazyListScope.songs(
    reports: Reports,
    wide: Boolean,
) {
    val now = reports.now
    val deep = reports.deep
    item(key = "ranking") { SongRanking(now) }
    pair("moments", wide, 1f, { DayPartsCard(deep, it) }, { ReplayedCard(deep, it) })
    pair("together", wide, 1f, { Together(now, it) }, { Discoveries(now, it) })
    pair(
        "shape",
        wide,
        1f,
        { ShareCard("How long your songs are", "Plays by length", deep.lengths.map { (name, plays) -> name to plays.toLong() }, it, sorted = false) { plays -> count(plays.toInt(), "play") } },
        { EncoreCard("Where you give up on a song", "Share of plays still going at each point", it) { StayingChart(now) } },
    )
}

private fun LazyListScope.artists(
    reports: Reports,
    today: Long,
    wide: Boolean,
) {
    val now = reports.now
    val deep = reports.deep
    pair("who", wide, 1.2f, { ArtistRanking(now, it) }, { FocusCard(now, deep, it) })
    pair(
        "taste",
        wide,
        1f,
        {
            EncoreCard("How your taste moved", "Share of each month, by artist", it) {
                TasteChart(now.artists, reports.monthTotals, EncoreStats.date(today).month)
            }
        },
        { Loyalty(now, today, it) },
    )
    pair(
        "sources",
        wide,
        1f,
        { NamedCard("Albums", "By time listened. Select one to play your songs from it.", deep.albums, it, showBy = true) },
        { NamedCard("Playlists and queues", "Where your music came from", deep.playlists, it, showBy = false) },
    )
    // YouTube rarely names a genre or a year, so these appear only when it did.
    if (deep.genres.isNotEmpty()) item(key = "genres") { ShareCard("Genres", "Of the songs that name one", deep.genres, Modifier.fillMaxWidth()) { duration(it) } }
    if (deep.decades.isNotEmpty()) item(key = "decades") { ShareCard("Decades", "Of the songs with a known year", deep.decades, Modifier.fillMaxWidth()) { duration(it) } }
}

private fun LazyListScope.time(
    reports: Reports,
    today: Long,
    wide: Boolean,
) {
    val now = reports.now
    val deep = reports.deep
    item(key = "timeline") { TimelineCard(deep.timeline) }
    pair("clock", wide, 1.6f, { WeekGridCard(deep.week, it) }, { EncoreCard("Your day, as a clock", "Longer means more listening", it) { ClockChart(now) } })
    item(key = "calendar") { Calendar(reports.life, today, wide) }
    pair(
        "when",
        wide,
        1f,
        { EncoreCard("Phone or PC, hour by hour", "Where the music was playing", it) { DeviceHoursChart(now) } },
        { EncoreCard("Your week", "Listening on each weekday", it) { WeekdayChart(now) } },
    )
    item(key = "sessions") { SessionsCard(deep, Modifier.fillMaxWidth()) }
}

private fun LazyListScope.habits(
    reports: Reports,
    wide: Boolean,
) {
    val now = reports.now
    val before = reports.before
    val was = { value: String -> if (before.plays == 0) "" else ", was $value" }
    pair("ways", wide, 1f, { StartsCard(reports.deep, it) }, { EndsCard(reports.deep, it) })
    pair(
        "habits",
        wide,
        1f,
        {
            EncoreCard("How you listen", if (before.plays == 0) "This period" else "This period, with the one before it", it) {
                val average = { r: ListeningReport -> if (r.sessions.isEmpty()) 0 else r.ms / r.sessions.size }
                val share = { part: Int, whole: Int -> percent(ratio(part, whole)) }
                Fact("Finished", share(now.finished, now.plays) + was(share(before.finished, before.plays)))
                Fact("Skipped", share(now.skipped, now.plays) + was(share(before.skipped, before.plays)))
                Fact("Listening sessions", "${now.sessions.size}" + was("${before.sessions.size}"))
                Fact("Average session", duration(average(now)) + was(duration(average(before))))
                Fact("Songs you picked yourself", percent(now.pickedShare) + was(percent(before.pickedShare)))
                Fact("Repeated straight away", count(now.repeats, "time") + was("${before.repeats}"))
                Fact("Played on shuffle", share(now.shuffled, now.plays) + was(share(before.shuffled, before.plays)))
                Fact("After 9 at night", percent(now.nightShare) + was(percent(before.nightShare)))
            }
        },
        { HabitsCard(now, reports.deep, it) },
    )
    pair("picky", wide, 1f, { SkipHoursCard(reports.deep, it) }, { EncoreCard("Where you give up on a song", "Share of plays still going at each point", it) { StayingChart(now) } })
}

private fun LazyListScope.diary(
    plays: List<PlayRecord>,
    limit: Int,
    onMore: () -> Unit,
    onOpen: (PlayedSong) -> Unit,
) {
    plays.take(limit).groupBy { it.day }.forEach { (day, own) ->
        item(key = "day-$day") {
            Column(Modifier.padding(top = 10.dp)) {
                Text(dayName(day), style = MaterialTheme.typography.headlineSmall, color = EncoreColors.Ink)
                // The last day on screen may continue below, so its sums would be wrong.
                if (plays.size <= limit || day != plays[limit - 1].day) {
                    Text("${count(own.size, "play")}, ${duration(own.sumOf { it.playedMs })}", style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft)
                }
            }
        }
        items(own, key = { it.id }) { DiaryRow(it, onOpen) }
    }
    if (plays.size > limit) item(key = "more") { Play("Show earlier plays", onMore) }
}

private fun LazyListScope.records(
    reports: Reports,
    plays: List<PlayRecord>,
    today: Long,
    wide: Boolean,
) {
    pair("records", wide, 1f, { MilestonesCard(reports.milestones, it) }, { Records(reports.life, it) })
    pair("year", wide, 1f, { PaceCard(plays, today, it) }, { OnThisDayCard(reports.thisDay, it) })
    item(key = "stories") { Stories(reports.now, reports.life, wide) }
}

@Composable
private fun Calendar(
    life: LifetimeReport,
    today: Long,
    wide: Boolean,
) {
    EncoreCard("Every day", streakLine(life), Modifier.fillMaxWidth()) { CalendarChart(life.dayMs, today, if (wide) 53 else 20) }
}

@Composable
private fun ChapterTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(Modifier.width(IntrinsicSize.Max).clip(RoundedCornerShape(8.dp)).selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Text(label, style = MaterialTheme.typography.titleLarge, color = if (selected) EncoreColors.Ink else EncoreColors.Soft, maxLines = 1)
        Box(Modifier.fillMaxWidth().height(4.dp).background(if (selected) EncoreColors.Tungsten else Color.Transparent, RoundedCornerShape(2.dp)))
    }
}

private fun LazyListScope.pair(
    key: String,
    wide: Boolean,
    weight: Float,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (wide) {
        item(key = key) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                first(Modifier.weight(weight).fillMaxHeight())
                second(Modifier.weight(1f).fillMaxHeight())
            }
        }
    } else {
        item(key = "$key-1") { first(Modifier.fillMaxWidth()) }
        item(key = "$key-2") { second(Modifier.fillMaxWidth()) }
    }
}

private fun streakLine(life: LifetimeReport): String {
    val from = life.streakFrom?.let { ", from ${dayName(it)}" }.orEmpty()
    return "Current streak ${count(life.currentStreak, "day")}. Longest ${count(life.longestStreak, "day")}$from."
}

@Composable
internal fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) EncoreColors.Tungsten else EncoreColors.Raised)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) EncoreColors.Card else EncoreColors.Ink, maxLines = 1)
    }
}

@Composable
private fun Hero(
    now: ListeningReport,
    before: ListeningReport,
    period: Period,
    wide: Boolean,
) {
    val covers = now.songs.mapNotNull { it.song.art }.distinct()
    Box(Modifier.fillMaxWidth().height(if (wide) 340.dp else 320.dp).clip(RoundedCornerShape(28.dp)).background(EncoreColors.Card)) {
        if (covers.isNotEmpty()) {
            val across = if (wide) 6 else 3
            Column(Modifier.fillMaxSize()) {
                repeat(2) { row ->
                    Row(Modifier.weight(1f)) {
                        repeat(across) { column ->
                            EncoreArt(covers[(row * across + column) % covers.size], Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                if (wide) {
                    Brush.horizontalGradient(0f to EncoreColors.Ground, 0.4f to EncoreColors.Ground.copy(alpha = 0.86f), 1f to EncoreColors.Ground.copy(alpha = 0.12f))
                } else {
                    Brush.verticalGradient(0f to Color.Transparent, 0.45f to EncoreColors.Ground.copy(alpha = 0.84f), 1f to EncoreColors.Ground)
                },
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(if (wide) 34.dp else 20.dp).fillMaxWidth(if (wide) 0.62f else 1f)) {
            Text(
                if (now.plays == 0) {
                    "The stage is set"
                } else {
                    "${duration(now.ms)}${if (now.nightShare >= 0.5f) ", mostly after dark" else " of music"}"
                },
                style = if (wide) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displaySmall,
                color = EncoreColors.Ink,
            )
            Text(
                if (now.plays == 0) {
                    "Play something and this page starts to fill. Every play, skip and replay counts from the first one."
                } else {
                    val change = now.ms - before.ms
                    "${count(now.plays, "play")}, ${count(now.songs.size, "song")} and ${count(now.artists.size, "artist")}." +
                        when {
                            period == Period.ALL || before.plays == 0 -> ""
                            change >= 0 -> " That is ${duration(change)} more than the time before."
                            else -> " That is ${duration(-change)} less than the time before."
                        }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = EncoreColors.Ink,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun TopSongs(
    now: ListeningReport,
    modifier: Modifier,
) {
    val controller = LocalPlaybackController.current
    val songs = now.songs.take(8)
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    EncoreCard("Songs you lived with", "By time listened. Select one to see its story.", modifier) {
        val first = songs.first()
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(20.dp)).clickable { open = first.song }) {
            EncoreArt(first.song.art, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                Text(first.song.title, style = MaterialTheme.typography.headlineMedium, color = EncoreColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${count(first.plays, "play")}, ${duration(first.ms)}", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
            }
        }
        songs.drop(1).forEach { stat ->
            SongRow(stat.song, duration(stat.ms), stat.ms.toFloat() / first.ms.coerceAtLeast(1)) { open = stat.song }
        }
        Play("Play these songs") { controller.playQueue(now.songs.take(50).map { it.song.toSongItem() }, queueTitle = "Songs you lived with") }
    }
}

@Composable
internal fun SongRow(
    song: PlayedSong,
    value: String,
    share: Float?,
    onClick: () -> Unit,
) {
    // Long figures would squeeze the title out on a phone.
    val beside = LocalWide.current || share == null || value.length <= 10
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EncoreArt(song.art, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    song.title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = EncoreColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (beside) Text(value, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft, maxLines = 1)
            }
            if (share != null) {
                Bar(share)
                if (!beside) Text(value, style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1)
            } else {
                Text(song.artists.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun Bar(share: Float) {
    Box(Modifier.fillMaxWidth().height(8.dp).background(EncoreColors.Raised, RoundedCornerShape(4.dp))) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0.01f, 1f)).fillMaxHeight().background(EncoreColors.Phone, RoundedCornerShape(4.dp)))
    }
}

@Composable
internal fun Fact(
    name: String,
    value: String,
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = EncoreColors.Ink, textAlign = TextAlign.End)
        }
        HorizontalDivider(color = EncoreColors.Line)
    }
}

@Composable
internal fun Play(
    label: String,
    onClick: () -> Unit,
) {
    Button(
        onClick,
        colors = ButtonDefaults.buttonColors(containerColor = EncoreColors.Tungsten, contentColor = EncoreColors.Card),
        modifier = Modifier.heightIn(min = 44.dp),
    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
}

private class Story(
    val art: String?,
    val title: String,
    val line: String,
    val action: String,
    val songs: List<PlayedSong>,
)

@Composable
private fun Stories(
    now: ListeningReport,
    life: LifetimeReport,
    wide: Boolean,
) {
    val controller = LocalPlaybackController.current

    fun songs(stats: List<SongStat>) = stats.map { it.song }
    val stories =
        listOfNotNull(
            life.forgotten.firstOrNull()?.let {
                Story(it.song.art, "You left ${it.song.title} behind", "${count(it.plays, "play")}, the last on ${dayName(it.last.day)}.", "Play forgotten songs", songs(life.forgotten))
            },
            life.obsession?.let {
                val days = if (it.fromDay == it.toDay) "on ${dayName(it.fromDay)}" else "from ${dayName(it.fromDay)} to ${dayName(it.toDay)}"
                Story(it.song.art, "${it.song.title} was an obsession", "${it.plays} plays $days.", "Play it again", listOf(it.song))
            },
            life.neverSkipped.firstOrNull()?.let {
                Story(it.song.art, "Never skipped", "${count(life.neverSkipped.size, "song")} with five plays or more and not one skip.", "Play them all", songs(life.neverSkipped))
            },
            life.rising.firstOrNull()?.let {
                Story(it.song.art, "${it.song.title} is rising", "You are playing it more than last week.", "Play what is rising", songs(life.rising))
            },
            now.discoveries.firstOrNull()?.let {
                Story(it.song.art, "You found ${count(now.discoveries.size, "new song")}", "First heard in this period.", "Hear them again", songs(now.discoveries))
            },
        )
    if (stories.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        stories.forEach { story ->
            Box(Modifier.width(if (wide) 290.dp else 250.dp).height(290.dp).clip(RoundedCornerShape(24.dp)).background(EncoreColors.Raised)) {
                EncoreArt(story.art, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.05f to Color.Transparent, 0.5f to EncoreColors.Ground.copy(alpha = 0.86f), 1f to EncoreColors.Ground)))
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(story.title, style = MaterialTheme.typography.headlineSmall, color = EncoreColors.Ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(story.line, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Ink)
                    Play(story.action) { controller.playQueue(story.songs.map { it.toSongItem() }, queueTitle = story.title) }
                }
            }
        }
    }
}

@Composable
private fun Loyalty(
    now: ListeningReport,
    today: Long,
    modifier: Modifier,
) {
    val artists = now.artists.take(7)
    val top = artists.flatMap { it.months }.maxOrNull()?.coerceAtLeast(1) ?: 1
    val month = EncoreStats.date(today).month
    EncoreCard("Who you stay loyal to", "Brighter means more time, ${monthName(month + 1)} to ${monthName(month)}", modifier) {
        artists.forEach { artist ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(artist.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    artist.months.forEach { ms ->
                        val level = if (ms == 0L) 0 else 1 + (ms * 3.99f / top).toInt().coerceIn(0, 3)
                        Box(Modifier.weight(1f).height(22.dp).background(EncoreColors.Heat[level], RoundedCornerShape(4.dp)))
                    }
                }
            }
        }
    }
}

@Composable
private fun Records(
    life: LifetimeReport,
    modifier: Modifier,
) {
    EncoreCard("Personal records", "All time, phone and PC", modifier) {
        life.busiestDay?.let { Fact("Most plays in a day", "${it.second}, on ${dayName(it.first)}") }
        life.sameSongInADay?.let { Fact("Same song in a day", "${it.second}, ${it.first.title}") }
        life.longestSession?.let { Fact("Longest session", "${duration(it.ms)}, ${dayName(it.start.day)}") }
        life.latestNight?.let { Fact("Latest night", "${clockTime(it)}, ${dayName(it.day)}") }
        life.fastestSkip?.let { Fact("Fastest skip", "${seconds(it.playedMs)}, ${it.song.title}") }
        life.hotMoment?.let { Fact("Most replayed moment", "${songTime(it.atMs)} in ${it.song.title}") }
        Fact("Songs never skipped", life.neverSkipped.size.toString())
        Fact("Plays recorded", life.totalPlays.toString())
        Fact("Next milestone", "${life.nextMilestone} plays, ${life.nextMilestone - life.totalPlays} to go")
    }
}

@Composable
private fun Together(
    now: ListeningReport,
    modifier: Modifier,
) {
    val controller = LocalPlaybackController.current
    EncoreCard("Songs that go together", "What you play straight after", modifier) {
        if (now.pairs.isEmpty()) Text("No pair has come up twice yet.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        now.pairs.take(5).forEach { pair ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    controller.playQueue(listOf(pair.first.toSongItem(), pair.second.toSongItem()), queueTitle = "Songs that go together")
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                EncoreArt(pair.first.art, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                EncoreArt(pair.second.art, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f)) {
                    Text(count(pair.times, "time"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = EncoreColors.Ink)
                    Text("${pair.first.title}, then ${pair.second.title}", style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Discoveries(
    now: ListeningReport,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf<PlayedSong?>(null) }
    open?.let { song -> EncoreSongDialog(song) { open = null } }
    EncoreCard("New to you", "First heard in this period, most played first", modifier) {
        if (now.discoveries.isEmpty()) Text("Nothing new this time.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        now.discoveries.take(6).forEach { stat -> SongRow(stat.song, count(stat.plays, "play"), null) { open = stat.song } }
    }
}

@Composable
private fun DevicesCard(now: ListeningReport) {
    val sync by EncoreStore.sync.collectAsState()
    val devices by EncoreStore.devices.collectAsState()
    val youtube by EncoreStore.youtube.collectAsState()
    val names by EncoreDeviceNames.given.collectAsState()
    EncoreCard("Where these numbers come from", "Each device keeps its own log and they trade copies through Syncthing", Modifier.fillMaxWidth()) {
        Fact("Recorded in full", count(now.plays, "play"))
        Fact("Only known from YouTube", count(youtube.size, "play"))
        Text(
            "YouTube gives the day of a play and nothing else, so those plays are counted here and left out of hours, skips and minutes.",
            style = MaterialTheme.typography.bodyMedium,
            color = EncoreColors.Soft,
        )
        devices.forEach { Fact(names[it.id] ?: it.name, "Connected, last seen ${ago(nowMs() - it.at)}") }
        if (devices.isEmpty()) Fact("Other devices", "None yet")
        Fact("Sync folder", sync.folder ?: "Not chosen yet")
        sync.lastSync?.let { Fact("Last matched", ago(nowMs() - it)) }
        sync.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Tungsten) }
        EncoreStore.pickFolder?.let { pick -> Play(if (sync.folder == null) "Choose sync folder" else "Change sync folder", pick) }
    }
}

/** What YouTube remembers from before Encore or from other apps. Days and counts are all it tells. */
@Composable
private fun YouTubeCard(fromDay: Long) {
    val all by EncoreStore.youtube.collectAsState()
    val controller = LocalPlaybackController.current
    val plays = remember(all, fromDay) { all.filter { it.day >= fromDay } }
    if (plays.isEmpty()) return
    val songs = remember(plays) { plays.groupBy { it.songId }.values.sortedByDescending { it.size } }
    val artists = remember(plays) { plays.groupingBy { it.artist }.eachCount().entries.sortedByDescending { it.value } }
    EncoreCard("From your YouTube history", "Plays made outside Encore. YouTube tells the day, not the hour or the length.", Modifier.fillMaxWidth()) {
        Fact("Plays", plays.size.toString())
        Fact("Days with music", plays.distinctBy { it.day }.size.toString())
        Fact("Different songs", songs.size.toString())
        artists.firstOrNull { it.key.isNotBlank() }?.let { Fact("Most played artist", "${it.key}, ${count(it.value, "play")}") }
        val top = songs.map { own -> own.first().let { PlayedSong(it.songId, it.title, listOf(PlayedArtist(it.artist)), art = it.art) } to own.size }
        top.take(8).forEach { (song, times) ->
            SongRow(song, count(times, "play"), times.toFloat() / top.first().second) { controller.playQueue(listOf(song.toSongItem())) }
        }
        Play("Play these songs") { controller.playQueue(top.take(50).map { it.first.toSongItem() }, queueTitle = "From your YouTube history") }
    }
}
