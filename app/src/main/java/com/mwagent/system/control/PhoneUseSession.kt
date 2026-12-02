package com.mwagent.system.control

import com.mwagent.data.settings.CursorSpeed
import com.mwagent.data.settings.PhoneUseSettings
import com.mwagent.data.settings.TouchGuard
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min

data class CursorState(
    val x: Float? = null,
    val y: Float? = null,
    val caption: String? = null,
    val captionToken: Int = 0,
    val travelMs: Int? = null,
    val aimToken: Int = 0,
    val pressed: Boolean = false,
    val pressToken: Int = 0,
    val waiting: Boolean = false,
)

data class TouchArea(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun intersects(other: TouchArea): Boolean =
        left <= other.right && right >= other.left && top <= other.bottom && bottom >= other.top

    fun inflated(by: Int): TouchArea = TouchArea(left - by, top - by, right + by, bottom + by)

    companion object {
        fun around(fromX: Int, fromY: Int, toX: Int, toY: Int) = TouchArea(min(fromX, toX), min(fromY, toY), max(fromX, toX), max(fromY, toY))
    }
}

private data class Acknowledged(val arrived: Int = 0, val pressed: Int = 0)

data class TouchPassState(val areas: List<TouchArea> = emptyList(), val revision: Long = 0L)

class TouchPassUnavailableException : IllegalStateException("The phone overlay did not confirm touch pass-through; no gesture was sent")

class PhoneUseSession {
    private val activeChat = MutableStateFlow<String?>(null)
    private val cursorState = MutableStateFlow(CursorState())
    private val acknowledged = MutableStateFlow(Acknowledged())
    private val touchPass = MutableStateFlow(TouchPassState())
    private val touchPassApplied = MutableStateFlow(0L)
    private val hiding = MutableStateFlow(0)
    private val onScreen = MutableStateFlow(false)

    val settings = MutableStateFlow(PhoneUseSettings())
    val chatId: StateFlow<String?> = activeChat.asStateFlow()
    val cursor: StateFlow<CursorState> = cursorState.asStateFlow()
    val gestures: StateFlow<TouchPassState> = touchPass.asStateFlow()
    val isPassingTouches = touchPass.map { it.areas.isNotEmpty() }
    val touchesPassing: Boolean get() = touchPass.value.areas.isNotEmpty()
    val isOverlayHidden = hiding.map { it > 0 }

    @Volatile
    var opensChatWhenDone = false
        private set

    fun begin(chatId: String) {
        if (activeChat.value == chatId) return
        cursorState.update { CursorState(captionToken = it.captionToken, aimToken = it.aimToken, pressToken = it.pressToken) }
        opensChatWhenDone = false
        activeChat.value = chatId
    }

    fun openChatWhenDone(wanted: Boolean) {
        opensChatWhenDone = wanted
    }

    fun end() {
        activeChat.value = null
    }

    fun setOnScreen(shown: Boolean) {
        onScreen.value = shown
    }

    fun touchPassApplied(revision: Long) {
        if (revision == touchPass.value.revision) touchPassApplied.value = revision
    }

    fun arrived(aimToken: Int) {
        acknowledged.update { it.copy(arrived = max(it.arrived, aimToken)) }
    }

    fun pressSettled(pressToken: Int) {
        acknowledged.update { it.copy(pressed = max(it.pressed, pressToken)) }
    }

    suspend fun aim(x: Int, y: Int, caption: String?) {
        val speed = settings.value.cursorSpeed
        val token = cursorState.updateAndGet {
            it.copy(x = x.toFloat(), y = y.toFloat(), travelMs = if (speed == CursorSpeed.INSTANT) 0 else null, waiting = false, aimToken = it.aimToken + 1).withCaption(caption)
        }.aimToken
        if (!onScreen.value || speed == CursorSpeed.INSTANT) return
        val timeout = if (speed == CursorSpeed.FAST) FAST_ARRIVAL_TIMEOUT_MS else ARRIVAL_TIMEOUT_MS
        withTimeoutOrNull(timeout) { acknowledged.first { it.arrived >= token } }
    }

