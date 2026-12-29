package com.metrolist.shared.encore

import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.HistoryEntryUi
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.ui.encore.CategoryRow
import com.metrolist.shared.ui.encore.HistoryCategory
import com.metrolist.shared.ui.encore.SongPlays
import com.metrolist.shared.ui.encore.historyRows
import com.metrolist.shared.ui.encore.libraryArtistRows
import kotlin.test.Test
import kotlin.test.assertEquals

class EncoreCategoriesTest {
    private var next = 0

    private fun play(
        song: String,
        artist: String,
        album: String?,
    ) = HistoryEntryUi("${++next}", song, song, artist, album, null, next.toLong(), null)

    private fun text(rows: List<CategoryRow<SongPlays>>) =
        rows.map {
            when (it) {
                is CategoryRow.Artist -> "# ${it.name}"
                is CategoryRow.Heading -> "- ${it.title}"
                is CategoryRow.Entry -> "${it.item.latest.title} x${it.item.ids.size}"
            }
        }

    private val plays =
        listOf(
            play("Hello", "Zed, Guest", "Hello"),
            play("One", "abba", "Gold"),
            play("Two", "Abba", "Gold"),
            play("One", "Abba", "Gold"),
            play("Live clip", "Abba", null),
        )

    @Test
    fun anArtistHasAlbumsThenSinglesThenTheRest() =
        assertEquals(
            listOf("# Abba", "- Album · Gold", "One x2", "Two x1", "- Other songs", "Live clip x1", "# Zed", "- Singles & EPs", "Hello x1"),
            text(historyRows(plays, HistoryCategory.ARTISTS)),
        )

    @Test
    fun categoriesHoldOnlyTheirOwnSongs() {
        assertEquals(listOf("- Gold · Abba", "One x2", "Two x1"), text(historyRows(plays, HistoryCategory.ALBUMS)))
        assertEquals(listOf("Hello x1"), text(historyRows(plays, HistoryCategory.SINGLES)))
        assertEquals(listOf("Live clip x1"), text(historyRows(plays, HistoryCategory.OTHER)))
        assertEquals("One x2", text(historyRows(plays, HistoryCategory.MOST_PLAYED)).first())
    }

    @Test
    fun rowKeysAreUnique() =
        HistoryCategory.entries.forEach { category ->
            val keys = historyRows(plays, category).map { it.key }
            assertEquals(keys.distinct(), keys)
        }

    @Test
    fun guessesFollowTheReleaseName() {
        assertEquals(ReleaseKind.SINGLE, guessReleaseKind("Night (feat. X) - Single", listOf("Other")))
        assertEquals(ReleaseKind.SINGLE, guessReleaseKind("Night", listOf("Night (feat. X)")))
        assertEquals(ReleaseKind.ALBUM, guessReleaseKind("Night", listOf("Night", "Day")))
        assertEquals(ReleaseKind.ALBUM, guessReleaseKind("Deep", listOf("Night")))
        assertEquals(ReleaseKind.OTHER, guessReleaseKind(null, listOf("Night")))
    }

    @Test
    fun aSavedAlbumTellsItsSongsWhatTheyAre() {
        val by = listOf(ArtistTiny("a", "A"))
        val single = AlbumItem("s", "Extended", null, by, type = "Single")
        val song = SongItem("x", "Night", null, by, AlbumTiny("s", "Extended"))
        val rows = libraryArtistRows(listOf(song, single))
        assertEquals(listOf("Singles & EPs"), rows.filterIsInstance<CategoryRow.Heading>().map { it.title })
        assertEquals(2, rows.count { it is CategoryRow.Entry })
    }
}
