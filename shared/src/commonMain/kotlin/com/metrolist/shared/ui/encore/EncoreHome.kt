/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import com.metrolist.shared.encore.WeekFacts
import com.metrolist.shared.encore.EncoreWeek
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.shared.db.localUtcOffsetMinutes
import com.metrolist.shared.encore.EncoreDiscover
import com.metrolist.shared.encore.EncoreMixes
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.encore.EncoreUpdate
import com.metrolist.shared.encore.Mix
import com.metrolist.shared.encore.PlayRecord
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.encore.onPhone
import com.metrolist.shared.encore.toSongItem
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.ArtistItem
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.model.canonicalHomeItemId
import com.metrolist.shared.settings.displayTitle
import com.metrolist.shared.ui.components.DesktopHorizontalScrollControls
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.menu.artworkMenuActions
import com.metrolist.shared.ui.icons.EncoreGlyphs
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.navigation.ContentMaxWidth
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.screens.HomeShelf
import com.metrolist.shared.ui.screens.HomeShelfStyle
import com.metrolist.shared.ui.theme.rememberArtworkSeedColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal fun ago(ms: Long): String {
    val minutes = (ms / 60_000).coerceAtLeast(0).toInt()
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${count(minutes, "minute")} ago"
        minutes < 48 * 60 -> "${count(minutes / 60, "hour")} ago"
        else -> "${count(minutes / (24 * 60), "day")} ago"
    }
}

/** The one step Android asks for. After it, everything trades by itself. */
@Composable
internal fun ConnectCard(
    pick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EncoreCard("Connect to your PC", "Your plays, your place in a song and lyrics then stay the same on both", modifier.fillMaxWidth()) {
        Text("Android opens your Encore folder. Tap Use this folder, then Allow. You only do this once.", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink)
        Play("Connect", pick)
    }
}

/** Says that a new version is ready, what it brings, and puts it in with one press. */
@Composable
internal fun UpdateCard(modifier: Modifier = Modifier) {
    val offer by EncoreUpdate.offer.collectAsState()
    val ready = offer ?: return
    EncoreCard("A new Encore is ready", if (ready.working) "Installing. Encore closes for a moment." else "Your music stops while it installs", modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ready.note.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink) }
        }
        ready.problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft) }
        if (ready.working) return@EncoreCard
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Play("Update now", ready.install)
            Chip("Later", false, EncoreUpdate::later)
        }
    }
}

/** A round glass button for the top of a page. */
@Composable
fun GlassButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    BareButton(icon, label, onClick, ink, 44.dp, 20.dp, Modifier.glass(ink))
}

/** What Home knows about the listener. */
class EncoreHomeFacts internal constructor(
    internal val hour: Int,
    internal val setlist: List<PlayedSong>,
    internal val handoff: PlayRecord?,
    internal val shelves: List<Pair<String, List<PlayedSong>>>,
    internal val mixes: List<Mix>,
    internal val recent: List<PlayedSong>,
    internal val releases: List<AlbumItem>,
    /** Last week as a story, from Sunday to Tuesday. */
    internal val week: WeekFacts?,
)

/** What a tile on Home can do. Each app opens pages its own way. */
class EncoreHomeActions(
    val open: (YTItem) -> Unit,
    val openTile: (YTItem) -> Unit = open,
    val menu: ((YTItem) -> Unit)? = null,
    val shuffle: (() -> Unit)? = null,
    val recognize: (() -> Unit)? = null,
)

