package com.mwagent.feature.phoneuse

import com.mwagent.data.settings.TouchGuard

internal object ShieldPolicy {
    fun show(guard: TouchGuard): Boolean = guard == TouchGuard.BLOCK

    fun touchable(passing: Boolean, helping: Boolean): Boolean = !passing && !helping
}
