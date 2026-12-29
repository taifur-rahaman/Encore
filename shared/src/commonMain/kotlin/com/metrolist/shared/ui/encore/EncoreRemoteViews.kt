/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.encore.EncoreRemote
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Where the music plays, with the button that moves it: "Play here" while another device plays, "Play on ..." while
 * another device follows along. Nothing without a second device.
 */
@Composable
fun PlayingOn(modifier: Modifier = Modifier) {
    val link by EncoreRemote.link.collectAsState()
    val follower by EncoreRemote.follower.collectAsState()
    val notice by EncoreRemote.notice.collectAsState()
    val volume by EncoreRemote.volumeShown.collectAsState()
    val other = link
    val next = follower
    val words =
        notice ?: when {
            other != null -> volume?.let { "Volume ${(it * 100).roundToInt()}% on ${other.name}" } ?: "Playing on ${other.name}"
            next != null -> "Play on ${next.name}"
            else -> return
        }
    val movable = notice == null && (other != null || next != null)
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(EncoreColors.Raised)
            .clickable(enabled = movable, role = Role.Button, onClickLabel = "Move the music", onClick = EncoreRemote::move)
            .heightIn(min = 40.dp)
            .padding(start = 14.dp, end = if (movable && other != null) 4.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MetrolistIcons.Outlined.Devices, null, Modifier.size(18.dp), tint = EncoreColors.Ink)
        Text(
            words,
            style = MaterialTheme.typography.labelLarge,
            color = EncoreColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (movable && other != null) {
            Text(
                "Play here",
                style = MaterialTheme.typography.labelLarge,
                color = Color.Black,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** What [EncoreRemote.move] would do now, in words, or null when there is no second device. */
@Composable
fun moveLabel(): String? {
    val link by EncoreRemote.link.collectAsState()
    val follower by EncoreRemote.follower.collectAsState()
    return if (link != null) "Play here" else follower?.let { "Play on ${it.name}" }
}

/** The same button for the bar at the bottom of the PC window. */
@Composable
fun MoveMusic(
    modifier: Modifier = Modifier,
    iconOnly: Boolean = false,
) {
    val notice by EncoreRemote.notice.collectAsState()
    val label = moveLabel()
    val words = notice ?: label ?: return
    Row(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(EncoreColors.Raised)
            .clickable(enabled = notice == null, role = Role.Button, onClick = EncoreRemote::move)
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MetrolistIcons.Outlined.Devices, words, Modifier.size(18.dp), tint = EncoreColors.Ink)
        if (!iconOnly) {
            Text(
                words,
                style = MaterialTheme.typography.labelLarge,
                color = EncoreColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
    }
}

/** The volume of the device that plays, which may also be changed over there. */
@Composable
internal fun OtherDeviceVolume(modifier: Modifier = Modifier) {
    var volume by remember { mutableFloatStateOf(EncoreRemote.volume() ?: 0f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(dragging) {
        while (!dragging) {
            delay(500)
            (EncoreRemote.volumeShown.value ?: EncoreRemote.volume())?.let { volume = it }
        }
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Volume", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = volume,
            onValueChange = {
                dragging = true
                volume = it
                EncoreRemote.setVolume(it)
            },
            onValueChangeFinished = { dragging = false },
            modifier = Modifier.weight(1f).semantics { contentDescription = "Volume of the other device" },
        )
        Text("${(volume * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
    }
}

/** The artist line of the small players, which have no room for [PlayingOn]. */
@Composable
fun withDevice(artists: String): String {
    val link by EncoreRemote.link.collectAsState()
    return link?.let { "On ${it.name} · $artists" } ?: artists
}

/** Offers to pair with the user's other device once it shows up on the network. */
@Composable
internal fun PairWhenNearby(side: Dp) {
    val needsPermission by EncoreRemote.needsPermission.collectAsState()
    val ask = EncoreRemote.askPermission
    if (needsPermission && ask != null) {
        EncoreCard(
            "Control your PC from here",
            "Android asks first before Encore may find your PC on the home network.",
            Modifier.padding(horizontal = side).padding(bottom = 16.dp).fillMaxWidth(),
        ) { Play("Allow", ask) }
        return
    }
    val nearby by EncoreRemote.nearby.collectAsState()
    val device = nearby ?: return
    EncoreCard(
        if (device.refused) "${device.name} uses another account" else "Control ${device.name} from here",
        if (device.refused) {
            "Sign in to the same YouTube account and channel on both devices, then try again."
        } else {
            "Pair once and each device can control the other's music. Check that both show the same code, then approve on both."
        },
        Modifier.padding(horizontal = side).padding(bottom = 16.dp).fillMaxWidth(),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val label =
                when {
                    device.connecting -> "Connecting…"
                    device.refused -> "Try again"
                    else -> "Pair"
                }
            Play(label) { if (!device.connecting) EncoreRemote.pair(device.id) }
            Chip("Not now", false) { EncoreRemote.notNow(device.id) }
        }
    }
}
