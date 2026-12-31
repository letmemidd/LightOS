package com.letmemidd.lightos

import android.content.Context
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Own offline text-to-speech (v1.2.34): sherpa-onnx Piper Indonesian
 * (news_tts medium). Since sherpa-onnx v2 dropped espeak-ng, text is
 * phonemized by [IndonesianPhonemizer] below and handed to the engine
 * as phoneme codepoints. Model files are downloaded by the app into
 * filesDir/tts/; no platform/Google TTS engine is involved on this path.
 */
object OwnTts {
    private const val MODEL_NAME = "id_ID-news_tts-medium.onnx"
    private const val JSON_NAME = "id_ID-news_tts-medium.onnx.json"
    private const val TOKENS_NAME = "tokens.txt"
    private const val MODEL_SIZE = 62946438L
    private const val JSON_SIZE = 5050L
    private const val TOKENS_SIZE = 968L
    private const val BASE_URL =
        "https://huggingface.co/csukuangfj/vits-piper-id_ID-news_tts-medium/resolve/main/"

    private var tts: OfflineTts? = null
    private val lock = Any()

    fun dir(ctx: Context): File = File(ctx.filesDir, "tts").apply {
        if (!exists()) mkdirs()
    }

    private fun modelFile(ctx: Context) = File(dir(ctx), MODEL_NAME)
    private fun jsonFile(ctx: Context) = File(dir(ctx), JSON_NAME)
    private fun tokensFile(ctx: Context) = File(dir(ctx), TOKENS_NAME)

    fun isReady(ctx: Context): Boolean {
        val m = modelFile(ctx)
        val j = jsonFile(ctx)
        val t = tokensFile(ctx)
        return m.exists() && m.length() == MODEL_SIZE &&
            j.exists() && j.length() == JSON_SIZE &&
            t.exists() && t.length() == TOKENS_SIZE
    }

    suspend fun download(ctx: Context, onProgress: (Int) -> Unit) {
        withContext(Dispatchers.IO) {
            downloadOne(modelFile(ctx), BASE_URL + MODEL_NAME, MODEL_SIZE, onProgress, 0, 97)
            downloadOne(jsonFile(ctx), BASE_URL + JSON_NAME, JSON_SIZE, onProgress, 97, 99)
            downloadOne(tokensFile(ctx), BASE_URL + TOKENS_NAME, TOKENS_SIZE, onProgress, 99, 100)
            synchronized(lock) {
                try { tts?.release() } catch (_: Throwable) { }
                tts = null
            }
        }
    }

    private fun downloadOne(
        target: File,
        url: String,
        expected: Long,
        onProgress: (Int) -> Unit,
        from: Int,
        to: Int
    ) {
        if (target.exists() && target.length() == expected) {
            onProgress(to)
            return
        }
        val part = File(target.parentFile, target.name + ".part")
        if (part.exists()) part.delete()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 30000
            readTimeout = 120000
        }
        try {
            conn.inputStream.use { input ->
                FileOutputStream(part).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        total += n
                        val pct = (from + ((to - from) * total / expected).toInt())
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (part.length() != expected) {
            val got = part.length()
            part.delete()
            throw IllegalStateException(
                "Unduhan model TTS tidak lengkap ($got/$expected). Coba lagi."
            )
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            throw IllegalStateException("Gagal menyimpan model TTS.")
        }
        onProgress(to)
    }

    fun delete(ctx: Context) {
        synchronized(lock) {
            try { tts?.release() } catch (_: Throwable) { }
            tts = null
        }
        modelFile(ctx).delete()
        jsonFile(ctx).delete()
        tokensFile(ctx).delete()
    }

    private fun ensureTts(ctx: Context): OfflineTts {
        synchronized(lock) {
            tts?.let { return it }
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = modelFile(ctx).absolutePath,
                        tokens = tokensFile(ctx).absolutePath
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                ),
                maxNumSentences = 1
            )
            val t = OfflineTts(config = config)
            tts = t
            return t
        }
    }

    /**
     * Synthesizes [text] sentence by sentence and returns the
     * concatenated samples plus sample rate. Blocking; call on IO.
     */
    fun synthesize(ctx: Context, text: String, speed: Float): Pair<FloatArray, Int> {
        if (!isReady(ctx)) {
            throw IllegalStateException("Model TTS offline belum diunduh.")
        }
        val engine = ensureTts(ctx)
        val sentences = IndonesianPhonemizer.phonemize(text)
        val all = mutableListOf<Float>()
        var rate = engine.sampleRate()
        for ((plain, codes) in sentences) {
            val cfg = GenerationConfig(
                speed = speed,
                phonemeCodepoints = arrayOf(codes)
            )
            val audio = engine.generateWithConfig(plain, cfg)
            rate = audio.sampleRate
            for (s in audio.samples) all.add(s)
        }
        return FloatArray(all.size) { all[it] } to rate
    }
}

/**
 * Indonesian grapheme-to-phoneme converter for the Piper id model.
 * Emits eSpeak-style IPA phoneme strings (with ^/$ sentence markers
 * and spaces between words) matching the model's tokens.txt inventory.
 * Spelling is largely phonetic in Indonesian, so rule-based mapping
 * (ng->ŋ, ny->ɲ, kh->x, sy->ʃ, c->tʃ, j->dʒ, final e->e, other
 * non-final e->ə) plus number expansion covers everyday text;
 * loanwords and proper names may be approximated.
 */
object IndonesianPhonemizer {
    private val UNITS = listOf(
        "nol", "satu", "dua", "tiga", "empat",
        "lima", "enam", "tujuh", "delapan", "sembilan"
    )

