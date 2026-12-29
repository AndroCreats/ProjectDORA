package com.dora.companion.internet

import android.app.DownloadManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import com.dora.companion.security.SanitizedContent
import com.dora.companion.security.UntrustedContentGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class SearchResult(
    val title: String,
    val url: String,
    val snippet: String
)

data class WebPageSummary(
    val url: String,
    val title: String,
    val summary: String,
    val keyPoints: List<String>,
    val links: List<Pair<String, String>>,
    val sanitized: SanitizedContent
)

/**
 * Pure Kotlin extractive summarizer (word-frequency + position weighting).
 * Works 100% offline with zero external AI API and minimal RAM overhead.
 */
object ExtractiveSummarizer {
    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "were", "have", "has", "had",
        "not", "but", "you", "your", "all", "can", "will", "more", "about", "into", "than", "then", "also",
        "been", "their", "they", "which", "when", "what", "who", "its", "out", "over", "some", "such", "only"
    )

    fun summarize(text: String, maxSentences: Int = 4): List<String> {
        val sentences = text
            .split(Regex("(?<=[.!?।])\\s+"))
            .map { it.trim() }
            .filter { it.length in 35..340 }
        if (sentences.size <= maxSentences) return sentences

        val freq = mutableMapOf<String, Int>()
        for (s in sentences) {
            for (w in s.lowercase(Locale.ROOT).split(Regex("[^a-z0-9\\u0900-\\u097F]+"))) {
                if (w.length >= 3 && w !in stopWords) {
                    freq[w] = (freq[w] ?: 0) + 1
                }
            }
        }
        if (freq.isEmpty()) return sentences.take(maxSentences)

        val scored = sentences.mapIndexed { idx, s ->
            val words = s.lowercase(Locale.ROOT).split(Regex("[^a-z0-9\\u0900-\\u097F]+")).filter { it.length >= 3 && it !in stopWords }
            val contentScore = if (words.isEmpty()) 0.0 else words.sumOf { freq[it] ?: 0 }.toDouble() / words.size
            val leadBoost = if (idx == 0) 1.35 else if (idx < 3) 1.15 else 1.0
            Triple(idx, s, contentScore * leadBoost)
        }
        return scored
            .sortedByDescending { it.third }
            .take(maxSentences)
            .sortedBy { it.first }
            .map { it.second }
    }
}

class InternetEngine(private val context: Context) {

    // Bounded timeouts & safe user-agent for regular HTTP access (no external AI API!)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val userAgent = "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun search(query: String, maxResults: Int = 5): Result<List<SearchResult>> = withContext(Dispatchers.IO) {
        if (!isOnline()) {
            return@withContext Result.failure(IllegalStateException("Device appears to be offline. Connect to Wi-Fi or mobile data."))
        }
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")

