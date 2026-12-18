package com.example.data

import android.util.Log
import com.example.model.RedditComment
import com.example.model.RedditPost
import com.example.model.RedditThreadDetail
import com.example.model.SubredditInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "RedditApiClient"
private const val USER_AGENT = "android:com.aistudio.redditdeepdive.vrkmqz:v1.0.0 (research-agent)"

class RedditApiClient {
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class DiscoveryResult(
        val subreddits: List<SubredditInfo>,
        val posts: List<RedditPost>,
        val payload: JsonObject
    )

    data class SearchResult(
        val posts: List<RedditPost>,
        val payload: JsonObject
    )

    data class ThreadFetchResult(
        val detail: RedditThreadDetail?,
        val payload: JsonObject
    )

    suspend fun discoverSubredditsAndThreads(query: String): DiscoveryResult =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            val subUrl = "https://www.reddit.com/subreddits/search.json".toHttpUrlOrNull()!!
                .newBuilder()
                .addQueryParameter("q", cleanQuery)
                .addQueryParameter("limit", "8")
                .addQueryParameter("raw_json", "1")
                .build()
                .toString()

            val postUrl = "https://www.reddit.com/search.json".toHttpUrlOrNull()!!
                .newBuilder()
                .addQueryParameter("q", cleanQuery)
                .addQueryParameter("sort", "relevance")
                .addQueryParameter("t", "all")
                .addQueryParameter("limit", "10")
                .addQueryParameter("raw_json", "1")
                .build()
                .toString()

            val subreddits = mutableListOf<SubredditInfo>()
            val posts = mutableListOf<RedditPost>()
            val errors = mutableListOf<String>()

            fetchJson(subUrl).fold(
                onSuccess = { root ->
                    val children = root["data"]?.jsonObject?.get("children")?.jsonArray
                    children?.forEach { child ->
                        parseSubreddit(child.jsonObject["data"]?.jsonObject)?.let { subreddits.add(it) }
                    }
                },
                onFailure = { e -> errors.add("Subreddit discovery failed: ${e.message}") }
            )

            fetchJson(postUrl).fold(
                onSuccess = { root ->
                    val children = root["data"]?.jsonObject?.get("children")?.jsonArray
                    children?.forEach { child ->
                        parsePost(child.jsonObject["data"]?.jsonObject)?.let { posts.add(it) }
                    }
                },
                onFailure = { e -> errors.add("Thread discovery failed: ${e.message}") }
            )

            // Also infer active subreddits directly from discovered threads
            val extraSubNames = posts.map { it.subreddit }.distinct()
                .filter { name -> subreddits.none { it.name.equals(name, ignoreCase = true) } }

            val payload = buildJsonObject {
                put("query", cleanQuery)
                put("subreddits", buildJsonArray {
                    subreddits.forEach { sub ->
                        add(buildJsonObject {
                            put("name", sub.name)
                            put("title", sub.title)
                            put("subscribers", sub.subscribers)
                            put("description", sub.publicDescription.take(280))
                            put("url", sub.url)
                        })
                    }
                })
                put("additionalActiveSubreddits", buildJsonArray {
                    extraSubNames.forEach { add(JsonPrimitive(it)) }
                })
                put("topMatchingThreads", postsToJsonArray(posts, maxSelftextChars = 500))
                if (errors.isNotEmpty()) {
                    put("warnings", buildJsonArray { errors.forEach { add(JsonPrimitive(it)) } })
                }
            }