    fun numWords(nIn: Long): String {
        var n = nIn
        if (n < 0) return "minus " + numWords(-n)
        if (n < 10) return UNITS[n.toInt()]
        if (n == 10L) return "sepuluh"
        if (n == 11L) return "sebelas"
        if (n < 20) return UNITS[(n - 10).toInt()] + " belas"
        if (n < 100) {
            val t = n / 10
            val r = n % 10
            return UNITS[t.toInt()] + " puluh" + if (r > 0) " " + UNITS[r.toInt()] else ""
        }
        if (n < 200) return "seratus" + if (n % 100 > 0) " " + numWords(n % 100) else ""
        if (n < 1000) {
            val h = n / 100
            val r = n % 100
            return UNITS[h.toInt()] + " ratus" + if (r > 0) " " + numWords(r) else ""
        }
        if (n < 2000) return "seribu" + if (n % 1000 > 0) " " + numWords(n % 1000) else ""
        if (n < 1000000) {
            val th = n / 1000
            val r = n % 1000
            return numWords(th) + " ribu" + if (r > 0) " " + numWords(r) else ""
        }
        if (n < 1000000000) {
            val m = n / 1000000
            val r = n % 1000000
            return numWords(m) + " juta" + if (r > 0) " " + numWords(r) else ""
        }
        if (n < 1000000000000L) {
            val m = n / 1000000000
            val r = n % 1000000000
            return numWords(m) + " miliar" + if (r > 0) " " + numWords(r) else ""
        }
        val t = n / 1000000000000L
        val r = n % 1000000000000L
        return numWords(t) + " triliun" + if (r > 0) " " + numWords(r) else ""
    }

    private fun expandNumbers(text: String): String {
        var t = text.replace("%", " persen")
        // Decimal comma: 3,14 -> tiga koma satu empat
        t = Regex("""(?<!\d)(\d+),(\d+)(?!\d)""").replace(t) { m ->
            val intPart = m.groupValues[1].toLongOrNull() ?: 0L
            val dec = m.groupValues[2]
            numWords(intPart) + " koma " + dec.map { UNITS[it - '0'] }.joinToString(" ")
        }
        // Thousand separators: 1.000.000 -> seratus... one million
        t = Regex("""(?<!\d)(\d{1,3}(?:\.\d{3})+)(?!\d)""").replace(t) { m ->
            numWords(m.groupValues[1].replace(".", "").toLongOrNull() ?: 0L)
        }
        // Plain integers
        t = Regex("""(?<!\d)(\d+)(?!\d)""").replace(t) { m ->
            val v = m.groupValues[1].toLongOrNull()
            if (v == null) {
                m.groupValues[1].map { UNITS[it - '0'] }.joinToString(" ")
            } else {
                numWords(v)
            }
        }
        return t
    }

    fun phonemizeWord(w: String): String {
        val sb = StringBuilder()
        var i = 0
        var prev: Char = ' '
        while (i < w.length) {
            val rest = w.substring(i)
            when {
                rest.startsWith("sch") -> { sb.append("ʃ"); i += 3 }
                rest.startsWith("ng") -> { sb.append("ŋ"); i += 2 }
                rest.startsWith("ny") -> { sb.append("ɲ"); i += 2 }
                rest.startsWith("kh") -> { sb.append("x"); i += 2 }
                rest.startsWith("sy") -> { sb.append("ʃ"); i += 2 }
                else -> {
                    val c = w[i]
                    if (c == prev && c.isLetter() && c !in "aeiou") {
                        i++
                        continue
                    }
                    when (c) {
                        'c' -> sb.append("tʃ")
                        'j' -> sb.append("dʒ")
                        'g' -> sb.append("ɡ")
                        'y' -> sb.append("j")
                        'q' -> sb.append("k")
                        'x' -> sb.append("ks")
                        'e' -> sb.append(if (i == w.length - 1) "e" else "ə")
                        else -> sb.append(c)
                    }
                    i++
                }
            }
            if (i > 0) prev = w[i - 1]
        }
        return sb.toString()
    }

    private fun phonemizeSentence(s: String, term: Char?): String {
        val out = StringBuilder("^")
        var first = true
        val tokenRegex = Regex("""[a-z']+|[.,:;?!()\u002d]""")
        for (m in tokenRegex.findAll(s)) {
            val tok = m.value
            val c0 = tok[0]
            if (c0.isLetter() || c0 == '\'') {
                if (!first) out.append(' ')
                out.append(phonemizeWord(tok))
                first = false
            } else {
                out.append(c0)
            }
        }
        if (term != null) out.append(term)
        out.append('$')
        return out.toString()
    }

    /**
     * Returns (plain sentence text, phoneme codepoints) pairs,
     * one per sentence, ready for GenerationConfig.phonemeCodepoints.
     */
    fun phonemize(text: String): List<Pair<String, IntArray>> {
        val expanded = expandNumbers(text.lowercase())
        val result = mutableListOf<Pair<String, IntArray>>()
        val cur = StringBuilder()
        fun flush(term: Char?) {
            val s = cur.toString().trim()
            if (s.isNotEmpty()) {
                val ph = phonemizeSentence(s, term)
                val codes = ph.codePoints().toArray()
                result.add(s to codes)
            }
            cur.setLength(0)
        }
        for (ch in expanded) {
            when (ch) {
                '.', '!', '?' -> flush(ch)
                '\n' -> flush(null)
                else -> cur.append(ch)
            }
        }
        flush(null)
        return result
    }
}