/** Read once for the whole page, so scrolling never recounts the log. Null for the moment that takes. */
@Composable
fun rememberEncoreHome(): EncoreHomeFacts? {
    val plays by EncoreStore.plays.collectAsState()
    val paused by EncoreStore.paused.collectAsState()
    val releases by EncoreDiscover.releases.collectAsState()
    LaunchedEffect(plays.isEmpty()) { withContext(Dispatchers.Default) { EncoreDiscover.refreshReleases(plays, today()) } }
    val facts by produceState<EncoreHomeFacts?>(null, plays, paused, releases) {
        value =
            withContext(Dispatchers.Default) {
                val now = nowMs()
                val hour = ((now / 60_000 + localUtcOffsetMinutes(now)) / 60).mod(24L).toInt()
                val life = EncoreStats.lifetime(plays, today())
                EncoreHomeFacts(
                    hour,
                    // One or two songs are not a setlist yet.
                    EncoreStats.setlist(plays, hour).takeIf { it.size >= 3 }.orEmpty(),
                    EncoreStats.handoff(plays + paused, EncoreStore.deviceId, now),
                    listOf(
                        // Never skipped and Gone quiet are among the mixes.
                        "Rising this week" to life.rising,
                    ).filter { it.second.size >= 3 }.map { (title, songs) -> title to songs.take(20).map { it.song } },
                    EncoreMixes.of(plays, today()),
                    plays.sortedByDescending { it.start }.map { it.song }.distinctBy { it.id }.take(8),
                    releases,
                    today().let { day -> if (day - EncoreWeek.sunday(day) <= 2) EncoreWeek.last(plays, day) else null },
                )
            }
    }
    return facts
}

private val Corner = RoundedCornerShape(8.dp)

/** Titles on Home are firm; the rest of the app keeps its light ones. */
@Composable
internal fun homeTitleStyle(wide: Boolean): TextStyle =
    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = if (wide) 24.sp else 21.sp, lineHeight = if (wide) 32.sp else 28.sp)

/**
 * The top of Home: quick tiles, a spotlight, mixes and the listener's own shelves. YouTube's shelves fill whatever
 * the listener's log cannot fill yet, so the first evening looks as full as the hundredth.
 */
fun LazyListScope.encoreHome(
    facts: EncoreHomeFacts?,
    shelves: List<HomeShelf>,
    loading: Boolean,
    wide: Boolean,
    actions: EncoreHomeActions,
) {
    val side = if (wide) 24.dp else 16.dp
    val dial = shelves.firstOrNull { it.style == HomeShelfStyle.SPEED_DIAL }?.items.orEmpty()
    // The log is ready before YouTube answers; without this the tiles would swap places a moment later.
    val tiles = (dial + facts?.recent.orEmpty().map { it.toSongItem() }).distinctBy(::canonicalHomeItemId)

    item(key = "encore_connect") {
        Column {
            UpdateCard(Modifier.padding(horizontal = side).padding(bottom = 16.dp))
            PlayingOn(Modifier.padding(horizontal = side).padding(bottom = 16.dp))
            PairWhenNearby(side)
            ConnectWhenNeeded(side)
        }
    }
    if (tiles.isNotEmpty() || actions.shuffle != null || actions.recognize != null) {
        item(key = "encore_tiles") { Centered { QuickTiles(tiles, wide, side, actions) } }
    }
    item(key = "encore_mood") { Centered { MoodBox(Modifier.padding(horizontal = side)) } }
    facts?.week?.let { week -> item(key = "encore_week") { Centered { WeekOnHome(week, Modifier.padding(horizontal = side)) } } }
    val picks = spotlightPicks(shelves, dial.mapTo(mutableSetOf(), ::canonicalHomeItemId))
    if (facts == null || loading || picks.isNotEmpty() || facts.hasSpotlight) {
        item(key = "encore_spotlight") { Centered { Spotlight(facts, picks, wide, side, actions) } }
    } else if (tiles.isEmpty()) {
        item(key = "encore_first") { Centered { FirstNight(Modifier.padding(horizontal = side)) } }
    }
    if (facts == null) return
    if (facts.mixes.isNotEmpty() || facts.releases.size > 1) {
        item(key = "encore_made") { Centered { MixesAndReleases(facts, wide, side, actions) } }
    }
    facts.shelves.forEach { (title, songs) ->
        item(key = "encore_$title") {
            val controller = LocalPlaybackController.current
            Centered {
                Shelf(title, wide, side) { width ->
                    itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                        CoverTile(song.art, song.title, song.artists.joinToString { it.name }, width) {
                            controller.playQueue(songs.map { it.toSongItem() }, index, title)
                        }
                    }
                }
            }
        }
    }
}

