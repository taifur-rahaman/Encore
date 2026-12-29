/** Encore, based on Metrolist. Licensed under GPL-3.0. */

@file:Suppress("FunctionName")

package com.metrolist.shared.ui.encore

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metrolist.shared.encore.ArtistStat
import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.ListeningReport
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun EncoreCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.background(EncoreColors.Card, RoundedCornerShape(24.dp)).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, color = EncoreColors.Ink)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Soft)
        }
        content()
    }
}

/** Reports the point under the cursor or finger, so every chart can say its exact value. */
internal fun Modifier.inspect(onPoint: (Offset?, Size) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val area = Size(size.width.toFloat(), size.height.toFloat())
                when (event.type) {
                    PointerEventType.Move, PointerEventType.Press, PointerEventType.Enter -> onPoint(event.changes.first().position, area)
                    PointerEventType.Exit -> onPoint(null, area)
                }
            }
        }
    }

@Composable
internal fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = EncoreColors.Ink)
}

@Composable
internal fun Axis(vararg labels: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft) }
    }
}

@Composable
internal fun Legend(items: List<Pair<String, Color>>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { (name, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.size(12.dp).background(color, RoundedCornerShape(3.dp)))
                        Text(name, style = MaterialTheme.typography.bodyMedium, color = EncoreColors.Ink, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** The day as a clock: midnight on top, longer where more music played. */
@Composable
internal fun ClockChart(report: ListeningReport) {
    val hours = report.phoneHours.zip(report.pcHours) { a, b -> a + b }
    val top = hours.max().coerceAtLeast(1)
    val busiest = hours.indexOf(hours.max())
    var shown by remember(report) { mutableStateOf<Int?>(null) }
    val hour = shown ?: busiest
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Midnight", style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft)
        Box(Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .matchParentSize()
                    .semantics { contentDescription = "Listening by hour. Busiest at ${hourName(busiest)}." }
                    .inspect { point, area ->
                        shown =
                            point?.let {
                                val turn = atan2(it.y - area.height / 2, it.x - area.width / 2) / (2 * PI) + 0.25
                                (turn * 24 + 0.5).toInt().mod(24)
                            }
                    },
            ) {
                val radius = size.minDimension / 2
                val inner = radius * 0.33f
                drawCircle(EncoreColors.Line, radius - 1, style = Stroke(1.dp.toPx()))
                hours.forEachIndexed { index, ms ->
                    val length = (radius - inner) * ms / top
                    val color = if (index == hour) EncoreColors.Tungsten else EncoreColors.Phone
                    val step = 2 * PI.toFloat() / 24
                    val middle = index * step - PI.toFloat() / 2
                    drawPath(wedge(inner, inner + length.coerceAtLeast(3f), middle, step * 0.42f), color)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hourName(hour), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = EncoreColors.Ink)
                Text(duration(hours[hour]), style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft)
            }
        }
        Text("Noon", style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft)
    }
}

private fun DrawScope.wedge(
    inner: Float,
    outer: Float,
    middle: Float,
    half: Float,
) = Path().apply {
    val steps = 6

    fun at(
        radius: Float,
        angle: Float,
    ) = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
    at(inner, middle - half).let { moveTo(it.x, it.y) }
    for (step in 0..steps) at(outer, middle - half + 2 * half * step / steps).let { lineTo(it.x, it.y) }
    for (step in steps downTo 0) at(inner, middle - half + 2 * half * step / steps).let { lineTo(it.x, it.y) }
    close()
}

@Composable
internal fun DeviceHoursChart(report: ListeningReport) {
    val top = report.phoneHours.zip(report.pcHours) { a, b -> a + b }.max().coerceAtLeast(1)
    var shown by remember(report) { mutableStateOf<Int?>(null) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .semantics { contentDescription = "Phone and PC listening for each hour" }
            .inspect { point, area -> shown = point?.let { (it.x / area.width * 24).toInt().coerceIn(0, 23) } },
    ) {
        val slot = size.width / 24
        val gap = 2.dp.toPx()
        val corner = CornerRadius(4.dp.toPx())
        repeat(24) { hour ->
            val pc = size.height * report.pcHours[hour] / top
            val phone = size.height * report.phoneHours[hour] / top
            val fade = if (shown == null || shown == hour) 1f else 0.45f
            if (pc > 0) {
                drawRoundRect(EncoreColors.Pc.copy(alpha = fade), Offset(hour * slot + gap / 2, size.height - pc), Size(slot - gap, pc), corner)
            }
            if (phone > gap) {
                val lift = if (pc > 0) gap else 0f
                drawRoundRect(
                    EncoreColors.Phone.copy(alpha = fade),
                    Offset(hour * slot + gap / 2, size.height - pc - phone),
                    Size(slot - gap, (phone - lift).coerceAtLeast(1f)),
                    corner,
                )
            }
        }
    }
    Axis("Midnight", "6 am", "Noon", "6 pm", "11 pm")
    Legend(listOf("Phone, ${duration(report.phoneHours.sum())}" to EncoreColors.Phone, "PC, ${duration(report.pcHours.sum())}" to EncoreColors.Pc))
    shown?.let { Caption("${hourName(it)}: phone ${duration(report.phoneHours[it])}, PC ${duration(report.pcHours[it])}") }
}

/** One square a day for the last [weeks] weeks, Monday on top. */
@Composable
internal fun CalendarChart(
    dayMs: Map<Long, Long>,
    today: Long,
    weeks: Int,
) {
    val weekday = (today + 3).mod(7L)
    val firstDay = today - weekday - (weeks - 1) * 7L
    var shown by remember(today, weeks) { mutableStateOf<Long?>(null) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(weeks / 7f)
            .semantics { contentDescription = "Listening on each day" }
            .inspect { point, area ->
                shown =
                    point
                        ?.let { firstDay + (it.x / area.width * weeks).toInt() * 7L + (it.y / area.height * 7).toInt().coerceIn(0, 6) }
                        ?.takeIf { it in firstDay..today }
            },
    ) {
        val cell = size.width / weeks
        val gap = (cell * 0.16f).coerceAtMost(3.dp.toPx())
        for (day in firstDay..today) {
            val index = day - firstDay
            val at = Offset(index / 7 * cell + gap / 2, index % 7 * cell + gap / 2)
            drawRoundRect(heatColor(dayMs[day] ?: 0), at, Size(cell - gap, cell - gap), CornerRadius(cell * 0.16f))
            if (day == shown) drawRoundRect(EncoreColors.Ink, at, Size(cell - gap, cell - gap), CornerRadius(cell * 0.16f), Stroke(2.dp.toPx()))
        }
    }
    Axis(*(0..3).map { monthName(EncoreStats.date(firstDay + (today - firstDay) * it / 3).month) }.toTypedArray())
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("None", style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft)
        EncoreColors.Heat.forEach { Box(Modifier.size(14.dp).background(it, RoundedCornerShape(3.dp))) }
        Text("2 hours or more", style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft)
    }
    shown?.let { Caption("${dayName(it)}: ${dayMs[it]?.let(::duration) ?: "nothing played"}") }
}

