/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.encore.EncoreMood
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.ui.icons.EncoreGlyphs
import com.metrolist.shared.ui.playback.LocalPlaybackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One line where the listener says what they feel like, answered with a queue. */
@Composable
internal fun MoodBox(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val controller = LocalPlaybackController.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var words by rememberSaveable { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(false) }

    fun ask() {
        val asked = words.trim()
        if (asked.isEmpty() || looking) return
        focus.clearFocus()
        keyboard?.hide()
        looking = true
        answer = null
        scope.launch {
            try {
                val wish = EncoreMood.read(asked)
                val songs = withContext(Dispatchers.Default) { EncoreMood.songs(wish, EncoreStore.plays.value, today()) }
                answer =
                    when {
                        songs == null -> "YouTube didn't answer. Check your connection and try again."
                        songs.isEmpty() -> "Nothing fits that yet. Name a mood and a language, like \"slow Bangla songs\"."
                        else -> {
                            controller.playQueue(songs, queueTitle = asked.replaceFirstChar(Char::uppercase))
                            "Playing ${count(songs.size, "song")}" +
                                when (wish.leaveOut) {
                                    EncoreMood.LeaveOut.NOTHING -> ""
                                    EncoreMood.LeaveOut.LATELY -> ", without any you played here in the last two weeks"
                                    EncoreMood.LeaveOut.EVER -> ", without any Encore has seen you play"
                                }
                        }
                    }
            } finally {
                looking = false
            }
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(
            value = words,
            onValueChange = { words = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.onSurface),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { ask() }, onDone = { ask() }, onSearch = { ask() }),
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().semantics { contentDescription = "What do you feel like hearing?" },
            decorationBox = { field ->
                val shape = RoundedCornerShape(28.dp)
                Row(
                    Modifier.heightIn(min = 56.dp).background(scheme.surfaceContainer, shape).border(1.5.dp, EncoreSpectrum.ring, shape).padding(start = 20.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(EncoreGlyphs.Search, null, Modifier.padding(end = 12.dp).size(20.dp), tint = scheme.onSurfaceVariant)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (words.isEmpty()) {
                            Text(
                                "Type a mood, e.g. sad Hindi songs",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Light, fontStyle = FontStyle.Italic),
                                color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    }
                    if (looking) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), color = scheme.onSurface, strokeWidth = 2.dp) }
                    } else {
                        BareButton(EncoreGlyphs.Play, "Play this mood", if (words.isBlank()) null else ::ask, scheme.onSurface, 44.dp, 20.dp)
                    }
                }
            },
        )
        (answer ?: "Encore finds songs that match and plays them.").let { Text(it, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
    }
}
