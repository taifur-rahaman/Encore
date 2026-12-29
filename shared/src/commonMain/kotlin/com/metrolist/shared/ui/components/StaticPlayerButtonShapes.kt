@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import com.metrolist.shared.ui.encore.EncoreSpectrum
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.ui.player.asStaticShape
import com.metrolist.shared.ui.theme.morphSafe

internal fun ToggleButtonShapes.withStaticCorners(): ToggleButtonShapes =
    copy(
        shape = shape.asStaticShape(),
        pressedShape = pressedShape.asStaticShape(),
        checkedShape = checkedShape.asStaticShape(),
    )

/**
 * Connected-group corners that turn fully round when checked; a lone button is always round. The shapes stay
 * corner based so ToggleButton morphs between them.
 */
@Composable
internal fun playerGroupButtonShapes(
    leading: Boolean,
    trailing: Boolean,
): ToggleButtonShapes =
    when {
        leading && trailing -> {
            ButtonGroupDefaults.connectedLeadingButtonShapes(
                shape = CircleShape,
                pressedShape = CircleShape,
                checkedShape = CircleShape,
            )
        }

        leading -> {
            ButtonGroupDefaults.connectedLeadingButtonShapes()
        }

        trailing -> {
            ButtonGroupDefaults.connectedTrailingButtonShapes()
        }

        else -> {
            ButtonGroupDefaults.connectedMiddleButtonShapes()
        }
    }.morphSafe()

/** Width of an icon-only button in a player group of the given height. */
internal fun playerGroupButtonWidth(height: Dp): Dp = height + 8.dp

/**
 * One button of the player's connected button groups (queue, lyrics, like, more and so on). Android and desktop both
 * use it so every group in the player has the same shape and tonal colours.
 */
@Composable
fun PlayerGroupToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leading: Boolean,
    trailing: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    // Inside a glass capsule the button has no fill of its own until it is on.
    bare: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val ink = playerControlContentColor()
    // ToggleButton morphs its shape but swaps colours instantly, so fade them alongside the morph.
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val containerColor by animateColorAsState(
        targetValue =
            when {
                checked -> ink.copy(alpha = 0.2f)
                bare -> ink.copy(alpha = 0f)
                else -> ink.copy(alpha = 0.1f)
            },
        animationSpec = colorSpec,
    )
    val contentColor = ink.copy(alpha = if (checked || !bare) 1f else 0.85f)
    // Material's shape morph extrapolates past its target, so retargeting it mid-flight when the group moves this
    // button to another position can produce negative corners and crash. A new position starts a fresh morph.
    key(leading, trailing) {
        ToggleButton(
            checked = checked,
            onCheckedChange = onCheckedChange,
            // A fixed height: the button's 40dp minimum would overflow a shorter group and be clipped by the blend layer.
            modifier = modifier.height(height),
            enabled = enabled,
            shapes = playerGroupButtonShapes(leading = true, trailing = true),
            colors =
                ToggleButtonDefaults.colors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    checkedContainerColor = containerColor,
                    checkedContentColor = contentColor,
                ),
            contentPadding = contentPadding,
            interactionSource = interactionSource,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) { content() }
                if (checked && bare) {
                    Box(Modifier.align(Alignment.BottomCenter).offset(y = 5.dp).size(14.dp, 2.dp).background(EncoreSpectrum.line(ink), CircleShape))
                }
            }
        }
    }
}