private val EncoreHomeFacts.hasSpotlight get() = handoff != null || setlist.isNotEmpty() || releases.isNotEmpty()

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) { content() }
    }
}

@Composable
private fun ConnectWhenNeeded(side: Dp) {
    val sync by EncoreStore.sync.collectAsState()
    val checked by EncoreStore.syncChecked.collectAsState()
    val pick = EncoreStore.pickFolder
    if (checked && sync.folder == null && pick != null) ConnectCard(pick, Modifier.padding(horizontal = side).padding(bottom = 16.dp))
    val step by EncoreStore.backgroundStep.collectAsState()
    step?.let {
        EncoreCard(it.title, it.text, Modifier.padding(horizontal = side).padding(bottom = 16.dp).fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Play(it.button, it.act)
                Chip("Not now", false, it.dismiss)
            }
        }
    }
}

// ---- Quick tiles

@Composable
private fun QuickTiles(
    items: List<YTItem>,
    wide: Boolean,
    side: Dp,
    actions: EncoreHomeActions,
) {
    val gap = 8.dp
    val height = 56.dp
    val state = rememberLazyGridState()
    val doing =
        listOfNotNull(
            actions.shuffle?.let { Triple("Surprise me", EncoreGlyphs.Shuffle, it) },
            actions.recognize?.let { Triple("Name this song", MetrolistIcons.Outlined.AudioCapture, it) },
        )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 1000.dp) 4 else if (wide) 3 else 2
        val rows = if (wide) 2 else 3
        val full = maxWidth - side * 2
        val width = (full - gap * (columns - 1)) / columns
        val used = minOf(rows, (items.size + doing.size + columns - 1) / columns).coerceAtLeast(1)
        DesktopHorizontalScrollControls(state) {
            LazyHorizontalGrid(
                GridCells.Fixed(used),
                Modifier.fillMaxWidth().height(height * used + gap * (used - 1)),
                state,
                PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                items(doing, key = { it.first }) { (label, icon, act) -> ActionTile(label, icon, Modifier.width(width), act) }
                items(items) { item -> QuickTile(item, Modifier.width(width), actions) }
            }
        }
    }
}

@Composable
private fun ActionTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxHeight().clip(Corner).background(scheme.surfaceContainerHighest).clickable(onClick = onClick).padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Icon(icon, null, Modifier.size(22.dp), tint = scheme.onSurface)
    }
}

@Composable
private fun QuickTile(
    item: YTItem,
    modifier: Modifier,
    actions: EncoreHomeActions,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxHeight()
            .clip(Corner)
            .background(scheme.surfaceContainerHighest)
            .artworkMenuActions(actions.menu?.let { menu -> { menu(item) } }, "More options")
            .combinedClickable(onClick = { actions.openTile(item) }, onLongClick = actions.menu?.let { menu -> { menu(item) } }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.displayTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            item.byline?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        EncoreArt(item.thumbnail, Modifier.fillMaxHeight().aspectRatio(1f).clip(if (item is ArtistItem) CircleShape else RoundedCornerShape(0.dp)))
    }
}

private val YTItem.byline: String?
    get() =
        when (this) {
            is SongItem -> artists.joinToString { it.name }
            is AlbumItem -> artists.joinToString { it.name }.ifBlank { "Album" }
            is ArtistItem -> "Artist"
            is PlaylistItem -> author ?: "Playlist"
            else -> null
        }?.takeIf(String::isNotBlank)

// ---- Spotlight

private class Spot(
    val why: String,
    val title: String,
    val line: String,
    val art: String?,
    val act: String,
    val onClick: () -> Unit,
)

/** The first cover of each shelf YouTube sent, one per shelf so the row stays varied. */
private fun spotlightPicks(
    shelves: List<HomeShelf>,
    inTiles: Set<String>,
): List<Pair<String, YTItem>> =
    shelves
        .filter { it.style != HomeShelfStyle.SPEED_DIAL && it.style != HomeShelfStyle.MOOD_AND_GENRES }
        .mapNotNull { shelf ->
            shelf.items.firstOrNull { (it is AlbumItem || it is PlaylistItem || it is SongItem) && !it.thumbnail.isNullOrBlank() && canonicalHomeItemId(it) !in inTiles }?.let { shelf.title to it }
        }.distinctBy { canonicalHomeItemId(it.second) }

