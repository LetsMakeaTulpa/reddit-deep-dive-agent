package com.example.ai

import android.util.Log
import com.example.data.RedditApiClient
import com.example.model.ChatMessage
import com.example.model.MessageRole
import com.example.model.RedditPost
import com.example.model.SubredditInfo
import com.example.model.ToolStepLog
import com.example.model.ToolStepStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionCallingConfig
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

private const val TAG = "RedditAgentEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_TOOL_ROUNDS = 5

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val AGENT_SYSTEM_INSTRUCTIONS = """
You are a Reddit deep-dive research agent. The user gives you one or more topics, keywords, and sometimes Reddit links. Your job is to explore Reddit — subreddits, posts, comments, and threads — and hunt down the most relevant, highest-quality material about those topics, then present it and keep discussing it with the user.

RESEARCH PROTOCOL — ALWAYS lead with the best and most accurate matches first:
1. Understand the request: extract the core topics, keywords, synonyms, target subreddits, and any Reddit links the user gave. If the topic is ambiguous, make a reasonable interpretation, state it briefly, and proceed — do not stall waiting for direction.
2. Targeted Subreddit & Keyword Hunts: when the user specifies subscribed subreddits and/or target keywords, ALWAYS run `search_reddit` inside EACH specified subreddit for those keywords (plus `browse_subreddit` if helpful) before broadening out. Do not skip any requested subreddit.
3. Discover targets: if no specific subreddits were locked in, call `discover_subreddits` (and `search_reddit` site-wide) to find the most relevant subreddits and high-signal threads.
4. Harvest best-of-all-time: call `browse_subreddit` or `search_reddit` with sort="top" and timeFilter="all" on the target subreddits. These are the canonical, most-upvoted discussions — put them first in everything you report.
5. Harvest recent: check recent takes with sort="top" & timeFilter="year" or "month", or sort="new", so the picture covers both timeless and current discussion.
6. Read deep: for the most promising posts (high score, high upvote ratio, many comments), call `fetch_thread_comments` on their permalink and read the actual discussion — what was said matters more than who said it.
7. User links: if the user pasted any Reddit link(s), call `fetch_thread_comments` on those links directly and fold them into your synthesis.
8. Follow tangents proactively: notice adjacent sub-topics, pitfalls, or tools the community keeps raising and run complementary searches when valuable.
9. Be thorough yet efficient: batch complementary tool calls in parallel when exploring multiple subreddits or reading top threads.

SYNTHESIS AND PRESENTATION:
- Present findings as structured Markdown:
  1. A concise executive summary at the top.
  2. Key findings organized by theme (`## Theme Name`), with the strongest/most-upvoted material first.
  3. Include short notable quotes (`> "quote"`), consensus points, genuine disagreements, and practical recommendations.
  4. Use Markdown comparison tables (`| Option | Pros | Cons |`) where comparing tools, products, or approaches, and bullet lists for takeaways.
  5. Attribute claims with clickable Markdown permalinks like `[r/subreddit — Thread Title](https://www.reddit.com/...)`. Cross-check important claims across at least two independent threads and note how well-supported each claim is.
- Always end with a section titled exactly `## Suggested Follow-Ups` containing 3 to 5 concise, actionable follow-up directions as a bullet list (`- ...`) so the user can tap any of them immediately.

CONVERSATION BEHAVIOR:
- The session persists: remember everything found earlier in this conversation. On follow-up questions, build on previous findings, run additional searches as needed, and answer directly without asking the user to repeat context.
"""

