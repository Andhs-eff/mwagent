package com.mwagent

import android.content.Context
import com.mwagent.data.files.ChatSentFiles
import com.mwagent.data.files.FileLibrary
import com.mwagent.data.files.RemovalFallback
import com.mwagent.data.chat.SearchHistory
import com.mwagent.ui.haptics.HapticEngine
import com.mwagent.assistant.AssistantPresence
import com.mwagent.assistant.ScreenContextStore
import com.mwagent.automation.AutoRuns
import com.mwagent.automation.Automations
import com.mwagent.automation.Subagents
import com.mwagent.data.search.LocalSearch
import com.mwagent.system.contacts.PhoneContacts
import com.mwagent.system.media.PhotoLibrary
import com.mwagent.tools.automation.CheckSubagentTool
import com.mwagent.tools.automation.StartSubagentTool
import com.mwagent.tools.contacts.CallLogTool
import com.mwagent.tools.contacts.FindContactsTool
import com.mwagent.tools.files.SearchLocalTool
import com.mwagent.tools.media.FindPhotosTool
import com.mwagent.tools.media.GetPhotoTool
import com.mwagent.tools.skills.SkillExportTool
import com.mwagent.tools.skills.SkillImportTool
import com.mwagent.data.automation.TaskRepository
import com.mwagent.data.automation.WatchRepository
import com.mwagent.system.automation.TaskAlarms
import com.mwagent.system.notifications.NotificationLog
import com.mwagent.telegram.TelegramWatcher
import com.mwagent.tools.automation.AddWatchTool
import com.mwagent.tools.automation.CancelTaskTool
import com.mwagent.tools.automation.ListTasksTool
import com.mwagent.tools.automation.ListWatchesTool
import com.mwagent.tools.automation.RemoveWatchTool
import com.mwagent.tools.automation.ScheduleTaskTool
import com.mwagent.tools.notifications.ReadNotificationsTool
import com.mwagent.conversation.BackgroundWorkService
import com.mwagent.conversation.ChatSpace
import com.mwagent.conversation.ConversationRunner
import com.mwagent.system.lifecycle.AppVisibility
import com.mwagent.conversation.GeneratedImages
import com.mwagent.conversation.UserPrompts
import com.mwagent.data.media.InlineMedia
import com.mwagent.llm.auth.ChatGptAuthClient
import com.mwagent.llm.auth.ChatGptTokenAuthorizer
import com.mwagent.skills.SkillInstaller
import com.mwagent.skills.SkillSearchClient
import com.mwagent.skills.SkillStore
import com.mwagent.tools.AskUserTool
import com.mwagent.tools.TodoWriteTool
import com.mwagent.tools.ToolOutputOverflow
import com.mwagent.tools.UseSkillTool
import com.mwagent.tools.files.EditFileTool
import com.mwagent.tools.system.StopCommandTool
import com.mwagent.data.models.ModelCatalog
import com.mwagent.conversation.ToolApprovals
import com.mwagent.data.attachments.AttachmentStore
import com.mwagent.data.chat.ChatDrafts
import com.mwagent.tools.chats.ExportChatTool
import com.mwagent.tools.chats.ListChatsTool
import com.mwagent.tools.chats.ReadChatTool
import com.mwagent.tools.chats.SearchMessagesTool
import com.mwagent.data.updates.UpdateChecker
import com.mwagent.data.chat.ChatRepository
import com.mwagent.data.db.AppDatabase
import com.mwagent.data.memory.MemoryStore
import com.mwagent.llm.EmbeddingClient
import com.mwagent.tools.memory.MemoryDeleteTool
import com.mwagent.tools.memory.MemorySaveTool
import com.mwagent.tools.memory.MemorySearchTool
import com.mwagent.tools.memory.MemoryUpdateTool
import com.mwagent.data.settings.AssistantSettings
import com.mwagent.feature.mode.ModeController
import com.mwagent.data.settings.LockGuard
import com.mwagent.data.settings.ShellMode
import com.mwagent.data.settings.SecretCipher
import com.mwagent.data.settings.SettingsRepository
import com.mwagent.llm.ChatCompletionClient
import com.mwagent.llm.ToolCall
import com.mwagent.mcp.McpToolbox
import com.mwagent.mcp.auth.McpOAuth
import com.mwagent.mcp.auth.McpSignIn
import com.mwagent.data.settings.McpOAuthSession
import com.mwagent.llm.ModelCatalogClient
import com.mwagent.llm.TranscriptionClient
import com.mwagent.llm.VoiceListClient
import com.mwagent.net.HttpClientProvider
import com.mwagent.prompt.DeviceInfoProvider
import com.mwagent.prompt.SystemPromptRenderer
import com.mwagent.tools.ReadScreenTool
import com.mwagent.system.control.PhoneControl
import com.mwagent.system.control.PhoneUseSounds
import com.mwagent.tools.phone.PhoneActionTool
import com.mwagent.tools.phone.PhoneScreenTool
import com.mwagent.system.lock.DeviceLock
import com.mwagent.tools.phone.PhoneHandoffTool
import com.mwagent.tools.phone.PhoneScreenshotTool
import com.mwagent.tools.ShowChartTool
import com.mwagent.tools.ShowDiagramTool
import com.mwagent.tools.ShowUiTool
import com.mwagent.tools.system.RunCommandTool
import com.mwagent.tools.system.RunPythonTool
import com.mwagent.system.skills.SkillLibrary
import com.mwagent.tools.skills.SkillDeleteTool
import com.mwagent.tools.skills.SkillListTool
import com.mwagent.tools.skills.SkillRunTool
import com.mwagent.tools.skills.SkillSaveTool
import com.mwagent.system.health.DeviceHealth
import com.mwagent.system.health.NetworkWatch
import com.mwagent.system.health.WorkKeepAlive
import com.mwagent.system.shell.AccessStatus
import com.mwagent.system.shell.ShellAccess
import com.mwagent.tools.ToolRegistry
import com.mwagent.data.reminders.ReminderRepository
import com.mwagent.system.reminders.ClockApp
import com.mwagent.system.reminders.ReminderAlarms
import com.mwagent.tools.reminders.CancelReminderTool
import com.mwagent.tools.reminders.ListRemindersTool
import com.mwagent.tools.reminders.SetAlarmTool
import com.mwagent.tools.reminders.SetReminderTool
import com.mwagent.tools.reminders.SetTimerTool
import com.mwagent.system.files.DeviceFiles
import com.mwagent.system.files.ShellRemoval
import com.mwagent.system.location.DeviceLocation
import com.mwagent.data.telegram.TelegramAccountStore
import com.mwagent.telegram.TelegramUserApi
import com.mwagent.system.python.PythonRuntime
import com.mwagent.tools.files.ListFilesTool
import com.mwagent.tools.files.ReadFileTool
import com.mwagent.tools.files.SendFilesTool
import com.mwagent.tools.files.WriteFileTool
import com.mwagent.tools.location.LocationTool
import com.mwagent.tools.telegram.TelegramChatsTool
import com.mwagent.tools.telegram.TelegramMeTool
import com.mwagent.tools.telegram.TelegramMessagesTool
import com.mwagent.tools.telegram.TelegramSearchTool
import com.mwagent.tools.system.CopyToClipboardTool
import com.mwagent.tools.system.ReadClipboardTool
import com.mwagent.system.clipboard.DeviceClipboard
import com.mwagent.system.device.DeviceControls
import com.mwagent.system.device.DeviceStatus
import com.mwagent.system.intents.PhoneIntents
import com.mwagent.tools.apps.AddCalendarEventTool
import com.mwagent.tools.apps.ComposeMessageTool
import com.mwagent.tools.apps.DialTool
import com.mwagent.tools.apps.NavigateTool
import com.mwagent.tools.apps.OpenLinkTool
import com.mwagent.tools.apps.ShareTool
import com.mwagent.tools.media.DownloadMediaTool
import com.mwagent.tools.media.SaveToDownloadsTool
import com.mwagent.tools.web.CurrencyTool
import com.mwagent.system.media.MediaDownloader
import com.mwagent.tools.device.DeviceStatusTool
import com.mwagent.tools.device.FlashlightTool
import com.mwagent.tools.device.QrCodeTool
import com.mwagent.tools.device.SetVolumeTool
import com.mwagent.tools.telegram.TelegramSendTool
import com.mwagent.tools.weather.WeatherTool
import com.mwagent.tools.web.PageFetcher
import com.mwagent.tools.web.ReadWebpageTool
import com.mwagent.tools.web.WebSearchTool
import com.mwagent.tools.web.WebSearcher
import com.mwagent.data.settings.AgentProfile
import com.mwagent.data.settings.VoiceSettings
import com.mwagent.voice.ProviderSpeechSynthesizer
import com.mwagent.voice.SpeechSynthesizer
import com.mwagent.voice.SystemSpeechSynthesizer
import com.mwagent.voice.VoicePreviewPlayer
import com.mwagent.voice.VoiceRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val visibility = AppVisibility()
    val assistant = AssistantPresence()

    val settings = SettingsRepository(context, SecretCipher(), applicationScope)
    val mode = ModeController(settings)
    val assistantSettings: StateFlow<AssistantSettings?> = settings.settings.map { it.assistant }.distinctUntilChanged()
        .stateIn(applicationScope, SharingStarted.Eagerly, null)
    val hapticEngine = HapticEngine(appContext)
    val httpClients = HttpClientProvider(settings.networkSettings, applicationScope)

    private val database = AppDatabase.build(context)
    val attachments = AttachmentStore(context)
    val chats = ChatRepository(database.chatDao(), database.messageDao(), database.folderDao(), attachments, ChatDrafts(appContext))
    private val incognitoDirectory = File(appContext.cacheDir, INCOGNITO_DIR)
    private val incognitoDatabase = AppDatabase.buildInMemory(context)
    private val incognitoAttachments = AttachmentStore(appContext, incognitoDirectory)
    private val incognitoChats = ChatRepository(
        incognitoDatabase.chatDao(), incognitoDatabase.messageDao(), incognitoDatabase.folderDao(), incognitoAttachments, ChatDrafts(appContext, persisted = false),
    )
    val searchHistory = SearchHistory(appContext)
    val reminders = ReminderRepository(database.reminderDao(), ReminderAlarms(appContext))
    val tasks = TaskRepository(database.taskDao(), TaskAlarms(appContext))
    val watches = WatchRepository(database.watchDao())
    private val notificationLog = NotificationLog()
    private val embeddings = EmbeddingClient(httpClients)
    val memories = MemoryStore(database.memoryDao(), embeddings, settings.settings.map { it.tools.memory })

    private val networkWatch = NetworkWatch(appContext)
    val health = DeviceHealth(appContext, networkWatch, { visibility.isVisible.value }, { BackgroundWorkService.running })
    val keepAlive = WorkKeepAlive(appContext, networkWatch, health)

    val chatGptAuth = ChatGptAuthClient(httpClients)
    private val chatGptAuthorizer = ChatGptTokenAuthorizer(settings, chatGptAuth)
    val skills = SkillStore(File(appContext.filesDir, SKILLS_DIR))
    val skillInstaller = SkillInstaller(httpClients, skills)
    val skillSearch = SkillSearchClient(httpClients)
    val completions = ChatCompletionClient(httpClients, health.streamDiagnostics(), chatGptAuthorizer)
    val modelCatalogClient = ModelCatalogClient(httpClients, chatGptAuthorizer)
    val voiceList = VoiceListClient(httpClients)
    val modelCatalog = ModelCatalog(modelCatalogClient, File(appContext.filesDir, MODEL_CATALOG_DIR))
    val transcriptions = TranscriptionClient(httpClients)
    val voicePreviews = VoicePreviewPlayer(httpClients, appContext.cacheDir, applicationScope)
    val inlineMedia = InlineMedia(appContext, visibility, applicationScope)
    val systemPrompt = SystemPromptRenderer(DeviceInfoProvider(context))

    val screenContext = ScreenContextStore()
    val shellAccess = ShellAccess(appContext)
    private val uploads = File(appContext.filesDir, UPLOADS_DIR)
    val deviceFiles = DeviceFiles(shellAccess.workspace, attachments.directory, File(appContext.cacheDir, FILE_STAGING_DIR), uploads)
    val library = FileLibrary(
        appContext.contentResolver,
        uploads,
        shellAccess.workspace,
        ChatSentFiles(database.messageDao(), attachments),
        removalFallback = RemovalFallback.firstOf(
            ShellRemoval(appContext.filesDir) { shellAccess.shell(ShellMode.SANDBOX) },
            ShellRemoval(appContext.filesDir) { shellAccess.privilegedShell(settings.current().tools.access) },
        ),
    )

    val python = PythonRuntime(appContext)
    val telegramAccounts = TelegramAccountStore(appContext, SecretCipher())
    val telegram = TelegramUserApi(python, telegramAccounts)
    val phoneControl = PhoneControl(appContext, assistant) {
        when {
            shellAccess.shizuku.status() == AccessStatus.READY -> shellAccess.shizuku
            shellAccess.root.status() == AccessStatus.READY -> shellAccess.root
            else -> null
        }
    }
    val phoneSounds = PhoneUseSounds(appContext)
    val deviceLocation = DeviceLocation(appContext)
    private val clipboard = DeviceClipboard(appContext)
    private val deviceControls = DeviceControls(appContext)

    val prompts = UserPrompts()
    private val clockApp = ClockApp(appContext) { visibility.isVisible.value }
    private val phoneIntents = PhoneIntents(appContext) { visibility.isVisible.value }
    private val mcpOAuth = McpOAuth(httpClients::current)
    val mcpSignIn = McpSignIn(mcpOAuth, settings)
    val mcp = McpToolbox(httpClients, attachments, prompts, mcpOAuth, ::saveMcpSession, applicationScope)

    val pythonSkills = SkillLibrary(File(shellAccess.workspace, SKILLS_DIR))
    private val runPython = RunPythonTool(python, shellAccess.workspace, phoneControl, telegram)
    private val contacts = PhoneContacts(appContext)
    private val photos = PhotoLibrary(appContext)
    private val localSearch = LocalSearch(
        { listOf(deviceFiles.workspace, deviceFiles.uploads) }, chats, embeddings, settings.settings.map { it.tools.memory },
        File(appContext.filesDir, SEARCH_VECTORS_FILE),
    )

    val tools = ToolRegistry(
        listOf(
            WebSearchTool(WebSearcher(httpClients)),
            ReadWebpageTool(PageFetcher(httpClients)),
            WeatherTool(httpClients),
            CurrencyTool(httpClients),
            DownloadMediaTool(MediaDownloader(python, File(shellAccess.workspace, DOWNLOADS_DIR)), attachments),
            LocationTool(deviceLocation),
            TelegramMeTool(telegram),
            TelegramChatsTool(telegram),
            TelegramMessagesTool(telegram),
            TelegramSearchTool(telegram),
            TelegramSendTool(telegram, deviceFiles),
            ReadScreenTool(screenContext),
            PhoneScreenTool(phoneControl),
            PhoneScreenshotTool(phoneControl, attachments),
            PhoneActionTool(phoneControl, attachments),
            PhoneHandoffTool(phoneControl, prompts, phoneSounds, appContext),
            ShowUiTool(),
            ShowChartTool(),
            ShowDiagramTool(),
            AskUserTool(prompts),
            UseSkillTool(skills),
            TodoWriteTool(),
            MemorySaveTool(memories),
            MemoryUpdateTool(memories),
            MemoryDeleteTool(memories),
            MemorySearchTool(memories),
            RunCommandTool(shellAccess),
            StopCommandTool(),
            runPython,
            SkillSaveTool(pythonSkills),
            SkillRunTool(pythonSkills, runPython),
            SkillListTool(pythonSkills),
            SkillDeleteTool(pythonSkills),
            SkillExportTool(pythonSkills, attachments),
            SkillImportTool(pythonSkills, deviceFiles),
            SearchLocalTool(localSearch),
            FindContactsTool(contacts),
            CallLogTool(contacts),
            FindPhotosTool(photos, attachments),
            GetPhotoTool(photos, attachments),
            StartSubagentTool { subagents },
            CheckSubagentTool { subagents },
            ListFilesTool(deviceFiles),
            ReadFileTool(deviceFiles, attachments),
            WriteFileTool(deviceFiles),
            EditFileTool(deviceFiles),
            SendFilesTool(deviceFiles, attachments),
            SaveToDownloadsTool(deviceFiles, attachments),
            CopyToClipboardTool(clipboard),
            ReadClipboardTool(clipboard),
            DeviceStatusTool(DeviceStatus(appContext)),
            FlashlightTool(deviceControls),
            SetVolumeTool(deviceControls),
            QrCodeTool(attachments),
            SetReminderTool(reminders),
            ListRemindersTool(reminders),
            CancelReminderTool(reminders),
            ScheduleTaskTool(tasks),
            ListTasksTool(tasks),
            CancelTaskTool(tasks),
            AddWatchTool(watches, { telegramAccounts.current().linked }, { NotificationLog.isEnabled(appContext) }),
            ListWatchesTool(watches),
            RemoveWatchTool(watches),
            ReadNotificationsTool(notificationLog, { NotificationLog.isEnabled(appContext) }),
            SetAlarmTool(clockApp),
            SetTimerTool(clockApp),
            AddCalendarEventTool(phoneIntents),
            DialTool(phoneIntents),
            ComposeMessageTool(phoneIntents),
            NavigateTool(phoneIntents),
            OpenLinkTool(phoneIntents),
            ShareTool(phoneIntents, deviceFiles, attachments),
            ListChatsTool(chats),
            ReadChatTool(chats),
            SearchMessagesTool(chats),
            ExportChatTool(chats, deviceFiles),
        ),
        sources = listOf(mcp),
        overflow = ToolOutputOverflow(File(shellAccess.workspace, ToolOutputOverflow.DIRECTORY)),
    )

    private suspend fun saveMcpSession(serverId: String, session: McpOAuthSession) = settings.updateTools { tools ->
        tools.copy(mcpServers = tools.mcpServers.map { if (it.id == serverId) it.copy(oauth = session) else it })
    }

    fun newVoiceRecorder() = VoiceRecorder(appContext)

    fun newSpeechSynthesizer(voice: VoiceSettings, agent: AgentProfile): SpeechSynthesizer {
        val provider = voice.speechProviderFor(agent.voice)
        return if (provider != null) {
            ProviderSpeechSynthesizer(httpClients, provider, appContext.cacheDir)
        } else {
            SystemSpeechSynthesizer(appContext, voice.language)
        }
    }

    val updates = UpdateChecker(httpClients, BuildConfig.VERSION_NAME)

    val approvals = ToolApprovals()

    val deviceLock = DeviceLock(appContext, { assistantSettings.value?.lockGuard ?: LockGuard.BIOMETRIC })

    val conversations = ConversationRunner(
        chats, settings, completions, systemPrompt, tools, attachments, approvals, prompts,
        modelCatalog, GeneratedImages(attachments, httpClients), memories, skills, applicationScope, deviceLock,
    )

    private val incognitoConversations = ConversationRunner(
        incognitoChats, settings, completions, systemPrompt, tools, incognitoAttachments, approvals, prompts,
        modelCatalog, GeneratedImages(incognitoAttachments, httpClients), memories, skills, applicationScope, deviceLock, incognito = true,
    )

    fun chatSpace(incognito: Boolean): ChatSpace =
        if (incognito) ChatSpace(incognitoChats, incognitoConversations, incognitoAttachments) else ChatSpace(chats, conversations, attachments)

    private val runs: AutoRuns by lazy { AutoRuns(appContext, chats, conversations, settings) }

    private val subagents: Subagents by lazy { Subagents(chats, conversations, settings, runs, applicationScope) }

    val automations = Automations(appContext, tasks, watches, notificationLog, runs, TelegramWatcher(python), telegramAccounts, applicationScope)

    init {
        applicationScope.launch(Dispatchers.IO) { pythonSkills.install(bundledSkills()) }
        applicationScope.launch {
            settings.settings.map { it.tools.mcpServers }.distinctUntilChanged().collect(mcp::sync)
        }
        applicationScope.launch {
            settings.settings.map { it.tools.phoneUse }.distinctUntilChanged().collect { phoneControl.session.settings.value = it }
        }
        applicationScope.launch {
            conversations.drafts.collect { drafts ->
                drafts.forEach { (chatId, draft) ->
                    val awaiting = draft.toolCalls.firstOrNull { it.id == draft.awaitingCallId }
                    if (awaiting != null && awaiting.drivesPhone()) phoneControl.session.begin(chatId)
                }
                val active = phoneControl.session.chatId.value
                if (active != null && active !in drafts) phoneControl.session.end()
            }
        }
        listOf(conversations, incognitoConversations).forEach { runner ->
            applicationScope.launch {
                runner.activity.map { it.isNotEmpty() }.distinctUntilChanged().collect { busy ->
                    if (busy) withContext(Dispatchers.Main) { BackgroundWorkService.start(appContext) }
                }
            }
        }
        applicationScope.launch(Dispatchers.IO) { incognitoDirectory.deleteRecursively() }
    }

    private fun bundledSkills(): Map<String, String> = appContext.assets.list(SKILLS_DIR).orEmpty()
        .filter { it.endsWith(".${SkillLibrary.EXTENSION}") }
        .associate { name -> name.removeSuffix(".${SkillLibrary.EXTENSION}") to appContext.assets.open("$SKILLS_DIR/$name").bufferedReader().use { it.readText() } }

    private fun ToolCall.drivesPhone(): Boolean = name in PHONE_TOOLS || (name == RunPythonTool.NAME && runCatching { RunPythonTool.usesPhone(Json.parseToJsonElement(arguments).jsonObject) }.getOrDefault(false))

    private companion object {
        val PHONE_TOOLS = setOf(PhoneScreenTool.NAME, PhoneScreenshotTool.NAME, PhoneActionTool.NAME, PhoneHandoffTool.NAME)
        const val FILE_STAGING_DIR = "file-staging"
        const val UPLOADS_DIR = "uploads"
        const val MODEL_CATALOG_DIR = "model-catalog"
        const val SKILLS_DIR = "skills"
        const val INCOGNITO_DIR = "incognito"
        const val DOWNLOADS_DIR = "downloads"
        const val SEARCH_VECTORS_FILE = "search-vectors.json"
    }
}
