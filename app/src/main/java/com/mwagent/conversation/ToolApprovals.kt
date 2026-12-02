package com.mwagent.conversation

import com.mwagent.llm.ToolCall
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

enum class ApprovalDecision { ALLOW, DENY, ALLOW_FOR_TURN, ALLOW_FOR_SESSION }

class ToolApprovals {
    private val waiting = MutableStateFlow<Map<String, Waiting>>(emptyMap())
    private val turnAllowed = ConcurrentHashMap<String, TurnGrants>()
    private val sessionAllowed = ConcurrentHashMap<String, Set<String>>()

    fun beginTurn(chatId: String, turn: Any) {
        turnAllowed[chatId] = TurnGrants(turn, emptySet())
    }

    fun clearTurn(chatId: String, turn: Any) {
        turnAllowed.computeIfPresent(chatId) { _, grants -> grants.takeUnless { it.token === turn } }
    }

    fun isAllowedForSession(chatId: String, toolName: String, turn: Any? = null): Boolean =
        toolName in sessionAllowed[chatId].orEmpty() ||
            (turn != null && turnAllowed[chatId]?.takeIf { it.token === turn }?.tools?.contains(toolName) == true)

    suspend fun request(chatId: String, call: ToolCall, turn: Any? = null): Boolean {
        val entry = Waiting(call, CompletableDeferred())
        waiting.update { it + (chatId to entry) }
        try {
            val decision = entry.decision.await()
            when (decision) {
                ApprovalDecision.ALLOW_FOR_TURN -> if (turn != null) {
                    turnAllowed.computeIfPresent(chatId) { _, grants ->
                        if (grants.token === turn) grants.copy(tools = grants.tools + call.name) else grants
                    }
                }
                ApprovalDecision.ALLOW_FOR_SESSION -> sessionAllowed.merge(chatId, setOf(call.name), Set<String>::plus)
                ApprovalDecision.ALLOW, ApprovalDecision.DENY -> Unit
            }
            return decision != ApprovalDecision.DENY
        } finally {
            waiting.update { current -> if (current[chatId] === entry) current - chatId else current }
        }
    }

    fun respond(chatId: String, callId: String, decision: ApprovalDecision): Boolean =
        waiting.value[chatId]?.takeIf { it.call.id == callId }?.decision?.complete(decision) ?: false

    private data class TurnGrants(val token: Any, val tools: Set<String>)

    private class Waiting(val call: ToolCall, val decision: CompletableDeferred<ApprovalDecision>)
}
