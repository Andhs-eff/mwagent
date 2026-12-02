package com.mwagent

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.mwagent.feature.main.IncomingShare
import java.io.IOException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mwagent.ui.avatar.ProvideAgentLook
import com.mwagent.ui.haptics.ProvideHaptics
import com.mwagent.ui.keyboard.KeyboardGuard
import com.mwagent.ui.locale.AppLocale
import com.mwagent.ui.navigation.AppNavHost
import com.mwagent.ui.navigation.ChatRoute
import com.mwagent.ui.navigation.LaunchTarget
import com.mwagent.ui.theme.AssistantTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingChat = MutableStateFlow<ChatRoute?>(null)
    private val pendingTarget = MutableStateFlow<LaunchTarget?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) consume(intent)
        setContent {
            val chatToOpen by pendingChat.collectAsStateWithLifecycle()
            val target by pendingTarget.collectAsStateWithLifecycle()
            AssistantTheme {
                ProvideAgentLook {
                    ProvideHaptics {
                        KeyboardGuard()
                        AppNavHost(
                            chatToOpen = chatToOpen,
                            onChatOpened = { pendingChat.value = null },
                            target = target,
                            onTargetHandled = { pendingTarget.value = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consume(intent)
    }

    private fun consume(intent: Intent?) {
        intent?.getStringExtra(EXTRA_CHAT_ID)?.let { pendingChat.value = ChatRoute(it) }
        if (intent?.getBooleanExtra(EXTRA_NEW_CHAT, false) == true) {
            pendingChat.value = ChatRoute(listen = intent.getBooleanExtra(EXTRA_LISTEN, false))
        }
        LaunchTarget.parse(intent?.getStringExtra(EXTRA_TARGET))?.let { pendingTarget.value = it }
        val container = (application as App).container
        intent?.data?.takeIf(container.mcpSignIn::isCallback)?.let { callback ->
            container.applicationScope.launch { container.mcpSignIn.complete(callback) }
        }
        IncomingShare.from(intent)?.let(::openShareInNewChat)
    }

    private fun openShareInNewChat(share: IncomingShare) {
        val container = (application as App).container
        lifecycleScope.launch {
            val imported = share.files.mapNotNull { uri ->
                try {
                    container.attachments.import(uri)
                } catch (e: IOException) {
                    null
                } catch (e: SecurityException) {
                    null
                }
            }
            if (imported.size < share.files.size) Toast.makeText(this@MainActivity, R.string.share_some_files_failed, Toast.LENGTH_SHORT).show()
            val draft = container.chats.draft(null)
            container.chats.saveDraft(null, IncomingShare.merged(draft.text, share.text), draft.attachments + imported)
            pendingTarget.value = LaunchTarget.NEW_CHAT
        }
    }

    companion object {
        const val EXTRA_CHAT_ID = "com.mwagent.extra.CHAT_ID"
        const val EXTRA_TARGET = "com.mwagent.extra.TARGET"
        private const val EXTRA_NEW_CHAT = "com.mwagent.extra.NEW_CHAT"
        private const val EXTRA_LISTEN = "com.mwagent.extra.LISTEN"

        fun targetIntent(context: Context, target: LaunchTarget): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_TARGET, target.name)

        fun chatIntent(context: Context, chatId: String?): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { chatId?.let { putExtra(EXTRA_CHAT_ID, it) } }

        fun newChatIntent(context: Context, listen: Boolean): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(if (listen) ACTION_LISTEN else ACTION_ASK)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_NEW_CHAT, true)
                .putExtra(EXTRA_LISTEN, listen)

        private const val ACTION_ASK = "com.mwagent.action.ASK"
        private const val ACTION_LISTEN = "com.mwagent.action.LISTEN"
    }
}
