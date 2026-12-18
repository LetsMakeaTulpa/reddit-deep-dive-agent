package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.ResearchSession
import com.example.model.SavedReport
import com.example.model.SubscribedSubreddit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private const val TAG = "SessionStore"

class SessionStore(context: Context) {
    private val sessionsDir = File(context.filesDir, "research_sessions").apply { mkdirs() }
    private val reportsDir = File(context.filesDir, "saved_reports").apply { mkdirs() }
    private val subscriptionsFile = File(context.filesDir, "subscribed_subreddits.json")

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private val _sessions = MutableStateFlow<List<ResearchSession>>(emptyList())
    val sessions: StateFlow<List<ResearchSession>> = _sessions.asStateFlow()

    private val _reports = MutableStateFlow<List<SavedReport>>(emptyList())
    val reports: StateFlow<List<SavedReport>> = _reports.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<SubscribedSubreddit>>(emptyList())
    val subscriptions: StateFlow<List<SubscribedSubreddit>> = _subscriptions.asStateFlow()

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        loadSessions()
        loadReports()
        loadSubscriptions()
    }

    suspend fun loadSessions(): List<ResearchSession> = withContext(Dispatchers.IO) {
        val loaded = sessionsDir.listFiles { file -> file.extension == "json" }
            ?.mapNotNull { file ->
                runCatching {
                    json.decodeFromString<ResearchSession>(file.readText())
                }.onFailure { e ->
                    Log.w(TAG, "Failed to parse session file ${file.name}", e)
                }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAtMs }
            ?: emptyList()

        _sessions.value = loaded
        loaded
    }

    suspend fun saveSession(session: ResearchSession) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(sessionsDir, "${session.id}.json")
            file.writeText(json.encodeToString(session))
            val updated = (_sessions.value.filterNot { it.id == session.id } + session)
                .sortedByDescending { it.updatedAtMs }
            _sessions.value = updated
        }.onFailure { e ->
            Log.e(TAG, "Failed to save session ${session.id}", e)
        }
    }

    suspend fun deleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(sessionsDir, "$sessionId.json")
            if (file.exists()) file.delete()
            _sessions.value = _sessions.value.filterNot { it.id == sessionId }
        }.onFailure { e ->
            Log.e(TAG, "Failed to delete session $sessionId", e)
        }
    }

    suspend fun loadReports(): List<SavedReport> = withContext(Dispatchers.IO) {
        val loaded = reportsDir.listFiles { file -> file.extension == "json" }
            ?.mapNotNull { file ->
                runCatching {
                    json.decodeFromString<SavedReport>(file.readText())
                }.onFailure { e ->
                    Log.w(TAG, "Failed to parse report file ${file.name}", e)
                }.getOrNull()
            }
            ?.sortedByDescending { it.createdAtMs }
            ?: emptyList()

        _reports.value = loaded
        loaded
    }

    suspend fun saveReport(report: SavedReport) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(reportsDir, "${report.id}.json")
            file.writeText(json.encodeToString(report))
            val updated = (_reports.value.filterNot { it.id == report.id } + report)
                .sortedByDescending { it.createdAtMs }
            _reports.value = updated
        }.onFailure { e ->
            Log.e(TAG, "Failed to save report ${report.id}", e)
        }
    }

    suspend fun deleteReport(reportId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(reportsDir, "$reportId.json")
            if (file.exists()) file.delete()
            _reports.value = _reports.value.filterNot { it.id == reportId }
        }.onFailure { e ->
            Log.e(TAG, "Failed to delete report $reportId", e)
        }
    }

    suspend fun loadSubscriptions(): List<SubscribedSubreddit> = withContext(Dispatchers.IO) {
        val loaded = if (subscriptionsFile.exists()) {
            runCatching {
                json.decodeFromString<List<SubscribedSubreddit>>(subscriptionsFile.readText())
            }.onFailure { e ->
                Log.w(TAG, "Failed to parse subscriptions file", e)
            }.getOrNull()
        } else {
            defaultStarterSubscriptions()
        } ?: emptyList()

        if (!subscriptionsFile.exists() && loaded.isNotEmpty()) {
            saveSubscriptionsInternal(loaded)
        }
        _subscriptions.value = loaded.sortedBy { it.name.lowercase() }
        loaded
    }

    suspend fun addSubscription(sub: SubscribedSubreddit) = withContext(Dispatchers.IO) {
        val cleanName = sub.name.trim().removePrefix("r/").removePrefix("/r/")
        if (cleanName.isBlank()) return@withContext
        val normalized = sub.copy(name = cleanName)
        val current = _subscriptions.value.filterNot { it.name.equals(cleanName, ignoreCase = true) }
        val updated = (current + normalized).sortedBy { it.name.lowercase() }
        saveSubscriptionsInternal(updated)
        _subscriptions.value = updated
    }

    suspend fun removeSubscription(name: String) = withContext(Dispatchers.IO) {
        val updated = _subscriptions.value.filterNot { it.name.equals(name, ignoreCase = true) }
        saveSubscriptionsInternal(updated)
        _subscriptions.value = updated
    }

    private fun saveSubscriptionsInternal(list: List<SubscribedSubreddit>) {
        runCatching {
            subscriptionsFile.writeText(json.encodeToString(list))
        }.onFailure { e ->
            Log.e(TAG, "Failed to persist subscribed subreddits", e)
        }
    }

    private fun defaultStarterSubscriptions(): List<SubscribedSubreddit> {
        val now = System.currentTimeMillis()
        return listOf(
            SubscribedSubreddit("technology", "Technology", 0L, "Tech news, analysis, and discussions", now),
            SubscribedSubreddit("LocalLLaMA", "LocalLLaMA", 0L, "Local and open-weight AI models", now),
            SubscribedSubreddit("selfhosted", "selfhosted", 0L, "Self-hosted apps, servers, and homelabs", now),
            SubscribedSubreddit("BuyItForLife", "BuyItForLife", 0L, "Durable, repairable, long-lasting products", now),
            SubscribedSubreddit("productivity", "productivity", 0L, "Workflows, tools, and focus habits", now),
            SubscribedSubreddit("personalfinance", "personalfinance", 0L, "Budgeting, saving, and financial planning", now)
        )
    }

    fun buildMarkdownExport(session: ResearchSession): String {
        val sb = StringBuilder()
        sb.appendLine("# ${session.title}")
        sb.appendLine()
        for (msg in session.messages) {
            if (msg.isError) continue
            val heading = if (msg.role.name == "USER") "## Prompt" else "## Findings"
            sb.appendLine(heading)
            sb.appendLine()
            sb.appendLine(msg.content)
            sb.appendLine()
        }
        if (session.harvestedThreads.isNotEmpty()) {
            sb.appendLine("## Sources Excavated")
            sb.appendLine()
            session.harvestedThreads.forEach { thread ->
                sb.appendLine("- [r/${thread.subreddit}: ${thread.title}](${thread.fullPermalink}) (${thread.score} pts, ${thread.numComments} comments)")
            }
        }
        return sb.toString()
    }

    fun buildReportMarkdownExport(report: SavedReport): String {
        val sb = StringBuilder()
        sb.appendLine("# ${report.title}")
        sb.appendLine()
        if (report.topic.isNotBlank()) sb.appendLine("**Topic:** ${report.topic}")
        if (report.subreddits.isNotEmpty()) {
            sb.appendLine("**Subreddits:** ${report.subreddits.joinToString(", ") { "r/$it" }}")
        }
        if (report.keywords.isNotEmpty()) {
            sb.appendLine("**Keywords:** ${report.keywords.joinToString(", ")}")
        }
        sb.appendLine()
        sb.appendLine(report.markdownContent)
        if (report.citedThreads.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## Cited Reddit Threads")
            sb.appendLine()
            report.citedThreads.forEach { thread ->
                sb.appendLine("- [r/${thread.subreddit}: ${thread.title}](${thread.fullPermalink}) (${thread.score} pts, ${thread.numComments} comments)")
            }
        }
        return sb.toString()
    }
}
