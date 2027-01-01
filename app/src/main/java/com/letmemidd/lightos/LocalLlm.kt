package com.letmemidd.lightos

import android.app.ActivityManager
import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** One downloadable on-device model (LiteRT-LM .litertlm from litert-community). */
data class LlmModel(
    val id: String,
    val name: String,
    val sizeLabel: String,
    val fileName: String,
    val url: String,
    val blurb: String
)

/**
 * Shared assistant-text helpers (v1.2.52): single source of truth for the
 * system prompt, sampler mapping, thinking-strip and lesson hygiene used
 * by both the in-app assistant page and the floating panel, which drifted
 * apart when they were implemented twice.
 */
fun buildAssistantSystemPrompt(
    name: String, role: String, style: String, humor: Boolean, emoji: Boolean,
    memory: Boolean, honest: Boolean, len: String, lessons: List<String>
): String {
    val sb = StringBuilder()
    sb.append("Kamu adalah ").append(name).append(", asisten pribadi di aplikasi LightOS.")
    if (role.isNotBlank()) sb.append(" Peranmu: ").append(role).append(".")
    sb.append(" Balas dalam Bahasa Indonesia yang natural, kecuali pengguna memakai bahasa lain.")
    when (style) {
        "formal" -> sb.append(" Gunakan gaya formal dan sopan.")
        "santai" -> sb.append(" Gunakan gaya santai seperti teman, tapi tetap jelas.")
        else -> sb.append(" Gunakan gaya hangat dan jelas.")
    }
    if (humor) sb.append(" Sesekali boleh bercanda ringan bila cocok.")
    if (emoji) sb.append(" Kamu boleh memakai emoji secukupnya.") else sb.append(" Jangan memakai emoji.")
    if (honest) sb.append(" Jika tidak tahu jawabannya, akui dengan jujur dan jangan mengarang.")
    when (len) {
        "singkat" -> sb.append(" Jawab ringkas: maksimal sekitar 2-3 kalimat, kecuali pengguna meminta panjang.")
        "panjang" -> sb.append(" Jawaban boleh panjang dan terperinci bila topiknya memang kompleks.")
    }
    if (memory && lessons.isNotEmpty()) {
        sb.append("\nHal berikut sudah kamu pelajari dari pengguna, anggap benar:")
        // Deduped, capped at 30 entries and ~1200 chars so a long lesson
        // list cannot silently eat the whole context budget.
        var budget = 1200
        var count = 0
        val seen = HashSet<String>()
        for (lesson in lessons) {
            if (count >= 30) break
            val clean = lesson.trim()
            if (clean.isEmpty() || !seen.add(clean.lowercase())) continue
            val item = "\n- " + clean
            if (item.length > budget) break
            sb.append(item)
            budget -= item.length
            count++
        }
    }
    return sb.toString()
}

fun samplerForTemp(temp: String): Triple<Int, Double, Double> = when (temp) {
    "rendah" -> Triple(20, 0.85, 0.3)
    "tinggi" -> Triple(60, 0.98, 1.1)
    else -> Triple(40, 0.95, 0.8)
}

/** Strips thinking traces: Gemma `<|channel>` segments and `<think>` blocks. */
fun stripModelThinking(text: String): String {
    var t = text
    if (t.contains("<think>")) {
        t = Regex("<think>.*?</think>", RegexOption.DOT_MATCHES_ALL).replace(t, "")
        val ti = t.indexOf("<think>")
        if (ti >= 0) t = t.substring(0, ti)
    }
    while (true) {
        val sIdx = t.indexOf("<|channel>")
        if (sIdx < 0) break
        val eIdx = t.indexOf("<|channel>", sIdx + 10)
        if (eIdx < 0) {
            t = t.substring(0, sIdx)
            break
        }
        t = t.removeRange(sIdx, eIdx + 10)
    }
    return t.trim()
}

