package com.metrolist.shared.encore

import com.metrolist.shared.cast.CastState
import com.metrolist.shared.deviceconnect.DeviceConnectManager
import com.metrolist.shared.ui.components.ConnectedDevicesContent
import com.metrolist.shared.ui.screens.libraryContentText
import com.metrolist.shared.ui.screens.LibraryContent
import com.metrolist.shared.ui.screens.LibraryAutoPlaylist
import com.metrolist.shared.ui.screens.HistoryContent
import com.metrolist.shared.ui.components.LibraryItemContainer
import com.metrolist.shared.model.SortDirection
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.HistorySortMode
import com.metrolist.shared.model.HistoryEntryUi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.metrolist.shared.ui.icons.EncoreGlyphs
import com.metrolist.shared.ui.encore.TransportModes
import com.metrolist.shared.ui.encore.TransportRow
import com.metrolist.shared.ui.design.expressive.components.ExpressiveMiniPlayer
import com.metrolist.shared.ui.navigation.AdaptiveNavigationItem
import com.metrolist.shared.ui.navigation.FloatingNavigation
import com.metrolist.shared.model.RepeatMode
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.ui.encore.EncoreColors
import com.metrolist.shared.ui.encore.EncoreHomeActions
import com.metrolist.shared.ui.encore.WeekStory
import com.metrolist.shared.ui.encore.WeekOnHome
import com.metrolist.shared.ui.encore.MoodBox
import com.metrolist.shared.ui.encore.encoreHome
import com.metrolist.shared.ui.encore.rememberEncoreHome
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.ui.screens.HomeContent
import com.metrolist.shared.ui.screens.HomeContentText
import com.metrolist.shared.ui.screens.HomeShelf
import com.metrolist.shared.ui.screens.HomeShelfHeaderAction
import com.metrolist.shared.ui.screens.HomeShelfStyle
import com.metrolist.shared.viewmodels.HomeViewModel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import com.metrolist.shared.ui.encore.EncorePlaylistScreen
import com.metrolist.shared.ui.encore.EncoreSongDialog
import com.metrolist.shared.ui.encore.EncoreStatsScreen
import com.metrolist.shared.ui.encore.encoreTypography
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.playback.PlaybackUiState
import com.metrolist.shared.ui.theme.MetrolistTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Draws every Encore screen. With `ENCORE_SHOTS` set it also saves pictures, using the play logs in `ENCORE_SYNC_DIR`. */
@OptIn(ExperimentalCoroutinesApi::class)
class EncoreScreensTest {
    private val shots = System.getenv("ENCORE_SHOTS")?.let(::File)

    // One thread draws and receives results, as in the app.
    private val ui = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    @BeforeTest fun start() = Dispatchers.setMain(ui)

    private object Quiet : PlaybackController {
        override val state = MutableStateFlow(PlaybackUiState())

        override fun play(
            song: SongItem,
            queue: List<SongItem>,
            songsOnly: Boolean,
        ) = Unit

        override fun shuffleQueue(
            songs: List<SongItem>,
            queueTitle: String?,
            songsOnly: Boolean,
        ) = Unit

        override fun togglePlayPause() = Unit

        override fun seekTo(positionMs: Long) = Unit

        override fun skipToNext() = Unit

        override fun skipToPrevious() = Unit

        override fun setPlaybackSpeed(speed: Float) = Unit

        override fun startRadio(song: SongItem) = Unit

        override fun playNext(songs: List<SongItem>) = Unit

        override fun addToQueue(songs: List<SongItem>) = Unit
    }

