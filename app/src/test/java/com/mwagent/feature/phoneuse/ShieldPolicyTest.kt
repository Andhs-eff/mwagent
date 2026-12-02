package com.mwagent.feature.phoneuse

import com.mwagent.data.settings.TouchGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShieldPolicyTest {
    @Test
    fun `block shield stays mounted while a gesture passes through`() {
        assertTrue(ShieldPolicy.show(TouchGuard.BLOCK))
        assertTrue(ShieldPolicy.touchable(passing = false, helping = false))
        assertFalse(ShieldPolicy.touchable(passing = true, helping = false))
        assertFalse(ShieldPolicy.touchable(passing = false, helping = true))
        assertTrue(ShieldPolicy.touchable(passing = false, helping = false))
    }

    @Test
    fun `observe does not mount a shield`() {
        assertFalse(ShieldPolicy.show(TouchGuard.OBSERVE))
    }
}
