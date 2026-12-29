@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.components

import com.metrolist.shared.ui.encore.TransportModes
import com.metrolist.shared.ui.encore.TransportRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.action_like
import com.metrolist.shared.generated.resources.copied
import com.metrolist.shared.generated.resources.link_copied_to_clipboard
import com.metrolist.shared.generated.resources.loading
import com.metrolist.shared.generated.resources.more_options
import com.metrolist.shared.generated.resources.next
import com.metrolist.shared.generated.resources.podcast_skip_next_episode
import com.metrolist.shared.generated.resources.podcast_skip_previous_episode
import com.metrolist.shared.generated.resources.previous
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.playback.LocalPlayerSession
import com.metrolist.shared.settings.PlayerBackgroundStyle
import com.metrolist.shared.settings.PlayerType
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.LocalIsTv
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.navigation.navigationPopupSource
import com.metrolist.shared.ui.tv.tvFocusHighlight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

data class PlayerControlAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val text: String? = null,
    val wide: Boolean = false,
    val trailingText: String? = null,
)

@Composable
internal fun playerInactiveControlContainerColor(): Color {
    if (usesAdaptiveMonochromePlayerControls()) return adaptivePlayerControlContainerColor()
    if (usesSolidMonochromePlayerControls()) {
        return if (LocalPlayerDarkBackdrop.current) {
            Color.White.copy(alpha = 0.14f)
        } else {
            Color.Black.copy(alpha = 0.14f)
        }
    }
    val darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (darkTheme) 0.5f else 1f)
}

internal fun usesSolidMonochromePlayerControls(): Boolean =
    Settings.shared.monochromePlayerControls && Settings.shared.playerBackgroundStyle == PlayerBackgroundStyle.SOLID

internal val LocalPlayerDarkBackdrop = staticCompositionLocalOf { false }

/**
 * True while monochrome controls sit over an artwork or animated backdrop (blur, liquid, gradients, animated cover,
 * canvas). Solid backgrounds keep their own colours.
 */
internal val LocalPlayerAdaptiveBackdrop = staticCompositionLocalOf { false }

@Composable
internal fun usesAdaptiveMonochromePlayerControls(): Boolean =
    Settings.shared.monochromePlayerControls && LocalPlayerAdaptiveBackdrop.current

/**
 * Whether the backdrop behind the controls is dark. The player writes the colour it picked for text over the backdrop
 * (white on dark, black on light, including per-artwork contrast on fullscreen artwork).
 */
internal val LocalPlayerBackdropIsDark = staticCompositionLocalOf<State<Boolean>?> { null }

@Composable
internal fun adaptiveBackdropIsDark(): Boolean = LocalPlayerBackdropIsDark.current?.value ?: LocalPlayerDarkBackdrop.current

/** Container shared by every player button: a light tint on a dark backdrop, the solid-light dark tint on a light one. */
@Composable
internal fun adaptivePlayerControlContainerColor(): Color =
    if (adaptiveBackdropIsDark()) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

/** Icon colour paired with [adaptivePlayerControlContainerColor]: white on a dark backdrop, black on a light one. */
@Composable
internal fun adaptivePlayerControlContentColor(): Color = if (adaptiveBackdropIsDark()) Color.White else Color.Black

/** Filled accent buttons (play, checked toggles): white on a dark backdrop, black on a light one. */
@Composable
internal fun playerAccentContainerColor(): Color =
    if (usesAdaptiveMonochromePlayerControls()) adaptivePlayerControlContentColor() else MaterialTheme.colorScheme.primary

