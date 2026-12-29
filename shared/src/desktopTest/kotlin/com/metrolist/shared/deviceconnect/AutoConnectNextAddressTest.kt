/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.deviceconnect

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AutoConnectNextAddressTest {
    @Test
    fun anotherAddressIsTriedAtOnceAndTheWaitDoesNotGrow() {
        val retry = DeviceConnectAutoConnectRetry()
        repeat(3) {
            assertTrue(retry.begin("pc", 0L))
            retry.failed("pc", 0L)
            assertFalse(retry.isDue("pc", 0L))
            retry.nextAddress("pc")
            assertTrue(retry.isDue("pc", 0L))
        }
        assertTrue(retry.begin("pc", 0L))
        retry.failed("pc", 0L)
        assertFalse(retry.isDue("pc", 29_999L))
        assertTrue(retry.isDue("pc", 30_000L))
    }
}
