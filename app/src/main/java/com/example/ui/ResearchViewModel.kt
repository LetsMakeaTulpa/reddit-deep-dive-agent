package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.RedditAgentEngine
import com.example.data.RedditApiClient
import com.example.data.SessionStore
import com.example.model.AgentPhase
import com.example.model.ChatMessage
import com.example.model.DiveDepth
import com.example.model.MessageRole
import com.example.model.RedditPost
import com.example.model.RedditThreadDetail
import com.example.model.ResearchSession
import com.example.model.SavedReport
import com.example.model.SubredditInfo
import com.example.model.SubscribedSubreddit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "ResearchViewModel"

enum class MainTab {
    RESEARCH,
    TOPICS_SUBS,
    REPORTS
}

sealed interface ThreadInspectorState {
    data object Closed : ThreadInspectorState
    data class Loading(val post: RedditPost) : ThreadInspectorState
    data class Loaded(val detail: RedditThreadDetail) : ThreadInspectorState
    data class Error(val post: RedditPost, val message: String) : ThreadInspectorState
}

data class ResearchUiState(
    val activeTab: MainTab = MainTab.RESEARCH,
    val sessions: List<ResearchSession> = emptyList(),
    val activeSession: ResearchSession = createEmptySession(),
    val agentPhase: AgentPhase = AgentPhase.Idle,
    val draftInput: String = "",
    val errorBanner: String? = null,
    val statusSnackbar: String? = null,
    val threadInspector: ThreadInspectorState = ThreadInspectorState.Closed,
    // Topics & Subscribed Subreddits configurator
    val subscribedSubreddits: List<SubscribedSubreddit> = emptyList(),
    val selectedTopic: String = "",
    val selectedSubreddits: Set<String> = emptySet(),
    val keywordDraft: String = "",
    val targetKeywords: List<String> = emptyList(),
    val selectedDepth: DiveDepth = DiveDepth.THOROUGH_BOTH,
    val includeRelatedSubreddits: Boolean = true,
    val subredditSearchQuery: String = "",
    val subredditSearchResults: List<SubredditInfo> = emptyList(),
    val isSearchingSubreddits: Boolean = false,
    // Saved Reports
    val savedReports: List<SavedReport> = emptyList(),
    val activeReport: SavedReport? = null,
    val reportSearchQuery: String = ""
) {
    val isBusy: Boolean
        get() = agentPhase !is AgentPhase.Idle
}

private fun createEmptySession(): ResearchSession {
    val now = System.currentTimeMillis()
    return ResearchSession(
        id = UUID.randomUUID().toString(),
        title = "New Deep Dive",
        createdAtMs = now,
        updatedAtMs = now
    )
}

class ResearchViewModel(application: Application) : AndroidViewModel(application) {
    private val redditApi = RedditApiClient()
    private val agentEngine = RedditAgentEngine(redditApi)
    private val sessionStore = SessionStore(application.applicationContext)

    private val _uiState = MutableStateFlow(ResearchUiState())
    val uiState: StateFlow<ResearchUiState> = _uiState.asStateFlow()

    private var activeResearchJob: Job? = null