private fun heatColor(ms: Long): Color =
    EncoreColors.Heat[
        when {
            ms <= 0 -> 0
            ms < 1_800_000 -> 1
            ms < 3_600_000 -> 2
            ms < 7_200_000 -> 3
            else -> 4
        },
    ]

@Composable
internal fun StayingChart(report: ListeningReport) {
    var shown by remember(report) { mutableStateOf<Int?>(null) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .semantics { contentDescription = "Share of plays still going at each point of the song" }
            .inspect { point, area -> shown = point?.let { (it.x / area.width * 20 + 0.5f).toInt().coerceIn(0, 20) } },
    ) {
        for (line in 0..2) drawLine(EncoreColors.Line, Offset(0f, size.height * line / 2), Offset(size.width, size.height * line / 2), 1.dp.toPx())

        fun at(step: Int) = Offset(size.width * step / 20, size.height * (1 - report.staying[step]))
        val curve = Path().apply { (0..20).forEach { step -> at(step).let { if (step == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
        val area =
            Path().apply {
                addPath(curve)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
        drawPath(area, EncoreColors.Phone.copy(alpha = 0.22f))
        drawPath(curve, EncoreColors.Phone, style = Stroke(2.5.dp.toPx()))
        shown?.let {
            drawCircle(EncoreColors.Card, 7.dp.toPx(), at(it))
            drawCircle(EncoreColors.Phone, 5.dp.toPx(), at(it))
        }
    }
    Axis("Start", "Halfway", "End")
    val step = shown
    Caption(
        if (step == null) {
            "${percent(report.staying[20])} of plays reach the end"
        } else {
            "${percent(report.staying[step])} are still going ${step * 5}% of the way in"
        },
    )
}

/** Share of each month's listening for the artists with the most time, everyone else together. */
@Composable
internal fun TasteChart(
    artists: List<ArtistStat>,
    totals: List<Long>,
    thisMonth: Int,
) {
    val top = artists.sortedByDescending { it.months.sum() }.take(4)
    var shown by remember(artists) { mutableStateOf<Int?>(null) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .semantics { contentDescription = "Share of listening by artist for the last twelve months" }
            .inspect { point, area -> shown = point?.let { (it.x / area.width * 12).toInt().coerceIn(0, 11) } },
    ) {
        val slot = size.width / 12
        val gap = 3.dp.toPx()
        repeat(12) { month ->
            val total = totals[month]
            if (total <= 0) return@repeat
            var bottom = size.height
            val fade = if (shown == null || shown == month) 1f else 0.45f
            drawRoundRect(EncoreColors.Raised.copy(alpha = fade), Offset(month * slot + gap / 2, 0f), Size(slot - gap, size.height), CornerRadius(4.dp.toPx()))
            top.forEachIndexed { index, artist ->
                val part = size.height * artist.months[month] / total
                if (part > gap) {
                    drawRect(EncoreColors.Series[index].copy(alpha = fade), Offset(month * slot + gap / 2, bottom - part + gap / 2), Size(slot - gap, part - gap / 2))
                }
                bottom -= part
            }
        }
    }
    Axis(monthName(thisMonth + 1), monthName(thisMonth + 5), monthName(thisMonth + 9), monthName(thisMonth))
    Legend(top.mapIndexed { index, artist -> artist.name to EncoreColors.Series[index] } + ("Everyone else" to EncoreColors.Raised))
    shown?.let { month ->
        val best = top.maxByOrNull { it.months[month] }?.takeIf { it.months[month] > 0 }
        Caption("${monthName(thisMonth + 1 + month)}: ${duration(totals[month])}" + (best?.let { ", ${it.name} ${duration(it.months[month])}" } ?: ""))
    }
}

@Composable
internal fun WeekdayChart(report: ListeningReport) {
    val top = report.weekdays.max().coerceAtLeast(1)
    val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        report.weekdays.forEachIndexed { index, ms ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((108f * ms / top).coerceAtLeast(3f).dp)
                        .background(EncoreColors.Phone, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)),
                )
                Text(names[index], style = MaterialTheme.typography.bodySmall, color = EncoreColors.Soft, maxLines = 1)
                Text(if (ms >= 3_600_000) "${ms / 3_600_000}.${ms % 3_600_000 / 360_000} h" else "${ms / 60_000} m", style = MaterialTheme.typography.labelSmall, color = EncoreColors.Ink, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun HeatStrip(
    heat: List<Float>,
    color: Color,
    onPick: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier.fillMaxWidth().height(84.dp).pointerInput(heat) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Release) onPick((event.changes.first().position.x / size.width).coerceIn(0f, 1f))
                }
            }
        },
    ) {
        val slot = size.width / heat.size
        heat.forEachIndexed { index, value ->
            val tall = size.height * (0.1f + 0.9f * value)
            drawRoundRect(color, Offset(index * slot + slot * 0.18f, size.height - tall), Size(slot * 0.64f, tall), CornerRadius(slot * 0.3f))
        }
    }
}
