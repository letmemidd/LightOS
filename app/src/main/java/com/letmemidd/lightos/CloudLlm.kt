package com.letmemidd.lightos

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fase 6 (v1.2.40): OpenAI-compatible cloud chat client.
 *
 * Used when the user picks "API Eksternal" as the answer source, or as
 * an automatic fallback when the local model fails/refuses and the
 * "Otomatis ke Cloud" toggle is on. Config lives in the shared
 * lightos_prefs file (same keys the settings UI writes). No streaming:
 * the full JSON reply is awaited, which is fine for a fallback path.
 */
object CloudLlm {

    data class Preset(
        val id: String,
        val label: String,
        val base: String,
        val defaultModel: String,
        val models: List<String> = emptyList()
    )

    val PRESETS: List<Preset> = listOf(
        Preset(
            "openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini",
            listOf(
                "openai/gpt-4o-mini", "openai/gpt-4o", "anthropic/claude-3.5-sonnet",
                "google/gemini-2.0-flash-001", "deepseek/deepseek-chat",
                "meta-llama/llama-3.3-70b-instruct"
            )
        ),
        Preset(
            "openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini",
            listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1")
        ),
        Preset(
            "gemini", "Google Gemini (AI Studio)", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash",
            listOf("gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-1.5-flash", "gemini-1.5-pro")
        ),
        Preset(
            "deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat",
            listOf("deepseek-chat", "deepseek-reasoner")
        ),
        Preset(
            "groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile",
            listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "qwen-qwq-32b", "deepseek-r1-distill-llama-70b")
        ),
        Preset(
            "nvidia", "NVIDIA NIM", "https://integrate.api.nvidia.com/v1", "meta/llama-3.3-70b-instruct",
            listOf(
                "meta/llama-3.3-70b-instruct", "meta/llama-3.1-8b-instruct",
                "moonshotai/kimi-k3.1-pro", "microsoft/phi-4",
                "google/gemma-3-27b-it", "qwen/qwen2.5-32b-instruct"
            )
        ),
        Preset("custom", "Kustom (URL sendiri)", "", "")
    )

    @Volatile
    private var lastErrorMsg: String? = null

    /** Human-readable hint from the most recent failed [chat] call. */
    fun lastError(): String? = lastErrorMsg

    data class Config(
        val enabled: Boolean,
        val auto: Boolean,
        val base: String,
        val apiKey: String,
        val model: String
    )

    private const val PREFS_NAME = "lightos_prefs"

    fun preset(id: String): Preset = PRESETS.firstOrNull { it.id == id } ?: PRESETS[0]

    fun load(ctx: Context): Config {
        val p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val source = p.getString("as_source", "lokal") ?: "lokal"
        val auto = p.getBoolean("cloud_auto", true)
        val preset = preset(p.getString("cloud_preset", "openrouter") ?: "openrouter")
        val customBase = p.getString("cloud_base_custom", "") ?: ""
        val base = if (preset.id == "custom") customBase else preset.base
        val modelPref = (p.getString("cloud_model", "") ?: "").trim()
        val model = modelPref.ifBlank { preset.defaultModel }
        val key = (p.getString("as_api_key", "") ?: "").trim()
        return Config(
            enabled = source == "api" || auto,
            auto = auto,
            base = base.trim(),
            apiKey = key,
            model = model.trim()
        )
    }

    fun usable(cfg: Config): Boolean =
        cfg.enabled && cfg.base.isNotBlank() && cfg.apiKey.isNotBlank() && cfg.model.isNotBlank()

    /** Returns the assistant reply text, or null on any failure. */
    suspend fun chat(cfg: Config, system: String, user: String, temperature: Double = 0.7): String? =
        withContext(Dispatchers.IO) {
            lastErrorMsg = null
            try {
                val url = URL(cfg.base.trimEnd('/') + "/chat/completions")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 90_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer " + cfg.apiKey)
                }
                val msgs = JSONArray()
                if (system.isNotBlank()) {
                    msgs.put(JSONObject().put("role", "system").put("content", system))
                }
                msgs.put(JSONObject().put("role", "user").put("content", user))
                val body = JSONObject()
                    .put("model", cfg.model)
                    .put("messages", msgs)
                    .put("stream", false)
                    .put("temperature", temperature.coerceIn(0.0, 2.0))
                    .toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.let { ins ->
                    BufferedReader(InputStreamReader(ins, Charsets.UTF_8)).use { it.readText() }
                } ?: return@withContext null
                if (code !in 200..299) {
                    Log.w("CloudLlm", "HTTP $code: " + text.take(200))
                    lastErrorMsg = "HTTP " + code + " — periksa kunci API dan nama model"
                    return@withContext null
                }
                val content = JSONObject(text)
                    .optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optString("content")?.trim()
                if (content.isNullOrEmpty()) null else content
            } catch (e: Exception) {
                Log.w("CloudLlm", "chat failed: " + e.message)
                lastErrorMsg = if (e is java.net.SocketTimeoutException) {
                    "Timeout — jaringan lambat atau server sangat sibuk"
                } else {
                    (e.message ?: e.javaClass.simpleName)
                }
                null
            }
        }
}
