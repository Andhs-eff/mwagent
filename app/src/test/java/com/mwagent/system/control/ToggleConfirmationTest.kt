package com.mwagent.system.control

import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToggleConfirmationTest {
    @Test
    fun `switch transition is confirmed without an extra tap`() = runTest {
        var reads = 0
        val result = awaitToggleChange(before = false, timeoutMs = 500) {
            reads++
            if (currentTime >= 200L) true else false
        }

        assertEquals(ToggleChange.CHANGED, result)
        assertEquals(200L, currentTime)
        assertEquals(3, reads)
        assertEquals("Tapped [3] Bluetooth; switch state changed", toggleTapNote("[3] Bluetooth", result))
    }

    @Test
    fun `unchanged switch is reported as unconfirmed instead of replayed`() = runTest {
        var reads = 0
        val result = awaitToggleChange(before = false, timeoutMs = 250) { reads++; false }

        assertEquals(ToggleChange.UNCHANGED, result)
        assertEquals(250L, currentTime)
        assertEquals(4, reads)
        assertTrue(toggleTapNote("[3] Bluetooth", result).contains("did not change; do not tap again automatically"))
    }

    @Test
    fun `detached switch is reported as unavailable`() = runTest {
        val result = awaitToggleChange(before = false, timeoutMs = 500) { null }

        assertEquals(ToggleChange.UNAVAILABLE, result)
        assertEquals(0L, currentTime)
        assertTrue(toggleTapNote("[3] Bluetooth", result).contains("could not be confirmed"))
    }
}