            DiscoveryResult(subreddits = subreddits, posts = posts, payload = payload)
        }

    suspend fun searchReddit(
        query: String,
        subreddit: String? = null,
        sort: String = "top",
        timeFilter: String = "all",
        limit: Int = 12
    ): SearchResult = withContext(Dispatchers.IO) {
        val cleanSub = subreddit?.trim()?.removePrefix("r/")?.removePrefix("/r/")?.takeIf { it.isNotBlank() }
        val safeLimit = limit.coerceIn(1, 25)
        val safeSort = sort.lowercase().takeIf { it in setOf("relevance", "hot", "top", "new", "comments") } ?: "top"
        val safeTime = timeFilter.lowercase().takeIf { it in setOf("hour", "day", "week", "month", "year", "all") } ?: "all"

        val baseUrl = if (cleanSub != null) {
            "https://www.reddit.com/r/$cleanSub/search.json"
        } else {
            "https://www.reddit.com/search.json"
        }

        val builder = baseUrl.toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("q", query.trim())
            .addQueryParameter("sort", safeSort)
            .addQueryParameter("t", safeTime)
            .addQueryParameter("limit", safeLimit.toString())
            .addQueryParameter("raw_json", "1")
        if (cleanSub != null) {
            builder.addQueryParameter("restrict_sr", "1")
        }

        val posts = mutableListOf<RedditPost>()
        var errorMsg: String? = null

        fetchJson(builder.build().toString()).fold(
            onSuccess = { root ->
                val children = root["data"]?.jsonObject?.get("children")?.jsonArray
                children?.forEach { child ->
                    parsePost(child.jsonObject["data"]?.jsonObject)?.let { posts.add(it) }
                }
            },
            onFailure = { e -> errorMsg = e.message }
        )

        val payload = buildJsonObject {
            put("query", query)
            put("subreddit", cleanSub ?: "site-wide")
            put("sort", safeSort)
            put("timeFilter", safeTime)
            put("count", posts.size)
            put("posts", postsToJsonArray(posts, maxSelftextChars = 650))
            if (errorMsg != null) put("error", errorMsg)
        }

        SearchResult(posts = posts, payload = payload)
    }

    suspend fun browseSubreddit(
        subreddit: String,
        sort: String = "top",
        timeFilter: String = "all",
        limit: Int = 12
    ): SearchResult = withContext(Dispatchers.IO) {
        val cleanSub = subreddit.trim().removePrefix("r/").removePrefix("/r/")
        val safeLimit = limit.coerceIn(1, 25)
        val safeSort = sort.lowercase().takeIf { it in setOf("hot", "new", "top", "rising") } ?: "top"
        val safeTime = timeFilter.lowercase().takeIf { it in setOf("hour", "day", "week", "month", "year", "all") } ?: "all"

        val builder = "https://www.reddit.com/r/$cleanSub/$safeSort.json".toHttpUrlOrNull()!!
            .newBuilder()
            .addQueryParameter("limit", safeLimit.toString())
            .addQueryParameter("raw_json", "1")
        if (safeSort == "top") {
            builder.addQueryParameter("t", safeTime)
        }

        val posts = mutableListOf<RedditPost>()
        var errorMsg: String? = null

        fetchJson(builder.build().toString()).fold(
            onSuccess = { root ->
                val children = root["data"]?.jsonObject?.get("children")?.jsonArray
                children?.forEach { child ->
                    parsePost(child.jsonObject["data"]?.jsonObject)?.let { posts.add(it) }
                }
            },
            onFailure = { e -> errorMsg = e.message }
        )

        val payload = buildJsonObject {
            put("subreddit", cleanSub)
            put("sort", safeSort)
            put("timeFilter", safeTime)
            put("count", posts.size)
            put("posts", postsToJsonArray(posts, maxSelftextChars = 650))
            if (errorMsg != null) put("error", errorMsg)
        }

        SearchResult(posts = posts, payload = payload)
    }

    suspend fun fetchThreadWithComments(
        permalinkOrUrl: String,
        sort: String = "top",
        limit: Int = 35
    ): ThreadFetchResult = withContext(Dispatchers.IO) {
        val safeSort = sort.lowercase().takeIf { it in setOf("top", "best", "new", "controversial", "qa") } ?: "top"
        val safeLimit = limit.coerceIn(5, 60)

        val normalizedPath = normalizeRedditPath(permalinkOrUrl)
        if (normalizedPath == null) {
            return@withContext ThreadFetchResult(
                detail = null,
                payload = buildJsonObject {
                    put("error", "Invalid Reddit post URL or permalink: $permalinkOrUrl")
                }
            )
        }

        val requestUrl = "https://www.reddit.com$normalizedPath.json".toHttpUrlOrNull()!!
            .newBuilder()
            .addQueryParameter("sort", safeSort)
            .addQueryParameter("limit", safeLimit.toString())
            .addQueryParameter("depth", "4")
            .addQueryParameter("raw_json", "1")
            .build()
            .toString()

        val result = fetchJsonElement(requestUrl)
        result.fold(
            onSuccess = { element ->
                val listings = element as? JsonArray
                if (listings == null || listings.size < 2) {
                    return@fold ThreadFetchResult(
                        detail = null,
                        payload = buildJsonObject { put("error", "Unexpected thread JSON format.") }
                    )
                }
                val postData = listings[0].jsonObject["data"]?.jsonObject
                    ?.get("children")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("data")?.jsonObject
                val post = parsePost(postData)
                    ?: return@fold ThreadFetchResult(
                        detail = null,
                        payload = buildJsonObject { put("error", "Post could not be parsed.") }
                    )

                val comments = mutableListOf<RedditComment>()
                val commentChildren = listings[1].jsonObject["data"]?.jsonObject
                    ?.get("children")?.jsonArray
                if (commentChildren != null) {
                    collectComments(commentChildren, comments, maxTotal = 45)
                }

                val detail = RedditThreadDetail(post = post, comments = comments)
                val payload = buildJsonObject {
                    put("post", buildJsonObject {
                        put("id", post.id)
                        put("title", post.title)
                        put("subreddit", "r/${post.subreddit}")
                        put("score", post.score)
                        put("upvoteRatio", post.upvoteRatio)
                        put("numComments", post.numComments)
                        put("permalink", post.fullPermalink)
                        put("externalUrl", post.url)
                        put("selftext", post.selftext.take(4000))
                    })
                    put("commentsHarvested", comments.size)
                    put("comments", buildJsonArray {
                        comments.forEach { c ->
                            add(buildJsonObject {
                                put("score", c.score)
                                put("depth", c.depth)
                                put("author", c.author)
                                put("permalink", c.fullPermalink)
                                put("body", c.body.take(1200))
                            })
                        }
                    })
                }
                ThreadFetchResult(detail = detail, payload = payload)
            },
            onFailure = { e ->
                ThreadFetchResult(
                    detail = null,
                    payload = buildJsonObject {
                        put("error", "Failed to fetch thread comments: ${e.message}")
                    }
                )
            }
        )
    }

    private fun normalizeRedditPath(input: String): String? {
        val trimmed = input.trim().substringBefore("?").substringBefore("#").removeSuffix("/")
        if (trimmed.isBlank()) return null

        val path = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            if (!parsed.host.contains("reddit.com", ignoreCase = true) &&
                !parsed.host.contains("redd.it", ignoreCase = true)
            ) {
                return null
            }
            if (parsed.host.contains("redd.it", ignoreCase = true)) {
                val id = parsed.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
                return "/comments/$id"
            }
            parsed.encodedPath
        } else if (trimmed.startsWith("/")) {
            trimmed
        } else {
            "/$trimmed"
        }

        return path.removeSuffix(".json").takeIf { it.contains("/comments/") }
    }

    private fun collectComments(
        children: JsonArray,
        out: MutableList<RedditComment>,
        maxTotal: Int
    ) {
        for (item in children) {
            if (out.size >= maxTotal) return
            val obj = item as? JsonObject ?: continue
            val kind = obj["kind"]?.jsonPrimitive?.contentOrNull ?: continue
            if (kind != "t1") continue
            val data = obj["data"]?.jsonObject ?: continue

            val body = data["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val author = data["author"]?.jsonPrimitive?.contentOrNull ?: "[deleted]"
            if (body.isBlank() || body == "[deleted]" || body == "[removed]") continue
            if (author == "AutoModerator") continue

            val id = data["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val score = data["score"]?.jsonPrimitive?.intOrNull ?: 0
            val depth = data["depth"]?.jsonPrimitive?.intOrNull ?: 0
            val permalink = data["permalink"]?.jsonPrimitive?.contentOrNull.orEmpty()

            out.add(
                RedditComment(
                    id = id,
                    author = author,
                    body = body,
                    score = score,
                    depth = depth,
                    permalink = permalink
                )
            )

            val replies = data["replies"]
            if (replies is JsonObject) {
                val nested = replies["data"]?.jsonObject?.get("children")?.jsonArray
                if (nested != null && depth < 3) {
                    collectComments(nested, out, maxTotal)
                }
            }
        }
    }

    private fun parseSubreddit(data: JsonObject?): SubredditInfo? {
        data ?: return null
        val name = data["display_name"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = data["title"]?.jsonPrimitive?.contentOrNull ?: name
        val subscribers = data["subscribers"]?.jsonPrimitive?.longOrNull ?: 0L
        val desc = data["public_description"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val urlPath = data["url"]?.jsonPrimitive?.contentOrNull ?: "/r/$name/"
        return SubredditInfo(
            name = name,
            title = title,
            subscribers = subscribers,
            publicDescription = desc,
            url = "https://www.reddit.com$urlPath"
        )
    }

    private fun parsePost(data: JsonObject?): RedditPost? {
        data ?: return null
        val id = data["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = data["title"]?.jsonPrimitive?.contentOrNull ?: return null
        val subreddit = data["subreddit"]?.jsonPrimitive?.contentOrNull ?: return null
        val author = data["author"]?.jsonPrimitive?.contentOrNull ?: "[deleted]"
        val score = data["score"]?.jsonPrimitive?.intOrNull ?: 0
        val upvoteRatio = data["upvote_ratio"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val numComments = data["num_comments"]?.jsonPrimitive?.intOrNull ?: 0
        val createdUtc = data["created_utc"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
        val url = data["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val permalink = data["permalink"]?.jsonPrimitive?.contentOrNull ?: "/r/$subreddit/comments/$id/"
        val selftext = data["selftext"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val isSelf = data["is_self"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: true
        val flair = data["link_flair_text"]?.jsonPrimitive?.contentOrNull.orEmpty()

        return RedditPost(
            id = id,
            title = title,
            subreddit = subreddit,
            author = author,
            score = score,
            upvoteRatio = upvoteRatio,
            numComments = numComments,
            createdUtc = createdUtc,
            url = url,
            permalink = permalink,
            selftext = selftext,
            isSelf = isSelf,
            flair = flair
        )
    }

    private fun postsToJsonArray(posts: List<RedditPost>, maxSelftextChars: Int): JsonArray =
        buildJsonArray {
            posts.forEach { p ->
                add(buildJsonObject {
                    put("id", p.id)
                    put("title", p.title)
                    put("subreddit", "r/${p.subreddit}")
                    put("score", p.score)
                    put("upvoteRatio", p.upvoteRatio)
                    put("numComments", p.numComments)
                    put("createdUtc", p.createdUtc)
                    put("permalink", p.fullPermalink)
                    if (p.flair.isNotBlank()) put("flair", p.flair)
                    if (p.selftext.isNotBlank()) {
                        put("selftextExcerpt", p.selftext.take(maxSelftextChars))
                    } else if (!p.isSelf && p.url.isNotBlank()) {
                        put("externalUrl", p.url)
                    }
                })
            }
        }

    private fun fetchJson(url: String): Result<JsonObject> =
        fetchJsonElement(url).mapCatching { element ->
            element as? JsonObject ?: throw IOException("Expected JSON object from Reddit")
        }

    private fun fetchJsonElement(url: String): Result<JsonElement> {
        val attemptUrls = listOf(url, url.replace("https://www.reddit.com", "https://old.reddit.com"))
        var lastError: Throwable? = null

        for (targetUrl in attemptUrls) {
            try {
                val request = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = IOException("HTTP ${response.code} from Reddit")
                        Log.w(TAG, "Request failed for $targetUrl: ${response.code}")
                        lastError = err
                        if (response.code == 404) return Result.failure(err)
                        continue
                    }
                    val bodyString = response.body?.string().orEmpty()
                    if (bodyString.isBlank()) {
                        lastError = IOException("Empty response body")
                        continue
                    }
                    return Result.success(json.parseToJsonElement(bodyString))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Network error for $targetUrl", e)
                lastError = e
            }
        }
        return Result.failure(lastError ?: IOException("Reddit request failed"))
    }
}
