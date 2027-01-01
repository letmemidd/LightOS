package com.letmemidd.lightos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Live web search (v1.2.58): key-less search that grounds agent answers
 * in current information instead of model memory alone. Strategy:
 * DuckDuckGo HTML results first, then the lite endpoint, then Bing RSS
 * as a fallback. The top results' pages are fetched and reduced to
 * readable text so the answering model (local or cloud) cites real
 * content. Everything degrades gracefully offline: callers get the
 * snippet list, or an empty result when the network is unreachable.
 */
object WebSearch {

    data class Result(val title: String, val url: String, val snippet: String)

    data class Research(
        val query: String,
        val results: List<Result>,
        val pageTexts: Map<String, String> = emptyMap()
    )

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36 LightOS/1.2"

    /** Full research pass: search results + readable text of the top pages. */
    suspend fun research(query: String, maxResults: Int = 6, fetchPages: Int = 2): Research =
        withContext(Dispatchers.IO) {
            val results = search(query, maxResults)
            if (results.isEmpty()) return@withContext Research(query, results)
            val texts = LinkedHashMap<String, String>()
            for (r in results.take(fetchPages)) {
                if (!currentCoroutineContext().isActive) break
                try {
                    val text = fetchReadableText(r.url, 2600)
                    if (text.isNotBlank()) texts[r.url] = text
                } catch (e: Exception) {
                    // A dead/blocked page just means its snippet is used.
                }
            }
            Research(query, results, texts)
        }

