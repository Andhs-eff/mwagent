package com.mwagent.conversation

import com.mwagent.data.attachments.Attachment
import com.mwagent.llm.ToolCall
import com.mwagent.tools.ToolOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolDispatchTest {
    private fun call(id: String, name: String = "read") = ToolCall(id, name, "{}")

    @Test
    fun `preapproved parallel safe calls start together but results retain call order`() = runTest {
        val calls = listOf(call("first"), call("second"), call("third"))
        val gates = calls.associate { it.id to CompletableDeferred<Unit>() }
        val started = mutableListOf<String>()
        val results = mutableListOf<String>()
        val running = mutableListOf<Set<String>>()

        val dispatch = async {
            dispatchToolCalls(
                calls = calls,
                isParallelSafe = { true },
                isPreApproved = { true },
                approve = { error("preapproved batch should not ask") },
                onRunning = { running += it },
                execute = { started += it.id; gates.getValue(it.id).await(); ToolOutcome(it.id) },
                onResult = { call, outcome -> results += "${call.id}:${outcome.content}" },
            )
        }
        runCurrent()
        assertEquals(listOf("first", "second", "third"), started)
        assertEquals(listOf(setOf("first", "second", "third")), running)

        gates.getValue("third").complete(Unit)
        gates.getValue("second").complete(Unit)
        runCurrent()
        assertTrue(results.isEmpty())
        gates.getValue("first").complete(Unit)
        dispatch.await()
        assertEquals(listOf("first:first", "second:second", "third:third"), results)
    }

    @Test
    fun `a side effect waits for the parallel batch and later reads wait for the side effect`() = runTest {
        val calls = listOf(call("read-1"), call("read-2"), call("write", "write"), call("read-3"), call("read-4"))
        val gates = calls.associate { it.id to CompletableDeferred<Unit>() }
        val started = mutableListOf<String>()
        val results = mutableListOf<String>()
        val running = mutableListOf<Set<String>>()
        val approvals = mutableListOf<String>()

        val dispatch = async {
            dispatchToolCalls(
                calls = calls,
                isParallelSafe = { it == "read" },
                isPreApproved = { true },
                approve = { approvals += it.id; true },
                onRunning = { running += it },
                execute = { started += it.id; gates.getValue(it.id).await(); ToolOutcome(it.id) },
                onResult = { call, _ -> results += call.id },
            )
        }
        runCurrent()
        assertEquals(listOf("read-1", "read-2"), started)
        assertEquals(listOf(setOf("read-1", "read-2")), running)

        gates.getValue("read-2").complete(Unit)
        runCurrent()
        assertEquals(listOf("read-1", "read-2"), started)
        gates.getValue("read-1").complete(Unit)
        runCurrent()
        assertEquals(listOf("read-1", "read-2", "write"), started)
        assertEquals(listOf("read-1", "read-2"), results)
        assertEquals(listOf("write"), approvals)
        assertEquals(setOf("write"), running.last())

        gates.getValue("write").complete(Unit)
        runCurrent()
        assertEquals(listOf("read-1", "read-2", "write", "read-3", "read-4"), started)
        assertEquals(listOf("read-1", "read-2", "write"), results)
        assertEquals(setOf("read-3", "read-4"), running.last())
        gates.getValue("read-4").complete(Unit)
        gates.getValue("read-3").complete(Unit)
        dispatch.await()
        assertEquals(calls.map { it.id }, results)
        assertEquals(listOf("write"), approvals)
    }

    @Test
    fun `an ask splits safe batches and denial produces a result without execution`() = runTest {
        val calls = listOf(call("before-1"), call("before-2"), call("ask", "read"), call("after-1"), call("after-2"))
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        val decision = CompletableDeferred<Boolean>()
        val started = mutableListOf<String>()
        val results = mutableListOf<Pair<String, ToolOutcome>>()
        val running = mutableListOf<Set<String>>()
        val approvals = mutableListOf<String>()

        val dispatch = async {
            dispatchToolCalls(
                calls = calls,
                isParallelSafe = { true },
                isPreApproved = { it.id != "ask" },
                approve = { approvals += it.id; decision.await() },
                onRunning = { running += it },
                execute = {
                    started += it.id
                    when (it.id) {
                        "before-1" -> firstGate.await()
                        "before-2" -> secondGate.await()
                    }
                    ToolOutcome(it.id)
                },
                onResult = { call, outcome -> results += call.id to outcome },
            )
        }
        runCurrent()
        assertEquals(listOf("before-1", "before-2"), started)
        assertTrue(approvals.isEmpty())
        firstGate.complete(Unit)
        runCurrent()
        assertEquals(listOf("before-1"), results.map { it.first })
        assertTrue(approvals.isEmpty())
        secondGate.complete(Unit)
        runCurrent()
        assertEquals(listOf("ask"), approvals)
        assertEquals(listOf("before-1", "before-2"), started)

        decision.complete(false)
        dispatch.await()
        assertEquals(listOf("before-1", "before-2", "after-1", "after-2"), started)
        assertEquals(calls.map { it.id }, results.map { it.first })
        assertEquals(ToolOutcome.denied(), results[2].second)
        assertTrue(results[2].second.isDenied)
        assertFalse("ask" in started)
        assertEquals(listOf(setOf("before-1", "before-2"), setOf("after-1", "after-2")), running)
    }

    @Test
    fun `a permitted ask runs by itself before later reads`() = runTest {
        val decision = CompletableDeferred<Boolean>()
        val askFinished = CompletableDeferred<Unit>()
        val started = mutableListOf<String>()
        val results = mutableListOf<String>()
        val running = mutableListOf<Set<String>>()
        val dispatch = async {
            dispatchToolCalls(
                calls = listOf(call("ask"), call("next-1"), call("next-2")),
                isParallelSafe = { true },
                isPreApproved = { it.id != "ask" },
                approve = { decision.await() },
                onRunning = { running += it },
                execute = { started += it.id; if (it.id == "ask") askFinished.await(); ToolOutcome(it.id) },
                onResult = { call, _ -> results += call.id },
            )
        }
        runCurrent()
        assertTrue(started.isEmpty())
        decision.complete(true)
        runCurrent()
        assertEquals(listOf("ask"), started)
        assertEquals(listOf(setOf("ask")), running)
        askFinished.complete(Unit)
        dispatch.await()
        assertEquals(listOf("ask", "next-1", "next-2"), started)
        assertEquals(started, results)
        assertEquals(listOf(setOf("ask"), setOf("next-1", "next-2")), running)
    }

    @Test
    fun `vision sanitizing hides only model-bound images for nonvision models`() {
        val image = Attachment("image", "photo.png", "image/png", 10)
        val userImage = Attachment("shared", "shared.jpg", "image/jpeg", 20, forModel = false)
        val text = Attachment("text", "notes.txt", "text/plain", 30)
        val outcome = ToolOutcome("read result", isError = true, attachments = listOf(image, userImage, text))

        assertSame(outcome, sanitizeVisionOutcome(outcome, allowVisionInput = true))
        val sanitized = sanitizeVisionOutcome(outcome, allowVisionInput = false)
        assertEquals("read result\n\n[Image attachment omitted from model input because the selected model does not accept images.]", sanitized.content)
        assertEquals(listOf(image.copy(forModel = false), userImage, text), sanitized.attachments)
        assertTrue(sanitized.isError)
        assertFalse(sanitized.isDenied)
        val noModelImages = ToolOutcome("text only", attachments = listOf(userImage, text))
        assertSame(noModelImages, sanitizeVisionOutcome(noModelImages, allowVisionInput = false))
    }

    @Test
    fun `uncertain switch prevents later calls in the same response and records skipped results`() = runTest {
        val calls = listOf(call("toggle", "phone_action"), call("retry", "phone_action"), call("other", "phone_screen"))
        val executed = mutableListOf<String>()
        val results = mutableListOf<Pair<String, ToolOutcome>>()
        var uncertain = false

        dispatchToolCalls(
            calls = calls,
            isParallelSafe = { false },
            isPreApproved = { true },
            approve = { true },
            shouldSkip = { uncertain },
            onRunning = {},
            execute = { call -> executed += call.id; if (call.id == "toggle") uncertain = true; ToolOutcome("checked") },
            onResult = { call, outcome -> results += call.id to outcome },
        )

        assertEquals(listOf("toggle"), executed)
        assertEquals(calls.map { it.id }, results.map { it.first })
        assertTrue(results.drop(1).all { it.second.isError && it.second.content.contains("Skipped") })
    }

    @Test
    fun `blank image-only outcomes get one omission note without dropping attachments`() {
        val image = Attachment("image", "photo.png", "image/png", 10)
        val sanitized = sanitizeVisionOutcome(ToolOutcome("  ", attachments = listOf(image)), allowVisionInput = false)

        assertEquals("[Image attachment omitted from model input because the selected model does not accept images.]", sanitized.content)
        assertEquals(listOf(image.copy(forModel = false)), sanitized.attachments)
    }
}
