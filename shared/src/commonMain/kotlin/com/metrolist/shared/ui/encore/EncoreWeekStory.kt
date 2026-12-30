/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.EncoreWeek
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.WeekFacts
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.ui.components.lyrics.prepareLyricsArtwork
import com.metrolist.shared.ui.icons.EncoreGlyphs
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.utils.configurePreparedArtwork
import com.metrolist.shared.ui.utils.toImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Each app hands a finished picture over its own way: a save window on the PC, the share sheet on the phone. */
object EncoreShare {
    var label = "Share"
    var picture: (suspend (ImageBitmap) -> Boolean)? = null
}

/** One page of the story. The same drawing is shown and shared, so the picture always matches the screen. */
internal data class WeekCard(
    val say: String,
    val big: String,
    val line: String,
    val covers: List<String>,
    /** The closing page lists the week instead of showing one large thing. */
    val rows: List<Pair<String, String>> = emptyList(),
)

private fun PlayedSong.by() = artists.joinToString { it.name }

internal fun weekName(week: WeekFacts): String {
    val from = EncoreStats.date(week.from)
    val to = EncoreStats.date(week.to)
    return if (from.month == to.month) "${from.day} to ${to.day} ${monthName(to.month)}" else "${from.day} ${monthName(from.month)} to ${to.day} ${monthName(to.month)}"
}

internal fun weekCards(week: WeekFacts): List<WeekCard> =
    buildList {
        val art = week.songs.mapNotNull { it.song.art }.distinct()
        val compared =
            week.before?.let {
                val change = ((week.ms - it) * 100 / it).toInt()
                if (change >= 5) ", $change% more than the week before" else if (change <= -5) ", ${-change}% less than the week before" else ", about the same as the week before"
            }
        add(WeekCard("You listened for", duration(week.ms), "${count(week.plays, "play")} of ${count(week.songs.size, "song")}${compared.orEmpty()}", art.take(8)))
        add(WeekCard("Your song of the week", week.top.song.title, "${week.top.song.by()}, played ${count(week.top.plays, "time")}", listOfNotNull(week.top.song.art)))
        week.artist?.let { add(WeekCard("The artist you kept coming back to", it.name, "${duration(it.ms)} together", listOfNotNull(it.art))) }
        week.stuck?.let { (song, times, day) -> add(WeekCard("You couldn't let this one go", song.title, "$times plays on ${dayName(day)} alone", listOfNotNull(song.art))) }
        week.latest?.let { add(WeekCard("Your latest night", clockTime(it), "${it.song.title}, ${it.song.by()}", listOfNotNull(it.song.art))) }
        week.firsts?.let { new -> add(WeekCard("You met", count(new.size, "new song"), "${new.first().song.title} is the one you played most", new.mapNotNull { it.song.art }.distinct().take(8))) }
        add(
            WeekCard(
                "Your week in music",
                "",
                "",
                art.take(8),
                listOfNotNull(
                    "Listening" to duration(week.ms),
                    "Top song" to week.top.song.title,
                    week.artist?.let { "Top artist" to it.name },
                    "Songs" to week.songs.size.toString(),
                ),
            ),
        )
    }

/** A cover with the small blurred copy that colours the page behind it. */
private class WeekArt(
    val image: ImageBitmap,
    val blurred: ImageBitmap,
    /** Black bars at the top and bottom of a video picture, in pixels. */
    val bars: Int,
)

private fun barsOf(image: ImageBitmap): Int {
    val pixels = image.toPixelMap()

    fun black(y: Int) = (0 until image.width step maxOf(1, image.width / 40)).all { x -> pixels[x, y].luminance() < 0.004f }
    val most = image.height * 15 / 100
    var bars = 0
    while (bars < most && black(bars) && black(image.height - 1 - bars)) bars++
    // A cover that is dark all the way down has no bars to remove.
    return if (bars >= most) 0 else bars
}