    private fun draw(
        name: String,
        width: Int,
        height: Int,
        density: Float,
        content: @Composable () -> Unit,
    ) = runBlocking(ui) {
        ImageComposeScene(width, height, Density(density), ui) {
            MetrolistTheme(darkTheme = true) {
                MaterialTheme(typography = encoreTypography(MaterialTheme.typography)) {
                    CompositionLocalProvider(LocalPlaybackController provides Quiet) {
                        Box(Modifier.fillMaxSize().background(EncoreColors.Ground)) { content() }
                    }
                }
            }
        }.use { scene ->
            // Fonts, numbers and covers arrive over several frames.
            var image = scene.render(0)
            repeat(if (shots == null) 10 else 30) { frame ->
                delay(100)
                image = scene.render((frame + 1) * 100_000_000L)
            }
            assertTrue(image.width == width)
            if (name.startsWith("stats")) {
                // Text below the two rows of buttons proves that the section itself was drawn.
                val pixels = image.toComposeImageBitmap().toPixelMap()
                val top = (150 * density).toInt()
                val written = (top until minOf(height, top + (400 * density).toInt()) step 2).any { y -> (0 until width step 2).any { x -> pixels[x, y].luminance() > 0.7f } }
                assertTrue(written, "$name is blank")
            }
            shots?.let {
                it.mkdirs()
                File(it, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }

    private fun load() {
        val folder = shots?.let { System.getenv("ENCORE_SYNC_DIR") }?.let(::File) ?: return
        val cache = File(shots, "log").apply { deleteRecursively() }
        val log = PlayLog(cache, "viewer").also { it.sync(DirectoryPlayFolder(folder)) }
        EncoreStore.plays.value = log.all()
        EncoreStore.deviceId = "demopc000001"
    }

    @AfterTest fun clear() {
        EncoreStore.plays.value = emptyList()
        Dispatchers.resetMain()
        ui.close()
    }

    @Test fun emptyStatsPageOnBothSizes() {
        draw("empty-pc", 1400, 700, 1f) { EncoreStatsScreen() }
        draw("empty-phone", 824, 1600, 2f) { EncoreStatsScreen() }
    }

    @Test fun statsPageOnBothSizes() {
        load()
        // Overview, songs, artists, time, habits, diary, records.
        repeat(7) { chapter ->
            draw("stats-pc-$chapter", 1400, 3000, 1f) { EncoreStatsScreen(onOpenClassic = {}, startChapter = chapter) }
            draw("stats-phone-$chapter", 824, 6000, 2f) { EncoreStatsScreen(onOpenClassic = {}, startChapter = chapter) }
        }
    }

    @Test fun connectedDevices() {
        val peer =
            DeviceConnectManager.PeerDevice("phone1", "Acme X100", "192.168.0.2", 1, DeviceConnectManager.PeerState.CONNECTED, "Acme X100")
        val state =
            DeviceConnectManager.State(
                enabled = true,
                localDeviceId = "pc1",
                localDeviceName = "My PC",
                peers = listOf(peer),
                pairedDevices =
                    listOf(
                        DeviceConnectManager.PairedDevice("phone1", peer.name, peer.model),
                        DeviceConnectManager.PairedDevice("tab1", "Old tablet", "Tablet"),
                    ),
            )
        EncoreStore.devices.value = listOf(SeenDevice("log1", "X100", "android", 0))
        try {
            EncoreDeviceNames.give(peer, "  My   phone ")
            assertEquals("My phone", EncoreDeviceNames.given.value["phone1"])
            assertEquals("My phone", EncoreDeviceNames.given.value["log1"])
            draw("connected-devices", 400, 900, 1f) { ConnectedDevicesContent(emptyList(), CastState(), {}, {}, {}, deviceState = state) }
        } finally {
            EncoreDeviceNames.give(peer, "")
        }
        assertTrue(EncoreDeviceNames.given.value.isEmpty())
    }

    @Test fun selfBuildingPlaylists() {
        load()
        EncorePlaylist.entries.forEach { playlist ->
            draw("${playlist.type}-pc", 1200, 700, 1f) { EncorePlaylistScreen(playlist, {}) }
            draw("${playlist.type}-phone", 824, 1700, 2f) { EncorePlaylistScreen(playlist, {}) }
        }
    }

    @Test fun weekStoryAndMoodBox() {
        load()
        val plays = EncoreStore.plays.value
        val last = plays.maxOfOrNull { it.day } ?: 0
        val week = EncoreWeek.of(plays, last - 6, last)
        if (week != null) {
            repeat(7) { page -> draw("week-$page", 540, 1000, 1.5f) { WeekStory(week, {}, page) } }
            draw("week-pc", 1200, 800, 1f) { WeekStory(week, {}, 1) }
            draw("week-home", 824, 700, 2f) { WeekOnHome(week) }
        }
        draw("mood", 824, 300, 2f) { MoodBox() }
    }

    @Test fun historyAndLibrary() {
        load()
        val plays = EncoreStore.plays.value.sortedByDescending { it.start }
        val entries =
            plays.mapIndexed { index, it ->
                HistoryEntryUi("$index", it.song.id, it.song.title, it.song.artists.joinToString { a -> a.name }, it.song.album, it.song.art, it.start, null, it.playedMs, device = if (index % 3 == 0) "Phone" else "PC")
            }
        val history: @Composable (Boolean) -> Unit = { phone ->
            HistoryContent(
                entries, entries, "", HistorySortMode.DATE_LISTENED, SortDirection.DESCENDING, {}, emptySet(), false, false, null, true,
                {}, {}, {}, {}, {}, {}, { _, _, _, _ -> }, { _, _ -> }, { _, _ -> }, { "December 2026" },
                onNavigateBack = if (phone) ({}) else null,
                onSongMenu = {},
            )
        }
        draw("history-pc", 1690, 1000, 1f) { history(false) }
        draw("history-phone", 824, 1800, 2f) { history(true) }
        val songs = plays.map { it.song }.distinctBy { it.id }.filter { it.art != null }
        val saved = listOf("Podcast", "Soul Food", "Study Music", "Your Listening History").mapIndexed { index, name -> PlaylistItem("PL$index", name, songs.getOrNull(index)?.art, "You", "${index * 41 + 1}") }
        val collections =
            listOf("Never skipped" to EncorePlaylist.NEVER_SKIPPED.type, "Gone quiet" to EncorePlaylist.GONE_QUIET.type, "After midnight" to EncorePlaylist.AFTER_MIDNIGHT.type, "Liked" to "auto_playlist_icon_liked", "Downloaded" to "auto_playlist_icon_downloaded")
                .map { (name, type) -> LibraryAutoPlaylist(type, name, "Songs you always let play", EncoreGlyphs.Star) }
        val library: @Composable (Boolean) -> Unit = { phone ->
            LibraryContent(
                text = libraryContentText(), items = saved, autoPlaylists = collections, hiddenItemKeys = emptySet(), isLoading = false, isGridView = true,
                selectedFilter = null, manualOrder = "", topPadding = 8.dp, useGridItemSize = phone, onFilterChange = {}, onGridViewChange = {}, onManualOrderChange = {},
                onItemClick = {}, onPlaySongs = { _, _ -> }, currentSongId = null, isPlaying = false, onAutoPlaylistClick = {}, searchQuery = "", isSearchOpen = false,
                onSearchQueryChange = {}, onSearchToggle = {}, contentMatchedSongs = emptyList(), contentSearchHasMore = false, onLoadMoreContentMatches = {}, scrollState = rememberLazyGridState(),
                itemContainer = { _, _, grid, click, content -> LibraryItemContainer(grid, {}, Modifier.clickable(onClick = click), content) },
            )
        }
        draw("library-pc", 1690, 1000, 1f) { library(false) }
        draw("library-phone", 824, 1800, 2f) { library(true) }
    }

    @Test fun homeSongAndRing() {
        load()
        val song = EncoreStore.plays.value.firstOrNull { it.song.title == "Hello" }?.song ?: PlayedSong("x", "First time", durationMs = 200_000)
        draw("song-phone", 824, 1700, 2f) { EncoreSongDialog(song) {} }
    }

    private val words = HomeContentText("Moods", "Speed dial", "New releases", "Similar to", "Podcasts", "Charts", "Album charts", "Playlists", "Recaps", "Shuffle", "Play all", "Keep listening", "Quick picks", "Forgotten", "Loading", "Try again", "Unavailable")

    /** Stands in for YouTube's part of Home, with covers from the demo log. */
    private fun fromYouTube(): List<HomeShelf> {
        val folder = System.getenv("ENCORE_SYNC_DIR")?.let(::File)
        val songs =
            if (folder == null) {
                // The spotlight only shows what has a cover.
                (1..12).map { PlayedSong("s$it", "Song $it", listOf(PlayedArtist("Artist $it")), art = "cover$it") }
            } else {
                PlayLog(File(shots ?: folder, "yt-log").apply { deleteRecursively() }, "viewer").also { it.sync(DirectoryPlayFolder(folder)) }.all().map { it.song }.distinctBy { it.id }
            }
        val albums = songs.reversed().map { AlbumItem("al${it.id}", it.album ?: it.title, it.art, it.artists.map { artist -> ArtistTiny(artist.id, artist.name) }) }
        return listOf(
            HomeShelf("speed_dial", "Speed dial", songs.take(5).map { it.toSongItem() }, HomeShelfStyle.SPEED_DIAL),
            HomeShelf("quick", "Quick picks", songs.drop(3).take(12).map { it.toSongItem() }, HomeShelfStyle.SONG_GRID, HomeShelfHeaderAction.PLAY_ALL, rows = 4),
            HomeShelf("albums", "Albums for you", albums.take(10), HomeShelfStyle.CAROUSEL, HomeShelfHeaderAction.BROWSE, browseId = "x"),
            HomeShelf("more", "Long listens", albums.drop(4).take(10), HomeShelfStyle.CAROUSEL),
        )
    }

    @Composable
    private fun Home(
        shelves: List<HomeShelf>,
        opened: (YTItem) -> Unit = {},
        shuffled: () -> Unit = {},
    ) {
        val facts = rememberEncoreHome()
        HomeContent(
            HomeViewModel.HomeUiState(),
            words,
            onItemClick = opened,
            onItemLongClick = {},
            currentSongId = mutableStateOf(null),
            isPlaying = mutableStateOf(false),
            shelves = shelves,
            speedDialInHeader = true,
            header = { top -> encoreHome(facts, top.shelves, false, top.isWide, EncoreHomeActions(opened, shuffle = shuffled, recognize = {})) },
        )
    }

    /** The same page for someone new, for the listener's first days and for a full log. */
    @Test fun homeForEveryAmountOfHistory() {
        val youtube = fromYouTube()
        val mine = System.getenv("ENCORE_MINE")?.let(::File)
        for (log in listOf("empty", "mine", "full")) {
            EncoreStore.plays.value = emptyList()
            if (log == "full") load()
            if (log == "mine") {
                val folder = mine ?: continue
                EncoreStore.plays.value = PlayLog(File(shots, "mine-log").apply { deleteRecursively() }, "viewer").also { it.sync(DirectoryPlayFolder(folder)) }.all()
            }
            draw("newhome-$log-pc", 1290, 1500, 1f) { Home(youtube) }
            draw("newhome-$log-phone", 824, 3400, 2f) { Home(youtube) }
        }
        EncoreStore.plays.value = emptyList()
        draw("newhome-nothing", 824, 1200, 2f) { Home(emptyList()) }
    }

    /** Real pointer clicks on the tiles and the spotlight. */
    @Test fun homeAnswersToTheMouse() =
        runBlocking(ui) {
            val opened = mutableListOf<String>()
            var shuffles = 0
            ImageComposeScene(1290, 1500, Density(1f), ui) {
                MetrolistTheme(darkTheme = true) { CompositionLocalProvider(LocalPlaybackController provides Quiet) { Home(fromYouTube(), { opened += it.id }) { shuffles++ } } }
            }.use { scene ->
                repeat(12) { frame ->
                    delay(100)
                    scene.render((frame + 1) * 100_000_000L)
                }

                suspend fun click(
                    x: Float,
                    y: Float,
                ) {
                    val at = Offset(x, y)
                    scene.sendPointerEvent(PointerEventType.Move, at)
                    scene.sendPointerEvent(PointerEventType.Press, at)
                    delay(30)
                    scene.sendPointerEvent(PointerEventType.Release, at)
                    delay(60)
                    scene.render(5_000_000_000L)
                }
                click(100f, 28f)
                assertTrue(shuffles == 1, "the first tile shuffles")
                click(700f, 28f)
                assertTrue(opened.size == 1, "a quick tile opens")
                click(200f, 300f)
                assertTrue(opened.size == 2, "the spotlight opens")
            }
        }

    @Test fun playerPieces() {
        val pages = listOf("Home" to EncoreGlyphs.Home, "Search" to EncoreGlyphs.Search, "Library" to EncoreGlyphs.Library, "Statistics" to EncoreGlyphs.Equalizer)
        for ((name, width) in listOf("small" to 720, "phone" to 824)) {
            draw("pieces-$name", width, 1200, 2f) {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    listOf(200 to "Thin 200", 300 to "Light 300", 400 to "Regular 400", 600 to "Semibold 600").forEach { (weight, label) ->
                        Text("$label, Amake Amar Moto", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight(weight))
                    }
                    Text("আমাকে আমার মতো থাকতে দাও", style = MaterialTheme.typography.displaySmall)
                    TransportRow(true, false, "Pause", "Previous", "Next", {}, {}, {}, 72.dp, Color.White, Color.Black, Modifier.fillMaxWidth(), TransportModes(true, {}, RepeatMode.ONE, {}))
                    ExpressiveMiniPlayer(
                        song = PlayedSong("x", "Amake Amar Moto Thakte Dao, the very long live version", listOf(PlayedArtist("Anupam Roy")), durationMs = 200_000).toSongItem(),
                        isPlaying = true, isLoading = false, active = true, onTogglePlay = {}, onSkipNext = {}, onSkipPrevious = {}, onExpand = {},
                        canSkipNext = true, canSkipPrevious = true, playbackEnabled = true, swipeThresholdPx = 100f, isVisible = true,
                        progress = { 0.4f }, progressAvailable = true, isLiked = true, isArtistSubscribed = false, onLike = {}, onSubscribeToggle = {}, onAddToPlaylist = {},
                    )
                    FloatingNavigation(pages.map { AdaptiveNavigationItem(it.first, it.first, it.second, it.second) }, "Home", {}, true, null, { Modifier }, {})
                }
            }
        }
    }
}
