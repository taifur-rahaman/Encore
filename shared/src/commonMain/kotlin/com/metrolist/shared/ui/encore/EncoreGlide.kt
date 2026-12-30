/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.encore

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.metrolist.shared.encore.EncoreRemote
import com.metrolist.shared.ui.navigation.rememberNavigationMotion
import com.metrolist.shared.ui.playback.LocalPlaybackController
import kotlinx.coroutines.delay

/** After a move worked, the cover glides out towards the other device, or in from it. It takes no clicks. */
@Composable
fun MoveGlide(modifier: Modifier = Modifier) {
    val moved by EncoreRemote.moved.collectAsState()
    val motion = rememberNavigationMotion().enabled
    val controller = LocalPlaybackController.current
    var shown by remember { mutableStateOf<Pair<EncoreRemote.Moved, String?>?>(null) }
    val way = remember { Animatable(0f) }
    LaunchedEffect(moved) {
        val now = moved ?: return@LaunchedEffect
        if (motion) {
            shown = now to controller.state.value.currentSong?.thumbnail
            way.snapTo(0f)
            way.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            delay(500)
        }
        shown = null
        EncoreRemote.moved.value = null
    }
    val (now, art) = shown ?: return
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val away = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() * 0.62f }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EncoreArt(
                art,
                Modifier
                    .graphicsLayer {
                        val out = if (now.here) 1f - way.value else way.value
                        translationX = away * out
                        scaleX = lerp(1f, 0.5f, out)
                        scaleY = scaleX
                        rotationZ = 10f * out
                        alpha = lerp(1f, 0f, ((out - 0.6f) / 0.4f).coerceIn(0f, 1f))
                    }.shadow(24.dp, RoundedCornerShape(18.dp))
                    .size(168.dp)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Text(
                if (now.here) "Playing here" else "Now on ${now.name}",
                Modifier.graphicsLayer { alpha = (way.value * 3f).coerceAtMost(1f) }.clip(RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 7.dp),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
        }
    }
}
