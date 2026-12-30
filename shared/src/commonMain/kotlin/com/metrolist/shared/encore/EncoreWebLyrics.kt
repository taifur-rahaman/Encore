/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.api.lyrics.LrcLibResponse
import com.metrolist.shared.api.lyrics.MlxBuilder
import com.metrolist.shared.api.lyrics.expectMissingLyrics
import com.metrolist.shared.api.lyrics.lrcToMlx
import com.metrolist.shared.api.lyrics.readLyricsText
import com.metrolist.shared.api.musicvideo.MusicVideoMatcher
import com.metrolist.shared.model.LyricsWithProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.math.abs

/**
 * The last look for a song no source has under its own title: LRCLIB again with the title cleaned up and spelling
 * differences allowed, then what people wrote below other uploads of the song on YouTube.
 */
class EncoreWebLyrics(
    private val http: HttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun find(
        videoId: String,
        title: String,
        artist: String,
        duration: Long?,
    ): LyricsWithProvider? {
        val names = names(title)
        if (names.isEmpty()) return null
        // Uploads name the artist anywhere in the title, before or after the song.
        val people = (artist.split(PEOPLE) + names).map(::plain).filter { it.length >= 3 }.distinct()
        val heard = EncoreLyrics.written.value[videoId]?.lrc
        val inLibrary = library(names, people, artist)
        inLibrary
            .firstOrNull { duration != null && abs(it.duration * 1000 - duration) <= SAME_RECORDING_MS && !it.syncedLyrics.isNullOrBlank() }
            ?.let { hit -> lrcToMlx(hit.syncedLyrics!!, title, artist, source = "LrcLib", sourceId = hit.id.toString())?.let { return LyricsWithProvider(it, "LrcLib") } }
        // Another recording has the same words at other times.
        inLibrary.firstNotNullOfOrNull { hit -> hit.plainLyrics?.lines()?.map(String::trim)?.filter(String::isNotEmpty)?.takeIf { it.size >= 4 } }?.let { return untimed(it) }
        val texts = belowVideos(names.first(), people, artist, title).map { it to (heard?.let { lrc -> agreement(it, lrc) } ?: 1f) }.filter { it.second >= 0.25f }.map { it.first }
        // Several people writing the same words down is the best sign that they are right.
        return texts.maxByOrNull { text -> texts.sumOf { other -> if (other === text) 0.0 else overlap(text, other) } + text.size / 1000.0 }?.let(::untimed)
    }

    private fun untimed(lines: List<String>) = LyricsWithProvider(MlxBuilder().meta(PROVIDER).apply { lines.forEach(::unsyncedLine) }.build(), PROVIDER)

    private suspend fun library(
        names: List<String>,
        people: List<String>,
        artist: String,
    ): List<LrcLibResponse> {
        val who = artist.split(PEOPLE).firstOrNull()?.trim().orEmpty()
        for (name in names.take(3)) {
            val others = people.filterNot { alike(it, plain(name)) }
            // With the artist first; the name alone also finds songs whose upload credits someone else.
            for (asked in listOf("$name $who".trim(), name).distinct()) {
                val text = http.prepareGet("https://lrclib.net/api/search") { expectMissingLyrics(); parameter("q", asked) }.readLyricsText(singleAttempt = true) ?: continue
                json.decodeFromString<List<LrcLibResponse>>(text)
                    .filter { hit -> !hit.instrumental && alike(plain(names(hit.name).firstOrNull() ?: hit.name), plain(name)) && others.any { says(plain(hit.artistName), it) } }
                    .takeIf { it.isNotEmpty() }
                    ?.let { return it }
            }
        }
        return emptyList()
    }

    private suspend fun belowVideos(
        name: String,
        people: List<String>,
        artist: String,
        title: String,
    ): List<List<String>> =
        coroutineScope {
            val who = artist.split(PEOPLE).firstOrNull()?.trim().orEmpty()
            // A long title belongs to one song; a short one needs its artist beside it.
            val enough = plain(name).split(' ').size >= 3
            val others = people.filterNot { alike(it, plain(name)) }
            val videos =
                listOf("$name $who lyrics", "$name lyrics").distinct()
                    .map { async { videos(ask("search") { put("query", it) }) } }
                    .awaitAll().flatten().distinctBy { it.id }
                    .filter { says(plain(it.title), plain(name)) }
                    .take(MOST_VIDEOS)
            val gate = Semaphore(3)
            videos.map { video ->
                async {
                    val below = gate.withPermit { ask("next") { put("videoId", video.id) } }?.let(::description).orEmpty()
                    val named = others.any { says(plain(video.title + " " + video.by), it) || says(plain(below), it) }
                    if (named || enough) lyricsIn(below, title) else null
                }
            }.awaitAll().filterNotNull()
        }

    private suspend fun ask(
        what: String,
        fill: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): JsonElement? {
        val body =
            buildJsonObject {
                putJsonObject("context") { putJsonObject("client") { put("clientName", "WEB"); put("clientVersion", "2.20261201.00.00"); put("hl", "en") } }
                fill()
            }
        val text =
            http.preparePost("https://www.youtube.com/youtubei/v1/$what?prettyPrint=false") {
                expectMissingLyrics()
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }.readLyricsText(maxBytes = 6 * 1024 * 1024, singleAttempt = true) ?: return null
        return json.parseToJsonElement(text)
    }

    internal data class Video(
        val id: String,
        val title: String,
        val by: String,
    )

    companion object {
        /** Stands where a source's name does. */
        const val PROVIDER = "Found online"
        private const val SAME_RECORDING_MS = 5_000f
        private const val MOST_VIDEOS = 8
        private val PEOPLE = Regex("""(?i)[,&/+]|\b(?:feat\.?|ft\.?|featuring|with|x)\b""")
        private val BREAKS = Regex("""[|｜•()\[\]{}–—:।,"“”]+|\s*/\s*|\s+-\s+|(?<=[^\x00-\x7F])-|-(?=[^\x00-\x7F])""")
        private val NOISE =
            Regex(
                """(?i)\b(official|lyrics?|lyrical|music|video|audio|full|song|hd|4k|lofi|lo-fi|remix|slowed|reverb|cover|visualizer|ost|version|solo|new|bangla|bengali|hindi|with|english|translation|live|studio|original|karaoke|\d{4})\b|লিরিক্স|লিরিক|গানের কথা""",
            )
        private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)
        private val NOT_SUNG = Regex("""(?i)https?|www\.|\.com|[@#©:=]|subscribe|copyright|disclaimer|all rights|follow|download|channel|stream""")
        private val TIME = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")

        internal fun plain(text: String) =
            text.lowercase().map { if (it.isLetterOrDigit() || it.category in MARKS) it else ' ' }.joinToString("").split(' ').filter(String::isNotEmpty).joinToString(" ")

        /** "প্রিয় অসুখ || Priyo oshukh || Tahsan || Lyrics" gives the title in both scripts and the artist. */
        internal fun names(title: String): List<String> =
            title.split(BREAKS).map { it.replace(NOISE, " ").replace(Regex("""\s+"""), " ").trim(' ', '-', '\'', '.') }.filter { plain(it).length >= 3 }.distinctBy(::plain)

        /** Bangla names reach Latin letters in many ways: Ongko and Angko, Osukh and Oshukh. */
        internal fun alike(
            one: String,
            other: String,
        ) = one == other || (minOf(one.length, other.length) >= 5 && MusicVideoMatcher.levenshteinSimilarity(one, other) >= 0.84)

        /** Whether [text] contains [name] as whole words, give or take the spelling. */
        internal fun says(
            text: String,
            name: String,
        ): Boolean {
            val words = text.split(' ')
            val size = name.split(' ').size
            return name.isNotEmpty() && words.size >= size && words.windowed(size).any { alike(it.joinToString(" "), name) }
        }

        /** The verses in a description: the longest run of short lines that aren't links, credits or tags. */
        internal fun lyricsIn(
            description: String,
            title: String,
        ): List<String>? {
            val runs = mutableListOf(mutableListOf<String>())
            var gap = 0
            for (raw in description.lines()) {
                val line = raw.replace(Regex("[♪♫🎵🎶]"), " ").trim()
                val section = line.startsWith('[') && line.endsWith(']')
                when {
                    line.isEmpty() || section -> if (++gap > 3) runs.add(mutableListOf()).also { gap = 0 }
                    line.length > 90 || NOT_SUNG.containsMatchIn(line) || line.none { it.isLetter() } -> runs.add(mutableListOf())
                    else -> runs.last().add(line).also { gap = 0 }
                }
            }
            val verses = runs.maxByOrNull { it.size }.orEmpty().toMutableList()
            if (verses.firstOrNull()?.let { says(plain(it), plain(names(title).firstOrNull().orEmpty())) && NOISE.containsMatchIn(it) } == true) verses.removeAt(0)
            val letters = verses.sumOf { line -> line.count(Char::isLetter) }
            val foreign = verses.sumOf { line -> line.count { it.isLetter() && it.code > 0x24F } }
            // In Latin letters a list of credits looks like a verse, so those have to be longer.
            return verses.takeIf { it.size >= (if (foreign * 2 > letters) 8 else 16) }
        }

        internal fun videos(found: JsonElement?): List<Video> =
            all(found, "videoRenderer").filterIsInstance<JsonObject>().mapNotNull { video ->
                Video((video["videoId"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null, text(video["title"]), text(video["ownerText"]))
            }

        internal fun description(page: JsonElement): String =
            all(page, "attributedDescription").mapNotNull { ((it as? JsonObject)?.get("content") as? JsonPrimitive)?.contentOrNull }.maxByOrNull { it.length }.orEmpty()

        private fun text(element: JsonElement?): String =
            ((element as? JsonObject)?.get("runs") as? JsonArray)?.joinToString("") { run -> ((run as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty() }.orEmpty()

        private fun all(
            element: JsonElement?,
            key: String,
        ): List<JsonElement> =
            when (element) {
                is JsonObject -> element.entries.flatMap { (name, value) -> if (name == key) listOf(value) else all(value, key) }
                is JsonArray -> element.flatMap { all(it, key) }
                else -> emptyList()
            }

        private fun overlap(
            one: List<String>,
            other: List<String>,
        ): Double {
            val words = other.flatMap { plain(it).split(' ') }.toSet()
            val mine = one.flatMap { plain(it).split(' ') }
            return mine.count { it in words } / mine.size.coerceAtLeast(1).toDouble()
        }

        private class Word(
            val text: String,
            val line: Int,
            val place: Int,
            val at: Long,
        )

        private fun heardWords(lrc: String): List<Word> {
            val lines =
                lrc.lines().mapNotNull { line ->
                    val time = TIME.find(line) ?: return@mapNotNull null
                    val (minutes, seconds, rest) = time.destructured
                    (minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + (rest.padEnd(3, '0').take(3).toLongOrNull() ?: 0)) to plain(line.substring(time.range.last + 1))
                }.sortedBy { it.first }
            return lines.flatMapIndexed { index, (start, text) ->
                val words = text.split(' ').filter(String::isNotEmpty)
                val length = ((lines.getOrNull(index + 1)?.first ?: (start + 4_000)) - start).coerceIn(500, 6_000)
                words.mapIndexed { place, word -> Word(word, index, place, start + length * place / words.size) }
            }
        }

        /** Pairs the words of a text, in order, with the words the PC heard. */
        private fun paired(
            lines: List<String>,
            lrc: String,
        ): Pair<Int, List<Pair<Word, Word>>> {
            val heard = heardWords(lrc)
            val text = lines.flatMapIndexed { line, words -> plain(words).split(' ').filter(String::isNotEmpty).mapIndexed { place, word -> Word(word, line, place, 0) } }
            val best = Array(text.size + 1) { FloatArray(heard.size + 1) }
            val same = Array(text.size) { a -> FloatArray(heard.size) { b -> MusicVideoMatcher.levenshteinSimilarity(text[a].text, heard[b].text).toFloat().takeIf { it >= 0.6f } ?: 0f } }
            for (a in text.indices.reversed()) {
                for (b in heard.indices.reversed()) {
                    best[a][b] = maxOf(best[a + 1][b], best[a][b + 1], if (same[a][b] > 0) same[a][b] + best[a + 1][b + 1] else 0f)
                }
            }
            val pairs = mutableListOf<Pair<Word, Word>>()
            var a = 0
            var b = 0
            while (a < text.size && b < heard.size) {
                when {
                    same[a][b] > 0 && best[a][b] == same[a][b] + best[a + 1][b + 1] -> pairs.add(text[a++] to heard[b++])
                    best[a][b] == best[a + 1][b] -> a++
                    else -> b++
                }
            }
            return text.size to pairs
        }

        internal fun agreement(
            lines: List<String>,
            lrc: String,
        ): Float = paired(lines, lrc).let { (words, pairs) -> pairs.size / words.coerceAtLeast(1).toFloat() }

        /** The words people wrote down, at the times the PC heard them. Null when too few lines could be placed. */
        internal fun timed(
            lines: List<String>,
            lrc: String,
        ): List<Pair<Long, String>>? {
            val sizes = lines.map { plain(it).split(' ').size }
            val starts = arrayOfNulls<Long>(lines.size)
            paired(lines, lrc).second.groupBy { it.first.line }.forEach { (line, pairs) ->
                if (pairs.size * 5 >= sizes[line] * 2) starts[line] = (pairs.first().second.at - pairs.first().first.place * 350L).coerceAtLeast(0)
            }
            val placed = starts.indices.filter { starts[it] != null }
            if (placed.isEmpty() || placed.size * 2 < lines.size) return null
            return lines.indices.map { line ->
                val before = placed.lastOrNull { it <= line }
                val after = placed.firstOrNull { it >= line }
                val at =
                    when {
                        before == null -> (starts[after!!]!! - (after - line) * 3_000L).coerceAtLeast(0)
                        after == null -> starts[before]!! + (line - before) * 4_000L
                        before == after -> starts[line]!!
                        else -> starts[before]!! + (starts[after]!! - starts[before]!!) * (line - before) / (after - before)
                    }
                at to lines[line]
            }.let { all ->
                var last = -1L
                all.map { (at, text) -> maxOf(at, last + 1).also { last = it } to text }
            }
        }

        /** Gives lyrics found online the timing of what the PC wrote, once it has listened to the song. */
        internal fun withTiming(
            found: LyricsWithProvider,
            heard: String?,
        ): LyricsWithProvider {
            if (found.provider != PROVIDER || heard == null) return found
            val lines = found.lyrics.substringAfter("[lyrics]\n", "").lines().filter(String::isNotBlank)
            val timed = timed(lines, heard) ?: return found
            return LyricsWithProvider(MlxBuilder().meta(PROVIDER).apply { timed.forEach { (at, text) -> line(at, text) } }.build(), PROVIDER)
        }
    }
}
