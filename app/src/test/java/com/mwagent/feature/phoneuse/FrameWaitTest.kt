package com.mwagent.feature.phoneuse

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameWaitTest {
    private class FakeFrames {
        val pending = ArrayDeque<() -> Unit>()
        var withdrawn = 0

        fun schedule(callback: () -> Unit): () -> Unit {
            pending.addLast(callback)
            return {
                withdrawn++
                pending.remove(callback)
            }
        }

        fun draw() = pending.removeFirst()()
    }

    @Test
    fun `waits for every requested frame and registers one cancellation handler`() = runTest {
        val frames = FakeFrames()
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { awaitFrames(2, frames::schedule) }

        assertEquals(1, frames.pending.size)
        frames.draw()
        assertFalse(waiting.isCompleted)
        assertEquals(1, frames.pending.size)
        frames.draw()
        waiting.await()

        assertTrue(frames.pending.isEmpty())
    }

    @Test
    fun `cancelling while the second frame is pending withdraws it`() = runTest {
        val frames = FakeFrames()
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { awaitFrames(2, frames::schedule) }
        frames.draw()

        waiting.cancel()

        assertEquals(1, frames.withdrawn)
        assertTrue(frames.pending.isEmpty())
    }

    @Test
    fun `no frames means no waiting`() = runTest {
        val frames = FakeFrames()

        awaitFrames(0, frames::schedule)

        assertTrue(frames.pending.isEmpty())
    }
}
