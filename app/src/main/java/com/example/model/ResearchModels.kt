package com.example.model

import kotlinx.serialization.Serializable

@Serializable
data class RedditPost(
    val id: String,
    val title: String,
    val subreddit: String,
    val author: String,
    val score: Int,
    val upvoteRatio: Double,
    val numComments: Int,
    val createdUtc: Long,
    val url: String,
    val permalink: String,
    val selftext: String = "",
    val isSelf: Boolean = true,
    val flair: String = ""
) {
    val fullPermalink: String
        get() = if (permalink.startsWith("http")) permalink else "https://www.reddit.com$permalink"
}

@Serializable
data class RedditComment(
    val id: String,
    val author: String,
    val body: String,
    val score: Int,
    val depth: Int,
    val permalink: String
) {
    val fullPermalink: String
        get() = if (permalink.startsWith("http")) permalink else "https://www.reddit.com$permalink"
}

@Serializable
data class RedditThreadDetail(
    val post: RedditPost,
    val comments: List<RedditComment>
)

@Serializable
data class SubredditInfo(
    val name: String,
    val title: String,
    val subscribers: Long,
    val publicDescription: String,
    val url: String
)

@Serializable
data class SubscribedSubreddit(
    val name: String,
    val displayTitle: String = "",
    val subscribers: Long = 0L,
    val description: String = "",
    val addedAtMs: Long = System.currentTimeMillis()
)

@Serializable
enum class DiveDepth(val label: String, val directive: String) {
    THOROUGH_BOTH(
        label = "Thorough (All-Time + Recent)",
        directive = "Harvest BOTH top-all-time canonical discussions AND recent past-year/past-month posts, then read deep comment chains."
    ),
    ALL_TIME(
        label = "Best of All Time",
        directive = "Focus on sort=top with timeFilter=all to capture the highest-signal canonical threads and comments."
    ),
    PAST_YEAR(
        label = "Past Year",
        directive = "Focus on sort=top with timeFilter=year to capture well-vetted recent discussions."
    ),
    PAST_MONTH(
        label = "Recent (Past Month)",
        directive = "Focus on sort=top with timeFilter=month and sort=new to surface the latest community sentiment."
    )
}

@Serializable
data class SavedReport(
    val id: String,
    val title: String,
    val topic: String,
    val keywords: List<String> = emptyList(),
    val subreddits: List<String> = emptyList(),
    val markdownContent: String,
    val citedThreads: List<RedditPost> = emptyList(),
    val createdAtMs: Long,
    val sourceMessageId: String? = null
)

@Serializable
enum class ToolStepStatus {
    RUNNING,
    DONE,
    ERROR
}

@Serializable
data class ToolStepLog(
    val id: String,
    val toolName: String,
    val summary: String,
    val status: ToolStepStatus,
    val detail: String = ""
)

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT
}

@Serializable
data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val content: String,
    val timestampMs: Long,
    val toolSteps: List<ToolStepLog> = emptyList(),
    val citedThreads: List<RedditPost> = emptyList(),
    val followUpSuggestions: List<String> = emptyList(),
    val isError: Boolean = false,
    val researchTopic: String = "",
    val researchSubreddits: List<String> = emptyList(),
    val researchKeywords: List<String> = emptyList()
)

@Serializable
data class ResearchSession(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val messages: List<ChatMessage> = emptyList(),
    val discoveredSubreddits: List<SubredditInfo> = emptyList(),
    val harvestedThreads: List<RedditPost> = emptyList()
)

sealed interface AgentPhase {
    data object Idle : AgentPhase
    data class Working(
        val statusLabel: String,
        val activeSteps: List<ToolStepLog>
    ) : AgentPhase
    data class Streaming(
        val partialMarkdown: String,
        val completedSteps: List<ToolStepLog>
    ) : AgentPhase
}
