/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.ui.encore

import com.metrolist.shared.encore.EncoreStats
import com.metrolist.shared.encore.PlayRecord
import com.metrolist.shared.encore.localStart

private val MONTHS =
    listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

internal fun monthName(month: Int): String = MONTHS[(month - 1).mod(12)]

internal fun dayName(day: Long): String = EncoreStats.date(day).let { "${it.day} ${monthName(it.month)}" }

internal fun hourName(hour: Int): String = "${(hour % 12).let { if (it == 0) 12 else it }} ${if (hour < 12) "am" else "pm"}"

internal fun clockTime(play: PlayRecord): String {
    val minutes = (play.localStart.mod(86_400_000L) / 60_000).toInt()
    val hour = minutes / 60
    return "${(hour % 12).let { if (it == 0) 12 else it }}:${(minutes % 60).toString().padStart(2, '0')} ${if (hour < 12) "am" else "pm"}"
}

internal fun songTime(ms: Long): String = "${ms / 60_000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

internal fun duration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        ms < 60_000 -> "${ms / 1000} s"
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0L -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

internal fun seconds(ms: Long): String = "${ms / 1000}.${ms % 1000 / 100} seconds"

internal fun percent(share: Float): String = "${(share * 100 + 0.5f).toInt()}%"

internal fun count(
    number: Int,
    one: String,
    many: String = "${one}s",
): String = "$number ${if (number == 1) one else many}"