@Composable
private fun rememberWeekArt(urls: List<String>): Map<String, WeekArt> {
    val context = LocalPlatformContext.current
    val art by produceState(emptyMap<String, WeekArt>(), urls) {
        for (url in urls) {
            try {
                withContext(Dispatchers.Default) {
                    val request = ImageRequest.Builder(context).data(sharpCover(url)).size(900, 900).configurePreparedArtwork().build()
                    (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toImageBitmap()?.let { WeekArt(it, prepareLyricsArtwork(it).second, barsOf(it)) }
                }?.let { value = value + (url to it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The page is still readable without its cover.
            }
        }
    }
    return art
}

private fun DrawScope.cover(
    image: ImageBitmap,
    at: Rect,
    quality: FilterQuality = FilterQuality.High,
    bars: Int = 0,
) {
    val scale = minOf(image.width / at.width, (image.height - 2 * bars) / at.height)
    val width = (at.width * scale).roundToInt().coerceIn(1, image.width)
    val height = (at.height * scale).roundToInt().coerceIn(1, image.height)
    drawImage(
        image,
        IntOffset((image.width - width) / 2, (image.height - height) / 2),
        IntSize(width, height),
        IntOffset(at.left.roundToInt(), at.top.roundToInt()),
        IntSize(at.width.roundToInt(), at.height.roundToInt()),
        filterQuality = quality,
    )
}

private fun DrawScope.weekCard(
    card: WeekCard,
    week: String,
    art: Map<String, WeekArt>,
    text: TextMeasurer,
    base: TextStyle,
) {
    // Every size below is a share of the width, so the screen and the shared picture look the same.
    val u = size.width / 360f
    val sp = Density(density, 1f)

    fun words(
        what: String,
        px: Float,
        weight: Int,
        color: Color,
        lines: Int = 1,
        width: Float = size.width - 56 * u,
    ): TextLayoutResult =
        with(sp) {
            text.measure(
                what,
                base.copy(color = color, fontSize = px.toSp(), lineHeight = (px * 1.22f).toSp(), fontWeight = FontWeight(weight), letterSpacing = (if (px > 30 * u) -0.02 else 0.0).em),
                overflow = TextOverflow.Ellipsis,
                maxLines = lines,
                constraints = Constraints(maxWidth = width.roundToInt().coerceAtLeast(1)),
                density = sp,
            )
        }

    val left = 28 * u
    val shown = card.covers.mapNotNull { art[it] }
    drawRect(Color(0xFF19191E))
    shown.firstOrNull()?.let { cover(it.blurred, Rect(Offset.Zero, size), FilterQuality.Medium) }
    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.30f), 0.45f to Color.Black.copy(alpha = 0.38f), 1f to Color.Black.copy(alpha = 0.80f)))

    drawText(words(card.say, 19 * u, 500, Color.White), topLeft = Offset(left, 62 * u))
    val listed = card.rows.isNotEmpty()
    val side = (if (listed) 200 else 280) * u
    val frame = Rect(Offset(left, 102 * u), Size(side, side))
    clipPath(Path().apply { addRoundRect(RoundRect(frame, CornerRadius(14 * u))) }) {
        if (shown.size >= 4) {
            val half = side / 2
            shown.take(4).forEachIndexed { index, one -> cover(one.image, Rect(Offset(frame.left + index % 2 * half, frame.top + index / 2 * half), Size(half, half)), bars = one.bars) }
        } else {
            shown.firstOrNull()?.let { cover(it.image, frame, bars = it.bars) } ?: drawRect(Color.White.copy(alpha = 0.08f), frame.topLeft, frame.size)
        }
    }
    var y = frame.bottom + 26 * u
    if (listed) {
        card.rows.forEach { (name, value) ->
            val label = words(name, 14 * u, 400, Color.White.copy(alpha = 0.75f))
            drawText(label, topLeft = Offset(left, y))
            y += label.size.height
            val what = words(value, 24 * u, 700, Color.White)
            drawText(what, topLeft = Offset(left, y))
            y += what.size.height + 12 * u
        }
    } else {
        // Long titles step down in size before they lose words.
        val big = listOf(46f, 38f, 31f, 26f).map { words(card.big, it * u, 700, Color.White, 3) }.let { sizes -> sizes.firstOrNull { !it.hasVisualOverflow && it.lineCount <= 2 } ?: sizes.last() }
        drawText(big, topLeft = Offset(left, y))
        drawText(words(card.line, 17 * u, 400, Color.White.copy(alpha = 0.85f), 3), topLeft = Offset(left, y + big.size.height + 8 * u))
    }
    drawText(words("Encore", 16 * u, 700, Color.White), topLeft = Offset(left, size.height - 46 * u))
    val when_ = words(week, 13 * u, 400, Color.White.copy(alpha = 0.75f))
    drawText(when_, topLeft = Offset(size.width - left - when_.size.width, size.height - 44 * u))
}

/** The week as a story to swipe through, with every page ready to share. */
@Composable
internal fun WeekStoryDialog(
    week: WeekFacts,
    onDismiss: () -> Unit,
) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) { WeekStory(week, onDismiss) }
}

