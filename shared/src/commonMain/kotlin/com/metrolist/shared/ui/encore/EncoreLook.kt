/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import com.metrolist.shared.generated.resources.encore_outfit
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.EncoreStore
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.atan2

/** Colours of the stage. The four chart colours were checked for colour-blind separation on [Card]. */
object EncoreColors {
    val Ground = Color(0xFF000000)
    val Card = Color(0xFF19191E)
    val Raised = Color(0xFF29292F)
    val Line = Color(0xFF303037)
    val Ink = Color(0xFFF6F6F8)
    val Soft = Color(0xFFB4B4BD)
    val Tungsten = Color(0xFFF6F6F8)
    val Phone = Color(0xFFE8663C)
    val Pc = Color(0xFF2A93C4)
    val Series = listOf(Phone, Pc, Color(0xFFC08A12), Color(0xFFD6558F))
    val Heat = listOf(Color(0xFF29292F), Color(0xFF6E3426), Color(0xFFA84A2D), Color(0xFFE8663C), Color(0xFFFFB28F))
}

/** Outfit, one variable file. Scripts it lacks, such as Bangla, fall back to the system's own font. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun outfit(): FontFamily =
    FontFamily(
        listOf(200, 300, 400, 500, 600, 700).map {
            Font(Res.font.encore_outfit, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
        },
    )

/** Thin and large at the top, calm in the middle, firm only for small labels. Used unless the listener picked another font. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun encoreTypography(base: Typography): Typography {
    val family = outfit()
    return remember(base, family) {
        fun TextStyle.set(
            size: Float,
            line: Float,
            weight: Int,
            tracking: Float = 0f,
        ) = copy(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = tracking.em)

        val displayLarge = base.displayLarge.set(56f, 64f, 200, -0.03f)
        val displayMedium = base.displayMedium.set(44f, 54f, 200, -0.025f)
        val displaySmall = base.displaySmall.set(36f, 46f, 200, -0.02f)
        val headlineLarge = base.headlineLarge.set(34f, 44f, 200, -0.02f)
        val headlineMedium = base.headlineMedium.set(28f, 38f, 300, -0.015f)
        val headlineSmall = base.headlineSmall.set(24f, 34f, 300, -0.01f)
        val titleLarge = base.titleLarge.set(21f, 30f, 300, -0.01f)
        val titleMedium = base.titleMedium.set(16f, 23f, 500)
        val titleSmall = base.titleSmall.set(14f, 20f, 500)
        val bodyLarge = base.bodyLarge.set(16f, 23f, 400)
        val bodyMedium = base.bodyMedium.set(14.5f, 21f, 400)
        val bodySmall = base.bodySmall.set(13f, 18f, 400)
        val labelLarge = base.labelLarge.set(14f, 19f, 500, 0.01f)
        val labelMedium = base.labelMedium.set(12.5f, 17f, 500, 0.02f)
        val labelSmall = base.labelSmall.set(11.5f, 15f, 500, 0.03f)
        base.copy(
            displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall, titleLarge, titleMedium, titleSmall,
            bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall,
            displayLargeEmphasized = displayLarge,
            displayMediumEmphasized = displayMedium,
            displaySmallEmphasized = displaySmall,
            headlineLargeEmphasized = headlineLarge,
            headlineMediumEmphasized = headlineMedium,
            headlineSmallEmphasized = headlineSmall,
            titleLargeEmphasized = titleLarge,
            titleMediumEmphasized = titleMedium,
            titleSmallEmphasized = titleSmall,
            bodyLargeEmphasized = bodyLarge,
            bodyMediumEmphasized = bodyMedium,
            bodySmallEmphasized = bodySmall,
            labelLargeEmphasized = labelLarge,
            labelMediumEmphasized = labelMedium,
            labelSmallEmphasized = labelSmall,
        )
    }
}

/** House lights down: keeps white text readable over a white cover. */
@Composable
fun EncoreDimmer(
    modifier: Modifier = Modifier,
    top: Float = 0.42f,
    bottom: Float = 0.62f,
) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = top), Color.Black.copy(alpha = bottom))))
    }
}

/** How often each part of the song was heard, scaled to 0..1; null until something is known. */
@Composable
fun rememberReplayHeat(songId: String?): List<Float>? {
    val plays by EncoreStore.plays.collectAsState()
    val heat by produceState<List<Float>?>(null, songId, plays) {
        value = null
        if (songId == null) return@produceState
        value =
            withContext(Dispatchers.Default) {
                val counts = EncoreStats.heat(songId, plays)
                val top = counts.maxOrNull() ?: return@withContext null
                // One play heard once is flat, which is the truth: nothing has been replayed yet.
                val low = counts.min()
                counts.map { if (top == low) 0.25f else (it - low).toFloat() / (top - low) }
            }
    }
    return heat
}

private val FramedCover = Regex("""ytimg\.com/.*/(hqdefault|sddefault|default|0)\.""")

private object InsideBars : ContentScale {
    override fun computeScaleFactor(
        srcSize: Size,
        dstSize: Size,
    ): ScaleFactor = ContentScale.Crop.computeScaleFactor(srcSize, dstSize).let { ScaleFactor(it.scaleX * 4 / 3, it.scaleY * 4 / 3) }
}

private val VideoStill = Regex("""(ytimg\.com/vi(?:_webp)?/[^/?#]+/)(?:default|0|mqdefault|hqdefault|sddefault|hq720)(\.(?:jpg|webp))[^#]*""")

/** Asks for the large frame of a video. The image loader falls back to the small one where YouTube has no large one. */
internal fun sharpCover(url: String?): String? = url?.replace(VideoStill, "$1maxresdefault$2")

/** Fills the space with a cover. YouTube frames wide pictures with black bars at some sizes, and those are cut away. */
fun coverScale(url: String?): ContentScale = if (url != null && FramedCover.containsMatchIn(url)) InsideBars else ContentScale.Crop

@Composable
internal fun EncoreArt(
    url: String?,
    modifier: Modifier = Modifier,
) = sharpCover(url).let { AsyncImage(it, modifier.clipToBounds(), contentScale = coverScale(it)) }
