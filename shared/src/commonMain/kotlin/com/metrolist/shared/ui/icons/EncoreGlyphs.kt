/** Encore. Glyphs from Prism (github.com/Yigder/Prism), GPL-3.0. */

package com.metrolist.shared.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun glyph(name: String, mirror: Boolean, line: String, solid: String = "", tint: String = ""): ImageVector =
    ImageVector.Builder("Encore.$name", 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
        val ink = SolidColor(Color.Black)
        if (tint.isNotEmpty()) addPath(PathParser().parsePathString(tint).toNodes(), fill = ink, fillAlpha = 0.22f)
        if (solid.isNotEmpty()) addPath(PathParser().parsePathString(solid).toNodes(), fill = ink)
        if (line.isNotEmpty()) addPath(PathParser().parsePathString(line).toNodes(), stroke = ink, strokeLineWidth = 1.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()

internal object EncoreGlyphs {
    val SidePanel by lazy { glyph("SidePanel", true, "M5.5 5h13a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z M9.5 5v14", "") }
    val SidePanelOn by lazy { glyph("SidePanelOn", true, "M5.5 5h13a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z M9.5 5v14", "", "M5.5 5h4v14h-4a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z") }
    val Previous by lazy { glyph("Previous", false, "M5.25 5.5v13", "M18.5 6.4v11.2a.9.9 0 0 1-1.4.75l-8.3-5.6a.9.9 0 0 1 0-1.5l8.3-5.6a.9.9 0 0 1 1.4.75z") }
    val Next by lazy { glyph("Next", false, "M18.75 5.5v13", "M5.5 6.4v11.2a.9.9 0 0 0 1.4.75l8.3-5.6a.9.9 0 0 0 0-1.5L6.9 5.65a.9.9 0 0 0-1.4.75z") }
    val Play by lazy { glyph("Play", false, "", "M7 5.6v12.8a1 1 0 0 0 1.53.85l10.2-6.4a1 1 0 0 0 0-1.7L8.53 4.75A1 1 0 0 0 7 5.6z") }
    val Pause by lazy { glyph("Pause", false, "", "M7.7 5h1.35a1.2 1.2 0 0 1 1.2 1.2v11.6a1.2 1.2 0 0 1 -1.2 1.2h-1.35a1.2 1.2 0 0 1 -1.2 -1.2v-11.6a1.2 1.2 0 0 1 1.2 -1.2z M14.95 5h1.35a1.2 1.2 0 0 1 1.2 1.2v11.6a1.2 1.2 0 0 1 -1.2 1.2h-1.35a1.2 1.2 0 0 1 -1.2 -1.2v-11.6a1.2 1.2 0 0 1 1.2 -1.2z") }
    val Shuffle by lazy { glyph("Shuffle", false, "M4 7.5h2.6c1.7 0 2.7.8 3.6 2.1l3.6 4.8c.9 1.3 1.9 2.1 3.6 2.1H20M4 16.5h2.6c1.2 0 2-.4 2.7-1.1M14.7 8.6c.7-.7 1.5-1.1 2.7-1.1H20M17.5 5 20 7.5 17.5 10M17.5 14 20 16.5 17.5 19", "") }
    val Repeat by lazy { glyph("Repeat", false, "M4.5 12v-2A2.5 2.5 0 0 1 7 7.5h12.5M17 5l2.5 2.5L17 10M19.5 12v2a2.5 2.5 0 0 1-2.5 2.5H4.5M7 19l-2.5-2.5L7 14", "") }
    val RepeatOne by lazy { glyph("RepeatOne", false, "M4.5 12v-2A2.5 2.5 0 0 1 7 7.5h12.5M17 5l2.5 2.5L17 10M19.5 12v2a2.5 2.5 0 0 1-2.5 2.5H4.5M7 19l-2.5-2.5L7 14 M11.1 10.9l1.2-.9v4", "") }
    val Queue by lazy { glyph("Queue", true, "M8.5 6.5h11M8.5 12h11M8.5 17.5h11", "M3.65 6.5a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z M3.65 12a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z M3.65 17.5a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z") }
    val Lyrics by lazy { glyph("Lyrics", false, "M5.5 5h13A1.5 1.5 0 0 1 20 6.5v9a1.5 1.5 0 0 1-1.5 1.5H10l-4 3.25V17h-.5A1.5 1.5 0 0 1 4 15.5v-9A1.5 1.5 0 0 1 5.5 5z M8 9.5h8M8 12.75h5", "") }
    val LyricsOn by lazy { glyph("LyricsOn", false, "M5.5 5h13A1.5 1.5 0 0 1 20 6.5v9a1.5 1.5 0 0 1-1.5 1.5H10l-4 3.25V17h-.5A1.5 1.5 0 0 1 4 15.5v-9A1.5 1.5 0 0 1 5.5 5z M8 9.5h8M8 12.75h5", "", "M5.5 5h13A1.5 1.5 0 0 1 20 6.5v9a1.5 1.5 0 0 1-1.5 1.5H10l-4 3.25V17h-.5A1.5 1.5 0 0 1 4 15.5v-9A1.5 1.5 0 0 1 5.5 5z") }
    val Heart by lazy { glyph("Heart", false, "M12 19.6s-7.25-4.3-7.25-9.65A3.95 3.95 0 0 1 12 7.6a3.95 3.95 0 0 1 7.25 2.35c0 5.35-7.25 9.65-7.25 9.65z", "") }
    val HeartOn by lazy { glyph("HeartOn", false, "M12 19.6s-7.25-4.3-7.25-9.65A3.95 3.95 0 0 1 12 7.6a3.95 3.95 0 0 1 7.25 2.35c0 5.35-7.25 9.65-7.25 9.65z", "M12 19.6s-7.25-4.3-7.25-9.65A3.95 3.95 0 0 1 12 7.6a3.95 3.95 0 0 1 7.25 2.35c0 5.35-7.25 9.65-7.25 9.65z") }
    val MoreVertical by lazy { glyph("MoreVertical", false, "", "M10.5 5.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z M10.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z M10.5 18.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z") }
    val More by lazy { glyph("More", false, "", "M4 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z M10.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z M17 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z") }
    val Home by lazy { glyph("Home", false, "M4.5 10.2 12 4.5l7.5 5.7V19a1 1 0 0 1-1 1h-13a1 1 0 0 1-1-1z M9.75 20v-5.25h4.5V20", "") }
    val HomeOn by lazy { glyph("HomeOn", false, "M4.5 10.2 12 4.5l7.5 5.7V19a1 1 0 0 1-1 1h-13a1 1 0 0 1-1-1z M9.75 20v-5.25h4.5V20", "", "M4.5 10.2 12 4.5l7.5 5.7V19a1 1 0 0 1-1 1h-13a1 1 0 0 1-1-1z") }
    val Search by lazy { glyph("Search", false, "M4.5 10.75a6.25 6.25 0 1 0 12.5 0a6.25 6.25 0 1 0 -12.5 0z M15.4 15.4 19.75 19.75", "") }
    val Library by lazy { glyph("Library", false, "M4.75 4.5h1.75a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-1.75a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z M10.25 4.5h1.75a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-1.75a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z M14.75 19.5h3.75L21 5.25h-3.75z", "") }
    val LibraryOn by lazy { glyph("LibraryOn", false, "M4.75 4.5h1.75a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-1.75a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z M10.25 4.5h1.75a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-1.75a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z M14.75 19.5h3.75L21 5.25h-3.75z", "", "M4.75 4.5h1.75a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-1.75a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z M10.25 4.5h1.75a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-1.75a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z M14.75 19.5h3.75L21 5.25h-3.75z") }
    val Video by lazy { glyph("Video", false, "M5.75 6h7.5a2.25 2.25 0 0 1 2.25 2.25v7.5a2.25 2.25 0 0 1 -2.25 2.25h-7.5a2.25 2.25 0 0 1 -2.25 -2.25v-7.5a2.25 2.25 0 0 1 2.25 -2.25z M15.5 10.25l4.2-2.45a.55.55 0 0 1 .8.48v7.44a.55.55 0 0 1-.8.48l-4.2-2.45", "") }
    val Moon by lazy { glyph("Moon", false, "M19.25 14.6A7.75 7.75 0 1 1 9.4 4.75a7.2 7.2 0 0 0 9.85 9.85z", "") }
    val Share by lazy { glyph("Share", false, "M12 15V4.5M8.25 8.25 12 4.5l3.75 3.75M7 11.5h-.5A1.5 1.5 0 0 0 5 13v5a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 18v-5a1.5 1.5 0 0 0-1.5-1.5H17", "") }
    val Cast by lazy { glyph("Cast", false, "M4 9V7a1.5 1.5 0 0 1 1.5-1.5h13A1.5 1.5 0 0 1 20 7v10a1.5 1.5 0 0 1-1.5 1.5H14M4 13a5.5 5.5 0 0 1 5.5 5.5M4 16.25a2.25 2.25 0 0 1 2.25 2.25", "") }
    val VolumeUp by lazy { glyph("VolumeUp", true, "M4.5 9.5h2.75L11 6.25v11.5L7.25 14.5H4.5a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1zM14.5 9.5a3.5 3.5 0 0 1 0 5M17 7a7 7 0 0 1 0 10", "") }
    val VolumeDown by lazy { glyph("VolumeDown", true, "M4.5 9.5h2.75L11 6.25v11.5L7.25 14.5H4.5a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1zM14.5 9.5a3.5 3.5 0 0 1 0 5", "") }
    val VolumeOff by lazy { glyph("VolumeOff", true, "M4.5 9.5h2.75L11 6.25v11.5L7.25 14.5H4.5a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1zM15 9.5l5 5M20 9.5l-5 5", "") }
    val Settings by lazy { glyph("Settings", false, "M4 8h8.5M16.5 8H20M4 16h3.5M11.5 16H20 M12.5 8a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z M7.5 16a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z", "") }
    val SettingsOn by lazy { glyph("SettingsOn", false, "M4 8h8.5M16.5 8H20M4 16h3.5M11.5 16H20 M12.5 8a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z M7.5 16a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z", "", "M12.5 8a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z M7.5 16a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z") }
    val History by lazy { glyph("History", false, "M4.5 12a7.5 7.5 0 1 0 2.2-5.3M6.7 3.2v3.5h3.5M12 8v4l2.75 1.75", "") }
    val Stats by lazy { glyph("Stats", false, "M3.5 12h3.25l2-5 3.5 10 2.5-7 1.5 2h4.25", "") }
    val ChevronDown by lazy { glyph("ChevronDown", false, "M5.5 9.25 12 15.75l6.5-6.5", "") }
    val ChevronUp by lazy { glyph("ChevronUp", false, "M5.5 14.75 12 8.25l6.5 6.5", "") }
    val ChevronRight by lazy { glyph("ChevronRight", true, "M9.25 5.5 15.75 12l-6.5 6.5", "") }
    val Download by lazy { glyph("Download", false, "M12 4.5V15M7.75 11 12 15.25 16.25 11M5 19.5h14", "") }
    val Close by lazy { glyph("Close", false, "M6.5 6.5l11 11M17.5 6.5l-11 11", "") }
    val Check by lazy { glyph("Check", false, "M5.5 12.5l4 4 9-9", "") }
    val Add by lazy { glyph("Add", false, "M12 5v14M5 12h14", "") }
    val Remove by lazy { glyph("Remove", false, "M5 12h14", "") }
    val Speed by lazy { glyph("Speed", false, "M4.75 17.5a8.25 8.25 0 1 1 14.5 0M12 14l3.75-4.5", "M10.6 14a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z") }
    val Equalizer by lazy { glyph("Equalizer", false, "M6 4.5v8M6 17.25v2.25M12 4.5v1.75M12 10.75v8.75M18 4.5v6M18 15.25v4.25 M3.75 15a2.25 2.25 0 1 0 4.5 0a2.25 2.25 0 1 0 -4.5 0z M9.75 8.5a2.25 2.25 0 1 0 4.5 0a2.25 2.25 0 1 0 -4.5 0z M15.75 13a2.25 2.25 0 1 0 4.5 0a2.25 2.25 0 1 0 -4.5 0z", "") }
    val Headphones by lazy { glyph("Headphones", false, "M4.5 15v-2.5a7.5 7.5 0 0 1 15 0V15 M5 13.5h1.5a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-1.5a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z M17.5 13.5h1.5a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-1.5a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z", "") }
    val Person by lazy { glyph("Person", false, "M8.25 8.5a3.75 3.75 0 1 0 7.5 0a3.75 3.75 0 1 0 -7.5 0z M4.75 19.75a7.25 7.25 0 0 1 14.5 0", "") }
    val PersonAdd by lazy { glyph("PersonAdd", false, "M6.5 8.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z M3.5 19.75a6.5 6.5 0 0 1 13 0M19 7v6M16 10h6", "") }
    val Edit by lazy { glyph("Edit", false, "M4.5 19.5l.9-3.85L15.6 5.45a1.6 1.6 0 0 1 2.26 0l.69.69a1.6 1.6 0 0 1 0 2.26L8.35 18.6zM13.75 7.3l2.95 2.95", "") }
    val Delete by lazy { glyph("Delete", false, "M4.5 6.5h15M9.5 6.5V5a1 1 0 0 1 1-1h3a1 1 0 0 1 1 1v1.5M6.5 6.5l.85 12.1a1.5 1.5 0 0 0 1.5 1.4h6.3a1.5 1.5 0 0 0 1.5-1.4l.85-12.1M10 10.5v5.5M14 10.5v5.5", "") }
    val Fullscreen by lazy { glyph("Fullscreen", false, "M4 9V5.5A1.5 1.5 0 0 1 5.5 4H9M15 4h3.5A1.5 1.5 0 0 1 20 5.5V9M20 15v3.5a1.5 1.5 0 0 1-1.5 1.5H15M9 20H5.5A1.5 1.5 0 0 1 4 18.5V15", "") }
    val FullscreenExit by lazy { glyph("FullscreenExit", false, "M9 4v3.5A1.5 1.5 0 0 1 7.5 9H4M20 9h-3.5A1.5 1.5 0 0 1 15 7.5V4M15 20v-3.5a1.5 1.5 0 0 1 1.5-1.5H20M4 15h3.5A1.5 1.5 0 0 1 9 16.5V20", "") }
    val PictureInPicture by lazy { glyph("PictureInPicture", false, "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z", "M13 12h4a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1z") }
    val Radio by lazy { glyph("Radio", false, "M8.6 15.4a4.8 4.8 0 0 1 0-6.8M15.4 8.6a4.8 4.8 0 0 1 0 6.8M5.9 18.1a8.6 8.6 0 0 1 0-12.2M18.1 5.9a8.6 8.6 0 0 1 0 12.2", "M10.25 12a1.75 1.75 0 1 0 3.5 0a1.75 1.75 0 1 0 -3.5 0z") }
    val Podcasts by lazy { glyph("Podcasts", false, "M12 14v6.5M8.5 14a4.95 4.95 0 1 1 7 0M6 16.5a8.5 8.5 0 1 1 12 0", "M10 10.5a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z") }
    val Groups by lazy { glyph("Groups", false, "M5.75 8.5a3.25 3.25 0 1 0 6.5 0a3.25 3.25 0 1 0 -6.5 0z M3 19.5a6 6 0 0 1 12 0M17 14a4.5 4.5 0 0 1 4.5 4.5 M14.25 9.25a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z", "") }
    val Link by lazy { glyph("Link", false, "M10 14l4-4M8.75 11.25 7 13a3.55 3.55 0 0 0 5 5l1.75-1.75M15.25 12.75 17 11a3.55 3.55 0 0 0-5-5l-1.75 1.75", "") }
    val Copy by lazy { glyph("Copy", false, "M10.5 8.5h7.5a2 2 0 0 1 2 2v7.5a2 2 0 0 1 -2 2h-7.5a2 2 0 0 1 -2 -2v-7.5a2 2 0 0 1 2 -2z M15.5 5.5A1.5 1.5 0 0 0 14 4H5.5A1.5 1.5 0 0 0 4 5.5V14a1.5 1.5 0 0 0 1.5 1.5", "") }
    val Handoff by lazy { glyph("Handoff", false, "M5.5 3.5h4a2 2 0 0 1 2 2v13a2 2 0 0 1 -2 2h-4a2 2 0 0 1 -2 -2v-13a2 2 0 0 1 2 -2z M6.5 17.5h2M14 12h7M18 9l3 3-3 3", "") }
    val PlaylistAdd by lazy { glyph("PlaylistAdd", true, "M4.5 6.5h13M4.5 11.5h13M4.5 16.5h6.5M17 14v6M14 17h6", "") }
    val PlaylistPlay by lazy { glyph("PlaylistPlay", true, "M4.5 6.5h15M4.5 11.5h15M4.5 16.5h8", "M15.5 14.4v4.7a.6.6 0 0 0 .9.5l3.7-2.35a.6.6 0 0 0 0-1l-3.7-2.35a.6.6 0 0 0-.9.5z") }
    val Info by lazy { glyph("Info", false, "M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z M12 11v5", "M11 8.25a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z") }
    val Refresh by lazy { glyph("Refresh", false, "M19.5 12a7.5 7.5 0 1 1-2.2-5.3M17.3 3.2v3.5h-3.5", "") }
    val Sync by lazy { glyph("Sync", false, "M4.5 12a7.5 7.5 0 0 1 13.1-5M17.6 3.5V7h-3.5M19.5 12a7.5 7.5 0 0 1-13.1 5M6.4 20.5V17h3.5", "") }
    val ThumbDown by lazy { glyph("ThumbDown", false, "M16.5 13.5V4.7h2a1.5 1.5 0 0 1 1.5 1.5V12a1.5 1.5 0 0 1-1.5 1.5z M16.5 13.5l-3.6 6a1.3 1.3 0 0 1-2.4-.9l.7-3.6H6a1.75 1.75 0 0 1-1.7-2.1l1.3-6.6a2 2 0 0 1 2-1.6h8.9", "") }
    val ThumbDownOn by lazy { glyph("ThumbDownOn", false, "M16.5 13.5V4.7h2a1.5 1.5 0 0 1 1.5 1.5V12a1.5 1.5 0 0 1-1.5 1.5z M16.5 13.5l-3.6 6a1.3 1.3 0 0 1-2.4-.9l.7-3.6H6a1.75 1.75 0 0 1-1.7-2.1l1.3-6.6a2 2 0 0 1 2-1.6h8.9", "M16.5 13.5V4.7h2a1.5 1.5 0 0 1 1.5 1.5V12a1.5 1.5 0 0 1-1.5 1.5z M16.5 13.5l-3.6 6a1.3 1.3 0 0 1-2.4-.9l.7-3.6H6a1.75 1.75 0 0 1-1.7-2.1l1.3-6.6a2 2 0 0 1 2-1.6h8.9") }
    val Star by lazy { glyph("Star", false, "M12 4.1l2.29 5.34 5.79.53-4.37 3.84 1.29 5.67L12 16.5l-5 2.98 1.29-5.67-4.37-3.84 5.79-.53z", "") }
    val StarOn by lazy { glyph("StarOn", false, "M12 4.1l2.29 5.34 5.79.53-4.37 3.84 1.29 5.67L12 16.5l-5 2.98 1.29-5.67-4.37-3.84 5.79-.53z", "M12 4.1l2.29 5.34 5.79.53-4.37 3.84 1.29 5.67L12 16.5l-5 2.98 1.29-5.67-4.37-3.84 5.79-.53z") }
    val Translate by lazy { glyph("Translate", false, "M3.5 6.5H13M8.25 4v2.5M11.4 6.5c-.6 4-3.4 7.3-6.9 8.9M6.4 9.6c1.4 2.4 3.4 4 5.6 4.9M13 20.5l3.8-9.5 3.8 9.5M14.4 17.3h4.8", "") }
    val Palette by lazy { glyph("Palette", false, "M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z", "M12 4a8 8 0 0 0 0 16z") }
    val ArrowBack by lazy { glyph("ArrowBack", true, "M19.5 12H4.75M10.75 6 4.75 12l6 6", "") }
    val ArrowForward by lazy { glyph("ArrowForward", true, "M4.5 12h14.75M13.25 6l6 6-6 6", "") }
    val Login by lazy { glyph("Login", true, "M14 4.5h3.5a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H14M4.5 12H14M10.5 8.5 14 12l-3.5 3.5", "") }
    val Logout by lazy { glyph("Logout", true, "M10 4.5H6.5a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2H10M10 12h9.5M16 8.5l3.5 3.5-3.5 3.5", "") }
    val OpenInNew by lazy { glyph("OpenInNew", true, "M13.5 4.5h6v6M19.5 4.5l-8.5 8.5M18.5 14v4a1.5 1.5 0 0 1-1.5 1.5H6A1.5 1.5 0 0 1 4.5 18V7A1.5 1.5 0 0 1 6 5.5h4", "") }
    val TrendingUp by lazy { glyph("TrendingUp", true, "M3.5 16.5l5.5-5.5 4 4 7.5-7.5M15 7.5h5.5V13", "") }
    val Album by lazy { glyph("Album", false, "M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z M9.75 12a2.25 2.25 0 1 0 4.5 0a2.25 2.25 0 1 0 -4.5 0z", "") }
    val Song by lazy { glyph("Song", false, "M6 17a2.75 2.75 0 1 0 5.5 0a2.75 2.75 0 1 0 -5.5 0z M11.5 17V4.5c2.6.4 5.1 1.9 6 4.6", "") }
    val DragHandle by lazy { glyph("DragHandle", false, "M5 9.5h14M5 14.5h14", "") }
    val Pin by lazy { glyph("Pin", false, "M9 4.25h6l-1 5.25 3.25 3.25v1.5H6.75v-1.5L10 9.5z M12 14.25v5.5", "") }
    val PinOn by lazy { glyph("PinOn", false, "M9 4.25h6l-1 5.25 3.25 3.25v1.5H6.75v-1.5L10 9.5z M12 14.25v5.5", "M9 4.25h6l-1 5.25 3.25 3.25v1.5H6.75v-1.5L10 9.5z") }
    val Mic by lazy { glyph("Mic", false, "M12 3.75h0a3 3 0 0 1 3 3v4.5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-4.5a3 3 0 0 1 3 -3z M5.75 11.5a6.25 6.25 0 0 0 12.5 0M12 17.75v2.75", "") }
    val MicOn by lazy { glyph("MicOn", false, "M12 3.75h0a3 3 0 0 1 3 3v4.5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-4.5a3 3 0 0 1 3 -3z M5.75 11.5a6.25 6.25 0 0 0 12.5 0M12 17.75v2.75", "M12 3.75h0a3 3 0 0 1 3 3v4.5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-4.5a3 3 0 0 1 3 -3z") }
    val Lock by lazy { glyph("Lock", false, "M7.5 10.5h9a2 2 0 0 1 2 2v5.25a2 2 0 0 1 -2 2h-9a2 2 0 0 1 -2 -2v-5.25a2 2 0 0 1 2 -2z M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5", "") }
    val Globe by lazy { glyph("Globe", false, "M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z M12 4c-2.2 2.2-3.3 5-3.3 8s1.1 5.8 3.3 8c2.2-2.2 3.3-5 3.3-8S14.2 6.2 12 4zM4 12h16", "") }
}

/** The glyphs the desktop module draws itself. */
object EncoreIcons {
    val SidePanel: ImageVector get() = EncoreGlyphs.SidePanel
    val SidePanelOn: ImageVector get() = EncoreGlyphs.SidePanelOn
}