        // Strategy 1: DuckDuckGo Lite HTML (no API key required)
        runCatching {
            val req = Request.Builder()
                .url("https://html.duckduckgo.com/html/?q=$encoded")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Search HTTP ${resp.code}")
                val html = readCappedString(resp, 800_000)
                val doc = Jsoup.parse(html)
                val results = mutableListOf<SearchResult>()
                for (el in doc.select(".result")) {
                    val a = el.selectFirst(".result__a") ?: continue
                    val title = a.text().trim()
                    val rawHref = a.attr("href").trim()
                    val url = unwrapDuckDuckGoUrl(rawHref)
                    val snippet = el.selectFirst(".result__snippet")?.text()?.trim().orEmpty()
                    if (title.isNotBlank() && url.startsWith("http")) {
                        results.add(SearchResult(title, url, snippet))
                    }
                    if (results.size >= maxResults) break
                }
                if (results.isNotEmpty()) return@withContext Result.success(results)
            }
        }

        // Strategy 2: Wikipedia OpenSearch API fallback (reliable & lightweight)
        runCatching {
            val wikiUrl = "https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=$maxResults&namespace=0&format=json"
            val req = Request.Builder().url(wikiUrl).header("User-Agent", "DoraCompanion/1.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Wikipedia HTTP ${resp.code}")
                val raw = readCappedString(resp, 250_000)
                val arr = org.json.JSONArray(raw)
                val titles = arr.optJSONArray(1)
                val descs = arr.optJSONArray(2)
                val urls = arr.optJSONArray(3)
                val list = mutableListOf<SearchResult>()
                val count = titles?.length() ?: 0
                for (i in 0 until count) {
                    list.add(
                        SearchResult(
                            title = titles?.optString(i).orEmpty(),
                            url = urls?.optString(i).orEmpty(),
                            snippet = descs?.optString(i).orEmpty()
                        )
                    )
                }
                if (list.isNotEmpty()) return@withContext Result.success(list)
            }
        }

        // Strategy 3: Wikipedia Summary fallback for direct topic lookup
        runCatching {
            val slug = URLEncoder.encode(query.trim().replace(" ", "_"), "UTF-8")
            val req = Request.Builder()
                .url("https://en.wikipedia.org/api/rest_v1/page/summary/$slug")
                .header("User-Agent", "DoraCompanion/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(readCappedString(resp, 150_000))
                    val title = obj.optString("title")
                    val extract = obj.optString("extract")
                    val pageUrl = obj.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page") ?: ""
                    if (title.isNotBlank() && extract.isNotBlank()) {
                        return@withContext Result.success(listOf(SearchResult(title, pageUrl, extract)))
                    }
                }
            }
        }

        Result.failure(IllegalStateException("Search returned no results right now (site may be rate-limiting or blocked)."))
    }

    suspend fun fetchAndSummarize(url: String): Result<WebPageSummary> = withContext(Dispatchers.IO) {
        if (!isOnline()) {
            return@withContext Result.failure(IllegalStateException("Device is offline."))
        }
        val cleanUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        try {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Website returned HTTP ${resp.code}"))
                }
                // Cap HTML read at 1.5 MB for Redmi A5 3 GB RAM safety
                val html = readCappedString(resp, 1_500_000)
                val doc = Jsoup.parse(html, cleanUrl)
                doc.select("script, style, nav, footer, header, aside, noscript, iframe, svg").remove()
                val title = doc.title().trim().ifBlank { cleanUrl }
                val bodyText = doc.select("article p, main p, p, h1, h2")
                    .map { it.text().trim() }
                    .filter { it.length >= 25 }
                    .distinct()
                    .joinToString(" ")
                    .ifBlank { doc.body()?.text().orEmpty() }
                    .take(12_000)

                val sanitized = UntrustedContentGuard.sanitize(bodyText, cleanUrl)
                val keyPoints = ExtractiveSummarizer.summarize(sanitized.safeText, maxSentences = 5)
                val summary = if (keyPoints.isNotEmpty()) keyPoints.joinToString("\n• ", prefix = "• ") else sanitized.safeText.take(400)
                val links = doc.select("a[href]")
                    .mapNotNull { el ->
                        val abs = el.absUrl("href")
                        val lbl = el.text().trim()
                        if (abs.startsWith("https://") && lbl.length in 3..60) lbl to abs else null
                    }
                    .distinctBy { it.second }
                    .take(6)

                Result.success(
                    WebPageSummary(
                        url = cleanUrl,
                        title = title,
                        summary = summary,
                        keyPoints = keyPoints,
                        links = links,
                        sanitized = sanitized
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Failed to fetch website: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    fun enqueueDownload(url: String): Result<Long> {
        return try {
            val cleanUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            val uri = Uri.parse(cleanUrl)
            val fileName = (uri.lastPathSegment ?: "dora_download").replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(80)
            val req = DownloadManager.Request(uri)
                .setTitle("DORA Download: $fileName")
                .setDescription("Requested by Host")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                .setAllowedOverMetered(true)
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            Result.success(dm.enqueue(req))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readCappedString(resp: okhttp3.Response, maxBytes: Int): String {
        val body = resp.body ?: return ""
        val stream = body.byteStream()
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun unwrapDuckDuckGoUrl(href: String): String {
        return if (href.contains("uddg=")) {
            runCatching {
                val part = href.substringAfter("uddg=").substringBefore("&")
                java.net.URLDecoder.decode(part, "UTF-8")
            }.getOrDefault(href)
        } else if (href.startsWith("//")) {
            "https:$href"
        } else {
            href
        }
    }
}
