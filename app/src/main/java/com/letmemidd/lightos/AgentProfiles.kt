package com.letmemidd.lightos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-agent task profiles (v1.2.59): each agent ships with a default
 * task bundle matched to its role, and the user can add their own
 * named multi-step tasks per agent. Defaults are code-defined (always
 * available); customs persist as JSON in lightos_prefs under
 * "agent_tasks_<agentId>" and survive restarts. [plannerHint] steers
 * the AI task planner toward the agent's specialty when a free-form
 * goal has no explicit steps.
 */
data class AgentTaskPreset(
    val id: String,
    val title: String,
    val steps: List<String>
)

data class AgentCustomTask(
    val id: String,
    val name: String,
    val steps: List<String>
)

object AgentProfiles {

    const val MAX_CUSTOM_TASKS = 8
    const val MAX_STEPS_PER_TASK = 6

    fun defaults(agentId: String): List<AgentTaskPreset> = when (agentId) {
        "hermes" -> listOf(
            AgentTaskPreset(
                "briefing", "Briefing hari ini",
                listOf("jadwal hari ini", "baca notifikasi", "ringkas hasil sebelumnya")
            ),
            AgentTaskPreset(
                "riset", "Riset web terkini",
                listOf("cari di web berita terbaru Indonesia", "ringkas hasil sebelumnya")
            ),
            AgentTaskPreset(
                "hitungcatat", "Hitung & catat",
                listOf("hitung 1250 * 48", "catat hasilnya")
            ),
            AgentTaskPreset(
                "ringkasdok", "Ringkas dokumen",
                listOf("ringkas dokumen")
            )
        )
        "openbot" -> listOf(
            AgentTaskPreset(
                "status", "Status perangkat",
                listOf("jam berapa sekarang", "baterai berapa")
            ),
            AgentTaskPreset(
                "sentertimer", "Senter + timer",
                listOf("nyalakan senter", "timer 5 menit")
            ),
            AgentTaskPreset(
                "notif", "Notifikasi terbaru",
                listOf("baca notifikasi", "ringkas hasil sebelumnya")
            ),
            AgentTaskPreset(
                "panel", "Panel melayang",
                listOf("tampilkan bola ai")
            )
        )
        else -> listOf( // openclaw
            AgentTaskPreset(
                "layar", "Baca & ringkas layar",
                listOf("baca layar", "ringkas hasil sebelumnya")
            ),
            AgentTaskPreset(
                "sentertimer", "Senter + timer",
                listOf("nyalakan senter", "timer 5 menit")
            ),
            AgentTaskPreset(
                "panel", "Tampilkan panel AI",
                listOf("tampilkan bola ai")
            ),
            AgentTaskPreset(
                "pengaturan", "Buka Pengaturan",
                listOf("buka pengaturan")
            )
        )
    }

    /** Tailored planning bias for AI-generated plans, per agent role. */
    fun plannerHint(agentId: String?): String? = when (agentId) {
        "openclaw" -> "Profil agen OpenClaw (operator perangkat): prioritaskan langkah eksekusi perangkat yang jelas " +
            "(baca layar, buka aplikasi, senter, timer, alarm, bola AI, kembali/beranda). " +
            "Hindari langkah riset web kecuali tujuan memintanya."
        "hermes" -> "Profil agen Hermes Agent (perencana/penalar): prioritaskan langkah pengamatan dan riset teks " +
            "(baca layar, baca notifikasi, jadwal/kalender, cari di web, dokumen, hitung), " +
            "ringkas hasil sebelumnya, dan catat hasilnya. Susun langkah sebagai alur briefing/laporan yang masuk akal."
        "openbot" -> "Profil agen OpenBot (pengendali perangkat): prioritaskan kontrol cepat dan pendek " +
            "(senter, timer, alarm, jam, baterai, baca notifikasi, bola AI, kembali/beranda). " +
            "Maksimalkan 4 langkah; hindari langkah panjang atau riset kecuali diminta."
        else -> null
    }

    // ---- capability locks (v1.2.60): default unlocked; a locked kind
    // is refused in AgentCore.execute and hidden from AI plans.
    // Kinds: "layar" (screen actions), "web" (web research), "kirim" (draft replies).

    fun isLocked(ctx: Context, agentId: String?, kind: String): Boolean {
        if (agentId.isNullOrBlank()) return false
        return prefs(ctx).getBoolean("agent_lock_" + agentId + "_" + kind, false)
    }

    fun setLocked(ctx: Context, agentId: String, kind: String, locked: Boolean) {
        prefs(ctx).edit().putBoolean("agent_lock_" + agentId + "_" + kind, locked).apply()
    }

    fun lockNotes(ctx: Context, agentId: String?): String {
        if (agentId.isNullOrBlank()) return ""
        val locked = listOf(
            "web" to "riset web",
            "layar" to "aksi layar (baca/ketuk/ketik)",
            "kirim" to "draf balasan"
        ).filter { isLocked(ctx, agentId, it.first) }.map { it.second }
        return if (locked.isEmpty()) ""
        else "LARANGAN profil agen ini: jangan buat langkah " + locked.joinToString(", ") + "."
    }

    // ---- custom tasks persistence ----

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)

    fun loadCustom(ctx: Context, agentId: String): List<AgentCustomTask> {
        val raw = prefs(ctx).getString("agent_tasks_" + agentId, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<AgentCustomTask>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                val steps = (0 until stepsArr.length()).map { stepsArr.optString(it).trim() }
                    .filter { it.isNotEmpty() }.take(MAX_STEPS_PER_TASK)
                if (name.isEmpty() || steps.isEmpty()) continue
                out.add(AgentCustomTask(obj.optString("id", "custom_$i"), name, steps))
            }
            out.take(MAX_CUSTOM_TASKS)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveCustom(ctx: Context, agentId: String, tasks: List<AgentCustomTask>) {
        val arr = JSONArray()
        for (t in tasks) {
            val stepsArr = JSONArray()
            for (s in t.steps) stepsArr.put(s)
            arr.put(JSONObject().put("id", t.id).put("name", t.name).put("steps", stepsArr))
        }
        prefs(ctx).edit().putString("agent_tasks_" + agentId, arr.toString()).apply()
    }

    fun addCustom(ctx: Context, agentId: String, name: String, steps: List<String>): List<AgentCustomTask> {
        val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_STEPS_PER_TASK)
        val cleanName = name.trim().ifBlank { cleanSteps.firstOrNull()?.take(28).orEmpty() }
        if (cleanName.isEmpty() || cleanSteps.isEmpty()) return loadCustom(ctx, agentId)
        val current = loadCustom(ctx, agentId).toMutableList()
        current.add(
            AgentCustomTask(
                "custom_" + System.currentTimeMillis().toString(36),
                cleanName.take(48),
                cleanSteps
            )
        )
        val capped = current.takeLast(MAX_CUSTOM_TASKS)
        saveCustom(ctx, agentId, capped)
        return capped
    }

    fun deleteCustom(ctx: Context, agentId: String, taskId: String): List<AgentCustomTask> {
        val kept = loadCustom(ctx, agentId).filter { it.id != taskId }
        saveCustom(ctx, agentId, kept)
        return kept
    }
}
