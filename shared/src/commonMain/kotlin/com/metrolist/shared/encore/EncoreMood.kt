/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.model.isPodcast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Turns a sentence such as "slow Bangla songs I haven't heard lately" into a queue. The play log never leaves the device. */
object EncoreMood {
    enum class LeaveOut { NOTHING, LATELY, EVER }

    data class Wish(
        /** What YouTube is asked for. Blank when the sentence only says what to leave out. */
        val search: String,
        val language: String?,
        val leaveOut: LeaveOut,
    )

    private const val LATELY_DAYS = 14
    private const val PER_ARTIST = 3
    private const val MOST = 50

    private val languages =
        listOf(
            "bangla" to listOf("bangla", "bengali", "bangladeshi", "বাংলা"),
            "hindi" to listOf("hindi", "bollywood"),
            "punjabi" to listOf("punjabi"),
            "urdu" to listOf("urdu", "pakistani"),
            "tamil" to listOf("tamil"),
            "telugu" to listOf("telugu"),
            "korean" to listOf("korean", "kpop", "k-pop"),
            "japanese" to listOf("japanese", "jpop", "j-pop"),
            "arabic" to listOf("arabic"),
            "spanish" to listOf("spanish", "latin"),
            "english" to listOf("english"),
        )
    private val never = Regex("""(that |which )?(i('ve| have)? )?never (heard|played)( before)?|(that are )?new to me|আগে শুনিনি""")
    private val lately =
        Regex("""(that |which )?(i )?((have ?n[o']?t|haven’t|didn'?t) (heard|played|listened to|hear|play)( (in a while|for a while|lately|recently|this week))?|not (heard |played )?(lately|recently))|অনেক ?দিন শুনিনি""")
    private val filler = Regex("""\b(please|play|give|me|some|something|i|want|to|hear|listen|a|the|music for|songs for when)\b""")
    private val kindOfThing = Regex("""\b(songs?|music|instrumentals?|gaan|playlist|sangeet|qawwali|lo-?fi)\b|গান|সঙ্গীত|সংগীত""")
    private val cheerful = Regex("""\b(happy|upbeat|cheerful|feel ?good)\b""")
    private val notOneSong = Regex("""\b(full album|jukebox|non ?-?stop|top \d+|best of|collection|hours?|mashup|playlist|mixed album)\b""")
    private val birthday = Regex("""birthday|জন্মদিন""")

    fun read(sentence: String): Wish {
        var text = sentence.lowercase().trim().replace('’', '\'')
        val leaveOut =
            when {
                never.containsMatchIn(text) -> LeaveOut.EVER
                lately.containsMatchIn(text) -> LeaveOut.LATELY
                else -> LeaveOut.NOTHING
            }
        text = text.replace(never, " ").replace(lately, " ").replace(filler, " ")
        val bengaliScript = text.any { it in '\u0980'..'\u09FF' }
        val language = languages.firstOrNull { (_, words) -> words.any { text.contains(it) } }?.first ?: "bangla".takeIf { bengaliScript }
        // YouTube answers "happy bangla" with birthday songs, while dance songs are what was meant.
        if (language == "bangla" && !birthday.containsMatchIn(text)) text = text.replace(cheerful, "dance")
        text = text.replace(Regex("""[^\p{L}\p{M}\p{N}'&-]+"""), " ").trim()
        val bare = text.replace(kindOfThing, " ").isBlank()
        if (bare) return Wish("", language, leaveOut)
        if (!kindOfThing.containsMatchIn(text)) text += " songs"
        if (bengaliScript && "বাংলা" !in text) text = "বাংলা $text"
        return Wish(text, language, leaveOut)
    }

    /** Keeps single songs, at most a few per artist, without what [wish] leaves out or the listener keeps skipping. */
    fun choose(
        wish: Wish,
        found: List<SongItem>,
        plays: List<PlayRecord>,
        today: Long,
    ): List<SongItem> {
        val out = mutableSetOf<String>()
        plays.groupBy { it.song.id }.forEach { (id, own) ->
            val recent = own.maxOf { it.day } > today - LATELY_DAYS
            val disliked = own.none { it.finished } && own.count { it.skipped } >= 2
            if (disliked || wish.leaveOut == LeaveOut.EVER || (wish.leaveOut == LeaveOut.LATELY && recent)) out += id
        }
        val perArtist = mutableMapOf<String, Int>()
        val titles = mutableSetOf<String>()
        return found
            .filter { song ->
                val title = song.title.lowercase()
                val seconds = song.duration
                song.id !in out && !song.isPodcast && (seconds == null || seconds in 60..720) && !notOneSong.containsMatchIn(title) &&
                    (birthday.containsMatchIn(wish.search) || !birthday.containsMatchIn(title))
            }.filter { song ->
                val artist = song.artists.firstOrNull()?.name?.lowercase().orEmpty()
                val already = perArtist[artist] ?: 0
                (already < PER_ARTIST && titles.add(song.title.lowercase().substringBefore('(').trim() + artist)).also { if (it) perArtist[artist] = already + 1 }
            }.take(MOST)
    }

    /** Null when YouTube could not be reached. */
    suspend fun songs(
        wish: Wish,
        plays: List<PlayRecord>,
        today: Long,
    ): List<SongItem>? {
        if (wish.search.isBlank()) {
            // Nothing to search for, so the listener's own favourites answer.
            val own = EncoreStats.songs(plays).filter { it.finished > 0 && it.skipped <= it.finished }.map { it.song.toSongItem() }
            return if (wish.leaveOut == LeaveOut.EVER || wish.language != null) emptyList() else choose(wish, own, plays, today)
        }
        val youtube = GlobalYouTube.repository
        return try {
            coroutineScope {
                val songs =
                    async {
                        val first = youtube.searchFiltered(wish.search, SearchFilter.SONG)
                        if (first.onlineSearchFailed) return@async null
                        val more = first.continuation?.let { youtube.searchFiltered(wish.search, SearchFilter.SONG, it).items }.orEmpty()
                        (first.items + more).filterIsInstance<SongItem>()
                    }
                // YouTube's playlists ignore the language asked for, so only one that names it is trusted.
                val list =
                    async {
                        listOf(SearchFilter.FEATURED_PLAYLIST, SearchFilter.COMMUNITY_PLAYLIST)
                            .firstNotNullOfOrNull { kind -> youtube.searchFiltered(wish.search, kind).items.filterIsInstance<PlaylistItem>().firstOrNull { fits(wish, it.title) } }
                            ?.let { youtube.getPlaylistPlaybackPage(it.id).songs }
                            .orEmpty()
                    }
                val one = songs.await() ?: return@coroutineScope null
                val two = runCatching { list.await() }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
                val mixed = (0 until maxOf(one.size, two.size)).flatMap { listOfNotNull(one.getOrNull(it), two.getOrNull(it)) }
                choose(wish, mixed.distinctBy { it.id }, plays, today)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Whether a playlist's title names the language and at least one other word that was asked for. */
    internal fun fits(
        wish: Wish,
        title: String,
    ): Boolean {
        val name = title.lowercase()
        val names = languages.firstOrNull { it.first == wish.language }?.second.orEmpty()
        val words = wish.search.split(' ').filter { it.length > 2 && it !in names && !kindOfThing.matches(it) }
        return (names.isEmpty() || names.any { it in name }) && words.any { it in name } && !birthday.containsMatchIn(name)
    }
}
