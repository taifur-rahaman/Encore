package com.metrolist.shared.viewmodels

import com.metrolist.shared.api.lastfm.LastFM
import com.metrolist.shared.encore.ArtistBio
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalInnerTube
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

private const val MAX_CACHED_ARTISTS = 50
private val REFRESH_INTERVAL = 24.hours

@Serializable
internal data class CachedLastFmArtist(
    val data: LastFmArtistData,
    val fetchedAtMillis: Long = 0,
    val language: String = "",
)

class LastFmArtistCache internal constructor(
    private val read: () -> String,
    private val write: (String) -> Unit,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val contentLanguage: () -> String = LastFM::contentLanguage,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val entries =
        MutableStateFlow(
            runCatching { json.decodeFromString<Map<String, CachedLastFmArtist>>(read()) }.getOrDefault(emptyMap()),
        )

    private val refreshLock = Mutex()

    internal fun currentLanguage(): String = contentLanguage()

    fun get(artistId: String): LastFmArtistData? = entries.value[artistId]?.current()

    fun artist(artistId: String): Flow<LastFmArtistData?> = entries.map { it[artistId]?.current() }.distinctUntilChanged()

    private fun CachedLastFmArtist.current() = if (language == contentLanguage()) data else data.copy(summary = null)

    suspend fun refresh(
        artistId: String,
        artistName: String,
        catalogTitles: List<String>,
        client: HttpClient = GlobalInnerTube.client,
        force: Boolean = false,
    ) = withContext(dispatcher) {
        refreshLock.withLock {
            val cached = entries.value[artistId]
            val language = contentLanguage()
            val age = now() - (cached?.fetchedAtMillis ?: 0)
            val complete = cached != null && cached.data.photos.isNotEmpty() && cached.data.summary != null
            val keep = if (complete) REFRESH_INTERVAL else REFRESH_INTERVAL / 4
            if (!force && cached != null && cached.language == language && age < keep.inWholeMilliseconds) return@withLock
            // Without a single title there is no telling two artists of one name apart.
            if (catalogTitles.isEmpty()) return@withLock
            val article =
                try {
                    ArtistBio.find(client, artistName, catalogTitles)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            val old = cached?.data ?: LastFmArtistData()
            if (article != null) store(artistId, old.copy(summary = article.text, summaryUrl = article.url), 0, language)
            val matched = LastFM.getMatchedArtist(client, artistName, catalogTitles, language)
            if (matched == null) {
                store(artistId, old.copy(summary = article?.text ?: old.summary, summaryUrl = article?.url ?: old.summaryUrl), now(), language)
                return@withLock
            }
            val audience = LastFM.parseArtistAudience(matched.info, matched.page)
            val fallbackPhotos = listOfNotNull(LastFM.parseArtistImage(matched.info), matched.page?.avatarUrl)

            fun toPhotos(vararg sources: List<String>) =
                mergeLastFmArtistPhotos(*sources).map { ArtistPhoto(it, LastFM.photoPageUrl(artistName, it)) }
            val lastFmBio = LastFM.parseArtistBio(matched.info, matched.page, language)
            val bio = ArtistBio.best(lastFmBio, article?.text)
            val metadata =
                LastFmArtistData(
                    photos = old.photos.ifEmpty { toPhotos(fallbackPhotos) },
                    tags = audience.genres,
                    summary = bio,
                    summaryUrl = if (bio == null) null else if (bio == article?.text) article?.url else LastFM.artistPageUrl(artistName),
                    listeners = audience.listeners,
                    scrobbles = audience.scrobbles,
                    similarArtists = audience.similarArtists,
                )
            store(artistId, metadata, 0, language)
            val photos = LastFM.getArtistPhotos(client, artistName, language)
            store(artistId, metadata.copy(photos = toPhotos(photos, fallbackPhotos)), now(), language)
        }
    }

    private fun store(
        artistId: String,
        data: LastFmArtistData,
        fetchedAtMillis: Long,
        language: String,
    ) {
        val entry = CachedLastFmArtist(data, fetchedAtMillis, language)
        if (entries.value[artistId] == entry) return
        entries.update { current ->
            (current - artistId + (artistId to entry)).toList().takeLast(MAX_CACHED_ARTISTS).toMap()
        }
        write(json.encodeToString(entries.value))
    }

    companion object {
        val shared by lazy {
            LastFmArtistCache(
                read = { Settings.shared.lastFmArtistCacheJson },
                write = { Settings.shared.lastFmArtistCacheJson = it },
            )
        }
    }
}
