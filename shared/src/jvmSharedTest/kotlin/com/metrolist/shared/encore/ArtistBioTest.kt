/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.viewmodels.mergeLastFmArtistPhotos
import io.ktor.client.HttpClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArtistBioTest {
    @Test fun onlyMusiciansWithTheSameNameCount() {
        assertTrue(ArtistBio.isMusician("Queen", "Queen (band)", "British rock band"))
        assertFalse(ArtistBio.isMusician("Queen", "Queen", "Topics referred to by the same term"))
        assertFalse(ArtistBio.isMusician("Afsana Khan", "Ghulam Ali (singer)", "Pakistani singer (born 1940)"))
        assertFalse(ArtistBio.isMusician("Billie Eilish", "Billie Eilish", "2017 album by an American singer"))
    }

    @Test fun anArticleMustNameOneOfTheirWorks() {
        assertTrue(ArtistBio.mentions("Her song \"Naal Nachna\" was a hit.", "Afsana Khan", listOf("Naal Nachna (From \"Dhurandhar\")")))
        assertFalse(ArtistBio.mentions("Afsana Khan is a cricketer.", "Afsana Khan", listOf("Naal Nachna", "Afsana Khan")))
    }

    @Test fun aLongArticleKeepsTheLifeAndLosesTheLists() {
        val text = ArtistBio.trim("Opening.\n\n== Early life ==\nBorn here.\n\n=== School ===\nWent there.\n\n== Awards ==\nA list.\n\n=== 2020 ===\nMore list.\n\n== Career ==\nSang.")
        assertEquals("Opening.\n\nBorn here.\n\nWent there.\n\nSang.", text)
    }

    @Test fun factsComeFromTheirOwnReleases() {
        val her = ArtistTiny("UC1", "Tasnova")
        val sections =
            mapOf(
                "Singles" to
                    listOf(
                        AlbumItem("a", "First", null, listOf(her), year = "2024"),
                        AlbumItem("b", "Second", null, listOf(her, ArtistTiny("UC2", "Friend")), year = "2026"),
                        AlbumItem("c", "Not hers", null, listOf(ArtistTiny("UC3", "Other")), year = "2025"),
                    ),
            )
        assertEquals(
            "Tasnova has 2 releases on YouTube Music between 2024 and 2026. The newest is Second (2026). Shares songs with Friend.",
            ArtistBio.facts("UC1", "Tasnova", sections),
        )
        assertNull(ArtistBio.facts("UC1", "Tasnova", emptyMap()))
    }

    @Test fun lastFmsBlankDiscIsNotAPicture() {
        val disc = "https://lastfm.freetls.fastly.net/i/u/ar0/c6f59c1e5e7240a4c0d427abd71f3dbb.jpg"
        assertEquals(listOf("https://a/real.jpg"), mergeLastFmArtistPhotos(listOf(disc, "https://a/real.jpg")))
    }

    @Test fun musicKeepsPlayingWhenTheAppIsSwipedAway() = assertFalse(Settings.shared.stopMusicOnTaskClear)

    /** Asks the real Wikipedia, so it only runs when told to. */
    @Test fun findsRealArtists() {
        if (System.getenv("ENCORE_LIVE") == null) return
        runBlocking {
            HttpClient().use { client ->
                for ((name, work) in listOf("Billie Eilish" to "Bad Guy", "Queen" to "Bohemian Rhapsody", "Irshad Kamil" to "Rockstar", "Afsana Khan" to "Titliaan", "Reble" to "Naal Nachna", "Shashwat Sachdev" to "Dhurandhar", "Anupam Roy" to "Amake Amar Moto Thakte Dao")) {
                    val found = ArtistBio.find(client, name, listOf(work))
                    println("BIO $name | ${found?.url} | ${found?.text?.length} | ${found?.text?.take(90)}")
                    if (name in setOf("Billie Eilish", "Queen")) assertNotNull(found)
                    delay(6000)
                }
                assertNull(ArtistBio.find(client, "Caio Klin", listOf("Let's go")))
            }
        }
    }
}
