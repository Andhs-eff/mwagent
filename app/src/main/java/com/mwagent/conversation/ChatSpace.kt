package com.mwagent.conversation

import com.mwagent.data.attachments.AttachmentStore
import com.mwagent.data.chat.ChatRepository

class ChatSpace(
    val chats: ChatRepository,
    val runner: ConversationRunner,
    val attachments: AttachmentStore,
)