@Composable
internal fun WeekStory(
    week: WeekFacts,
    onDismiss: () -> Unit,
    startAt: Int = 0,
) {
    val cards = remember(week) { weekCards(week) }
    val name = remember(week) { weekName(week) }
    val art = rememberWeekArt(remember(cards) { cards.flatMap { it.covers }.distinct() })
    val pager = rememberPagerState(startAt) { cards.size }
    val scope = rememberCoroutineScope()
    val controller = LocalPlaybackController.current
    val text = rememberTextMeasurer()
    val base = MaterialTheme.typography.bodyLarge
    var busy by remember { mutableStateOf(false) }

    fun turn(by: Int) {
        val next = pager.currentPage + by
        if (next in cards.indices) scope.launch { pager.animateScrollToPage(next) } else if (by > 0) onDismiss()
    }

    fun share() {
        val give = EncoreShare.picture ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                val picture = ImageBitmap(1080, 1920)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture), Size(1080f, 1920f)) { weekCard(cards[pager.currentPage], name, art, text, base) }
                give(picture)
            } finally {
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.86f)).systemBarsPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BoxWithConstraints(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
                    val arrows = maxWidth >= 640.dp
                    val room = if (arrows) maxWidth - 144.dp else maxWidth
                    val width = minOf(room, maxHeight * 9f / 16f)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (arrows) BareButton(EncoreGlyphs.Previous, "Previous page", if (pager.currentPage > 0) ({ turn(-1) }) else null, Color.White, 56.dp, 24.dp)
                        Box(Modifier.size(width, width * 16f / 9f).clip(RoundedCornerShape(20.dp))) {
                            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                                val card = cards[page]
                                Canvas(
                                    Modifier.fillMaxSize().semantics {
                                        contentDescription = listOf(card.say, card.big, card.line).filter(String::isNotBlank).joinToString(". ") + card.rows.joinToString { " ${it.first}: ${it.second}" }
                                    },
                                ) { weekCard(card, name, art, text, base) }
                            }
                            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                cards.indices.forEach { index ->
                                    Spacer(Modifier.weight(1f).height(3.dp).background(Color.White.copy(alpha = if (index <= pager.currentPage) 1f else 0.35f), CircleShape))
                                }
                            }
                        }
                        if (arrows) BareButton(EncoreGlyphs.Next, "Next page", if (pager.currentPage < cards.lastIndex) ({ turn(1) }) else null, Color.White, 56.dp, 24.dp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (EncoreShare.picture != null) Play(EncoreShare.label, ::share)
                Chip("Play this week", false) {
                    controller.playQueue(week.songs.take(50).map { it.song.toSongItem() }, queueTitle = "Your week in music")
                    onDismiss()
                }
                Chip("Close", false, onDismiss)
            }
        }
    }
}

/** On Home from Sunday to Tuesday, once last week had enough music to tell a story. */
@Composable
internal fun WeekOnHome(
    week: WeekFacts,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    if (open) WeekStoryDialog(week) { open = false }
    WeekBanner(week, "Your week in music", modifier) { open = true }
}

@Composable
private fun WeekBanner(
    week: WeekFacts,
    title: String,
    modifier: Modifier,
    onOpen: () -> Unit,
) {
    EncoreCard(title, "${weekName(week)}: ${duration(week.ms)}, and ${week.top.song.title} on top", modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            week.songs.mapNotNull { it.song.art }.distinct().take(5).forEach { EncoreArt(it, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))) }
        }
        Play("See your story", onOpen)
    }
}

/** Both weeks in Statistics, where they can be opened on any day. */
@Composable
internal fun WeekInStats(
    today: Long,
    modifier: Modifier = Modifier,
) {
    val plays by EncoreStore.plays.collectAsState()
    val weeks by produceState<Pair<WeekFacts?, WeekFacts?>?>(null, plays, today) {
        value = withContext(Dispatchers.Default) { EncoreWeek.soFar(plays, today) to EncoreWeek.last(plays, today) }
    }
    val (now, last) = weeks ?: return
    var open by remember { mutableStateOf<WeekFacts?>(null) }
    open?.let { week -> WeekStoryDialog(week) { open = null } }
    if (now == null && last == null) {
        EncoreCard("Your week in music", "Your story starts once a week has ${count(EncoreWeek.ENOUGH, "play")}. A new one appears on Home every Sunday.", modifier.fillMaxWidth()) {}
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        now?.let { week -> WeekBanner(week, "Your week so far", Modifier) { open = week } }
        last?.let { week -> WeekBanner(week, "Last week in music", Modifier) { open = week } }
    }
}