    init {
        viewModelScope.launch {
            sessionStore.sessions.collect { saved ->
                _uiState.update { it.copy(sessions = saved) }
            }
        }
        viewModelScope.launch {
            sessionStore.reports.collect { reports ->
                _uiState.update { state ->
                    val refreshedActive = state.activeReport?.let { curr ->
                        reports.find { it.id == curr.id }
                    }
                    state.copy(savedReports = reports, activeReport = refreshedActive)
                }
            }
        }
        viewModelScope.launch {
            sessionStore.subscriptions.collect { subs ->
                _uiState.update { it.copy(subscribedSubreddits = subs) }
            }
        }
        viewModelScope.launch {
            sessionStore.loadAll()
            val loadedSessions = sessionStore.sessions.value
            if (loadedSessions.isNotEmpty() && _uiState.value.activeSession.messages.isEmpty()) {
                _uiState.update { it.copy(activeSession = loadedSessions.first()) }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateDraftInput(text: String) {
        _uiState.update { it.copy(draftInput = text) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(statusSnackbar = null) }
    }

    // --- Topics & Subscribed Subreddits Configurator ---

    fun updateTopic(topic: String) {
        _uiState.update { it.copy(selectedTopic = topic) }
    }

    fun toggleSubredditSelection(name: String) {
        _uiState.update { state ->
            val next = if (name in state.selectedSubreddits) {
                state.selectedSubreddits - name
            } else {
                state.selectedSubreddits + name
            }
            state.copy(selectedSubreddits = next)
        }
    }

    fun selectAllSubreddits() {
        _uiState.update { state ->
            state.copy(selectedSubreddits = state.subscribedSubreddits.map { it.name }.toSet())
        }
    }

    fun clearSelectedSubreddits() {
        _uiState.update { it.copy(selectedSubreddits = emptySet()) }
    }

    fun updateKeywordDraft(text: String) {
        _uiState.update { it.copy(keywordDraft = text) }
    }

    fun addKeyword(raw: String? = null) {
        val candidate = (raw ?: _uiState.value.keywordDraft).trim()
        if (candidate.isBlank()) return
        val splitTerms = candidate.split(",").map { it.trim() }.filter { it.isNotBlank() }
        _uiState.update { state ->
            val merged = (state.targetKeywords + splitTerms).distinctBy { it.lowercase() }
            state.copy(
                targetKeywords = merged,
                keywordDraft = if (raw == null) "" else state.keywordDraft
            )
        }
    }

    fun removeKeyword(keyword: String) {
        _uiState.update { state ->
            state.copy(targetKeywords = state.targetKeywords.filterNot { it == keyword })
        }
    }

    fun selectDiveDepth(depth: DiveDepth) {
        _uiState.update { it.copy(selectedDepth = depth) }
    }

    fun setIncludeRelatedSubreddits(include: Boolean) {
        _uiState.update { it.copy(includeRelatedSubreddits = include) }
    }

    fun updateSubredditSearchQuery(query: String) {
        _uiState.update { it.copy(subredditSearchQuery = query) }
    }

    fun searchSubredditsToSubscribe(overrideQuery: String? = null) {
        val query = (overrideQuery ?: _uiState.value.subredditSearchQuery).trim()
        if (query.isBlank()) return
        _uiState.update {
            it.copy(
                subredditSearchQuery = query,
                isSearchingSubreddits = true
            )
        }
        viewModelScope.launch {
            try {
                val res = redditApi.discoverSubredditsAndThreads(query)
                _uiState.update {
                    it.copy(
                        subredditSearchResults = res.subreddits,
                        isSearchingSubreddits = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Subreddit search failed", e)
                _uiState.update {
                    it.copy(
                        isSearchingSubreddits = false,
                        errorBanner = e.localizedMessage ?: "Failed to search subreddits."
                    )
                }
            }
        }
    }

    fun addSubscribedSubreddit(rawName: String, info: SubredditInfo? = null) {
        val clean = rawName.trim().removePrefix("r/").removePrefix("/r/")
        if (clean.isBlank()) return
        viewModelScope.launch {
            val sub = SubscribedSubreddit(
                name = clean,
                displayTitle = info?.title ?: clean,
                subscribers = info?.subscribers ?: 0L,
                description = info?.publicDescription ?: "",
                addedAtMs = System.currentTimeMillis()
            )
            sessionStore.addSubscription(sub)
            _uiState.update { state ->
                state.copy(
                    selectedSubreddits = state.selectedSubreddits + clean,
                    statusSnackbar = "Subscribed to r/$clean"
                )
            }
        }
    }

    fun removeSubscribedSubreddit(name: String) {
        viewModelScope.launch {
            sessionStore.removeSubscription(name)
            _uiState.update { state ->
                state.copy(selectedSubreddits = state.selectedSubreddits - name)
            }
        }
    }

    fun launchTargetedDeepDive(autoStartNewSession: Boolean = true) {
        if (_uiState.value.isBusy) return
        val state = _uiState.value

        // Flush any unsubmitted keyword draft
        val pendingDraftKeywords = state.keywordDraft.trim()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val keywords = (state.targetKeywords + pendingDraftKeywords).distinctBy { it.lowercase() }
        val topic = state.selectedTopic.trim()
        val subs = state.selectedSubreddits.toList().sorted()

        if (topic.isBlank() && keywords.isEmpty() && subs.isEmpty()) {
            _uiState.update {
                it.copy(errorBanner = "Select a topic, subreddit, or keyword before launching a deep dive.")
            }
            return
        }

        val effectiveTopic = topic.ifBlank {
            when {
                keywords.isNotEmpty() -> keywords.joinToString(", ")
                else -> subs.joinToString(", ") { "r/$it" }
            }
        }

        val prompt = buildString {
            appendLine("Run a thorough targeted Reddit deep dive with these parameters:")
            appendLine("- TOPIC: $effectiveTopic")
            if (subs.isNotEmpty()) {
                appendLine("- TARGET SUBSCRIBED SUBREDDITS (search EACH of these specifically): ${subs.joinToString(", ") { "r/$it" }}")
            }
            if (keywords.isNotEmpty()) {
                appendLine("- SPECIFIC KEYWORDS TO HUNT FOR: ${keywords.joinToString(", ")}")
            }
            if (state.includeRelatedSubreddits) {
                appendLine("- RELATED SUBREDDIT DISCOVERY: Also discover and dive into adjacent/related subreddits and pro-tip communities relevant to this topic.")
            }
            appendLine("- DEPTH & TIMEFRAME: ${state.selectedDepth.label} — ${state.selectedDepth.directive}")
            append("Search thoroughly for the topic and keywords, read deep into the highest-signal posts and nested comments, cross-check findings across threads, and present a structured report with permalinks.")
        }

        if (autoStartNewSession) {
            startNewSession()
        }

        _uiState.update {
            it.copy(
                activeTab = MainTab.RESEARCH,
                keywordDraft = "",
                targetKeywords = keywords
            )
        }

        sendQuery(
            promptOverride = prompt,
            metadataTopic = effectiveTopic,
            metadataSubreddits = subs,
            metadataKeywords = keywords
        )
    }

    // --- Sessions & Chat ---

    fun startNewSession() {
        activeResearchJob?.cancel()
        _uiState.update {
            it.copy(
                activeSession = createEmptySession(),
                agentPhase = AgentPhase.Idle,
                draftInput = "",
                errorBanner = null,
                threadInspector = ThreadInspectorState.Closed
            )
        }
    }

    fun selectSession(session: ResearchSession) {
        activeResearchJob?.cancel()
        _uiState.update {
            it.copy(
                activeTab = MainTab.RESEARCH,
                activeSession = session,
                agentPhase = AgentPhase.Idle,
                errorBanner = null,
                threadInspector = ThreadInspectorState.Closed
            )
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            sessionStore.deleteSession(sessionId)
            val remaining = _uiState.value.sessions.filterNot { it.id == sessionId }
            if (_uiState.value.activeSession.id == sessionId) {
                _uiState.update {
                    it.copy(
                        activeSession = remaining.firstOrNull() ?: createEmptySession(),
                        agentPhase = AgentPhase.Idle
                    )
                }
            }
        }
    }

    fun stopActiveResearch() {
        activeResearchJob?.cancel()
        activeResearchJob = null
        _uiState.update { it.copy(agentPhase = AgentPhase.Idle) }
    }

    fun sendQuery(
        promptOverride: String? = null,
        metadataTopic: String = "",
        metadataSubreddits: List<String> = emptyList(),
        metadataKeywords: List<String> = emptyList()
    ) {
        val rawPrompt = (promptOverride ?: _uiState.value.draftInput).trim()
        if (rawPrompt.isBlank() || _uiState.value.isBusy) return

        val currentSession = _uiState.value.activeSession
        val previousMessages = currentSession.messages
        val now = System.currentTimeMillis()

        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.USER,
            content = rawPrompt,
            timestampMs = now,
            researchTopic = metadataTopic,
            researchSubreddits = metadataSubreddits,
            researchKeywords = metadataKeywords
        )

        val updatedTitle = if (currentSession.messages.isEmpty()) {
            metadataTopic.takeIf { it.isNotBlank() }?.take(46) ?: deriveSessionTitle(rawPrompt)
        } else {
            currentSession.title
        }

        val sessionWithUser = currentSession.copy(
            title = updatedTitle,
            updatedAtMs = now,
            messages = currentSession.messages + userMessage
        )

        _uiState.update {
            it.copy(
                activeSession = sessionWithUser,
                draftInput = if (promptOverride == null) "" else it.draftInput,
                errorBanner = null,
                agentPhase = AgentPhase.Working("Starting Reddit deep dive...", emptyList())
            )
        }

        activeResearchJob = viewModelScope.launch {
            try {
                sessionStore.saveSession(sessionWithUser)

                val output = agentEngine.runDeepDiveTurn(
                    userPrompt = rawPrompt,
                    previousMessages = previousMessages,
                    onStatusUpdate = { label, steps ->
                        _uiState.update { state ->
                            if (state.activeSession.id == sessionWithUser.id) {
                                state.copy(agentPhase = AgentPhase.Working(label, steps))
                            } else {
                                state
                            }
                        }
                    },
                    onStreamChunk = { partial, steps ->
                        _uiState.update { state ->
                            if (state.activeSession.id == sessionWithUser.id) {
                                state.copy(agentPhase = AgentPhase.Streaming(partial, steps))
                            } else {
                                state
                            }
                        }
                    }
                )

                val inferredSubs = metadataSubreddits.ifEmpty {
                    output.harvestedThreads.map { it.subreddit }.distinct()
                }
                val assistantMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = MessageRole.ASSISTANT,
                    content = output.markdown.ifBlank {
                        "I finished exploring the threads, though no readable summary text was returned. Try refining your question or inspecting the excavated threads."
                    },
                    timestampMs = System.currentTimeMillis(),
                    toolSteps = output.toolSteps,
                    citedThreads = output.harvestedThreads.take(8),
                    followUpSuggestions = output.followUps,
                    researchTopic = metadataTopic.ifBlank { updatedTitle },
                    researchSubreddits = inferredSubs,
                    researchKeywords = metadataKeywords
                )

                val latestSession = _uiState.value.activeSession
                val mergedSubreddits = (latestSession.discoveredSubreddits + output.discoveredSubreddits)
                    .distinctBy { it.name.lowercase() }
                val mergedThreads = (latestSession.harvestedThreads + output.harvestedThreads)
                    .distinctBy { it.id }
                    .sortedByDescending { it.score }

                val completedSession = latestSession.copy(
                    updatedAtMs = System.currentTimeMillis(),
                    messages = latestSession.messages + assistantMessage,
                    discoveredSubreddits = mergedSubreddits,
                    harvestedThreads = mergedThreads
                )

                sessionStore.saveSession(completedSession)
                _uiState.update {
                    it.copy(
                        activeSession = completedSession,
                        agentPhase = AgentPhase.Idle
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Deep dive timed out", e)
                appendErrorToSession(
                    sessionWithUser.id,
                    "Research timed out while waiting for Gemini or Reddit. Tap retry or try fewer subreddits."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep dive failed", e)
                appendErrorToSession(
                    sessionWithUser.id,
                    e.localizedMessage ?: "Failed to complete Reddit deep dive."
                )
            }
        }
    }

    // --- Saved Reports ---

    fun saveMessageAsReport(message: ChatMessage, customTitle: String? = null) {
        if (message.role != MessageRole.ASSISTANT || message.isError) return
        val session = _uiState.value.activeSession
        val existing = _uiState.value.savedReports.find { it.sourceMessageId == message.id }
        val reportTitle = (customTitle?.trim()?.takeIf { it.isNotBlank() }
            ?: message.researchTopic.takeIf { it.isNotBlank() }
            ?: session.title)

        val report = SavedReport(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = reportTitle,
            topic = message.researchTopic.ifBlank { session.title },
            keywords = message.researchKeywords,
            subreddits = message.researchSubreddits.ifEmpty {
                message.citedThreads.map { it.subreddit }.distinct()
            },
            markdownContent = message.content,
            citedThreads = message.citedThreads,
            createdAtMs = System.currentTimeMillis(),
            sourceMessageId = message.id
        )

        viewModelScope.launch {
            sessionStore.saveReport(report)
            _uiState.update {
                it.copy(statusSnackbar = "Saved \"${report.title}\" to Reports")
            }
        }
    }

    fun updateReportSearchQuery(query: String) {
        _uiState.update { it.copy(reportSearchQuery = query) }
    }

    fun openReport(report: SavedReport) {
        _uiState.update { it.copy(activeReport = report) }
    }

    fun closeReport() {
        _uiState.update { it.copy(activeReport = null) }
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            sessionStore.deleteReport(reportId)
            _uiState.update { state ->
                state.copy(
                    activeReport = if (state.activeReport?.id == reportId) null else state.activeReport,
                    statusSnackbar = "Report deleted"
                )
            }
        }
    }

    fun exportReportMarkdown(report: SavedReport): String {
        return sessionStore.buildReportMarkdownExport(report)
    }

    // --- Thread Inspector ---

    fun inspectThread(post: RedditPost) {
        _uiState.update { it.copy(threadInspector = ThreadInspectorState.Loading(post)) }
        viewModelScope.launch {
            try {
                val res = redditApi.fetchThreadWithComments(post.fullPermalink, sort = "top", limit = 40)
                if (res.detail != null) {
                    _uiState.update { it.copy(threadInspector = ThreadInspectorState.Loaded(res.detail)) }
                } else {
                    _uiState.update {
                        it.copy(
                            threadInspector = ThreadInspectorState.Error(
                                post,
                                "Could not load comments for this thread."
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect thread ${post.id}", e)
                _uiState.update {
                    it.copy(
                        threadInspector = ThreadInspectorState.Error(
                            post,
                            e.localizedMessage ?: "Failed to load thread."
                        )
                    )
                }
            }
        }
    }

    fun closeThreadInspector() {
        _uiState.update { it.copy(threadInspector = ThreadInspectorState.Closed) }
    }

    fun exportActiveSessionMarkdown(): String {
        return sessionStore.buildMarkdownExport(_uiState.value.activeSession)
    }

    private suspend fun appendErrorToSession(sessionId: String, message: String) {
        val current = _uiState.value.activeSession
        if (current.id != sessionId) return

        val errMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.ASSISTANT,
            content = message,
            timestampMs = System.currentTimeMillis(),
            isError = true
        )
        val updated = current.copy(
            updatedAtMs = System.currentTimeMillis(),
            messages = current.messages + errMsg
        )
        sessionStore.saveSession(updated)
        _uiState.update {
            it.copy(
                activeSession = updated,
                agentPhase = AgentPhase.Idle,
                errorBanner = message
            )
        }
    }

    private fun deriveSessionTitle(prompt: String): String {
        val cleaned = prompt
            .replace(Regex("https?://\\S+"), "")
            .trim()
            .ifBlank { "Reddit Thread Analysis" }
        return if (cleaned.length <= 46) cleaned else cleaned.take(43).trimEnd() + "..."
    }
}