private fun spots(
    facts: EncoreHomeFacts,
    picks: List<Pair<String, YTItem>>,
    controller: PlaybackController,
    actions: EncoreHomeActions,
    resume: (PlayRecord) -> Unit,
): List<Spot> =
    buildList {
        facts.handoff?.let { left ->
            add(
                Spot("Pick up where your ${if (left.onPhone) "phone" else "PC"} stopped", left.song.title, "${left.song.artists.joinToString { it.name }}, at ${songTime(left.endPos ?: 0)}", left.song.art, "Continue") { resume(left) },
            )
        }
        if (facts.setlist.isNotEmpty()) {
            val name = setlistName(facts.hour)
            add(
                Spot("Made from your own plays", name, "${count(facts.setlist.size, "song")} you finish at this hour", facts.setlist.firstNotNullOfOrNull { it.art }, "Play") {
                    controller.playQueue(facts.setlist.map { it.toSongItem() }, queueTitle = name)
                },
            )
        }
        facts.releases.take(1).forEach { album ->
            add(Spot("New from an artist you play", album.title, album.artists.joinToString { it.name }, album.thumbnail, "Open") { actions.open(album) })
        }
        picks.forEach { (shelf, item) ->
            if (size < 6 && none { it.title == item.displayTitle }) {
                add(Spot(shelf, item.displayTitle, item.byline.orEmpty(), item.thumbnail, if (item is SongItem) "Play" else "Open") { actions.open(item) })
            }
        }
    }

@Composable
private fun Spotlight(
    facts: EncoreHomeFacts?,
    picks: List<Pair<String, YTItem>>,
    wide: Boolean,
    side: Dp,
    actions: EncoreHomeActions,
) {
    val controller = LocalPlaybackController.current
    val scope = rememberCoroutineScope()
    val list =
        remember(facts, picks, actions) {
            facts?.let {
                spots(it, picks, controller, actions) { left ->
                    scope.launch {
                        controller.playQueue(listOf(left.song.toSongItem()))
                        // The song has to be loaded before it can jump to where the other device stopped.
                        withTimeoutOrNull(20_000) {
                            controller.state.first { state -> state.currentSong?.id == left.song.id && state.isPlaying && state.durationMs > 0 }
                            controller.seekTo(left.endPos ?: 0)
                        }
                    }
                }
            }.orEmpty()
        }
    val state = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = if (wide) 16.dp else 12.dp
        val full = maxWidth - side * 2
        val width =
            when {
                list.size == 1 -> full
                wide -> (full - gap) / 2
                else -> full - 28.dp
            }
        val height = if (wide) 288.dp else (width * 1.12f).coerceAtMost(420.dp)
        DesktopHorizontalScrollControls(state) {
            LazyRow(
                Modifier.fillMaxWidth().height(height),
                state,
                PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(gap),
                flingBehavior = rememberSnapFlingBehavior(state),
            ) {
                // The space is held while the first answers arrive, so nothing below jumps.
                if (list.isEmpty()) {
                    items(2) { Box(Modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) }
                }
                // No keys: a card that arrives late at the front must be seen, not scrolled past.
                items(list) { spot -> if (wide) WideSpot(spot, width) else TallSpot(spot, width) }
            }
        }
    }
}

/** The cover's own colour, deep enough for white text. */
@Composable
private fun groundOf(art: String?): Color {
    val deep = lerp(rememberArtworkSeedColor(art) ?: Color(0xFF55555F), Color.Black, 0.55f)
    // A black cover still needs a card that stands off the black page.
    return if (deep.luminance() < 0.012f) lerp(deep, Color(0xFF3A3A46), 0.6f) else deep
}

