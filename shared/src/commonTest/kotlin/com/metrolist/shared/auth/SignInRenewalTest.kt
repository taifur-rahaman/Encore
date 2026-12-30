package com.metrolist.shared.auth

import com.metrolist.shared.auth.SignInRenewal.Result
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SignInRenewalTest {
    private val old = "SAPISID=me; __Secure-1PSIDTS=old"
    private val new = "__Secure-1PSIDTS=new; SAPISID=me"
    private var stored = old
    private val tried = mutableListOf<String>()

    private suspend fun renew(
        page: suspend () -> PageSignIn?,
        works: (String) -> Boolean,
    ) = SignInRenewal.renew(old, { stored }, page, { cookie, _ -> tried += cookie; works(cookie).also { if (it) stored = cookie } })

    @Test
    fun freshCookiesReplaceRefusedOnes() = runTest {
        assertEquals(Result.RENEWED, renew({ PageSignIn(new, "v") }) { it == new })
        assertEquals(new, stored)
    }

    @Test
    fun aPassingRefusalKeepsTheSignIn() = runTest {
        assertEquals(Result.RENEWED, renew({ null }) { tried.size == 2 })
        assertEquals(old, stored)
    }

    @Test
    fun failureKeepsTheStoredSignInAndAsks() = runTest {
        assertEquals(Result.FAILED, renew({ null }) { false })
        assertEquals(old, stored)
        assertEquals(3, tried.size)
    }

    @Test
    fun anotherAccountIsNeverTakenOver() = runTest {
        assertEquals(Result.FAILED, renew({ PageSignIn("SAPISID=other", "v") }) { it != old })
        assertEquals(old, stored)
    }

    @Test
    fun signingOutMeanwhileWins() = runTest {
        assertEquals(Result.REPLACED, renew({ stored = ""; PageSignIn(new, "v") }) { true })
        assertEquals("", stored)
        assertTrue(tried.isEmpty())
    }

    @Test
    fun accountsAreComparedByTheirLastingCookie() {
        assertTrue(SignInRenewal.sameAccount(old, new))
        assertFalse(SignInRenewal.sameAccount("a=b", "a=b"))
    }
}
