package com.letmemidd.lightos

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Real on-device LLM via LiteRT-LM (Google AI Edge).
 *
 * Model: Gemma 4 E2B int4 (.litertlm, ±2,6 GB) downloaded at runtime from the
 * public litert-community Hugging Face mirror (Apache-2.0, ungated).
 * The model file is never bundled in the APK; the user downloads it from
 * Pengaturan › Asisten › Model Lokal.
 */
object LocalLlm {
    const val MODEL_URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    const val MODEL_FILE_NAME = "gemma-4-E2B-it.litertlm"

    private const val PREFS = "local_llm"
    private const val KEY_SIZE = "model_size"

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var conversationKey: String = ""

    fun modelFile(ctx: Context): File = File(File(ctx.filesDir, "models"), MODEL_FILE_NAME)

    private fun partFile(ctx: Context): File = File(File(ctx.filesDir, "models"), "$MODEL_FILE_NAME.part")

    fun isModelReady(ctx: Context): Boolean {
        val f = modelFile(ctx)
        if (!f.exists()) return false
        val expected = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_SIZE, -1L)
        return expected > 0 && f.length() == expected
    }

    fun isLoaded(): Boolean = engine != null

    /** Downloads the model file with progress (0..100). Returns true on success. */
    suspend fun downloadModel(ctx: Context, onProgress: (Int) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(ctx.filesDir, "models").apply { mkdirs() }
                val part = File(dir, "$MODEL_FILE_NAME.part")
                val conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                }
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(1024 * 256)
                        var done = 0L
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
                if (total > 0 && part.length() != total) {
                    part.delete()
                    return@withContext false
                }
                val finalFile = modelFile(ctx)
                if (part.renameTo(finalFile)) {
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putLong(KEY_SIZE, finalFile.length()).apply()
                    onProgress(100)
                    true
                } else {
                    part.delete()
                    false
                }
            } catch (e: Exception) {
                false
            }
        }

    /**
     * Generates a reply, streaming chunks to [onChunk]. Creates the engine on
     * first use and recreates the conversation whenever the system prompt or
     * sampler settings change. Throws on failure (caller shows an error).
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
        withContext(Dispatchers.IO) {
            val eng = ensureEngine(ctx)
            val key = systemInstruction + "|" + topK + "|" + topP + "|" + temperature
            if (conversation == null || conversationKey != key) {
                try {
                    conversation?.close()
                } catch (e: Exception) {
                }
                conversation = null
                conversationKey = ""
                conversation = eng.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(systemInstruction),
                        samplerConfig = SamplerConfig(
                            topK = topK,
                            topP = topP,
                            temperature = temperature
                        )
                    )
                )
                conversationKey = key
            }
            val conv = conversation ?: throw IllegalStateException("Conversation tidak tersedia")
            conv.sendMessageAsync(prompt).collect { msg -> onChunk(msg.toString()) }
        }
    }

    private fun ensureEngine(ctx: Context): Engine {
        engine?.let { return it }
        val config = EngineConfig(
            modelPath = modelFile(ctx).absolutePath,
            backend = Backend.CPU(),
            cacheDir = ctx.cacheDir.absolutePath
        )
        val eng = Engine(config)
        eng.initialize()
        engine = eng
        return eng
    }

    fun closeEngine() {
        try {
            conversation?.close()
        } catch (e: Exception) {
        }
        conversation = null
        conversationKey = ""
        try {
            engine?.close()
        } catch (e: Exception) {
        }
        engine = null
    }

    /** Deletes the downloaded model file(s) and its stored size (engine untouched). */
    fun deleteModelFile(ctx: Context) {
        try {
            modelFile(ctx).delete()
        } catch (e: Exception) {
        }
        try {
            partFile(ctx).delete()
        } catch (e: Exception) {
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_SIZE).apply()
    }
}
