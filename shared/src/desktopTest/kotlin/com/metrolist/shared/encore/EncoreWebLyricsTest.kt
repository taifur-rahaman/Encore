/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.encore.EncoreWebLyrics.Companion.agreement
import com.metrolist.shared.encore.EncoreWebLyrics.Companion.lyricsIn
import com.metrolist.shared.encore.EncoreWebLyrics.Companion.names
import com.metrolist.shared.encore.EncoreWebLyrics.Companion.plain
import com.metrolist.shared.encore.EncoreWebLyrics.Companion.says
import com.metrolist.shared.encore.EncoreWebLyrics.Companion.timed
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EncoreWebLyricsTest {
    @Test fun uploadTitlesAreTakenApart() {
        assertEquals(listOf("প্রিয় অসুখ", "Priyo oshukh", "Tahsan", "Hasan D'useless"), names("প্রিয় অসুখ || Priyo oshukh || Tahsan || Lyrics || Hasan D'useless ||"))
        assertEquals(listOf("Shopnolok", "Ekhon Ami", "এখন আমি"), names("Shopnolok - Ekhon Ami (এখন আমি) | Lofi Remix  | Official Video").take(3))
        assertEquals(listOf("প্রিয় অসুখ", "Priyo Oshukh"), names("প্রিয় অসুখ-Priyo Oshukh | Lyrical video"))
    }

    @Test fun spellingMayDifferButNotTheSong() {
        assertTrue(says(plain("Angko Na Janar Gaan By Udoyon Rajib"), plain("Ongko Na Janar Gaan")))
        assertTrue(says(plain("Priyo Osukh Lyrics (Vocals Only)"), plain("Priyo Oshukh")))
        assertFalse(says(plain("Olpo Ektu Jiboner Gaan"), plain("Ongko Na Janar Gaan")))
        assertFalse(says(plain("Aaro Dure Chalo Jai"), plain("Onno Groher Chand")))
    }

    private val verses = (1..10).map { "গানের লাইন নম্বর ${"কখগঘঙচছজঝঞ"[it - 1]} এখানে আছে" }

    @Test fun versesAreFoundBetweenLinksAndCredits() {
        val description = "Listen now https://example.com\nSinger: Someone\n\n" + verses.take(5).joinToString("\n") + "\n\n[Chorus]\n" + verses.drop(5).joinToString("\n") + "\n\n#tag #other\nSubscribe to my channel"
        assertEquals(verses, lyricsIn(description, "Something"))
        assertNull(lyricsIn("Presenting a song\nSinger: A\nLyrics: B\n${verses.take(3).joinToString("\n")}", "Something"))
        assertNull(lyricsIn((1..12).joinToString("\n") { "Thanks to person number $it" }, "Something"))
    }

    @Test fun foundWordsTakeTheTimesThatWereHeard() {
        val text = listOf("আমি তোমার গান শুনি", "রাতের আকাশ অনেক কালো", "এই লাইন শোনা যায়নি", "সকাল হলে ফিরে আসি")
        val heard = "[00:10.00]আমি তমার গান শুনি\n[00:15.50]রাতে আকাশ অনেক কাল\n[00:30.00]সকাল হলে ফিরে আসি"
        val times = assertNotNull(timed(text, heard))
        assertEquals(text, times.map { it.second })
        assertEquals(listOf(10_000L, 15_500L, 22_750L, 30_000L), times.map { it.first })
        assertTrue(agreement(text, heard) > 0.6f)
        assertNull(timed(text, "[00:10.00]সম্পূর্ণ অন্য একটি কবিতা যেটা মেলে না"))
    }

    /** Asks the real sites, only when told to. Prints counts, never the words. */
    @Test fun realSongs() {
        if (System.getenv("ENCORE_LIVE") == null) return
        HttpClient().use { client ->
            val web = EncoreWebLyrics(client)
            val heard = System.getenv("ENCORE_HEARD")?.let { java.io.File(it).readText() }
            heard?.let { EncoreLyrics.publish(listOf(WrittenLyrics("3DRGCaK9KlE", "x", it, 1))) }
            val songs =
                listOf(
                    listOf("3DRGCaK9KlE", "Ongko Na Janar Gaan", "Tasnova Atoshi", "317581"),
                    listOf("CDA_uK7LZek", "প্রিয় অসুখ || Priyo oshukh || Tahsan || Lyrics || Hasan D'useless ||", "", "308301"),
                    listOf("C45d06b-pSA", "Shopnolok - Ekhon Ami (এখন আমি) | Lofi Remix  | Ayon Chaklader | Ahmed Shakib", "Ahmed Shakib", "230261"),
                    listOf("MmtQ6bLgaKc", "Aro Dure", "Sandhi", "217021"),
                    listOf("LWgrFfkPQEk", "Avijog", "Tanveer Evan", "207281"),
                    listOf("yevtEU8QkN4", "Caio Klin - Call Me", "Caio Klin", "157761"),
                    listOf("none", "Zzqx Blorv Tannid", "Nobody Atall", "200000"),
                )
            runBlocking {
                for ((id, title, artist, length) in songs) {
                    val found = runCatching { web.find(id, title, artist, length.toLong()) }
                    val ready = found.getOrNull()?.let { EncoreWebLyrics.withTiming(it, EncoreLyrics.written.value[id]?.lrc) }
                    val lines = ready?.lyrics?.substringAfter("[lyrics]\n")?.lines()?.filter(String::isNotBlank).orEmpty()
                    val text = lines.map { it.substringAfter(']') }
                    println("LIVE $title | ${ready?.provider ?: found.exceptionOrNull() ?: "nothing"} | ${lines.size} lines, ${lines.count { it.startsWith("[0") }} timed | agrees with heard ${if (id == "3DRGCaK9KlE" && heard != null) agreement(text, heard) else "-"} | ${lines.firstOrNull()?.take(40)}")
                }
            }
            EncoreLyrics.publish(emptyList())
        }
    }
}
