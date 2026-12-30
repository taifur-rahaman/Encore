/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt

/** The cover travelling between the small and the full player while the sheet moves. */
internal class CoverFlight {
    var sheet: LayoutCoordinates? = null
    var small by mutableStateOf<Rect?>(null)
    var full by mutableStateOf<Rect?>(null)
    var image by mutableStateOf<ImageBitmap?>(null)
    var progress: () -> Float = { 0f }

    /** Both ends and the picture must be known; otherwise the players fade as before. */
    val flying: Boolean get() = small != null && full != null && image != null && progress().let { it > 0.001f && it < 0.999f }
}

/** Marks where the cover sits in one of the players, and hides it there while the travelling copy is drawn. */
@Composable
internal fun Modifier.coverSpot(inFullPlayer: Boolean): Modifier {
    val flight = LocalPlayerArtworkHandoff.current?.flight ?: return this
    DisposableEffect(flight, inFullPlayer) { onDispose { if (inFullPlayer) flight.full = null else flight.small = null } }
    return onGloballyPositioned { child ->
        val sheet = flight.sheet?.takeIf { it.isAttached } ?: return@onGloballyPositioned
        val at = Rect(sheet.localPositionOf(child, Offset.Zero), sheet.localPositionOf(child, Offset(child.size.width.toFloat(), child.size.height.toFloat())))
        if (inFullPlayer) flight.full = at else flight.small = at
    }.graphicsLayer { alpha = if (flight.flying) 0f else 1f }
}

/** For the small player, which lives in the app module. */
@Composable
fun Modifier.smallPlayerCover(): Modifier = coverSpot(inFullPlayer = false)

@Composable
internal fun FlyingCover(flight: CoverFlight) {
    Canvas(Modifier.fillMaxSize()) {
        if (!flight.flying) return@Canvas
        val image = flight.image ?: return@Canvas
        val part = flight.progress().coerceIn(0f, 1f)
        val at = lerp(flight.small ?: return@Canvas, flight.full ?: return@Canvas, part)
        val corner = lerp(8.dp.toPx(), 20.dp.toPx(), part)
        val scale = minOf(image.width / at.width.coerceAtLeast(1f), image.height / at.height.coerceAtLeast(1f))
        val width = (at.width * scale).roundToInt().coerceIn(1, image.width)
        val height = (at.height * scale).roundToInt().coerceIn(1, image.height)
        clipPath(Path().apply { addRoundRect(RoundRect(at, CornerRadius(corner))) }) {
            drawImage(
                image,
                IntOffset((image.width - width) / 2, (image.height - height) / 2),
                IntSize(width, height),
                IntOffset(at.left.roundToInt(), at.top.roundToInt()),
                IntSize(at.width.roundToInt(), at.height.roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
        }
    }
}
