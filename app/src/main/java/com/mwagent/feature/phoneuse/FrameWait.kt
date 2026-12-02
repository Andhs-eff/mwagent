package com.mwagent.feature.phoneuse

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Suspends until [count] frames have been drawn. [schedule] posts a callback for the next frame and returns a
 * function that withdraws it. A continuation accepts a single cancellation handler, so one handler cancels
 * whichever callback is pending.
 */
internal suspend fun awaitFrames(count: Int, schedule: (() -> Unit) -> (() -> Unit)) {
    if (count <= 0) return
    suspendCancellableCoroutine { continuation ->
        var withdraw: () -> Unit = {}
        fun next(remaining: Int) {
            withdraw = schedule {
                if (!continuation.isActive) return@schedule
                if (remaining <= 1) continuation.resume(Unit) else next(remaining - 1)
            }
        }
        next(count)
        continuation.invokeOnCancellation { withdraw() }
    }
}