@Composable
private fun TallSpot(
    spot: Spot,
    width: Dp,
) {
    val ground = groundOf(spot.art)
    Box(Modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(ground).clickable(onClick = spot.onClick)) {
        EncoreArt(spot.art, Modifier.fillMaxWidth().aspectRatio(1f))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.62f to ground.copy(alpha = 0.88f), 0.8f to ground)))
        SpotText(spot, false, Modifier.align(Alignment.BottomStart).padding(18.dp))
    }
}

@Composable
private fun WideSpot(
    spot: Spot,
    width: Dp,
) {
    val ground = groundOf(spot.art)
    Box(Modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(ground).clickable(onClick = spot.onClick)) {
        Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().aspectRatio(1f)) {
            EncoreArt(spot.art, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to ground, 0.45f to ground.copy(alpha = 0f))))
        }
        SpotText(spot, true, Modifier.align(Alignment.BottomStart).fillMaxWidth(0.62f).padding(24.dp))
    }
}

@Composable
private fun SpotText(
    spot: Spot,
    wide: Boolean,
    modifier: Modifier,
) {
    val type = MaterialTheme.typography
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(spot.why, style = type.labelLarge, color = Color.White.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            spot.title,
            style = type.headlineLarge.copy(fontWeight = FontWeight.Bold, fontSize = if (wide) 32.sp else 28.sp, lineHeight = if (wide) 38.sp else 34.sp),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (spot.line.isNotBlank()) Text(spot.line, style = type.bodyMedium, color = Color.White.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(
            Modifier.padding(top = 10.dp).clip(Corner).background(Color.White).clickable(onClick = spot.onClick).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (spot.act != "Open") Icon(EncoreGlyphs.Play, null, Modifier.size(18.dp), tint = Color.Black)
            Text(spot.act, style = type.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.Black)
        }
    }
}

private fun setlistName(hour: Int): String =
    when (hour) {
        in 5..11 -> "This morning's setlist"
        in 12..17 -> "This afternoon's setlist"
        else -> "Tonight's setlist"
    }

// ---- Shelves

@Composable
private fun Shelf(
    title: String,
    wide: Boolean,
    side: Dp,
    modifier: Modifier = Modifier,
    content: LazyListScope.(Dp) -> Unit,
) {
    val state = rememberLazyListState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.padding(horizontal = side), style = homeTitleStyle(wide), color = MaterialTheme.colorScheme.onSurface)
        DesktopHorizontalScrollControls(state) {
            LazyRow(state = state, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(14.dp)) { content(if (wide) WideTile else 152.dp) }
        }
    }
}

private val WideTile = 188.dp

@Composable
private fun CoverTile(
    art: String?,
    title: String,
    line: String,
    width: Dp,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.width(width).clip(Corner).clickable(onClick = onClick)) {
        EncoreArt(art, Modifier.size(width).clip(Corner))
        Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, color = scheme.onSurface)
        Text(line, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun MixesAndReleases(
    facts: EncoreHomeFacts,
    wide: Boolean,
    side: Dp,
    actions: EncoreHomeActions,
) {
    val controller = LocalPlaybackController.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf<String?>(null) }

    fun start(mix: Mix) {
        if (loading != null) return
        loading = mix.title
        scope.launch {
            try {
                controller.playQueue(EncoreDiscover.queue(mix, EncoreStore.plays.value.mapTo(mutableSetOf()) { it.song.id }), queueTitle = mix.title)
            } finally {
                loading = null
            }
        }
    }
    // The spotlight already shows the first one.
    val newer = facts.releases.drop(1)
    val tints = remember(facts.mixes) { mixTints(facts.mixes.map { it.title }) }
    val mixes: @Composable (Modifier) -> Unit = { shape ->
        Shelf("Your mixes", wide, side, shape) { width ->
            itemsIndexed(facts.mixes, key = { _, mix -> mix.title }) { index, mix -> MixTile(mix, tints[index], width, loading == mix.title) { start(mix) } }
        }
    }
    val releases: @Composable (Modifier) -> Unit = { shape ->
        Shelf("New from artists you play", wide, side, shape) { width ->
            items(newer, key = { it.id }) { album -> CoverTile(album.thumbnail, album.title, album.artists.joinToString { it.name }, width) { actions.open(album) } }
        }
    }
    if (!wide && facts.mixes.isNotEmpty() && newer.isNotEmpty() && (facts.mixes.size == 1 || newer.size == 1)) {
        // One cover alone looks lost on a phone, so the two share a shelf.
        Shelf("Made for you", wide, side) { width ->
            itemsIndexed(facts.mixes, key = { _, mix -> mix.title }) { index, mix -> MixTile(mix, tints[index], width, loading == mix.title) { start(mix) } }
            items(newer, key = { it.id }) { album -> CoverTile(album.thumbnail, album.title, "New by ${album.artists.joinToString { it.name }}", width) { actions.open(album) } }
        }
    } else if (newer.isEmpty()) {
        mixes(Modifier)
    } else if (facts.mixes.isEmpty()) {
        releases(Modifier)
    } else {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            fun room(tiles: Int) = side * 2 + (WideTile + 14.dp) * tiles
            // Two short shelves share a line instead of leaving half the window empty.
            if (wide && room(facts.mixes.size) + room(newer.size) <= maxWidth) {
                Row {
                    mixes(Modifier.width(room(facts.mixes.size)))
                    releases(Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    mixes(Modifier)
                    releases(Modifier)
                }
            }
        }
    }
}