/** Storage hygiene for lessons: trimmed, single-spaced, deduped, at most 200 chars each and 100 entries (newest kept). */
fun sanitizeLessons(list: List<String>): List<String> {
    val out = mutableListOf<String>()
    val seen = HashSet<String>()
    for (raw in list) {
        val t = raw.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) continue
        val capped = if (t.length > 200) t.substring(0, 197) + "…" else t
        if (seen.add(capped.lowercase())) out.add(capped)
    }
    return if (out.size > 100) out.takeLast(100) else out
}

/**
 * Real on-device LLM via LiteRT-LM (Google AI Edge).
 *
 * Models are never bundled in the APK; the user downloads the selected one
 * from Pengaturan › Asisten › Model Lokal. All files live in
 * filesDir/models/, one file per model id.
 */
object LocalLlm {
    val MODELS: List<LlmModel> = listOf(
        LlmModel(
            "qwen3_dyn", "Qwen3 0,6B Dinamis", "0,34 GB",
            "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            "Paling ringan & cepat"
        ),
        LlmModel(
            "qwen3_06", "Qwen3 0,6B", "0,6 GB",
            "Qwen3-0.6B.litertlm",
            "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
            "Ringan, multibahasa kuat"
        ),
        LlmModel(
            "gemma4_e2b", "Gemma 4 E2B", "2,6 GB",
            "gemma-4-E2B-it.litertlm",
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            "Seimbang, pintar"
        ),
        LlmModel(
            "gemma4_e2b_unc", "Gemma 4 E2B Uncensored", "2,55 GB",
            "gemma-4-E2B-it-Uncensored-MAX.litertlm",
            "https://huggingface.co/PeppX/gemma-4-e2b-uncensored-litertlm/resolve/main/gemma-4-E2B-it-Uncensored-MAX.litertlm",
            "Komunitas, tanpa penolakan"
        ),
        LlmModel(
            "gemma4_e2b_abl", "Gemma 4 E2B Abliterated", "2,56 GB",
            "Gemma-4-E2B-Abliterated.litertlm",
            "https://huggingface.co/DuoNeural/Gemma-4-Abliterated-LiteRT/resolve/main/Gemma-4-E2B-Abliterated.litertlm",
            "Komunitas, abliterated"
        ),
        LlmModel(
            "gemma4_e4b", "Gemma 4 E4B", "3,5 GB",
            "gemma-4-E4B-it.litertlm",
            "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
            "Terpintar, butuh RAM 6 GB+"
        ),
        LlmModel(
            "qwen3_17_dyn", "Qwen3 1,7B Dinamis", "0,98 GB",
            "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            "Lebih pintar dari 0,6B"
        ),
        LlmModel(
            "qwen25_15b", "Qwen2.5 1.5B", "1,6 GB",
            "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            "Seimbang, tanpa thinking"
        )
    )

    private const val PREFS = "local_llm"
    private const val KEY_SELECTED = "selected_model"
    private const val KEY_SIZE_PREFIX = "size_"
    const val DEFAULT_MODEL_ID = "gemma4_e2b"

    // Exact on-disk byte sizes of the catalog files (verified against the
    // Hugging Face repos). Used to reject truncated/wrong downloads before
    // the native engine ever opens them (a corrupt mmap crashes the process).
    private val EXPECTED_BYTES: Map<String, Long> = mapOf(
        "qwen3_dyn" to 343_490_560L,
        "qwen3_06" to 613_722_264L,
        "gemma4_e2b" to 2_481_831_936L,
        "gemma4_e2b_unc" to 2_550_041_824L,
        "gemma4_e2b_abl" to 2_556_215_296L,
        "gemma4_e4b" to 3_486_040_064L,
        "qwen3_17_dyn" to 977_184_032L,
        "qwen25_15b" to 1_597_922_856L
    )

    fun expectedBytes(model: LlmModel): Long = EXPECTED_BYTES[model.id] ?: 0L

