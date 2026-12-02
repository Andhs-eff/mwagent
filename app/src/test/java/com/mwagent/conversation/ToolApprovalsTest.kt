package com.mwagent.conversation

import com.mwagent.llm.ToolCall
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolApprovalsTest {
    private val approvals = ToolApprovals()

    private fun call(id: String, name: String = "write_file") = ToolCall(id, name, "{}")

    @Test
    fun `an overlapping old turn cannot grant or clear the new turn`() = runTest {
        val oldTurn = Any()
        val newTurn = Any()
        approvals.beginTurn("chat", oldTurn)
        val oldRequest = async { approvals.request("chat", call("old"), oldTurn) }
        runCurrent()

        approvals.beginTurn("chat", newTurn)
        assertTrue(approvals.respond("chat", "old", ApprovalDecision.ALLOW_FOR_TURN))
        assertTrue(oldRequest.await())
        assertFalse(approvals.isAllowedForSession("chat", "write_file", oldTurn))
        assertFalse(approvals.isAllowedForSession("chat", "write_file", newTurn))

        val newRequest = async { approvals.request("chat", call("new"), newTurn) }
        runCurrent()
        assertTrue(approvals.respond("chat", "new", ApprovalDecision.ALLOW_FOR_TURN))
        assertTrue(newRequest.await())
        approvals.clearTurn("chat", oldTurn)
        assertTrue(approvals.isAllowedForSession("chat", "write_file", newTurn))
        assertFalse(approvals.isAllowedForSession("chat", "write_file"))
        assertFalse(approvals.isAllowedForSession("chat", "delete_file", newTurn))
        assertFalse(approvals.isAllowedForSession("other", "write_file", newTurn))
        approvals.clearTurn("chat", newTurn)
        assertFalse(approvals.isAllowedForSession("chat", "write_file", newTurn))
    }

    @Test
    fun `a replaced request ignores stale responses and old cleanup keeps the new request`() = runTest {
        val oldTurn = Any()
        val newTurn = Any()
        approvals.beginTurn("chat", oldTurn)
        val oldRequest = async { approvals.request("chat", call("old"), oldTurn) }
        runCurrent()

        approvals.beginTurn("chat", newTurn)
        val newRequest = async { approvals.request("chat", call("new"), newTurn) }
        runCurrent()
        assertFalse(approvals.respond("chat", "old", ApprovalDecision.ALLOW_FOR_SESSION))
        oldRequest.cancel()
        runCurrent()

        assertTrue(approvals.respond("chat", "new", ApprovalDecision.ALLOW_FOR_TURN))
        assertTrue(newRequest.await())
        assertTrue(approvals.isAllowedForSession("chat", "write_file", newTurn))
        assertFalse(approvals.isAllowedForSession("chat", "write_file", oldTurn))
    }

    @Test
    fun `allow once and deny do not create lasting grants`() = runTest {
        val turn = Any()
        approvals.beginTurn("chat", turn)

        val allowed = async { approvals.request("chat", call("once"), turn) }
        runCurrent()
        assertFalse(approvals.respond("chat", "wrong-id", ApprovalDecision.ALLOW))
        assertTrue(approvals.respond("chat", "once", ApprovalDecision.ALLOW))
        assertTrue(allowed.await())
        assertFalse(approvals.isAllowedForSession("chat", "write_file", turn))
        assertFalse(approvals.respond("chat", "once", ApprovalDecision.ALLOW_FOR_SESSION))

        val denied = async { approvals.request("chat", call("denied"), turn) }
        runCurrent()
        assertTrue(approvals.respond("chat", "denied", ApprovalDecision.DENY))
        assertFalse(denied.await())
        assertFalse(approvals.isAllowedForSession("chat", "write_file", turn))
    }

    @Test
    fun `session approval persists across turns only in its chat and for its tool`() = runTest {
        val firstTurn = Any()
        val nextTurn = Any()
        approvals.beginTurn("chat", firstTurn)
        val request = async { approvals.request("chat", call("session"), firstTurn) }
        runCurrent()
        assertTrue(approvals.respond("chat", "session", ApprovalDecision.ALLOW_FOR_SESSION))
        assertTrue(request.await())

        approvals.clearTurn("chat", firstTurn)
        approvals.beginTurn("chat", nextTurn)
        assertTrue(approvals.isAllowedForSession("chat", "write_file", nextTurn))
        assertTrue(approvals.isAllowedForSession("chat", "write_file"))
        assertFalse(approvals.isAllowedForSession("other", "write_file", nextTurn))
        assertFalse(approvals.isAllowedForSession("chat", "delete_file", nextTurn))
    }
}
