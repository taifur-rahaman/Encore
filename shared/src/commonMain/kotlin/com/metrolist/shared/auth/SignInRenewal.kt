package com.metrolist.shared.auth

import com.metrolist.innertubex.InnerTube
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.sanitizeDataSyncId
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What a signed-in YouTube Music page holds. */
class PageSignIn(
    val cookie: String,
    val visitorData: String,
)

/**
 * YouTube refuses a copied sign-in after some hours, because Google keeps changing part of its cookies.
 * The browser profile the user signed in with stays signed in, so fresh cookies come from there.
 * Only signing out erases the stored sign-in.
 */
object SignInRenewal {
    /** Opens YouTube Music out of sight in the profile the user signed in with, or returns null when it is signed out. */
    var page: (suspend () -> PageSignIn?)? = null

    /** Runs after a renewal, for screens that do not follow the session. */
    var renewed: (suspend () -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val busy = Mutex()
    private val renewing = MutableStateFlow(false)
    private val freshening = MutableStateFlow(false)
    private var keeping = false
    private var notBefore = 0L

    /** Waits while a renewal runs, so a screen does not fall back to what a signed-out listener gets. */
    suspend fun settled() {
        withTimeoutOrNull(45.seconds) { combine(renewing, freshening) { one, other -> one || other }.first { !it } }
    }

    /** Fetches fresh cookies before YouTube refuses the old ones, which it does after about two hours. */
    fun keepFresh() {
        if (keeping) return
        keeping = true
        // Set before anything can ask YouTube, so the first screens wait for it.
        freshening.value = isDue()
        scope.launch {
            while (true) {
                if (isDue() && !renewing.value) freshen()
                freshening.value = false
                // The clock is checked often because the PC may have slept.
                delay(5.minutes)
            }
        }
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private fun isDue() =
        accountKey(Settings.shared.innerTubeCookie) != null && now() >= notBefore &&
            now() - Settings.shared.encoreSignInFreshAt !in 0..FRESH_FOR.inWholeMilliseconds

    private suspend fun freshen() {
        freshening.value = true
        val old = Settings.shared.innerTubeCookie
        val fresh =
            runCatching { withTimeoutOrNull(40.seconds) { page?.invoke() } }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
        val saved =
            fresh != null && sameAccount(fresh.cookie, old) && Settings.shared.innerTubeCookie == old &&
                runCatching { save(AuthManager(), fresh.cookie, fresh.visitorData) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(false)
        Logger.w("SignInRenewal", "Renewal ahead of time: ${if (saved) "done" else "not possible now"}")
        if (saved) {
            runCatching { renewed?.invoke() }.onFailure { if (it is CancellationException) throw it }
        } else {
            notBefore = now() + 30.minutes.inWholeMilliseconds
        }
    }

    private suspend fun save(
        auth: AuthManager,
        cookie: String,
        visitor: String?,
    ): Boolean =
        auth
            .validateAndSaveCredentials(
                cookie,
                visitor ?: Settings.shared.visitorData,
                sanitizeDataSyncId(Settings.shared.dataSyncId),
                Settings.shared.innerTubeAuthUser,
            ).also { if (it) Settings.shared.encoreSignInFreshAt = now() }

    private val FRESH_FOR = 90.minutes

    /** YouTube refused [session], which was already dropped from memory. */
    internal fun refused(
        session: InnerTube.SessionSnapshot,
        askToSignIn: () -> Unit,
    ) {
        val cookie = session.cookie ?: return
        if (!busy.tryLock()) return
        renewing.value = true
        scope.launch {
            try {
                // Fresh cookies may already be on their way.
                freshening.first { !it }
                val auth = AuthManager()
                val result =
                    renew(
                        refused = cookie,
                        stored = { Settings.shared.innerTubeCookie },
                        page = { page?.invoke() },
                        save = { fresh, visitor -> save(auth, fresh, visitor) },
                    )
                Logger.w("SignInRenewal", "YouTube refused the sign-in; renewal: $result")
                when (result) {
                    Result.RENEWED -> renewed?.invoke()
                    Result.FAILED -> askToSignIn()
                    Result.REPLACED -> Unit
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Logger.w("SignInRenewal", "Renewal stopped: ${error::class.simpleName}")
                askToSignIn()
            } finally {
                renewing.value = false
                busy.unlock()
            }
        }
    }

    internal enum class Result { RENEWED, FAILED, REPLACED }

    internal suspend fun renew(
        refused: String,
        stored: () -> String,
        page: suspend () -> PageSignIn?,
        save: suspend (cookie: String, visitorData: String?) -> Boolean,
        waits: List<Duration> = listOf(Duration.ZERO, 20.seconds, 90.seconds),
    ): Result {
        for (wait in waits) {
            delay(wait)
            // The user signed out, or in again, meanwhile.
            if (stored() != refused) return Result.REPLACED
            val fresh = withTimeoutOrNull(60.seconds) { page() }
            if (stored() != refused) return Result.REPLACED
            // The profile may hold another account when a sign-in was not completed.
            if (fresh != null && sameAccount(fresh.cookie, refused) && save(fresh.cookie, fresh.visitorData)) return Result.RENEWED
            // A refusal can also be a passing fault at YouTube.
            if (stored() == refused && save(refused, null)) return Result.RENEWED
        }
        return if (stored() == refused) Result.FAILED else Result.REPLACED
    }

    /** These stay the same while an account stays signed in. */
    internal fun sameAccount(
        one: String,
        other: String,
    ): Boolean {
        val a = accountKey(one)
        return a != null && a == accountKey(other)
    }

    /** Names the account behind [cookie] and stays the same when the cookie is renewed. */
    internal fun accountKey(cookie: String): String? {
        val values = cookie.split(';').associate { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }
        return listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID").firstNotNullOfOrNull { values[it]?.takeIf(String::isNotEmpty) }
    }
}