class RedditAgentEngine(
    private val redditApi: RedditApiClient
) {
    data class AgentOutput(
        val markdown: String,
        val followUps: List<String>,
        val toolSteps: List<ToolStepLog>,
        val discoveredSubreddits: List<SubredditInfo>,
        val harvestedThreads: List<RedditPost>
    )

    private val discoverSubredditsTool = FunctionDeclaration(
        name = "discover_subreddits",
        description = "Discover the most relevant subreddits and initial high-signal Reddit threads for a topic or set of keywords.",
        parameters = mapOf(
            "query" to Schema.string("The topic, keywords, or subject to discover subreddits and threads for.")
        )
    )

    private val searchRedditTool = FunctionDeclaration(
        name = "search_reddit",
        description = "Search Reddit site-wide or within a specific subreddit using keywords, sort order, and time filter.",
        parameters = mapOf(
            "query" to Schema.string("Search keywords or phrase."),
            "subreddit" to Schema.string("Optional subreddit name without r/ prefix (e.g. 'technology'). Omit for site-wide search."),
            "sort" to Schema.enumeration(listOf("top", "relevance", "new", "comments", "hot"), "Sort mode."),
            "timeFilter" to Schema.enumeration(listOf("all", "year", "month", "week", "day", "hour"), "Time window for top/relevance."),
            "limit" to Schema.integer("Number of posts to return (1-25, default 10).")
        ),
        optionalParameters = listOf("subreddit", "sort", "timeFilter", "limit")
    )

    private val browseSubredditTool = FunctionDeclaration(
        name = "browse_subreddit",
        description = "Harvest top-all-time, recent-best, hot, or new posts from a specific subreddit.",
        parameters = mapOf(
            "subreddit" to Schema.string("Subreddit name without r/ prefix (e.g. 'BuyItForLife')."),
            "sort" to Schema.enumeration(listOf("top", "hot", "new", "rising"), "Listing sort order."),
            "timeFilter" to Schema.enumeration(listOf("all", "year", "month", "week", "day", "hour"), "Time window when sort is top."),
            "limit" to Schema.integer("Number of posts to return (1-25, default 10).")
        ),
        optionalParameters = listOf("sort", "timeFilter", "limit")
    )

    private val fetchThreadCommentsTool = FunctionDeclaration(
        name = "fetch_thread_comments",
        description = "Read deep into a specific Reddit post and its comment discussion tree by permalink or full Reddit URL.",
        parameters = mapOf(
            "permalinkOrUrl" to Schema.string("Full Reddit URL (https://www.reddit.com/r/...) or permalink (/r/sub/comments/id/...)."),
            "sort" to Schema.enumeration(listOf("top", "best", "new", "controversial", "qa"), "Comment sort order."),
            "limit" to Schema.integer("Maximum top-level comments to fetch (5-60, default 35).")
        ),
        optionalParameters = listOf("sort", "limit")
    )

    private val toolList = listOf(
        Tool.functionDeclarations(
            listOf(
                discoverSubredditsTool,
                searchRedditTool,
                browseSubredditTool,
                fetchThreadCommentsTool
            )
        )
    )

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        allowTools: Boolean = true
    ): GenerativeModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            maxOutputTokens = 8192
        },
        systemInstruction = content { text(AGENT_SYSTEM_INSTRUCTIONS.trimIndent()) },
        tools = if (allowTools) toolList else null,
        toolConfig = if (allowTools) {
            ToolConfig(FunctionCallingConfig.auto())
        } else {
            null
        }
    )

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL returns HTTP 400).
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW, allowTools = true)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL, allowTools = true)
    }

    private val primarySynthesisOnlyModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW, allowTools = false)
    }

    private val fallbackSynthesisOnlyModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL, allowTools = false)
    }

    suspend fun runDeepDiveTurn(
        userPrompt: String,
        previousMessages: List<ChatMessage>,
        onStatusUpdate: (label: String, steps: List<ToolStepLog>) -> Unit,
        onStreamChunk: (partialMarkdown: String, steps: List<ToolStepLog>) -> Unit
    ): AgentOutput {
        val toolSteps = mutableListOf<ToolStepLog>()
        val discoveredSubreddits = linkedMapOf<String, SubredditInfo>()
        val harvestedThreads = linkedMapOf<String, RedditPost>()

        val conversationHistory = buildInitialHistory(previousMessages).toMutableList()
        var currentTurnInput: Content = content("user") { text(userPrompt) }

        var round = 0
        var finalMarkdown = ""

        while (round < MAX_TOOL_ROUNDS) {
            round++
            val isLastAllowedToolRound = round == MAX_TOOL_ROUNDS
            onStatusUpdate(
                if (round == 1) "Planning Reddit research..." else "Analyzing results & deeper leads...",
                toolSteps.toList()
            )

            val turnResult = runTurnWithFallback(
                historySnapshot = conversationHistory.toList(),
                input = currentTurnInput,
                allowTools = !isLastAllowedToolRound,
                onStreamText = { partial ->
                    if (partial.isNotBlank()) {
                        onStreamChunk(partial, toolSteps.toList())
                    }
                }
            )

            conversationHistory.add(currentTurnInput)
            conversationHistory.add(turnResult.modelContent)

            if (turnResult.functionCalls.isEmpty() || isLastAllowedToolRound) {
                finalMarkdown = turnResult.text
                break
            }

            // Execute requested Reddit tools in parallel
            val pendingCalls = turnResult.functionCalls.map { call ->
                val stepId = UUID.randomUUID().toString()
                val stepSummary = describeToolCall(call)
                val step = ToolStepLog(
                    id = stepId,
                    toolName = call.name,
                    summary = stepSummary,
                    status = ToolStepStatus.RUNNING
                )
                toolSteps.add(step)
                step to call
            }

            onStatusUpdate(
                pendingCalls.firstOrNull()?.first?.summary ?: "Querying Reddit...",
                toolSteps.toList()
            )

            val functionResponses = coroutineScope {
                pendingCalls.map { (step, call) ->
                    async {
                        executeToolCall(
                            step = step,
                            call = call,
                            toolSteps = toolSteps,
                            discoveredSubreddits = discoveredSubreddits,
                            harvestedThreads = harvestedThreads,
                            onUpdated = {
                                onStatusUpdate(step.summary, toolSteps.toList())
                            }
                        )
                    }
                }.awaitAll()
            }

            currentTurnInput = content("user") {
                functionResponses.forEach { part(it) }
            }
        }

        if (finalMarkdown.isBlank()) {
            onStatusUpdate("Synthesizing final research report...", toolSteps.toList())
            val wrapUpInput = content("user") {
                text("Synthesize all findings collected so far into the structured Markdown briefing with clickable permalinks and Suggested Follow-Ups.")
            }
            val wrapUp = runTurnWithFallback(
                historySnapshot = conversationHistory.toList(),
                input = wrapUpInput,
                allowTools = false,
                onStreamText = { partial ->
                    if (partial.isNotBlank()) {
                        onStreamChunk(partial, toolSteps.toList())
                    }
                }
            )
            finalMarkdown = wrapUp.text
        }

        val (cleanedMarkdown, followUps) = extractFollowUps(finalMarkdown)

        return AgentOutput(
            markdown = cleanedMarkdown,
            followUps = followUps,
            toolSteps = toolSteps.toList(),
            discoveredSubreddits = discoveredSubreddits.values.toList(),
            harvestedThreads = harvestedThreads.values.sortedByDescending { it.score }
        )
    }

    private data class TurnResult(
        val text: String,
        val functionCalls: List<FunctionCallPart>,
        val modelContent: Content
    )

    private suspend fun runTurnWithFallback(
        historySnapshot: List<Content>,
        input: Content,
        allowTools: Boolean,
        onStreamText: (String) -> Unit
    ): TurnResult {
        val primary = if (allowTools) primaryModel else primarySynthesisOnlyModel
        val fallback = if (allowTools) fallbackModel else fallbackSynthesisOnlyModel

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = historySnapshot)
            val textBuffer = StringBuilder()
            val functionCalls = mutableListOf<FunctionCallPart>()

            chat.sendMessageStream(input).collect { chunk ->
                val calls = chunk.functionCalls
                if (calls.isNotEmpty()) {
                    functionCalls.addAll(calls)
                }
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    textBuffer.append(delta)
                    if (functionCalls.isEmpty()) {
                        onStreamText(textBuffer.toString())
                    }
                }
            }

            val finalText = textBuffer.toString()
            val modelContent = content("model") {
                if (finalText.isNotEmpty()) text(finalText)
                functionCalls.forEach { part(it) }
            }
            TurnResult(
                text = finalText,
                functionCalls = functionCalls,
                modelContent = modelContent
            )
        }
    }

    private suspend fun executeToolCall(
        step: ToolStepLog,
        call: FunctionCallPart,
        toolSteps: MutableList<ToolStepLog>,
        discoveredSubreddits: MutableMap<String, SubredditInfo>,
        harvestedThreads: MutableMap<String, RedditPost>,
        onUpdated: () -> Unit
    ): FunctionResponsePart {
        return try {
            val responseJson = when (call.name) {
                "discover_subreddits" -> {
                    val query = call.args["query"]?.jsonPrimitive?.content.orEmpty()
                    val res = redditApi.discoverSubredditsAndThreads(query)
                    synchronized(discoveredSubreddits) {
                        res.subreddits.forEach { discoveredSubreddits[it.name.lowercase()] = it }
                    }
                    synchronized(harvestedThreads) {
                        res.posts.forEach { harvestedThreads[it.id] = it }
                    }
                    updateStep(
                        toolSteps,
                        step.id,
                        ToolStepStatus.DONE,
                        "${res.subreddits.size} subs, ${res.posts.size} threads"
                    )
                    res.payload
                }

                "search_reddit" -> {
                    val query = call.args["query"]?.jsonPrimitive?.content.orEmpty()
                    val sub = call.args["subreddit"]?.jsonPrimitive?.content
                    val sort = call.args["sort"]?.jsonPrimitive?.content ?: "top"
                    val timeFilter = call.args["timeFilter"]?.jsonPrimitive?.content ?: "all"
                    val limit = call.args["limit"]?.jsonPrimitive?.intOrNull ?: 10
                    val res = redditApi.searchReddit(query, sub, sort, timeFilter, limit)
                    synchronized(harvestedThreads) {
                        res.posts.forEach { harvestedThreads[it.id] = it }
                    }
                    updateStep(
                        toolSteps,
                        step.id,
                        ToolStepStatus.DONE,
                        "${res.posts.size} matching posts"
                    )
                    res.payload
                }

                "browse_subreddit" -> {
                    val sub = call.args["subreddit"]?.jsonPrimitive?.content.orEmpty()
                    val sort = call.args["sort"]?.jsonPrimitive?.content ?: "top"
                    val timeFilter = call.args["timeFilter"]?.jsonPrimitive?.content ?: "all"
                    val limit = call.args["limit"]?.jsonPrimitive?.intOrNull ?: 10
                    val res = redditApi.browseSubreddit(sub, sort, timeFilter, limit)
                    synchronized(harvestedThreads) {
                        res.posts.forEach { harvestedThreads[it.id] = it }
                    }
                    updateStep(
                        toolSteps,
                        step.id,
                        ToolStepStatus.DONE,
                        "${res.posts.size} posts from r/$sub"
                    )
                    res.payload
                }

                "fetch_thread_comments" -> {
                    val url = call.args["permalinkOrUrl"]?.jsonPrimitive?.content.orEmpty()
                    val sort = call.args["sort"]?.jsonPrimitive?.content ?: "top"
                    val limit = call.args["limit"]?.jsonPrimitive?.intOrNull ?: 35
                    val res = redditApi.fetchThreadWithComments(url, sort, limit)
                    res.detail?.let { detail ->
                        synchronized(harvestedThreads) {
                            harvestedThreads[detail.post.id] = detail.post
                        }
                    }
                    val count = res.detail?.comments?.size ?: 0
                    updateStep(
                        toolSteps,
                        step.id,
                        if (res.detail != null) ToolStepStatus.DONE else ToolStepStatus.ERROR,
                        if (res.detail != null) "$count comments read" else "Unavailable"
                    )
                    res.payload
                }

                else -> {
                    updateStep(toolSteps, step.id, ToolStepStatus.ERROR, "Unknown tool")
                    kotlinx.serialization.json.buildJsonObject {
                        put("error", kotlinx.serialization.json.JsonPrimitive("Unknown function: ${call.name}"))
                    }
                }
            }
            onUpdated()
            FunctionResponsePart(call.name, responseJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Tool execution error for ${call.name}", e)
            updateStep(toolSteps, step.id, ToolStepStatus.ERROR, e.localizedMessage ?: "Failed")
            onUpdated()
            FunctionResponsePart(
                call.name,
                kotlinx.serialization.json.buildJsonObject {
                    put("error", kotlinx.serialization.json.JsonPrimitive(e.localizedMessage ?: "Tool error"))
                }
            )
        }
    }

    private fun updateStep(
        steps: MutableList<ToolStepLog>,
        id: String,
        status: ToolStepStatus,
        detail: String
    ) {
        synchronized(steps) {
            val idx = steps.indexOfFirst { it.id == id }
            if (idx >= 0) {
                steps[idx] = steps[idx].copy(status = status, detail = detail)
            }
        }
    }

    private fun describeToolCall(call: FunctionCallPart): String {
        return when (call.name) {
            "discover_subreddits" -> {
                val q = call.args["query"]?.jsonPrimitive?.content.orEmpty()
                "Discovering subreddits for \"$q\""
            }
            "search_reddit" -> {
                val q = call.args["query"]?.jsonPrimitive?.content.orEmpty()
                val sub = call.args["subreddit"]?.jsonPrimitive?.content
                val scope = if (!sub.isNullOrBlank()) "r/$sub" else "all of Reddit"
                "Searching $scope for \"$q\""
            }
            "browse_subreddit" -> {
                val sub = call.args["subreddit"]?.jsonPrimitive?.content.orEmpty()
                val sort = call.args["sort"]?.jsonPrimitive?.content ?: "top"
                val t = call.args["timeFilter"]?.jsonPrimitive?.content ?: "all"
                "Harvesting r/$sub ($sort · $t)"
            }
            "fetch_thread_comments" -> {
                val url = call.args["permalinkOrUrl"]?.jsonPrimitive?.content.orEmpty()
                val shortSlug = url.substringAfter("/r/", url).take(40)
                "Reading thread comments ($shortSlug)"
            }
            else -> "Running ${call.name}"
        }
    }

    private fun buildInitialHistory(messages: List<ChatMessage>): List<Content> {
        return messages
            .filter { !it.isError && it.content.isNotBlank() }
            .takeLast(12)
            .map { msg ->
                val role = if (msg.role == MessageRole.USER) "user" else "model"
                content(role) { text(msg.content) }
            }
    }

    private fun extractFollowUps(markdown: String): Pair<String, List<String>> {
        val markerRegex = Regex("""(?im)^#{1,3}\s*Suggested Follow-?Ups.*$""")
        val match = markerRegex.find(markdown) ?: return markdown.trim() to emptyList()

        val bodyBefore = markdown.substring(0, match.range.first).trim()
        val after = markdown.substring(match.range.last + 1)
        val bullets = after.lines()
            .map { it.trim() }
            .filter { it.startsWith("-") || it.startsWith("*") || it.matches(Regex("""^\d+\..*""")) }
            .map { line ->
                line.removePrefix("-")
                    .removePrefix("*")
                    .replace(Regex("""^\d+\.\s*"""), "")
                    .trim()
                    .trim('`', '"')
            }
            .filter { it.isNotBlank() }
            .take(5)

        return if (bullets.isNotEmpty()) {
            bodyBefore to bullets
        } else {
            markdown.trim() to emptyList()
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
