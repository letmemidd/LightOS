package com.letmemidd.lightos

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.InflaterInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * User-picked document reading (v1.2.58): the user attaches a file from
 * the Agent page via the system document picker (no broad storage
 * permission), and its text becomes agent context. Supports plain text
 * formats, HTML, DOCX/ODT (zip XML) and text-layer PDFs (best-effort
 * stream extraction; scanned-image PDFs yield no text). Long documents
 * are kept capped and later queried through [relevantExcerpts] so they
 * fit the small local-model context.
 */
data class AttachedDocument(
    val name: String,
    val text: String,
    val truncated: Boolean
)

object DocumentReader {

    private const val MAX_BYTES = 3_000_000
    private const val MAX_CHARS = 60_000

    suspend fun read(ctx: Context, uri: Uri): AttachedDocument = withContext(Dispatchers.IO) {
        var name = uri.lastPathSegment ?: "dokumen"
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(0)
                    if (!n.isNullOrBlank()) name = n
                }
            }
        } catch (e: Exception) { }

        val baos = ByteArrayOutputStream()
        var overBytes = false
        val input = ctx.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("File tidak bisa dibuka")
        input.use { ins ->
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                if (total + n > MAX_BYTES) {
                    val take = MAX_BYTES - total
                    if (take > 0) baos.write(buf, 0, take)
                    overBytes = true
                    break
                }
                baos.write(buf, 0, n)
                total += n
            }
        }

        val bytes = baos.toByteArray()
        val lowerName = name.lowercase()
        val mime = try { ctx.contentResolver.getType(uri) } catch (e: Exception) { null }
        val isImage = lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
            lowerName.endsWith(".png") || lowerName.endsWith(".webp") ||
            lowerName.endsWith(".bmp") || lowerName.endsWith(".gif") ||
            (mime?.startsWith("image/") == true)
        val rawText = when {
            isImage -> ocrImage(bytes)
            lowerName.endsWith(".xls") && !lowerName.endsWith(".xlsx") ->
                throw IllegalStateException("Format Excel lama (.xls) tidak didukung. Simpan ulang sebagai .xlsx atau .csv, lalu lampirkan lagi.")
            lowerName.endsWith(".xlsx") ->
                extractXlsx(bytes) ?: throw IllegalStateException("Isi spreadsheet .xlsx tidak terbaca. Coba simpan sebagai CSV lalu lampirkan lagi.")
            lowerName.endsWith(".pdf") || startsWith(bytes, "%PDF") -> extractPdf(bytes)
            lowerName.endsWith(".docx") || lowerName.endsWith(".odt") || startsWith(bytes, "PK") ->
                extractZipXml(bytes) ?: decodeText(bytes, name)
            lowerName.endsWith(".html") || lowerName.endsWith(".htm") -> stripHtml(decodeText(bytes, name))
            else -> decodeText(bytes, name)
        }
        val clean = normalize(rawText)
        if (clean.isBlank()) {
            throw IllegalStateException(
                "Teks dokumen tidak terbaca. Untuk PDF hasil pindai (gambar), teksnya memang tidak tersedia."
            )
        }
        val truncated = overBytes || clean.length > MAX_CHARS
        AttachedDocument(name, if (clean.length > MAX_CHARS) clean.take(MAX_CHARS) else clean, truncated)
    }

    private fun startsWith(bytes: ByteArray, prefix: String): Boolean {
        val p = prefix.toByteArray(Charsets.US_ASCII)
        if (bytes.size < p.size) return false
        for (i in p.indices) if (bytes[i] != p[i]) return false
        return true
    }

    private fun decodeText(bytes: ByteArray, name: String): String {
        // BOM-aware UTF-8 first; Latin-1 fallback keeps bytes visible
        // instead of failing outright on legacy encodings.
        val text = try {
            String(bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            String(bytes, Charsets.ISO_8859_1)
        }
        return text.trimStart('\uFEFF')
    }

    private fun stripHtml(html: String): String {
        var t = html
        t = Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(t, " ")
        t = Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(t, " ")
        t = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE).replace(t, "\n")
        t = Regex("</(p|div|li|tr|h[1-6])>", RegexOption.IGNORE_CASE).replace(t, "\n")
        t = Regex("<[^>]+>").replace(t, " ")
        return WebSearch.decodeEntities(t)
    }

    private fun normalize(text: String): String {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').lines()
            .map { it.replace(Regex("[ \t ]+"), " ").trim() }
        val sb = StringBuilder()
        var blanks = 0
        for (line in lines) {
            if (line.isBlank()) {
                blanks++
                if (blanks <= 1 && sb.isNotEmpty()) sb.append("\n")
            } else {
                blanks = 0
                sb.append(line).append("\n")
            }
        }
        return sb.toString().trim()
    }

    // ---- DOCX / ODT ----

    private fun extractZipXml(bytes: ByteArray): String? {
        return try {
            val zin = ZipInputStream(ByteArrayInputStream(bytes))
            var entry: ZipEntry? = zin.nextEntry
            var found: String? = null
            while (entry != null) {
                val n = entry.name
                if (n == "word/document.xml" || n == "content.xml") {
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val r = zin.read(buf)
                        if (r <= 0) break
                        baos.write(buf, 0, r)
                        if (baos.size() > MAX_BYTES) break
                    }
                    var xml = String(baos.toByteArray(), Charsets.UTF_8)
                    xml = xml.replace("</w:p>", "\n").replace("</text:p>", "\n")
                        .replace("</text:h>", "\n").replace("<w:tab/>", "\t")
                    found = stripHtml(xml)
                    break
                }
                entry = zin.nextEntry
            }
            zin.close()
            found?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }


    // ---- XLSX spreadsheet (v1.2.61): shared strings + worksheet cells,
    // rendered as "cell | cell | cell" rows so GradeRecap can parse them.

    private fun extractXlsx(bytes: ByteArray): String? {
        return try {
            val shared = mutableListOf<String>()
            val sheets = mutableListOf<Pair<String, String>>()
            val zin = ZipInputStream(ByteArrayInputStream(bytes))
            var entry: ZipEntry? = zin.nextEntry
            while (entry != null) {
                val n = entry.name
                val isShared = n == "xl/sharedStrings.xml"
                val isSheet = n.startsWith("xl/worksheets/sheet") && n.endsWith(".xml")
                if (isShared || isSheet) {
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val r = zin.read(buf)
                        if (r <= 0) break
                        baos.write(buf, 0, r)
                        if (baos.size() > MAX_BYTES) break
                    }
                    val xml = String(baos.toByteArray(), Charsets.UTF_8)
                    if (isShared) {
                        val siRe = Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL)
                        val tRe = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
                        for (m in siRe.findAll(xml)) {
                            val parts = tRe.findAll(m.groupValues[1]).map { it.groupValues[1] }.toList()
                            shared.add(WebSearch.decodeEntities(parts.joinToString("")))
                        }
                    } else {
                        sheets.add(n to xml)
                    }
                }
                entry = zin.nextEntry
            }
            zin.close()
            if (sheets.isEmpty()) return null
            fun sheetNo(name: String): Int =
                Regex("""(\d+)\.xml$""").find(name)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val ordered = sheets.sortedBy { sheetNo(it.first) }
            val rowRe = Regex("<row[ >].*?</row>", RegexOption.DOT_MATCHES_ALL)
            val cellRe = Regex("<c(\\s[^>]*)?>(.*?)</c>|<c(\\s[^>]*)?/>", RegexOption.DOT_MATCHES_ALL)
            val colRe = Regex("r=\"([A-Z]+)\\d+\"")
            val typeRe = Regex("t=\"(\\w+)\"")
            val vRe = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
            val tRe = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
            val sb = StringBuilder()
            for ((name, xml) in ordered) {
                if (ordered.size > 1) sb.append("== ").append(name.substringAfterLast('/')).append(" ==\n")
                var rowCount = 0
                for (rowMatch in rowRe.findAll(xml)) {
                    if (rowCount >= 400) break
                    val rowXml = rowMatch.value
                    val cells = mutableMapOf<Int, String>()
                    var maxCol = -1
                    for (cm in cellRe.findAll(rowXml)) {
                        val attrs = cm.groupValues[1].ifEmpty { cm.groupValues[3] }
                        val inner = cm.groupValues[2]
                        val colLetters = colRe.find(attrs)?.groupValues?.get(1) ?: continue
                        var col = 0
                        for (ch in colLetters) col = col * 26 + (ch - 'A' + 1)
                        col -= 1
                        if (col < 0 || col > 200) continue
                        val type = typeRe.find(attrs)?.groupValues?.get(1).orEmpty()
                        val v = vRe.find(inner)?.groupValues?.get(1)
                        val value = when {
                            type == "s" && v != null -> shared.getOrNull(v.trim().toIntOrNull() ?: -1).orEmpty()
                            inner.contains("<is>") -> WebSearch.decodeEntities(
                                tRe.findAll(inner).joinToString("") { it.groupValues[1] }
                            )
                            v != null -> WebSearch.decodeEntities(v)
                            else -> ""
                        }
                        cells[col] = value
                        if (col > maxCol) maxCol = col
                    }
                    if (maxCol < 0) continue
                    sb.append((0..maxCol).joinToString(" | ") { cells[it] ?: "" }.trimEnd(' ', '|'))
                        .append("\n")
                    rowCount++
                }
            }
            sb.toString().takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    // ---- Photo OCR (v1.2.61): on-device ML Kit text recognition ----

    private suspend fun ocrImage(bytes: ByteArray): String {
        val bitmap = decodeSampledBitmap(bytes)
            ?: throw IllegalStateException("Gambar tidak bisa dibuka. Coba foto lain (JPG/PNG yang tajam).")
        try {
            val text = withContext(Dispatchers.Default) {
                suspendCancellableCoroutine<String> { cont ->
                    val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    try {
                        val image = InputImage.fromBitmap(bitmap, 0)
                        client.process(image)
                            .addOnSuccessListener { result ->
                                try { client.close() } catch (e: Exception) { }
                                if (cont.isActive) cont.resume(result.text)
                            }
                            .addOnFailureListener { e ->
                                try { client.close() } catch (ignored: Exception) { }
                                if (cont.isActive) cont.resumeWithException(e)
                            }
                    } catch (e: Exception) {
                        try { client.close() } catch (ignored: Exception) { }
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                }
            }
            if (text.isBlank()) {
                throw IllegalStateException("Teks tidak terbaca dari gambar. Foto harus tajam, tegak, dan cukup terang — coba jepret ulang lebih dekat.")
            }
            return "Teks dari foto (OCR):\n" + text
        } finally {
            try { bitmap.recycle() } catch (e: Exception) { }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1600 && bounds.outHeight / (sample * 2) >= 1600) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    // ---- PDF text-layer extraction (best effort) ----

    private fun extractPdf(bytes: ByteArray): String {
        // Work on a Latin-1 view so byte positions survive; streams are
        // decoded (FlateDecode via Inflater) and text-showing operators
        // are scanned for literal/hex strings.
        val doc = String(bytes, Charsets.ISO_8859_1)
        val out = StringBuilder()
        val streamRe = Regex("stream\r?\n")
        var pos = 0
        while (true) {
            val m = streamRe.find(doc, pos) ?: break
            val start = m.range.last + 1
            val end = doc.indexOf("endstream", start)
            if (end < 0) break
            val dictStart = doc.lastIndexOf("<<", m.range.first)
            val dict = if (dictStart >= 0) doc.substring(dictStart, m.range.first) else ""
            val rawBytes = doc.substring(start, end).toByteArray(Charsets.ISO_8859_1)
            var content: ByteArray? = rawBytes
            if (dict.contains("FlateDecode")) {
                content = try {
                    InflaterInputStream(ByteArrayInputStream(rawBytes)).use { ins ->
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = ins.read(buf)
                            if (n <= 0) break
                            baos.write(buf, 0, n)
                            if (baos.size() > 2_000_000) break
                        }
                        baos.toByteArray()
                    }
                } catch (e: Exception) {
                    null
                }
            }
            if (content != null) {
                val text = pdfContentText(String(content, Charsets.ISO_8859_1))
                if (text.isNotBlank()) {
                    if (out.isNotEmpty()) out.append("\n")
                    out.append(text)
                }
            }
            pos = end + 9
        }
        return out.toString()
    }

    private fun pdfContentText(content: String): String {
        val sb = StringBuilder()
        var i = 0
        var inArray = false
        while (i < content.length) {
            val c = content[i]
            when {
                c == '[' -> { inArray = true; i++ }
                c == ']' -> { inArray = false; i++ }
                c == '(' -> {
                    val (text, next) = readPdfLiteral(content, i)
                    sb.append(text)
                    i = next
                }
                c == '<' && i + 1 < content.length && content[i + 1] != '<' -> {
                    val end = content.indexOf('>', i + 1)
                    if (end < 0) break
                    sb.append(decodePdfHex(content.substring(i + 1, end)))
                    i = end + 1
                }
                c.isDigit() || (c == '-' && i + 1 < content.length && content[i + 1].isDigit()) -> {
                    // Kerning numbers inside a TJ array: large negative
                    // adjustments mark word gaps.
                    var j = i + 1
                    while (j < content.length && (content[j].isDigit() || content[j] == '.')) j++
                    if (inArray) {
                        val num = content.substring(i, j).toDoubleOrNull()
                        if (num != null && num < -180.0) sb.append(' ')
                    }
                    i = j
                }
                else -> {
                    // Text-showing operators end a run: add a space so
                    // adjacent Tj strings from different lines separate.
                    if ((content.startsWith("Tj", i) || content.startsWith("TJ", i) ||
                            content.startsWith("ET", i)) && sb.isNotEmpty() &&
                        !sb.last().isWhitespace()
                    ) {
                        sb.append(' ')
                    }
                    i++
                }
            }
        }
        return sb.toString()
    }

    /** Parses a PDF literal string starting at [start] ('('); returns the
     *  decoded text and the index just past the closing ')'. */
    private fun readPdfLiteral(s: String, start: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = start + 1
        var depth = 1
        while (i < s.length && depth > 0) {
            val c = s[i]
            when {
                c == '\\' && i + 1 < s.length -> {
                    val n = s[i + 1]
                    when (n) {
                        'n' -> { sb.append('\n'); i += 2 }
                        'r' -> { sb.append('\r'); i += 2 }
                        't' -> { sb.append('\t'); i += 2 }
                        'b' -> { sb.append('\b'); i += 2 }
                        'f' -> { sb.append('\u000C'); i += 2 }
                        '(', ')', '\\' -> { sb.append(n); i += 2 }
                        '\n' -> i += 2
                        '\r' -> { i += 2; if (i < s.length && s[i] == '\n') i++ }
                        in '0'..'7' -> {
                            var j = i + 1
                            var oct = ""
                            while (j < s.length && oct.length < 3 && s[j] in '0'..'7') {
                                oct += s[j]; j++
                            }
                            val v = oct.toIntOrNull(8)
                            if (v != null) sb.append(v.toChar())
                            i = j
                        }
                        else -> { sb.append(n); i += 2 }
                    }
                }
                c == '(' -> { depth++; sb.append(c); i++ }
                c == ')' -> { depth--; if (depth > 0) sb.append(c); i++ }
                else -> { sb.append(c); i++ }
            }
        }
        return Pair(sb.toString(), i)
    }

    private fun decodePdfHex(hexRaw: String): String {
        val hex = hexRaw.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
        if (hex.length < 2) return ""
        val bytes = ByteArray(hex.length / 2) { idx ->
            hex.substring(idx * 2, idx * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
        // UTF-16BE heuristic: BOM or frequent zero high-bytes.
        val utf16 = bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()
        val zeros = bytes.count { it == 0.toByte() }
        return if (utf16 || (bytes.size >= 4 && zeros * 3 >= bytes.size)) {
            try {
                String(bytes, Charsets.UTF_16BE).trim { it == '\uFEFF' || it.code == 0 }
            } catch (e: Exception) {
                String(bytes, Charsets.ISO_8859_1)
            }
        } else {
            String(bytes, Charsets.ISO_8859_1)
        }
    }

    // ---- question-focused excerpts ----

    private val STOPWORDS = setOf(
        "yang", "dan", "di", "ke", "dari", "untuk", "dengan", "adalah", "ini", "itu",
        "pada", "dalam", "tidak", "ada", "akan", "juga", "saya", "kamu", "dia", "apa",
        "bagaimana", "mengapa", "kapan", "dimana", "siapa", "berapa", "tolong",
        "the", "and", "of", "to", "a", "an", "is", "in", "on", "for"
    )

    /** Splits text into ~900-character chunks at paragraph boundaries. */
    fun chunks(text: String, chunkChars: Int = 900): List<String> {
        val paras = text.split(Regex("\n{2,}")).flatMap { p ->
            val t = p.trim()
            if (t.length <= chunkChars) listOf(t) else splitLong(t, chunkChars)
        }.filter { it.isNotBlank() }
        val out = mutableListOf<String>()
        var cur = StringBuilder()
        for (p in paras) {
            if (cur.isNotEmpty() && cur.length + p.length + 2 > chunkChars) {
                out.add(cur.toString())
                cur = StringBuilder()
            }
            if (cur.isNotEmpty()) cur.append("\n\n")
            cur.append(p)
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun splitLong(text: String, chunkChars: Int): List<String> {
        val out = mutableListOf<String>()
        var rest = text
        while (rest.length > chunkChars) {
            var cut = rest.lastIndexOf(". ", minOf(chunkChars, rest.length - 1))
            if (cut < chunkChars / 3) cut = chunkChars
            out.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotBlank()) out.add(rest)
        return out
    }

    /** Top-scoring chunks for a question, restored to document order. */
    fun relevantExcerpts(text: String, question: String, maxChars: Int = 4500): String {
        val all = chunks(text)
        if (all.isEmpty()) return ""
        val tokens = question.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .map { it.trim() }
            .filter { it.length >= 3 && it !in STOPWORDS }
            .distinct()
        if (tokens.isEmpty()) return takeChunks(all, maxChars)
        val scored = all.mapIndexed { idx, chunk ->
            val low = chunk.lowercase()
            var score = 0
            for (tok in tokens) {
                var from = 0
                while (true) {
                    val at = low.indexOf(tok, from)
                    if (at < 0) break
                    score++
                    from = at + tok.length
                }
            }
            Triple(idx, score, chunk)
        }
        val ranked = scored.filter { it.second > 0 }.sortedWith(
            compareByDescending<Triple<Int, Int, String>> { it.second }.thenBy { it.first }
        )
        if (ranked.isEmpty()) return takeChunks(all, maxChars)
        val picked = mutableListOf<Triple<Int, Int, String>>()
        var total = 0
        for (item in ranked) {
            if (total + item.third.length > maxChars && picked.isNotEmpty()) break
            picked.add(item)
            total += item.third.length + 6
        }
        return picked.sortedBy { it.first }.joinToString("\n\n---\n\n") { it.third }
    }

    /** Beginning + evenly spaced middle + end, for whole-document summaries. */
    fun sampleForSummary(text: String, maxChars: Int = 10000): String {
        if (text.length <= maxChars) return text
        val all = chunks(text)
        if (all.isEmpty()) return text.take(maxChars)
        val per = maxChars / 3
        val head = takeChunks(all, per)
        val tail = takeChunksLast(all, per)
        val midStart = (all.size / 2 - 2).coerceIn(0, all.size - 1)
        val mid = takeChunks(all.subList(midStart, all.size), per)
        return head + "\n\n---\n\n" + mid + "\n\n---\n\n" + tail
    }

    private fun takeChunks(all: List<String>, maxChars: Int): String {
        val sb = StringBuilder()
        for (c in all) {
            if (sb.isNotEmpty()) sb.append("\n\n")
            if (sb.length + c.length > maxChars) {
                sb.append(c.take((maxChars - sb.length).coerceAtLeast(0)))
                break
            }
            sb.append(c)
        }
        return sb.toString()
    }

    private fun takeChunksLast(all: List<String>, maxChars: Int): String {
        val sb = StringBuilder()
        for (c in all.asReversed()) {
            if (sb.isNotEmpty()) sb.insert(0, "\n\n")
            if (sb.length + c.length > maxChars) {
                sb.insert(0, c.takeLast((maxChars - sb.length).coerceAtLeast(0)))
                break
            }
            sb.insert(0, c)
        }
        return sb.toString()
    }
}