    private var engine: Engine? = null
    private var loadedModelId: String = ""
    private var conversation: Conversation? = null
    private var conversationKey: String = ""
    private var injectedKey: String = ""
    // Serializes every native generation/close: the assistant page and the
    // floating panel share this singleton, and concurrent use of one
    // Conversation (or closing the engine mid-generation) can corrupt
    // native state. Estimated prompt chars of the live conversation, used
    // to reset it before the 2048-token KV cache overflows on long chats.
    private val genMutex = Mutex()
    private var conversationChars: Long = 0L
    // Set when a generation is cancelled mid-stream: LiteRT-LM 0.21.0 has
    // no Conversation.cancel(), so native generation may keep running and
    // its unseen output would pollute the next turn. The next generate()
    // restarts the conversation cleanly when this is set.
    private var conversationTainted = false

    fun modelById(id: String): LlmModel = MODELS.firstOrNull { it.id == id }
        ?: MODELS.first { it.id == DEFAULT_MODEL_ID }

    fun selectedModel(ctx: Context): LlmModel {
        val id = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED, DEFAULT_MODEL_ID) ?: DEFAULT_MODEL_ID
        return modelById(id)
    }

    fun selectModel(ctx: Context, id: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SELECTED, modelById(id).id).apply()
    }

    fun modelsDir(ctx: Context): File = File(ctx.filesDir, "models").apply { mkdirs() }

    fun modelFile(ctx: Context, model: LlmModel): File = File(modelsDir(ctx), model.fileName)

    fun isModelReady(ctx: Context, model: LlmModel): Boolean {
        val f = modelFile(ctx, model)
        if (!f.exists()) return false
        val len = f.length()
        val stored = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_SIZE_PREFIX + model.id, -1L)
        if (stored > 0) return len == stored
        val exp = expectedBytes(model)
        return exp > 0 && len == exp
    }

    fun isLoaded(): Boolean = engine != null

    // --- crash probe: stage markers flushed to disk around every native
    // call in the generation path. A native crash (SIGSEGV/SIGABRT) cannot be
    // caught in Java, but the last marker survives in filesDir and tells us
    // exactly which native call was executing when the process died. The
    // file is deleted after every successful generation. ---
    private fun probeFile(ctx: Context): File = File(ctx.filesDir, "llm_probe.log")

    fun probe(ctx: Context, stage: String) {
        try {
            FileOutputStream(probeFile(ctx), true).use { it.write((stage + "\n").toByteArray()) }
        } catch (t: Throwable) { }
    }

    fun lastProbeStage(ctx: Context): String? {
        return try {
            val f = probeFile(ctx)
            if (!f.exists()) return null
            f.readLines().map { it.trim() }.lastOrNull { it.isNotEmpty() }
        } catch (t: Throwable) { null }
    }

    fun clearProbe(ctx: Context) {
        try { probeFile(ctx).delete() } catch (t: Throwable) { }
    }

    /** Downloads the model file with progress (0..100). Returns true on success. */
    suspend fun downloadModel(ctx: Context, model: LlmModel, onProgress: (Int) -> Unit, onFailure: (String) -> Unit = {}): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val dir = modelsDir(ctx)
                val part = File(dir, model.fileName + ".part")
                val exp0 = expectedBytes(model)
                var existing = if (part.exists()) part.length() else 0L
                if (exp0 > 0 && existing == exp0) {
                    // A previous download finished but the app died before
                    // finalizing: adopt the complete .part as-is.
                    val finalFile0 = modelFile(ctx, model)
                    if (part.renameTo(finalFile0)) {
                        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                            .edit().putLong(KEY_SIZE_PREFIX + model.id, finalFile0.length()).apply()
                        clearProbe(ctx)
                        onProgress(100)
                        return@withContext true
                    }
                    existing = 0L
                }
                if (exp0 > 0 && existing > exp0) { part.delete(); existing = 0L }
                val resume = existing > 0 && exp0 > 0
                val conn = (URL(model.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                    if (resume) setRequestProperty("Range", "bytes=$existing-")
                }
                val code = conn.responseCode
                if (code != 200 && code != 206) {
                    // Never save an error page as a model: its small
                    // Content-Length would pass the "transferred == total"
                    // check below and later be opened by the native engine.
                    probe(ctx, "download HTTP error model=" + model.id + " code=" + code)
                    onFailure("Server mengembalikan HTTP " + code + ". Periksa internet lalu unduh lagi.")
                    conn.disconnect()
                    return@withContext false
                }
                val append = resume && code == 206
                if (resume && !append) existing = 0L
                val total = if (append) {
                    val remain = conn.contentLengthLong
                    if (remain > 0) existing + remain else exp0
                } else conn.contentLengthLong
                if (total > 0) onProgress(((existing * 100) / total).toInt().coerceIn(0, 100))
                conn.inputStream.use { input ->
                    (if (append) FileOutputStream(part, true) else part.outputStream()).use { out ->
                        val buf = ByteArray(1024 * 256)
                        var done = existing
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                onProgress(((done * 100) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
                conn.disconnect()
                val exp = expectedBytes(model)
                val got = part.length()
                if (total > 0 && got != total) {
                    probe(ctx, "download incomplete model=" + model.id + " got=" + got + " total=" + total + " exp=" + exp)
                    onFailure("Unduhan belum lengkap (" + (got / 1048576) + "/" + (total / 1048576) + " MB). Ketuk Unduh lagi untuk melanjutkan dari file sementara.")
                    return@withContext false
                }
                if (exp > 0 && got != exp) {
                    // Upstream file changed size since the catalog was
                    // pinned; the transfer is complete per the server
                    // Content-Length. Accept only small drift (a few MB) —
                    // a wildly different size means the wrong/truncated
                    // file, which must never reach the native engine.
                    val tol = maxOf(4_194_304L, exp / 1000)
                    if (total > 0 && got == total && kotlin.math.abs(got - exp) <= tol) {
                        probe(ctx, "download size drift accepted model=" + model.id + " got=" + got + " exp=" + exp)
                    } else {
                        probe(ctx, "download size mismatch model=" + model.id + " got=" + got + " exp=" + exp + " total=" + total)
                        onFailure("Ukuran file tidak cocok dengan katalog (" + got + " dari " + exp + " byte). Periksa internet lalu unduh lagi.")
                        if (got > exp) part.delete()
                        return@withContext false
                    }
                }
                val finalFile = modelFile(ctx, model)
                if (part.renameTo(finalFile)) {
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putLong(KEY_SIZE_PREFIX + model.id, finalFile.length()).apply()
                    clearProbe(ctx)
                    onProgress(100)
                    true
                } else {
                    probe(ctx, "download rename failed model=" + model.id)
                    onFailure("File selesai diunduh tetapi tidak bisa disimpan. Ketuk Unduh lagi untuk melanjutkan.")
                    false
                }
            } catch (e: Throwable) {
                probe(ctx, "download exception model=" + model.id + " " + (e.message ?: e.javaClass.simpleName))
                onFailure("Unduhan gagal: " + (e.message ?: e.javaClass.simpleName) + ". Ketuk Unduh lagi untuk melanjutkan.")
                false
            }
        }

    /**
     * Generates a reply with the selected model, streaming chunks to
     * [onChunk]. Creates the engine on first use (and recreates it when the
     * selected model changes) and recreates the conversation whenever the
     * system prompt or sampler settings change. Throws on failure.
     */
    suspend fun generate(
        ctx: Context,
        systemInstruction: String,
        topK: Int,
        topP: Double,
        temperature: Double,
        prompt: String,
        onChunk: (String) -> Unit
    ) {
        genMutex.withLock {
            generateLocked(ctx, systemInstruction, topK, topP, temperature, prompt, onChunk)
        }
    }

    private suspend fun generateLocked(
        ctx: Context,
        systemInstruction: String,
        topK: Int,
        topP: Double,
        temperature: Double,
        prompt: String,
        onChunk: (String) -> Unit
    ) {
        // Sampler experiment (v1.2.50): topK/topP/temperature (the
        // Kreativitas setting) are now passed to ConversationConfig —
        // guarded by a persisted attempt flag: if the process dies while
        // a sampler conversation is in use, the next launch disqualifies
        // the sampler permanently and falls back to engine defaults.
        // Java-level creation failures retry once without the sampler.
        withContext(Dispatchers.IO) {
            probe(ctx, "tahap: generate mulai")
            val model = selectedModel(ctx)
            val eng = ensureEngine(ctx, model)
            if (conversation != null && (conversationTainted || conversationChars > 5_500L)) {
                // Long chats grow the native context without bound and
                // eventually overflow the 2048-token KV cache. Start a
                // fresh conversation instead (persona re-injects). Same
                // restart after a cancelled generation (tainted), whose
                // unseen native output must not pollute the next turn.
                val wasTainted = conversationTainted
                try { conversation?.close() } catch (e: Throwable) { }
                conversation = null
                conversationKey = ""
                injectedKey = ""
                conversationChars = 0L
                conversationTainted = false
                probe(ctx, if (wasTainted) "tahap: conversation direset (generasi sebelumnya dibatalkan)" else "tahap: conversation direset (batas konteks perkiraan)")
            }
            // Sampler self-heal: a leftover attempt flag means the previous
            // process ended (a native crash cannot be caught in Java) while
            // a sampler-enabled conversation was in use — disqualify the
            // sampler permanently. Cleared after every successful send.
            val llmPrefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!llmPrefs.getBoolean("sampler_dead", false) && llmPrefs.getBoolean("sampler_attempt", false)) {
                llmPrefs.edit().putBoolean("sampler_attempt", false).putBoolean("sampler_dead", true).apply()
                probe(ctx, "sampler: percobaan sebelumnya tidak selesai (kemungkinan crash) — sampler dinonaktifkan permanen")
            }
            val useSampler = !llmPrefs.getBoolean("sampler_dead", false)
            val key = if (useSampler) {
                systemInstruction + "\n[sampler:" + topK + "," + topP + "," + temperature + "]"
            } else {
                systemInstruction
            }
            if (conversation == null || conversationKey != key) {
                try {
                    conversation?.close()
                } catch (e: Throwable) {
                }
                conversation = null
                conversationKey = ""
                // No system instruction and no explicit SamplerConfig on
                // create: both poison native paths on the target device
                // (sampler kills createConversation; a system prompt kills
                // the first send's prefill across CPU/GPU backends). Since
                // v1.2.26 the first send also carries NO injected system
                // text (see below): v1.2.25 still died before the first
                // token even with the injection (sysChars=339 userChars=2).
                probe(ctx, "tahap: sebelum createConversation(native) sampler=" + useSampler)
                if (useSampler) {
                    // Mark BEFORE the native call: if the process dies
                    // inside it, the flag survives on disk and the next
                    // launch disables the sampler for good (self-heal).
                    llmPrefs.edit().putBoolean("sampler_attempt", true).apply()
                }
                try {
                    // Thinking OFF (v1.2.30): with thinking enabled the
                    // model burned most of its budget (and wall-clock)
                    // generating reasoning the UI then stripped, leaving
                    // slow, odd final answers.
                    conversation = createConversationOnce(
                        eng,
                        if (useSampler) Triple(topK, topP, temperature) else null
                    )
                } catch (t: Throwable) {
                    if (!useSampler) {
                        conversation = null
                        conversationKey = ""
                        throw IllegalStateException("Percakapan model gagal dibuat: " + (t.message ?: t.javaClass.simpleName), t)
                    }
                    // Java-level failure with the sampler: disqualify it
                    // and retry once without so the user still gets served.
                    llmPrefs.edit().putBoolean("sampler_attempt", false).putBoolean("sampler_dead", true).apply()
                    probe(ctx, "sampler: createConversation DENGAN sampler gagal (" + (t.message ?: t.javaClass.simpleName) + ") — ulangi tanpa sampler")
                    try {
                        conversation = createConversationOnce(eng, null)
                    } catch (t2: Throwable) {
                        conversation = null
                        conversationKey = ""
                        throw IllegalStateException("Percakapan model gagal dibuat: " + (t2.message ?: t2.javaClass.simpleName), t2)
                    }
                }
                probe(ctx, "tahap: sesudah createConversation, sysChars=" + systemInstruction.length + " userChars=" + prompt.length)
                conversationKey = key
                injectedKey = ""
                conversationChars = 0L
            }
            val conv = conversation ?: throw IllegalStateException("Conversation tidak tersedia")
            // Language rung (v1.2.28): YNNPACK + blocking send works
            // (v1.2.27), but replies came back in English. A short
            // instruction prefix on the user prompt forces Indonesian
            // replies without re-attaching a system instruction (the
            // path that killed earlier builds). Persona/lessons stay
            // out for now; reintroduce once this rung is stable.
            // Memory rung (Fase 2, v1.2.36): persona + lessons from
            // the system prompt are injected at the head of the first
            // user message of each conversation. Attaching a system
            // instruction at create time proved fatal on this device in
            // every earlier backend, so the prompt head remains the
            // delivery path. The language prefix stays on every turn.
            // A changed lesson set changes conversationKey, so the next
            // message starts a fresh conversation with updated memory.
            val sysPart = systemInstruction.take(3500)
            val toSend = if (injectedKey != conversationKey && sysPart.isNotBlank()) {
                "Balas selalu dalam Bahasa Indonesia.\n\n" + sysPart + "\n\n" + prompt
            } else {
                "Balas selalu dalam Bahasa Indonesia.\n\n" + prompt
            }
            // Blocking send (v1.2.27): the async Flow path is removed.
            // v1.2.26 died inside sendMessageAsync before any chunk on a
            // 4-char prompt (fresh cache, KV 1024, prompt only), so the
            // Flow/callback machinery is bypassed entirely. Replies
            // arrive whole instead of streamed on this rung.
            // Streaming restored on YNNPACK (v1.2.30) via
            // sendMessageStream: first tokens appear immediately instead
            // of waiting for the whole blocking reply.
            probe(ctx, "tahap: sebelum sendMessageStream len=" + toSend.length)
            var prevText = ""
            var streamedAny = false
            try {
                conv.sendMessageStream(toSend).collect { msg ->
                    val t = msg.toString()
                    if (!streamedAny && t.isNotEmpty()) {
                        streamedAny = true
                        probe(ctx, "tahap: token pertama keluar (stream)")
                    }
                    // Emissions may be cumulative or per-chunk deltas
                    // depending on backend; emit only the new suffix when
                    // cumulative, the chunk itself otherwise.
                    val delta = if (t.startsWith(prevText)) t.drop(prevText.length) else t
                    prevText = t
                    if (delta.isNotEmpty()) onChunk(delta)
                }
            } catch (e: CancellationException) {
                // No native cancel in 0.21.0: generation may continue in
                // the background. Taint the conversation so the next send
                // restarts it cleanly (see conversationTainted).
                conversationTainted = true
                throw e
            }
            // Mark persona injected only after a successful send: if the
            // first send dies, the next attempt must re-inject it.
            injectedKey = conversationKey
            conversationChars += toSend.length
            // Generation succeeded: the sampler (if attempted) is proven
            // safe for this conversation — clear the attempt flag.
            llmPrefs.edit().putBoolean("sampler_attempt", false).apply()
            probe(ctx, "tahap: sendMessageStream selesai")
            clearProbe(ctx)
        }
    }

    private fun createConversationOnce(eng: Engine, sampler: Triple<Int, Double, Double>?): Conversation {
        // Thinking OFF (v1.2.30) in both variants.
        val thinking = ThinkingConfig(enableThinking = false)
        return if (sampler == null) {
            eng.createConversation(ConversationConfig(thinkingConfig = thinking))
        } else {
            eng.createConversation(
                ConversationConfig(
                    samplerConfig = SamplerConfig(
                        topK = sampler.first.coerceAtLeast(1),
                        topP = sampler.second.coerceIn(0.0, 1.0),
                        temperature = sampler.third.coerceAtLeast(0.0)
                    ),
                    thinkingConfig = thinking
                )
            )
        }
    }

    private fun ensureEngine(ctx: Context, model: LlmModel): Engine {
        if (engine != null && loadedModelId == model.id) return engine!!
        closeEngineLocked()
        val file = modelFile(ctx, model)
        val exp = expectedBytes(model)
        val storedLen = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_SIZE_PREFIX + model.id, -1L)
        val sizeOk = file.length() == storedLen || (exp > 0 && file.length() == exp)
        if (!file.exists() || file.length() == 0L || !sizeOk) {
            throw IllegalStateException("File model tidak lengkap atau rusak. Hapus lalu unduh ulang di Pengaturan > Asisten.")
        }
        checkRam(ctx, model)
        // Fresh cache dir per model+backend: the shared cacheDir root was
        // reused across CPU/GPU builds and model switches and may hold
        // stale compiled artifacts left by crashed runs (suspect since
        // the GPU trial). A versioned subdir starts clean.
        val engineCache = File(ctx.cacheDir, "llm_cache_" + model.id + "_cpu4_v30")
        if (!engineCache.exists()) engineCache.mkdirs()
        val config = EngineConfig(
            modelPath = file.absolutePath,
            backend = Backend.CPU(threadCount = 4),
            cacheDir = engineCache.absolutePath,
            maxNumTokens = 2048
        )
        var eng: Engine? = null
        try {
            probe(ctx, "tahap: sebelum Engine() backend CPU-4thread KV2048 YNNPACK")
            eng = Engine(config)
            probe(ctx, "tahap: sesudah Engine(), sebelum initialize()")
            eng.initialize()
            probe(ctx, "tahap: sesudah initialize(), sebelum createConversation")
        } catch (t: Throwable) {
            try { eng?.close() } catch (_: Throwable) { }
            throw IllegalStateException("Model gagal dimuat (" + (t.message ?: t.javaClass.simpleName) + "). Coba model yang lebih kecil, atau hapus lalu unduh ulang.", t)
        }
        val ready = eng ?: throw IllegalStateException("Model gagal dimuat.")
        engine = ready
        loadedModelId = model.id
        return ready
    }

    private fun checkRam(ctx: Context, model: LlmModel) {
        val required = when (model.id) {
            "gemma4_e4b" -> 6_500_000_000L
            "gemma4_e2b", "gemma4_e2b_unc", "gemma4_e2b_abl" -> 4_500_000_000L
            "qwen3_06" -> 2_500_000_000L
            else -> 1_800_000_000L
        }
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        if (mi.totalMem > 0 && mi.totalMem < required) {
            throw IllegalStateException("RAM perangkat tidak cukup untuk " + model.name + ". Pakai model yang lebih kecil (disarankan Qwen3 0,6B Dinamis).")
        }
    }

    /** Clears the model-side conversation context (engine stays loaded). */
    suspend fun resetConversation() {
        genMutex.withLock { resetConversationLocked() }
    }

    private fun resetConversationLocked() {
        try {
            conversation?.close()
        } catch (e: Throwable) {
        }
        conversation = null
        conversationKey = ""
        injectedKey = ""
        conversationChars = 0L
        conversationTainted = false
    }

    suspend fun closeEngine() {
        genMutex.withLock { closeEngineLocked() }
    }

    private fun closeEngineLocked() {
        try {
            conversation?.close()
        } catch (e: Throwable) {
        }
        conversation = null
        conversationKey = ""
        injectedKey = ""
        conversationChars = 0L
        conversationTainted = false
        try {
            engine?.close()
        } catch (e: Throwable) {
        }
        engine = null
        loadedModelId = ""
    }

    /** Deletes one model's downloaded file(s) and its stored size (engine untouched). */
    fun deleteModelFile(ctx: Context, model: LlmModel) {
        try {
            modelFile(ctx, model).delete()
        } catch (e: Throwable) {
        }
        try {
            File(modelsDir(ctx), model.fileName + ".part").delete()
        } catch (e: Throwable) {
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_SIZE_PREFIX + model.id).apply()
    }
}
