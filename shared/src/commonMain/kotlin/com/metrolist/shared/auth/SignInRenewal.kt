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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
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

    /** YouTube refused [session], which was already dropped from memory. */
    internal fun refused(
        session: InnerTube.SessionSnapshot,
        askToSignIn: () -> Unit,
    ) {
        val cookie = session.cookie ?: return
        if (!busy.tryLock()) return
        scope.launch {
            try {
                val auth = AuthManager()
                val result =
                    renew(
                        refused = cookie,
                        stored = { Settings.shared.innerTubeCookie },
                        page = { page?.invoke() },
                        save = { fresh, visitor ->
                            auth.validateAndSaveCredentials(
                                fresh,
                                visitor ?: Settings.shared.visitorData,
                                sanitizeDataSyncId(Settings.shared.dataSyncId),
                                Settings.shared.innerTubeAuthUser,
                            )
                        },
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

    private fun accountKey(cookie: String): String? {
        val values = cookie.split(';').associate { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }
        return listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID").firstNotNullOfOrNull { values[it]?.takeIf(String::isNotEmpty) }
    }
}
