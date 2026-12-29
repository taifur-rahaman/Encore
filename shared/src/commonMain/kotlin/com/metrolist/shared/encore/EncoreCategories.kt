/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

/** What a song came out on. Singles include EPs; a song without a release, such as most videos, is [OTHER]. */
enum class ReleaseKind { ALBUM, SINGLE, OTHER }

data class Release<T>(
    val kind: ReleaseKind,
    val title: String,
    val items: List<T>,
)

data class ArtistReleases<T>(
    val artist: String,
    val releases: List<Release<T>>,
)

/** The word YouTube Music puts under a release, or null when it says nothing useful. */
fun releaseKindOf(type: String?): ReleaseKind? =
    when (type?.trim()?.lowercase()) {
        "single", "ep" -> ReleaseKind.SINGLE
        "album" -> ReleaseKind.ALBUM
        else -> null
    }

private val singleSuffix = Regex("""[\s\-–(\[]+(single|ep)[)\]]?$""", RegexOption.IGNORE_CASE)
private val extras = Regex("""\s*[(\[].*$""")

private fun plain(title: String) = title.replace(singleSuffix, "").replace(extras, "").trim().lowercase()

/**
 * A guess for releases nobody labelled: a single carries the name of its only known song. An album whose title song is
 * the only one played therefore counts as a single until another of its songs turns up.
 */
fun guessReleaseKind(
    release: String?,
    songTitles: Collection<String>,
): ReleaseKind {
    if (release.isNullOrBlank()) return ReleaseKind.OTHER
    if (singleSuffix.containsMatchIn(release.trim())) return ReleaseKind.SINGLE
    val songs = songTitles.mapTo(mutableSetOf(), ::plain)
    return if (songs.size == 1 && songs.single() == plain(release)) ReleaseKind.SINGLE else ReleaseKind.ALBUM
}

/** The kind of every release, by artist and release name, so all songs of one release agree. */
fun <T> releaseKinds(
    items: List<T>,
    artist: (T) -> String,
    release: (T) -> String?,
    title: (T) -> String,
    known: (T) -> ReleaseKind? = { null },
): (T) -> ReleaseKind {
    val kinds =
        items
            .filter { !release(it).isNullOrBlank() }
            .groupBy { artist(it).lowercase() to release(it)?.trim()?.lowercase() }
            .mapValues { (_, same) ->
                same.firstNotNullOfOrNull(known) ?: guessReleaseKind(release(same.first()), same.map(title))
            }
    return { item -> known(item) ?: kinds[artist(item).lowercase() to release(item)?.trim()?.lowercase()] ?: ReleaseKind.OTHER }
}

/** Artists by name, each with their albums, then singles, then everything else. Items keep their order within a release. */
fun <T> groupByArtist(
    items: List<T>,
    artist: (T) -> String,
    release: (T) -> String?,
    kind: (T) -> ReleaseKind,
): List<ArtistReleases<T>> =
    items
        .groupBy { artist(it).lowercase() }
        .values
        .sortedBy { artist(it.first()).lowercase() }
        .map { own ->
            val byKind = own.groupBy(kind)
            val albums =
                byKind[ReleaseKind.ALBUM]
                    .orEmpty()
                    .groupBy { release(it).orEmpty().trim().lowercase() }
                    .values
                    .map { Release(ReleaseKind.ALBUM, release(it.first()).orEmpty().trim(), it) }
            ArtistReleases(
                artist(own.first()),
                albums +
                    listOfNotNull(
                        byKind[ReleaseKind.SINGLE]?.let { Release(ReleaseKind.SINGLE, "Singles & EPs", it) },
                        byKind[ReleaseKind.OTHER]?.let { Release(ReleaseKind.OTHER, "Other songs", it) },
                    ),
            )
        }
