/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.encore.PlayedSong
import com.metrolist.shared.model.HistoryEntryUi
import com.metrolist.shared.ui.components.AiBadge
import com.metrolist.shared.ui.components.focusOutline
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.EncoreGlyphs
import com.metrolist.shared.ui.menu.onSecondaryClick
import com.metrolist.shared.ui.tv.tvRowActions
import kotlin.math.ceil

private val TileShape = RoundedCornerShape(10.dp)

/** A tilted wall of the listener's own covers. It stands still, so it costs nothing after the first frame. */
@Composable
private fun CoverWall(
    covers: List<String>,
    modifier: Modifier = Modifier,
) {
    if (covers.isEmpty()) return
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val tile = maxHeight * 0.6f
        val step = tile + 8.dp
        val across = (maxWidth / step).toInt() + 3
        val down = ceil((maxHeight + maxWidth * 0.22f) / step).toInt() + 1
        Column(
            Modifier.wrapContentSize(unbounded = true).graphicsLayer { rotationZ = -12f },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(down) { row ->
                Row(Modifier.offset(x = if (row % 2 == 1) tile / 2 else 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(across) { column ->
                        val url = covers[(column + row * (covers.size / 2 + 1)) % covers.size]
                        AsyncImage(url, Modifier.size(tile).clip(TileShape), contentScale = coverScale(url))
                    }
                }
            }
        }
    }
}

/** The opening of a page: a few large words in front of the covers they are about. */
@Composable
internal fun Poster(
    title: String,
    line: String?,
    covers: List<String>,
    wide: Boolean,
    modifier: Modifier = Modifier,
    onPlay: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(if (wide) 20.dp else 16.dp)
    Box(modifier.fillMaxWidth().height(if (wide) 232.dp else 196.dp).clip(shape).background(EncoreColors.Card)) {
        CoverWall(covers, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(if (wide) 0.72f else 1f))
        val shade =
            if (wide) {
                Brush.horizontalGradient(0.28f to EncoreColors.Card, 0.55f to EncoreColors.Card.copy(alpha = 0.55f), 1f to EncoreColors.Card.copy(alpha = 0.05f))
            } else {
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 0.45f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.9f))
            }
        Box(Modifier.fillMaxSize().background(shade))
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(if (wide) 28.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = if (wide) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displaySmall,
                    color = EncoreColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                line?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            onPlay?.let { PlayRound("Play $title", if (wide) 64.dp else 52.dp, it) }
        }
    }
}

@Composable
private fun PlayRound(
    label: String,
    size: Dp,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(size).focusOutline(CircleShape).clip(CircleShape).background(EncoreColors.Ink).combinedClickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(EncoreGlyphs.Play, null, Modifier.size(size * 0.42f), tint = Color.Black) }
}

/** The name of a later day, with its own play button. */
@Composable
internal fun DayHeading(
    title: String,
    line: String?,
    onPlay: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            line?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft) }
        }
        PlayRound("Play $title", 44.dp, onPlay)
    }
}

/** One song that was played, as its cover. [times] counts plays in a row. */
@Composable
internal fun HistoryTile(
    entry: HistoryEntryUi,
    times: Int,
    caption: String?,
    selected: Boolean,
    selecting: Boolean,
    aiLabeled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSongMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
    menu: @Composable () -> Unit,
) {
    val mouse = remember { MutableInteractionSource() }
    val over by mouse.collectIsHoveredAsState()
    Column(modifier.fillMaxWidth().hoverable(mouse), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .focusOutline(TileShape)
                .clip(TileShape)
                .background(EncoreColors.Raised)
                .tvRowActions()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .onSecondaryClick(onSongMenu)
                .semantics {
                    contentDescription = "${entry.title}, ${entry.artists}"
                    if (selecting) this.selected = selected
                },
        ) {
            EncoreArt(entry.thumbnailUrl, Modifier.fillMaxSize())
            if (over && !selecting) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                    Icon(EncoreGlyphs.Play, null, Modifier.size(44.dp), tint = EncoreColors.Ink)
                }
            }
            if (times > 1) {
                Text(
                    "×$times",
                    Modifier.align(Alignment.BottomStart).padding(8.dp).background(Color.Black.copy(alpha = 0.75f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = EncoreColors.Ink,
                )
            }
            if (selecting) {
                if (selected) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).border(3.dp, EncoreColors.Ink, TileShape))
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).background(if (selected) EncoreColors.Ink else Color.Black.copy(alpha = 0.6f), CircleShape).border(2.dp, EncoreColors.Ink, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (selected) Icon(EncoreGlyphs.Check, null, Modifier.size(18.dp), tint = Color.Black) }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(entry.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (aiLabeled) AiBadge(Modifier.padding(end = 4.dp))
                    Text(entry.artists, style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                caption?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (!selecting) menu()
        }
    }
}

/** A played song outside History. */
@Composable
internal fun SongTile(
    song: PlayedSong,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier.fillMaxWidth().focusOutline(TileShape).clip(TileShape).combinedClickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        EncoreArt(song.art, Modifier.fillMaxWidth().aspectRatio(1f).clip(TileShape))
        Text(song.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, color = EncoreColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artists.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