@Composable
internal fun playerOnAccentContentColor(): Color =
    if (usesAdaptiveMonochromePlayerControls()) {
        if (adaptiveBackdropIsDark()) Color.Black else Color.White
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

/** Icon colour of tonal player buttons. */
@Composable
fun playerControlContentColor(): Color =
    if (usesAdaptiveMonochromePlayerControls()) adaptivePlayerControlContentColor() else MaterialTheme.colorScheme.onSecondaryContainer

/** Colour of icons that sit on the backdrop without a container of their own. */
@Composable
internal fun playerAccentContentColor(): Color =
    if (usesAdaptiveMonochromePlayerControls()) adaptivePlayerControlContentColor() else MaterialTheme.colorScheme.primary

/**
 * Container color the classic player shares between its audio/video switcher and the cast, collapse and other
 * top-bar buttons. Light app themes draw a black scrim so the controls read over artwork; dark ones reuse the
 * translucent inactive control container.
 */
@Composable
internal fun classicPlayerControlContainerColor(): Color =
    when {
        usesAdaptiveMonochromePlayerControls() -> {
            adaptivePlayerControlContainerColor()
        }

        Settings.shared.monochromePlayerControls && Settings.shared.playerBackgroundStyle == PlayerBackgroundStyle.SOLID -> {
            playerInactiveControlContainerColor()
        }

        Settings.shared.monochromePlayerControls && isLightPlayerAppTheme() -> {
            Color.Black.copy(alpha = 0.5f)
        }

        Settings.shared.monochromePlayerControls && MaterialTheme.colorScheme.surface.luminance() < 0.5f -> {
            playerInactiveControlContainerColor()
        }

        Settings.shared.monochromePlayerControls -> {
            MaterialTheme.colorScheme.onSecondaryContainer
        }

        else -> {
            playerInactiveControlContainerColor()
        }
    }

/** Content color paired with [classicPlayerControlContainerColor]. */
@Composable
internal fun classicPlayerControlContentColor(): Color =
    if (usesAdaptiveMonochromePlayerControls()) {
        adaptivePlayerControlContentColor()
    } else if (Settings.shared.monochromePlayerControls) {
        if (Settings.shared.playerBackgroundStyle == PlayerBackgroundStyle.SOLID) {
            if (isLightPlayerAppTheme()) Color.Black else Color.White
        } else if (isLightPlayerAppTheme()) {
            Color.White
        } else {
            MaterialTheme.colorScheme.primary
        }
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

/**
 * Replaces the theme accents with white (dark backdrop) or black (light backdrop) when monochrome player controls are on.
 * [darkBackdrop] defaults to the effective color scheme; pass it when the player draws its own backdrop.
 * [values] are provided to [content] so callers that already provide locals avoid another nesting level.
 */
@Composable
fun PlayerControlColors(
    vararg values: ProvidedValue<*>,
    darkBackdrop: Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
    colorScheme: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val baseColorScheme = colorScheme ?: MaterialTheme.colorScheme
    if (!Settings.shared.monochromePlayerControls && colorScheme == null) {
        return CompositionLocalProvider(*values, content = content)
    }

    val accent = if (darkBackdrop) Color.White else Color.Black
    val onAccent = if (darkBackdrop) Color.Black else Color.White
    // Opaque because callers re-alpha container colors.
    val container = accent.copy(alpha = 0.16f).compositeOver(onAccent)
    MaterialTheme(
        colorScheme =
            if (Settings.shared.monochromePlayerControls) {
                baseColorScheme.copy(
                    primary = accent,
                    onPrimary = onAccent,
                    secondary = accent,
                    onSecondary = onAccent,
                    primaryContainer = container,
                    onPrimaryContainer = accent,
                    secondaryContainer = container,
                    onSecondaryContainer = accent,
                )
            } else {
                baseColorScheme
            },
    ) {
        CompositionLocalProvider(
            LocalPlayerDarkBackdrop provides darkBackdrop,
            *values,
            content = content,
        )
    }
}

val LocalPlayerAppColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

@Composable
internal fun isLightPlayerAppTheme(): Boolean {
    val appColorScheme = LocalPlayerAppColorScheme.current ?: MaterialTheme.colorScheme
    return appColorScheme.surface.luminance() >= 0.5f
}

val LocalPlayerControlBlendMode = compositionLocalOf<BlendMode?> { null }

/** Draw-phase alpha for player controls, avoiding an ancestor offscreen layer that breaks [BlendMode.Screen]. */
val LocalPlayerControlAlpha = staticCompositionLocalOf<(() -> Float)?> { null }

@Composable
fun Modifier.playerControlAlpha(): Modifier {
    val alphaProvider = LocalPlayerControlAlpha.current ?: return this
    return graphicsLayer { alpha = alphaProvider() }
}

@Composable
fun Modifier.playerControlBlend(): Modifier {
    val playerBackground = Settings.shared.playerBackgroundStyle
    val darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val blendMode = LocalPlayerControlBlendMode.current
    val alphaProvider = LocalPlayerControlAlpha.current
    return graphicsLayer {
        if (alphaProvider != null) alpha = alphaProvider()
        val effectiveBlendMode =
            blendMode ?: if (playerBackground != PlayerBackgroundStyle.SOLID && darkTheme) BlendMode.Screen else BlendMode.SrcOver
        this.blendMode = effectiveBlendMode
        compositingStrategy =
            if (effectiveBlendMode != BlendMode.SrcOver) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
}

/** The transport of every modern player. Callers keep their old sizes; the round button is a little smaller than the pill was tall. */
@Composable
fun PlayerPrimaryControls(
    isPlaying: Boolean,
    isLoading: Boolean,
    playText: String,
    pauseText: String,
    onSkipPrevious: (() -> Unit)?,
    onTogglePlay: () -> Unit,
    onSkipNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 72.dp,
    playPauseFocusRequester: FocusRequester? = null,
    previousText: String = stringResource(Res.string.previous),
    nextText: String = stringResource(Res.string.next),
    showLoadingIndicator: Boolean = true,
    onLongSkipPrevious: (() -> Unit)? = null,
    onLongSkipNext: (() -> Unit)? = null,
    modes: TransportModes? = null,
    ink: Color = playerAccentContentColor(),
) {
    val haptics = rememberMetrolistHaptics()
    val onInk = if (ink.luminance() > 0.5f) Color.Black else Color.White
    TransportRow(
        playing = isPlaying,
        loading = isLoading && showLoadingIndicator,
        playLabel = if (isPlaying) pauseText else playText,
        previousLabel = previousText,
        nextLabel = nextText,
        onPrevious = onSkipPrevious,
        onPlay = {
            haptics.toggle(!isPlaying)
            onTogglePlay()
        },
        onNext = onSkipNext,
        disc = buttonHeight,
        ink = ink,
        onInk = onInk,
        modifier = modifier.playerControlAlpha(),
        modes = modes,
        discModifier =
            Modifier
                .then(if (playPauseFocusRequester != null) Modifier.focusRequester(playPauseFocusRequester) else Modifier)
                .tvFocusHighlight(CircleShape, scale = 1f, color = onInk),
        previousModifier =
            Modifier.tvFocusHighlight(CircleShape, scale = 1f).episodeLongPress(onSkipPrevious != null, forward = false, action = onLongSkipPrevious),
        nextModifier =
            Modifier.tvFocusHighlight(CircleShape, scale = 1f).episodeLongPress(onSkipNext != null, forward = true, action = onLongSkipNext),
    )
}

@Composable
internal fun Modifier.episodeLongPress(
    enabled: Boolean,
    forward: Boolean,
    action: (() -> Unit)?,
): Modifier {
    if (!enabled || action == null) return this
    val active = LocalPlayerSession.current?.podcastSeekActive ?: return this
    val seekActive = active.collectAsState()
    val currentAction by rememberUpdatedState(action)
    val label = stringResource(if (forward) Res.string.podcast_skip_next_episode else Res.string.podcast_skip_previous_episode)
    val withSemantics =
        if (seekActive.value) {
            semantics {
                onLongClick(label) {
                    currentAction()
                    true
                }
            }
        } else {
            this
        }
    // Stays attached when the skip lands on music, so the release can't also click the button.
    return withSemantics.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(pass = PointerEventPass.Initial)
            if (!seekActive.value) return@awaitEachGesture
            // Release and cancellation both finish the block. Only a timeout starts an episode skip.
            val finished =
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    true
                }
            if (finished != null) return@awaitEachGesture
            currentAction()
            waitForUpOrCancellation(pass = PointerEventPass.Initial)?.consume()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun PlayerPrimaryControlButton(
    onClick: () -> Unit,
    shapes: ButtonShapes,
    interactionSource: MutableInteractionSource,
    colors: ButtonColors,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val configuration = LocalRippleConfiguration.current
    val rippleAlpha = configuration?.rippleAlpha ?: RippleDefaults.RippleAlpha
    val contentColor = if (enabled) colors.contentColor else colors.disabledContentColor
    val rippleColor = rememberUpdatedState(configuration?.color?.takeOrElse { contentColor } ?: contentColor)
    val indication = remember(rippleAlpha.pressedAlpha) { PlayerControlRipple(rippleColor, rippleAlpha.pressedAlpha) }
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        FilledTonalButton(
            onClick = onClick,
            shapes = shapes,
            interactionSource = interactionSource,
            colors = colors,
            contentPadding = contentPadding,
            modifier = modifier,
            enabled = enabled,
        ) {
            // Keep Material hover and focus feedback inside the animated surface clip.
            CompositionLocalProvider(LocalRippleConfiguration provides configuration) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .indication(interactionSource, ripple(focusRingShape = shapes.shape, enablePressIndication = false))
                            .then(if (configuration != null) Modifier.indication(interactionSource, indication) else Modifier),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@Composable
fun PlayerLikeShareButtons(
    isLiked: Boolean,
    onLikeClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
    groupHeight: Dp = 36.dp,
    buttonWidth: Dp = groupHeight,
    iconSize: Dp = 18.dp,
    onMoreClick: (() -> Unit)? = null,
    isMoreActive: Boolean = false,
    onAltShareClick: ((onCopied: () -> Unit) -> Unit)? = null,
) {
    val isTv = LocalIsTv.current
    // Round, whatever width the caller asked for.
    val round = groupHeight

    var isCopied by remember { mutableStateOf(false) }
    var copyAttempt by remember { mutableStateOf(0L) }
    var copyJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val coroutineScope = rememberCoroutineScope()
    var isShiftPressed by remember { mutableStateOf(false) }

    val shareInteractionSource = remember { MutableInteractionSource() }
    val hapticFeedback = rememberMetrolistHaptics()

    val linkCopiedDesc = stringResource(Res.string.link_copied_to_clipboard)
    val shareDesc = stringResource(Res.string.share)
    val likeDesc = stringResource(Res.string.action_like)
    val moreDesc = stringResource(Res.string.more_options)

    val triggerCopied = {
        isCopied = true
        copyJob?.cancel()
        copyJob =
            coroutineScope.launch {
                delay(800.milliseconds)
                isCopied = false
            }
    }

    val handleAltShareClick = {
        hapticFeedback.perform(HapticEvent.LONG_PRESS)
        val attempt = ++copyAttempt
        copyJob?.cancel()
        isCopied = false
        if (onAltShareClick != null) {
            onAltShareClick { if (attempt == copyAttempt) triggerCopied() }
        } else {
            onShareClick()
        }
    }

    val handleShareClick = {
        if (isShiftPressed && onAltShareClick != null) {
            handleAltShareClick()
        } else {
            copyAttempt++
            copyJob?.cancel()
            isCopied = false
            onShareClick()
        }
    }

    Row(
        modifier = modifier.height(groupHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ButtonGroup(
            overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
            expandedRatio = 1f,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .height(groupHeight)
                    .playerControlBlend(),
        ) {
            if (!isTv) {
                customItem(
                    buttonGroupContent = {
                        val shareShape = CircleShape
                        Surface(
                            shape = shareShape,
                            color = playerInactiveControlContainerColor(),
                            contentColor = playerControlContentColor(),
                            modifier =
                                Modifier
                                    .size(round)
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                isShiftPressed = event.keyboardModifiers.isShiftPressed
                                            }
                                        }
                                    }.clip(shareShape)
                                    .combinedClickable(
                                        hapticFeedbackEnabled = false,
                                        interactionSource = shareInteractionSource,
                                        indication = ripple(),
                                        onClick = { handleShareClick() },
                                        onLongClick = onAltShareClick?.let { { handleAltShareClick() } },
                                    ).tvFocusHighlight(shareShape, scale = 1f)
                                    .semantics {
                                        contentDescription = if (isCopied) linkCopiedDesc else shareDesc
                                        role = Role.Button
                                        if (onAltShareClick != null) {
                                            onLongClick {
                                                handleAltShareClick()
                                                true
                                            }
                                        }
                                    },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Icon(
                                    if (isCopied) MetrolistIcons.Default.Check else MetrolistIcons.Outlined.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(iconSize),
                                )
                            }
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    if (isCopied) MetrolistIcons.Default.Check else MetrolistIcons.Outlined.Share,
                                    contentDescription = null,
                                )
                            },
                            text = { Text(if (isCopied) stringResource(Res.string.copied) else stringResource(Res.string.share)) },
                            onClick = {
                                if (isShiftPressed && onAltShareClick != null) {
                                    handleAltShareClick()
                                } else {
                                    handleShareClick()
                                }
                                menuState.dismiss()
                            },
                        )
                    },
                )
            }
            customItem(
                buttonGroupContent = {
                    PlayerGroupToggleButton(
                        checked = isLiked,
                        onCheckedChange = { onLikeClick() },
                        leading = true,
                        trailing = true,
                        height = groupHeight,
                        modifier =
                            Modifier
                                .width(round)
                                .tvFocusHighlight(
                                    CircleShape,
                                    scale = 1f,
                                    color = if (isLiked) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.primary,
                                ).semantics { contentDescription = likeDesc },
                    ) {
                        Icon(
                            if (isLiked) MetrolistIcons.Default.Favorite else MetrolistIcons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            modifier = Modifier.size(iconSize),
                        )
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                if (isLiked) MetrolistIcons.Default.Favorite else MetrolistIcons.Outlined.FavoriteBorder,
                                contentDescription = null,
                            )
                        },
                        text = { Text(stringResource(Res.string.action_like)) },
                        onClick = {
                            onLikeClick()
                            menuState.dismiss()
                        },
                    )
                },
            )
        }

        if (onMoreClick != null) {
            Spacer(Modifier.width(8.dp))
            PlayerGroupToggleButton(
                checked = isMoreActive,
                onCheckedChange = { onMoreClick() },
                leading = true,
                trailing = true,
                height = groupHeight,
                modifier =
                    Modifier
                        .width(round)
                        .semantics { contentDescription = moreDesc }
                        .navigationPopupSource(),
            ) {
                Icon(
                    MetrolistIcons.Default.MoreVert,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