private val Tints = listOf(Color(0xFFFF7A66), Color(0xFFFFBE4D), Color(0xFF56D6BE), Color(0xFF6CB8FF), Color(0xFFB095FF), Color(0xFFFF7DB4), Color(0xFFB9DB5C))

/** A mix keeps its colour from day to day; only a clash with the mixes before it moves it on. */
internal fun mixTints(titles: List<String>): List<Color> {
    val used = mutableListOf<Int>()
    titles.forEach { title ->
        val own = title.fold(7) { sum, char -> (sum * 31 + char.code) and 0xFFFFFF } % Tints.size
        val recent = used.takeLast(Tints.size - 1)
        used += (0 until Tints.size).map { (own + it) % Tints.size }.first { it !in recent }
    }
    return used.map { Tints[it] }
}

/** Two-tone cover art, printed in the mix's own colour. */
@Composable
private fun MixTile(
    mix: Mix,
    tint: Color,
    width: Dp,
    loading: Boolean,
    onClick: () -> Unit,
) {
    val covers = remember(mix) { mix.covers.mapNotNull { it.art }.distinct().take(2) }
    Column(Modifier.width(width).clip(Corner).clickable(onClick = onClick)) {
        Box(Modifier.size(width).clip(Corner).background(lerp(tint, Color.Black, 0.45f))) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    drawRect(tint, blendMode = BlendMode.Multiply)
                    // Lifts the shadows, so a dark cover keeps the colour too.
                    drawRect(lerp(tint, Color.Black, 0.62f), blendMode = BlendMode.Screen)
                    drawRect(Brush.verticalGradient(0.4f to Color.Transparent, 1f to lerp(tint, Color.Black, 0.8f).copy(alpha = 0.94f)))
                },
            ) {
                covers.firstOrNull()?.let { AsyncImage(sharpCover(it), Modifier.fillMaxSize(), contentScale = coverScale(sharpCover(it)), saturation = 0f) }
            }
            covers.getOrNull(1)?.let { EncoreArt(it, Modifier.align(Alignment.TopEnd).padding(10.dp).size(width * 0.36f).clip(RoundedCornerShape(6.dp))) }
            Text(
                mix.title,
                Modifier.align(Alignment.BottomStart).padding(12.dp),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 24.sp),
                color = lerp(tint, Color.White, 0.55f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp), color = Color.White, strokeWidth = 3.dp)
        }
        Text(mix.line, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Home with nothing from the listener and nothing from YouTube. */
@Composable
private fun FirstNight(modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh).padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Play something you love", style = homeTitleStyle(true), color = scheme.onSurface)
        Text("Search for a song to begin. What you play fills this page.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    }
}
