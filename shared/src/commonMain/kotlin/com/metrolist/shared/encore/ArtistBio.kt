/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.network.readTextLimited
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Where an artist's story comes from when YouTube has none, or only a line or two. */
object ArtistBio {
    class Article(
        val text: String,
        val url: String,
    )

    private const val API = "https://en.wikipedia.org/w/api.php"
    private const val MAX_BYTES = 2_000_000
    private const val LENGTH = 3_500
    private val json = Json { ignoreUnknownKeys = true }
    private val kinds = listOf("", " (musician)", " (singer)", " (band)", " (rapper)", " (composer)")
    private val music =
        Regex(
            "\\b(singer|songwriter|musician|rapper|band|composer|lyricist|vocalist|guitarist|pianist|drummer|dj|disc jockey|record producer|music producer|music director|duo|trio|girl group|boy group|musical group|orchestra)\\b",
            RegexOption.IGNORE_CASE,
        )
    private val notAPerson = Regex("\\b(album|song|single|film|series|topics|list|discography|tour)\\b", RegexOption.IGNORE_CASE)
    private val heading = Regex("\\n+(={2,})\\s*(.+?)\\s*\\1\\s*\\n")
    private val story = Regex("life|career|biography|history|background|beginning|music|artistry|formation|\\d{4}", RegexOption.IGNORE_CASE)

    private fun plain(text: String) = text.lowercase().filter(Char::isLetterOrDigit)

    /** Title and description of a page that is about this name and about someone who makes music. */
    internal fun isMusician(
        name: String,
        title: String,
        description: String?,
    ): Boolean =
        plain(title.substringBefore(" (")) == plain(name) && description != null && music.containsMatchIn(description) &&
            !notAPerson.containsMatchIn(description)

    /** Two artists can share a name, so the article has to mention something this one released. */
    internal fun mentions(
        article: String,
        name: String,
        works: List<String>,
    ): Boolean {
        val text = plain(article)
        return works
            .map { plain(it.substringBefore(" (").substringBefore(" - ").substringBefore(" | ")) }
            .any { it.length >= 5 && it != plain(name) && it in text }
    }

    /** The opening and the parts about their life and music, cut at the end of a paragraph. */
    internal fun trim(article: String): String {
        val marks = heading.findAll(article).toList()
        val parts = mutableListOf(article.substring(0, marks.firstOrNull()?.range?.first ?: article.length).trim())
        var wanted = true
        marks.forEachIndexed { index, mark ->
            if (mark.groupValues[1].length == 2) wanted = story.containsMatchIn(mark.groupValues[2])
            val body = article.substring(mark.range.last + 1, marks.getOrNull(index + 1)?.range?.first ?: article.length).trim()
            if (wanted && body.isNotEmpty()) parts += body
        }
        val kept = StringBuilder()
        for (paragraph in parts.flatMap { it.split('\n') }.map(String::trim).filter(String::isNotEmpty)) {
            if (kept.isNotEmpty() && kept.length + paragraph.length > LENGTH) break
            if (kept.isNotEmpty()) kept.append("\n\n")
            kept.append(paragraph)
        }
        return kept.toString()
    }

    private suspend fun ask(
        client: HttpClient,
        titles: String,
        props: String,
    ): List<JsonObject> {
        val answer =
            client
                .prepareGet(API) {
                    headers[HttpHeaders.UserAgent] = "EncorePlayer/1.0"
                    parameter("action", "query")
                    parameter("format", "json")
                    parameter("formatversion", 2)
                    parameter("redirects", 1)
                    parameter("prop", props)
                    parameter("explaintext", 1)
                    parameter("titles", titles)
                }.readTextLimited(MAX_BYTES)
        check(answer.status.value in 200..299) { "Wikipedia answered ${answer.status.value}" }
        val pages =
            json
                .parseToJsonElement(answer.body.orEmpty())
                .jsonObject["query"]
                ?.jsonObject
                ?.get("pages")
                ?.jsonArray
                .orEmpty()
        return pages.map { it.jsonObject }.filter { "missing" !in it && "invalid" !in it }
    }

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull

    /** Null when Wikipedia has no article that is surely about this artist. Throws when it cannot be reached. */
    suspend fun find(
        client: HttpClient,
        name: String,
        works: List<String>,
    ): Article? {
        if (name.isBlank() || name.any { it in "|#<>[]{}" }) return null
        val titles =
            ask(client, kinds.joinToString("|") { name + it }, "description")
                .mapNotNull { page -> page.text("title")?.takeIf { isMusician(name, it, page.text("description")) } }
                .distinct()
        for (title in titles) {
            val article = ask(client, title, "extracts").firstOrNull()?.text("extract") ?: continue
            if (mentions(article, name, works)) {
                return Article(trim(article), "https://en.wikipedia.org/wiki/" + title.replace(' ', '_').encodeURLPathPart())
            }
        }
        return null
    }

    /** The fuller of the two texts. */
    fun best(
        youTube: String?,
        wikipedia: String?,
    ): String? = listOfNotNull(youTube?.takeIf(String::isNotBlank), wikipedia?.takeIf(String::isNotBlank)).maxByOrNull(String::length)

    /** Their own releases, newest first. */
    fun releases(
        id: String,
        name: String,
        sections: Map<String, List<YTItem>>,
    ): List<AlbumItem> =
        sections.values
            .flatten()
            .filterIsInstance<AlbumItem>()
            .filter { album -> album.artists.isEmpty() || album.artists.any { it.id == id || plain(it.name) == plain(name) } }
            .distinctBy { it.id }
            .sortedByDescending { it.year?.toIntOrNull() ?: 0 }

    fun songs(sections: Map<String, List<YTItem>>): List<SongItem> =
        sections.values
            .firstOrNull { items -> items.firstOrNull() is SongItem }
            .orEmpty()
            .filterIsInstance<SongItem>()
            .distinctBy { it.id }

    /** What YouTube Music itself shows about an artist nobody has written about. Only facts, never a guess. */
    fun facts(
        id: String,
        name: String,
        sections: Map<String, List<YTItem>>,
    ): String? {
        val releases = releases(id, name, sections)
        val songs = songs(sections)
        val lines = mutableListOf<String>()
        if (releases.isNotEmpty()) {
            val years = releases.mapNotNull { it.year?.toIntOrNull() }.filter { it > 1900 }
            // A shelf stops at ten, so a full one means there may be more.
            val count = if (releases.size >= 10) "${releases.size} or more releases" else if (releases.size == 1) "1 release" else "${releases.size} releases"
            val span =
                when {
                    years.isEmpty() -> ""
                    years.min() == years.max() -> " from ${years.min()}"
                    else -> " between ${years.min()} and ${years.max()}"
                }
            lines += "$name has $count on YouTube Music$span."
            val newest = releases.first()
            if (releases.size > 1) lines += "The newest is ${newest.title}${newest.year?.let { " ($it)" }.orEmpty()}."
        }
        if (songs.isNotEmpty()) lines += "Top songs: ${songs.take(3).joinToString { it.title }}."
        val partners =
            (songs.flatMap { it.artists } + releases.flatMap { it.artists })
                .filter { it.id != id && !it.id.isNullOrBlank() && plain(it.name) != plain(name) }
                .groupingBy { it.name }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(4)
                .map { it.key }
        if (partners.isNotEmpty()) lines += "Shares songs with ${partners.joinToString()}."
        return lines.joinToString(" ").ifBlank { null }
    }
}
