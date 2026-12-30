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
        )
    )

    private const val PREFS = "local_llm"
    private const val KEY_SELECTED = "selected_model"
    private const val KEY_SIZE_PREFIX = "size_"
    const val DEFAULT_MODEL_ID = "gemma4_e2b"

    private var engine: Engine? = null
    private var loadedModelId: String = ""
    private var conversation: Conversation? = null
    private var conversationKey: String = ""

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
        val expected = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_SIZE_PREFIX + model.id, -1L)
        return expected > 0 && f.length() == expected
    }

    fun isLoaded(): Boolean = engine != null

    /** Downloads the model file with progress (0..100). Returns true on success. */
    suspend fun downloadModel(ctx: Context, model: LlmModel, onProgress: (Int) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val dir = modelsDir(ctx)
                val part = File(dir, model.fileName + ".part")
                val conn = (URL(model.url).openConnection() as HttpURLConnection).apply {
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
                val finalFile = modelFile(ctx, model)
                if (part.renameTo(finalFile)) {
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putLong(KEY_SIZE_PREFIX + model.id, finalFile.length()).apply()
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
        withContext(Dispatchers.IO) {
            val model = selectedModel(ctx)
            val eng = ensureEngine(ctx, model)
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

    private fun ensureEngine(ctx: Context, model: LlmModel): Engine {
        if (engine != null && loadedModelId == model.id) return engine!!
        closeEngine()
        val config = EngineConfig(
            modelPath = modelFile(ctx, model).absolutePath,
            backend = Backend.CPU(),
            cacheDir = ctx.cacheDir.absolutePath
        )
        val eng = Engine(config)
        eng.initialize()
        engine = eng
        loadedModelId = model.id
        return eng
    }

    /** Clears the model-side conversation context (engine stays loaded). */
    fun resetConversation() {
        try {
            conversation?.close()
        } catch (e: Exception) {
        }
        conversation = null
        conversationKey = ""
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
        loadedModelId = ""
    }

    /** Deletes one model's downloaded file(s) and its stored size (engine untouched). */
    fun deleteModelFile(ctx: Context, model: LlmModel) {
        try {
            modelFile(ctx, model).delete()
        } catch (e: Exception) {
        }
        try {
            File(modelsDir(ctx), model.fileName + ".part").delete()
        } catch (e: Exception) {
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_SIZE_PREFIX + model.id).apply()
    }
}