    suspend fun <T> click(x: Int, y: Int, caption: String?, action: suspend () -> T): T {
        aim(x, y, caption)
        return pressing(TouchArea(x, y, x, y), waitForBlockTap = true, action)
    }

    suspend fun <T> doubleClick(x: Int, y: Int, caption: String?, action: suspend () -> T): T {
        aim(x, y, caption)
        return pressing(TouchArea(x, y, x, y), waitForBlockTap = true) {
            coroutineScope {
                val second = launch {
                    delay(PhoneGestures.TAP_MS)
                    cursorState.update { it.copy(pressed = false) }
                    delay(PhoneGestures.DOUBLE_TAP_GAP_MS)
                    cursorState.update { it.copy(pressed = true, pressToken = it.pressToken + 1) }
                }
                try {
                    action()
                } finally {
                    second.cancel()
                }
            }
        }
    }

    suspend fun <T> dragging(fromX: Int, fromY: Int, toX: Int, toY: Int, durationMs: Long, caption: String?, action: suspend () -> T): T {
        aim(fromX, fromY, caption)
        return pressing(TouchArea.around(fromX, fromY, toX, toY)) {
            cursorState.update { it.copy(x = toX.toFloat(), y = toY.toFloat(), travelMs = durationMs.toInt(), aimToken = it.aimToken + 1) }
            action()
        }
    }

    fun say(caption: String) {
        cursorState.update { it.withCaption(caption) }
    }

    fun waiting(isWaiting: Boolean) {
        cursorState.update { it.copy(waiting = isWaiting) }
    }

    suspend fun <T> passingTouches(area: TouchArea, block: suspend () -> T): T {
        val revision = touchPass.updateAndGet { it.copy(areas = it.areas + area, revision = it.revision + 1) }.revision
        try {
            if (onScreen.value && withTimeoutOrNull(TOUCH_PASS_TIMEOUT_MS) { touchPassApplied.first { it >= revision } } == null) {
                throw TouchPassUnavailableException()
            }
            return block()
        } finally {
            touchPass.update { state -> state.copy(areas = state.areas.toMutableList().also { it.remove(area) }, revision = state.revision + 1) }
        }
    }

    suspend fun <T> withOverlayHidden(block: suspend () -> T): T {
        if (!onScreen.value) return block()
        hiding.update { it + 1 }
        try {
            delay(HIDE_SETTLE_MS)
            return block()
        } finally {
            hiding.update { it - 1 }
        }
    }

    private suspend fun <T> pressing(area: TouchArea, waitForBlockTap: Boolean = false, action: suspend () -> T): T = passingTouches(area) {
        try {
            pressDown(waitForBlockTap)
            action()
        } finally {
            cursorState.update { it.copy(pressed = false) }
        }
    }

    private suspend fun pressDown(waitForBlockTap: Boolean) {
        val token = cursorState.updateAndGet { it.copy(pressed = true, pressToken = it.pressToken + 1) }.pressToken
        if (onScreen.value && (settings.value.cursorSpeed == CursorSpeed.SMOOTH ||
                waitForBlockTap && settings.value.touchGuard == TouchGuard.BLOCK)) {
            withTimeoutOrNull(PRESS_TIMEOUT_MS) { acknowledged.first { it.pressed >= token } }
        }
    }

    private fun CursorState.withCaption(caption: String?) =
        if (caption == null) this else copy(caption = caption, captionToken = captionToken + 1)

    private companion object {
        const val ARRIVAL_TIMEOUT_MS = 900L
        const val FAST_ARRIVAL_TIMEOUT_MS = 350L
        const val PRESS_TIMEOUT_MS = 400L
        const val TOUCH_PASS_TIMEOUT_MS = 900L
        const val HIDE_SETTLE_MS = 140L
    }
}
