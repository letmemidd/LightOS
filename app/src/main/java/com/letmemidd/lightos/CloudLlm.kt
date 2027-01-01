package com.letmemidd.lightos

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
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
 * lightos_prefs file (same keys the settings UI writes). Replies stream
 * over SSE (v1.2.51): delta chunks go to the caller's onChunk as they
 * arrive; providers that ignore stream=true and answer with a single
 * JSON body are handled by a fallback parse.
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
        val key = readApiKey(ctx)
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

    // ---- API key vault (v1.2.53): the key is stored AES/GCM-encrypted
    // with a key held by the Android Keystore, never as plaintext.
    // Format: "enc:v1:<base64 iv>:<base64 ciphertext>". Legacy plaintext
    // values (written by older builds) are still readable and migrate to
    // ciphertext on the next write. If the Keystore is unavailable the
    // write falls back to plaintext instead of losing the key. ----

    private const val VAULT_ALIAS = "lightos_api_key_v1"
    private const val VAULT_PREFIX = "enc:v1:"

    private fun vaultKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val existing = ks.getEntry(VAULT_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            VAULT_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    fun readApiKey(ctx: Context): String {
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("as_api_key", "") ?: ""
        if (!raw.startsWith(VAULT_PREFIX)) return raw.trim()
        return try {
            val parts = raw.removePrefix(VAULT_PREFIX).split(":")
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, vaultKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8).trim()
        } catch (t: Throwable) {
            // Unreadable (key rotated/invalidated): treat as not configured.
            ""
        }
    }

    fun writeApiKey(ctx: Context, key: String) {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (key.isBlank()) {
            prefs.edit().putString("as_api_key", "").apply()
            return
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, vaultKey())
            val ct = cipher.doFinal(key.toByteArray(Charsets.UTF_8))
            val stored = VAULT_PREFIX +
                Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(ct, Base64.NO_WRAP)
            prefs.edit().putString("as_api_key", stored).apply()
        } catch (t: Throwable) {
            prefs.edit().putString("as_api_key", key).apply()
        }
    }

    /** Returns the assistant reply text, or null on any failure. */
    suspend fun chat(
        cfg: Config,
        system: String,
        user: String,
        temperature: Double = 0.7,
        onChunk: (String) -> Unit = {}
    ): String? =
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
                    .put("stream", true)
                    .put("temperature", temperature.coerceIn(0.0, 2.0))
                    .toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val errText = conn.errorStream?.let { ins ->
                        BufferedReader(InputStreamReader(ins, Charsets.UTF_8)).use { it.readText() }
                    } ?: ""
                    Log.w("CloudLlm", "HTTP $code: " + errText.take(200))
                    lastErrorMsg = "HTTP " + code + " — periksa kunci API dan nama model"
                    return@withContext null
                }
                // SSE: emit delta.content chunks as they arrive so the UI
                // and panel render tokens immediately. Reasoning-only
                // deltas (reasoning_content) are intentionally not shown.
                val full = StringBuilder()
                val jsonFallback = StringBuilder()
                var sawData = false
                conn.inputStream.use { ins ->
                    val reader = BufferedReader(InputStreamReader(ins, Charsets.UTF_8))
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val l = line!!.trim()
                        if (l.isEmpty()) continue
                        if (l.startsWith("data:")) {
                            sawData = true
                            val payload = l.substring(5).trim()
                            if (payload == "[DONE]") break
                            try {
                                val obj = JSONObject(payload)
                                val deltaObj = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                                var deltaText = deltaObj?.optString("content") ?: ""
                                if (deltaText.isEmpty()) {
                                    val parts = deltaObj?.optJSONArray("content")
                                    if (parts != null) {
                                        deltaText = (0 until parts.length()).joinToString("") {
                                            parts.optJSONObject(it)?.optString("text") ?: ""
                                        }
                                    }
                                }
                                if (deltaText.isNotEmpty()) {
                                    full.append(deltaText)
                                    if (isActive) onChunk(deltaText)
                                }
                            } catch (e: Exception) {
                                // Non-JSON SSE event (keep-alive etc.): skip.
                            }
                        } else if (l.startsWith("event:") || l.startsWith(":")) {
                            continue
                        } else {
                            jsonFallback.append(l)
                        }
                    }
                }
                if (!sawData && jsonFallback.isNotEmpty()) {
                    // Provider ignored stream=true and sent one JSON body.
                    try {
                        val obj = JSONObject(jsonFallback.toString())
                        val content = obj.optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("message")?.optString("content")?.trim().orEmpty()
                        if (content.isNotEmpty()) {
                            full.append(content)
                            if (isActive) onChunk(content)
                        } else {
                            val errMsg = obj.optJSONObject("error")?.optString("message")?.trim().orEmpty()
                            if (errMsg.isNotEmpty()) lastErrorMsg = errMsg.take(160)
                        }
                    } catch (e: Exception) { }
                }
                val result = full.toString().trim()
                if (result.isEmpty()) null else result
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
