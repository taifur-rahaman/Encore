package com.metrolist.shared.encore

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EncoreMixesTest {
    private fun song(id: String, vararg artists: PlayedArtist) = PlayedSong(id, id, artists.toList(), durationMs = 200_000)

    @Test fun newSongsAreSpreadOutAndNeverRepeatPlayedOnes() {
        val known = listOf("a", "b", "c", "d").map { song(it).toSongItem() }
        val fresh = listOf("a", "x", "old", "y", "x").map { song(it).toSongItem() }
        assertEquals(listOf("a", "b", "x", "c", "d", "y"), EncoreMixes.blend(known, fresh, setOf("a", "b", "c", "d", "old")).map { it.id })
    }

    @Test fun withoutTheInternetAMixIsStillTheListenersOwnSongs() {
        val known = listOf("a", "b").map { song(it).toSongItem() }
        assertEquals(listOf("a", "b"), EncoreMixes.blend(known, emptyList(), emptySet()).map { it.id })
    }

    @Test fun nothingPlayedMeansNoMixes() = assertTrue(EncoreMixes.of(emptyList(), 20_000).isEmpty())

    @Test fun oneFinishedSongIsEnoughForAnArtistMix() {
        val play = PlayRecord(id = "p", device = "d", deviceName = "d", platform = "pc", start = 0, end = 200_000, offsetMin = 0, song = song("a", PlayedArtist("Asha")), playedMs = 200_000, endReason = PlayReason.FINISHED)
        val mix = EncoreMixes.of(listOf(play), 0).single()
        assertEquals("Asha mix", mix.title)
        assertEquals(listOf("a"), mix.seeds.map { it.id })
    }
}
