/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.deviceconnect

import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun aDeviceThatComesBackIsTriedAtOnce() {
        val retry = DeviceConnectAutoConnectRetry()
        repeat(6) { retry.failed("phone", 0L) }
        assertFalse(retry.isDue("phone", 500_000L))
        retry.addressFound("phone")
        assertTrue(retry.begin("phone", 0L))
        // An attempt that is still running is left alone.
        retry.addressFound("phone")
        assertFalse(retry.begin("phone", 0L))
    }

    @Test
    fun theServiceNameHoldsTheDeviceId() {
        assertEquals("wvzdYhj8ESEt", deviceConnectIdFromServiceName("metrolist-wvzdYhj8ESEt-b1fb5ab8"))
        assertEquals("uV7-l_chCTWa", deviceConnectIdFromServiceName("metrolist-uV7-l_chCTWa-b1fb5ab8-12-4"))
        assertEquals("", deviceConnectIdFromServiceName("another-service"))
    }
}
