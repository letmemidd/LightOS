package com.letmemidd.lightos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Recent agent task history (v1.2.60): prompts of tool tasks (web
 * search, multi-step chains, document questions, device commands run
 * through the tool pipeline) persisted newest-first (max 20) so they
 * can be re-run or loaded back into the command box for editing from
 * the Agen page. Recording has its own on/off switch in settings
 * ("Riwayat Tugas"); clearing is one tap in the task form.
 */
data class TaskHistoryEntry(
    val prompt: String,
    val kind: String,
    val atMillis: Long
)

object TaskHistory {

    const val MAX_ENTRIES = 20
    private const val KEY = "task_history_v1"

    fun load(ctx: Context): List<TaskHistoryEntry> {
        val raw = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<TaskHistoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val p = o.optString("p").trim()
                if (p.isEmpty()) continue
                out.add(TaskHistoryEntry(p, o.optString("k", "Perintah agen"), o.optLong("t", 0L)))
            }
            out.take(MAX_ENTRIES)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(ctx: Context, prompt: String, kind: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        val entries = load(ctx).filter { it.prompt != clean }.toMutableList()
        entries.add(0, TaskHistoryEntry(clean.take(300), kind, System.currentTimeMillis()))
        val capped = entries.take(MAX_ENTRIES)
        val arr = JSONArray()
        for (e in capped) {
            arr.put(JSONObject().put("p", e.prompt).put("k", e.kind).put("t", e.atMillis))
        }
        ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }
}
