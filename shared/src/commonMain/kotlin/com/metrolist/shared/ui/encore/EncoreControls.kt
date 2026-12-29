/** Encore, based on Metrolist. Licensed under GPL-3.0. The look follows Prism (github.com/Yigder/Prism), GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.loading
import com.metrolist.shared.generated.resources.shuffle
import com.metrolist.shared.model.RepeatMode
import com.metrolist.shared.ui.components.repeatContentDescription
import com.metrolist.shared.ui.icons.EncoreGlyphs
import org.jetbrains.compose.resources.stringResource

/** The one touch of colour: white light split, red to violet. */
object EncoreSpectrum {
    private val onDark =
        arrayOf(0f to Color(0xFFFF4D5E), 0.2f to Color(0xFFFF9F43), 0.38f to Color(0xFFFFD84D), 0.56f to Color(0xFF3DDC97), 0.76f to Color(0xFF36B8FF), 1f to Color(0xFF7C5CFF))
    private val onLight =
        arrayOf(0f to Color(0xFFE23347), 0.2f to Color(0xFFE57A12), 0.38f to Color(0xFFC79A00), 0.56f to Color(0xFF15A86C), 0.76f to Color(0xFF1789D6), 1f to Color(0xFF6A44F0))

    /** For a line [width] pixels long. [ink] is the text colour beside it, which tells a dark page from a light one. */
    fun line(
        ink: Color,
        width: Float = Float.POSITIVE_INFINITY,
    ): Brush = Brush.horizontalGradient(*(if (ink.luminance() > 0.5f) onDark else onLight), endX = width)

    val ring: Brush = Brush.sweepGradient(onDark.map { it.second } + onDark.first().second)
}

/** Shuffle and repeat, for a transport row that has room for them. */
class TransportModes(
    val shuffled: Boolean,
    val onShuffle: (() -> Unit)?,
    val repeat: RepeatMode,
    val onRepeat: (() -> Unit)?,
)

fun repeatModeOf(player: Int): RepeatMode =
    when (player) {
        1 -> RepeatMode.ONE
        2 -> RepeatMode.ALL
        else -> RepeatMode.OFF
    }

/** A bare icon with a round touch area. */
@Composable
internal fun BareButton(
    icon: ImageVector,
    label: String,
    onClick: (() -> Unit)?,
    ink: Color,
    size: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    on: Boolean? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        val strength =
            when {
                onClick == null -> 0.3f
                on == false -> 0.5f
                else -> 1f
            }
        Icon(icon, label, Modifier.size(iconSize).alpha(strength), tint = ink)
        if (on == true) Box(Modifier.align(Alignment.BottomCenter).offset(y = -(size - iconSize) / 2 + 7.dp).size(4.dp).background(ink, CircleShape))
    }
}

/** The round Play button: plain [ink] with a thin split-light ring. */
@Composable
fun PlayDisc(
    playing: Boolean,
    loading: Boolean,
    label: String,
    onClick: () -> Unit,
    size: Dp,
    ink: Color,
    onInk: Color,
    modifier: Modifier = Modifier,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.94f else 1f, label = "disc")
    val loadingText = stringResource(Res.string.loading)
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }.clip(CircleShape)
            .background(ink)
            .border(if (size < 48.dp) 1.5.dp else 2.dp, EncoreSpectrum.ring, CircleShape)
            .clickable(touch, ripple(color = onInk), role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(size * 0.4f).semantics { contentDescription = loadingText }, color = onInk, strokeWidth = 2.dp)
        } else {
            Icon(if (playing) EncoreGlyphs.Pause else EncoreGlyphs.Play, label, Modifier.size(size * 0.44f), tint = onInk)
        }
    }
}

/** Shuffle, previous, Play, next, repeat. The two modes give way first when the row is narrow. */
@Composable
internal fun TransportRow(
    playing: Boolean,
    loading: Boolean,
    playLabel: String,
    previousLabel: String,
    nextLabel: String,
    onPrevious: (() -> Unit)?,
    onPlay: () -> Unit,
    onNext: (() -> Unit)?,
    disc: Dp,
    ink: Color,
    onInk: Color,
    modifier: Modifier = Modifier,
    modes: TransportModes? = null,
    discModifier: Modifier = Modifier,
    previousModifier: Modifier = Modifier,
    nextModifier: Modifier = Modifier,
) {
    val side = maxOf(disc * 0.72f, 36.dp)
    val glyph = maxOf(disc * 0.4f, 20.dp)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val shown = modes?.takeIf { maxWidth >= disc + side * 4 }
        Row(
            // Past this width the buttons drift apart and stop reading as one group.
            Modifier.widthIn(max = disc * 5.4f).then(if (constraints.hasBoundedWidth) Modifier.fillMaxWidth() else Modifier),
            horizontalArrangement = if (shown != null) Arrangement.Absolute.SpaceBetween else Arrangement.Absolute.spacedBy(disc * 0.2f, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shown != null) BareButton(EncoreGlyphs.Shuffle, stringResource(Res.string.shuffle), shown.onShuffle, ink, side, glyph * 0.8f, on = shown.shuffled)
            BareButton(EncoreGlyphs.Previous, previousLabel, onPrevious, ink, side, glyph, previousModifier)
            PlayDisc(playing, loading, playLabel, onPlay, disc, ink, onInk, discModifier)
            BareButton(EncoreGlyphs.Next, nextLabel, onNext, ink, side, glyph, nextModifier)
            if (shown != null) {
                BareButton(
                    if (shown.repeat == RepeatMode.ONE) EncoreGlyphs.RepeatOne else EncoreGlyphs.Repeat,
                    repeatContentDescription(shown.repeat),
                    shown.onRepeat,
                    ink,
                    side,
                    glyph * 0.8f,
                    on = shown.repeat != RepeatMode.OFF,
                )
            }
        }
    }
}

/** Glass behind a few related icons. Translucent rather than blurred, so it costs nothing while music plays. */
@Composable
internal fun Modifier.glass(ink: Color): Modifier =
    clip(CircleShape).background(ink.copy(alpha = 0.10f)).border(1.dp, ink.copy(alpha = 0.16f), CircleShape)

/** Where this song was replayed most, 0..1; null until one part really stands out. */
@Composable
fun rememberBestPart(songId: String?): Float? {
    val heat = rememberReplayHeat(songId) ?: return null
    return remember(heat) {
        val top = heat.indices.maxBy { heat[it] }
        ((top + 0.5f) / heat.size).takeIf { heat.max() - heat.min() > 0.5f && it > 0.04f }
    }
}
