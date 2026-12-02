package com.mwagent.system.control

import kotlinx.coroutines.delay

internal enum class ToggleChange { CHANGED, UNCHANGED, UNAVAILABLE }

internal suspend fun awaitToggleChange(before: Boolean, timeoutMs: Long, current: () -> Boolean?): ToggleChange {
    var waited = 0L
    while (true) {
        val checked = current() ?: return ToggleChange.UNAVAILABLE
        if (checked != before) return ToggleChange.CHANGED
        if (waited >= timeoutMs) return ToggleChange.UNCHANGED
        val pause = minOf(100L, timeoutMs - waited)
        delay(pause)
        waited += pause
    }
}

internal fun toggleTapNote(name: String, change: ToggleChange): String = when (change) {
    ToggleChange.CHANGED -> "Tapped $name; switch state changed"
    ToggleChange.UNCHANGED -> "Tap dispatched to $name, but the switch state did not change; do not tap again automatically"
    ToggleChange.UNAVAILABLE -> "Tap dispatched to $name, but the switch state could not be confirmed; do not tap again automatically"
}