    suspend fun search(query: String, maxResults: Int = 6): List<Result> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            if (q.isEmpty()) return@withContext emptyList()
            val enc = URLEncoder.encode(q, "UTF-8")
            val attempts: List<() -> List<Result>> = listOf(
                { parseDuckHtml(getText("https://html.duckduckgo.com/html/?q=$enc", 400_000)) },
                { parseDuckLite(getText("https://lite.duckduckgo.com/lite/?q=$enc", 400_000)) },
                { parseBingRss(getText("https://www.bing.com/search?format=rss&q=$enc", 400_000)) }
            )
            for (attempt in attempts) {
                if (!currentCoroutineContext().isActive) break
                try {
                    val found = attempt().distinctBy { it.url }.take(maxResults)
                    if (found.isNotEmpty()) return@withContext found
                } catch (e: Exception) {
                    // Try the next source.
                }
            }
            emptyList()
        }

    /** Fetches a page and reduces it to readable plain text (scripts,
     *  styles, nav chrome and markup removed, whitespace collapsed). */
    suspend fun fetchReadableText(url: String, maxChars: Int = 3000): String =
        withContext(Dispatchers.IO) {
            try {
                val html = getText(url, 600_000)
                if (html.isBlank()) return@withContext ""
                readableText(html, maxChars)
            } catch (e: Exception) {
                ""
            }
        }

    fun readableText(html: String, maxChars: Int): String {
        var t = html
        t = Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(t, " ")
        t = Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(t, " ")
        t = Regex("<(head|nav|header|footer|aside|form|noscript)[^>]*>.*?</\\1>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(t, " ")
        t = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE).replace(t, "\n")
        t = Regex("</(p|div|li|tr|h[1-6]|section|article)>", RegexOption.IGNORE_CASE).replace(t, "\n")
        t = Regex("<[^>]+>").replace(t, " ")
        t = decodeEntities(t)
        val lines = t.lines().map { it.replace(Regex("[ \t ]+"), " ").trim() }.filter { it.isNotBlank() }
        val joined = lines.joinToString("\n")
        return if (joined.length > maxChars) joined.take(maxChars).trim() else joined
    }

    /** Source list for the fallback (no-AI) answer path. */
    fun formatSources(results: List<Result>): String {
        if (results.isEmpty()) return ""
        val sb = StringBuilder()
        results.forEachIndexed { i, r ->
            sb.append(i + 1).append(". ").append(r.title.ifBlank { r.url })
            if (r.snippet.isNotBlank()) sb.append(" — ").append(r.snippet)
            sb.append("\n").append(r.url)
            if (i < results.size - 1) sb.append("\n\n")
        }
        return sb.toString()
    }

    /** Compact evidence block handed to the answering model. */
    fun formatContext(research: Research, maxChars: Int = 4500): String {
        val sb = StringBuilder()
        research.results.forEachIndexed { i, r ->
            sb.append("[${i + 1}] ").append(r.title.ifBlank { r.url }).append("\nURL: ").append(r.url).append("\n")
            if (r.snippet.isNotBlank()) sb.append("Cuplikan: ").append(r.snippet).append("\n")
            val body = research.pageTexts[r.url]
            if (!body.isNullOrBlank()) sb.append("Isi halaman: ").append(body).append("\n")
            sb.append("\n")
            if (sb.length > maxChars) return sb.substring(0, maxChars).trim()
        }
        return sb.toString().trim()
    }

    // ---- sources ----

    private fun parseDuckHtml(html: String): List<Result> {
        if (html.isBlank()) return emptyList()
        val anchor = Regex(
            "<a[^>]+class=\"result__a\"[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val out = mutableListOf<Result>()
        val snippets = Regex(
            "<a[^>]+class=\"result__snippet\"[^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).findAll(html).map { stripTags(it.groupValues[1]) }.toList()
        var idx = 0
        for (m in anchor.findAll(html)) {
            val url = cleanDuckUrl(m.groupValues[1]) ?: continue
            val title = stripTags(m.groupValues[2])
            if (title.isBlank()) continue
            out.add(Result(title, url, snippets.getOrNull(idx) ?: ""))
            idx++
        }
        return out
    }

    private fun parseDuckLite(html: String): List<Result> {
        if (html.isBlank()) return emptyList()
        val anchor = Regex(
            "<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val out = mutableListOf<Result>()
        for (m in anchor.findAll(html)) {
            val rawUrl = decodeEntities(m.groupValues[1].trim())
            if (!rawUrl.startsWith("http") && !rawUrl.startsWith("//duckduckgo.com/l/")) continue
            val url = cleanDuckUrl(rawUrl) ?: continue
            val title = stripTags(m.groupValues[2])
            if (title.length < 3) continue
            if (title.contains("DuckDuckGo", ignoreCase = true)) continue
            out.add(Result(title, url, ""))
            if (out.size >= 8) break
        }
        return out
    }

    private fun parseBingRss(xml: String): List<Result> {
        if (xml.isBlank() || !xml.contains("<item>")) return emptyList()
        val itemRe = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
        val titleRe = Regex("<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL))
        val linkRe = Regex("<link>(.*?)</link>", RegexOption.DOT_MATCHES_ALL)
        val descRe = Regex("<description>(.*?)</description>", RegexOption.DOT_MATCHES_ALL)
        val out = mutableListOf<Result>()
        for (m in itemRe.findAll(xml)) {
            val block = m.groupValues[1]
            val title = decodeEntities(titleRe.find(block)?.groupValues?.get(1)?.trim().orEmpty())
            val link = decodeEntities(linkRe.find(block)?.groupValues?.get(1)?.trim().orEmpty())
            val desc = decodeEntities(descRe.find(block)?.groupValues?.get(1)?.trim().orEmpty())
            if (title.isBlank() || link.isBlank()) continue
            out.add(Result(title, link, desc))
        }
        return out
    }

    private fun cleanDuckUrl(raw: String): String? {
        var u = decodeEntities(raw.trim())
        if (u.startsWith("//")) u = "https:$u"
        // DuckDuckGo redirect wrapper: /l/?uddg=<encoded real url>&...
        val uddg = Regex("[?&]uddg=([^&]+)").find(u)?.groupValues?.get(1)
        if (uddg != null) {
            try {
                u = URLDecoder.decode(uddg)
            } catch (e: Exception) {
                return null
            }
        }
        return if (u.startsWith("http://") || u.startsWith("https://")) u else null
    }

    // ---- HTTP ----

    private fun getText(url: String, maxBytes: Int): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/rss+xml;q=0.9,*/*;q=0.5")
            setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en;q=0.6")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) return ""
            val type = (conn.contentType ?: "").lowercase()
            if (type.contains("pdf") || type.contains("image") || type.contains("octet-stream")) return ""
            val ins = conn.inputStream ?: return ""
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (total < maxBytes) {
                val n = ins.read(buf)
                if (n <= 0) break
                val take = minOf(n, maxBytes - total)
                baos.write(buf, 0, take)
                total += take
            }
            ins.close()
            val charset = Regex("charset=([A-Za-z0-9._-]+)").find(type)?.groupValues?.get(1) ?: "UTF-8"
            return try {
                String(baos.toByteArray(), charset(charset))
            } catch (e: Exception) {
                String(baos.toByteArray(), Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }

    // ---- text helpers ----

    private fun stripTags(html: String): String =
        decodeEntities(Regex("<[^>]+>").replace(html, " "))
            .replace(Regex("[ \t ]+"), " ").trim()

    /** One-pass HTML entity decoding (named + numeric), no double-decode. */
    fun decodeEntities(s: String): String {
        if (!s.contains("&")) return s
        val re = Regex("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z][a-zA-Z0-9]*);")
        return re.replace(s) { m ->
            val body = m.groupValues[1]
            when {
                body.startsWith("#x") || body.startsWith("#X") ->
                    body.substring(2).toIntOrNull(16)?.let { safeChar(it) } ?: m.value
                body.startsWith("#") ->
                    body.substring(1).toIntOrNull()?.let { safeChar(it) } ?: m.value
                else -> when (body.lowercase()) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    else -> m.value
                }
            }
        }
    }

    private fun safeChar(cp: Int): String = try {
        if (cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) String(Character.toChars(cp)) else ""
    } catch (e: Exception) {
        ""
    }
}
