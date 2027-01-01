package com.letmemidd.lightos

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * Multi-step task runner (v1.2.58): turns one user instruction into an
 * ordered list of steps and executes them in sequence — reading screen
 * or notifications, looking at the calendar or the web, calculating,
 * noting things down — feeding each result into the next step and into
 * a final synthesized answer. Steps come from explicit separators
 * ("langkah A lalu B kemudian C", numbered/bulleted lines) or, when the
 * goal has no explicit steps, from an AI-written plan restricted to
 * commands this engine can actually run. Confirmation-gated actions
 * (sending a reply, tapping the screen) stop the task and wait for the
 * user's "ya"/"kirim", exactly like single commands. A maximum of
 * [MAX_STEPS] steps bounds every run, and cancelling the caller's job
 * stops the chain between steps.
 */
/** AI answering callback supplied by the UI (local model or cloud). */
typealias AiAnswer = suspend (String) -> String?

object AgentTasks {

    const val MAX_STEPS = 6

    private val PREFIXES = listOf(
        "kerjakan bertahap:", "jalankan bertahap:", "tugas bertahap:",
        "kerjakan langkah demi langkah:", "langkah demi langkah:",
        "kerjakan tugas ini:", "kerjakan tugas:", "selesaikan tugas ini:",
        "selesaikan tugas:", "kerjakan:", "jalankan tugas:"
    )

    /** The goal with any task prefix stripped, or null when [raw] has none. */
    fun taskGoalOrNull(raw: String): String? {
        val t = raw.trim()
        val low = t.lowercase()
        for (p in PREFIXES) {
            if (low.startsWith(p)) {
                val goal = t.substring(p.length).trim()
                return goal.ifEmpty { null }
            }
        }
        return null
    }

    /**
     * Splits a goal into ordered steps: numbered/bulleted lines first,
     * then the conjunction separators ("lalu", "kemudian", …) and ";".
     */
    fun splitSteps(raw: String): List<String> {
        val goal = taskGoalOrNull(raw) ?: raw.trim()
        val lines = goal.lines().map { cleanStep(it) }.filter { it.isNotBlank() }
        if (lines.size >= 2) return lines.take(MAX_STEPS + 2)
        var parts = listOf(goal)
        for (sep in listOf(";", " lalu ", " kemudian ", " setelah itu ", " habis itu ", " terus ", " lanjut ")) {
            parts = parts.flatMap { it.split(sep) }
        }
        return parts.map { cleanStep(it) }.filter { it.length >= 3 }.take(MAX_STEPS + 2)
    }

    private fun cleanStep(s: String): String {
        var t = s.trim().trim('.', ',', '!', '•', '-', '–', '—')
        t = Regex("""^\d+[.)]\s*""").replace(t, "")
        t = Regex("""^[•\-–—]\s*""").replace(t, "")
        // Leading conjunctions/connectors left over after a split.
        for (p in listOf("lalu ", "kemudian ", "terus ", "habis itu ", "setelah itu ", "lanjut ", "dan ")) {
            if (t.lowercase().startsWith(p)) t = t.substring(p.length).trim()
        }
        return t.trim()
    }

    fun isSummaryStep(step: String): Boolean {
        val s = step.lowercase()
        return s.startsWith("ringkas") || s.startsWith("rangkum") ||
            s.startsWith("simpulkan") || s.contains("buatkan ringkasan") ||
            s.contains("buat ringkasan") || s.contains("susun ringkasan") ||
            s.startsWith("ringkasan") || s.startsWith("rangkuman")
    }

    fun isSaveResultStep(step: String): Boolean {
        val s = step.lowercase()
        val verb = s.startsWith("catat") || s.startsWith("simpan") || s.startsWith("tulis")
        if (!verb) return false
        val refs = listOf(
            "hasilnya", "hasil tersebut", "hasil ringkasan", "hasil rangkuman",
            "ringkasannya", "rangkumannya", "outputnya", "yang tadi", "hasil sebelumnya"
        )
        if (refs.any { s.contains(it) }) return true
        // Short generic forms: "catat hasil", "simpan ringkasan ini".
        return s.length < 42 && (s.contains("hasil") || s.contains("ringkasan") || s.contains("rangkuman"))
    }

    private fun looksFailed(result: String): Boolean {
        val s = result.lowercase()
        return listOf(
            "tidak bisa", "gagal", "tidak ditemukan", "tidak tersedia",
            "belum aktif", "belum ada notifikasi", "tidak menyediakan"
        ).any { s.contains(it) }
    }

    /**
     * Runs a whole task. [onProgress] receives a rendered checklist each
     * time a step starts/finishes; the return value is the final answer
     * text for the conversation. [navigate] handles in-app page jumps
     * requested by steps (pengaturan/asisten).
     */
    suspend fun run(
        ctx: Context,
        rawGoal: String,
        navigate: (String) -> Unit,
        aiAnswer: AiAnswer?,
        documentText: String?,
        openBareApp: ((String) -> String?)?,
        onProgress: (suspend (String) -> Unit)?,
        plannerHint: String? = null,
        agentId: String? = null,
        depth: Int = 0
    ): String {
        val goal = (taskGoalOrNull(rawGoal) ?: rawGoal).trim()
        var steps = splitSteps(goal)
        val results = mutableListOf<Pair<String, String>>()
        val states = mutableListOf<String>() // "selesai", "gagal", "menunggu konfirmasi", "dilewati"

        suspend fun progress(current: Int) {
            val cb = onProgress ?: return
            val sb = StringBuilder()
            sb.append("Mengerjakan tugas:\n").append(goal.take(160))
            steps.forEachIndexed { i, st ->
                val mark = when {
                    i < states.size -> when (states[i]) {
                        "selesai" -> "[✓]"
                        "gagal" -> "[!]"
                        "menunggu konfirmasi" -> "[?]"
                        else -> "[-]"
                    }
                    i == current -> "[►]"
                    else -> "[ ]"
                }
                sb.append("\n").append(mark).append(" ").append(st.take(110))
            }
            if (results.isNotEmpty()) {
                sb.append("\n\nTerakhir: ").append(results.last().second.take(300))
            }
            try { cb(sb.toString()) } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        }

        if (steps.size <= 1 && aiAnswer != null && depth == 0) {
            // No explicit steps: ask the AI for a plan made only of
            // runnable commands, then fall back to the goal itself.
            try {
                progress(-1)
                val planText = aiAnswer(plannerPrompt(goal, plannerHint) + lockSuffix(ctx, agentId))
                val planned = parsePlanLines(planText.orEmpty())
                if (planned.size >= 2) {
                    steps = planned.take(MAX_STEPS)
                } else if (planned.size == 1) {
                    steps = planned
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the original single-step goal.
            }
        }
        if (steps.isEmpty()) steps = listOf(goal)
        steps = steps.take(MAX_STEPS)

        var waitingConfirm = false
        var stopAll = false

        for ((index, step) in steps.withIndex()) {
            if (!currentCoroutineContext().isActive) throw CancellationException("task cancelled")
            progress(index)

            var result: String
            var state = "selesai"
            val lower = step.lowercase()

            when {
                isSaveResultStep(step) -> {
                    if (results.isEmpty()) {
                        result = "Belum ada hasil sebelumnya untuk dicatat. Jalankan langkah lain dulu (mis. baca layar), baru minta saya mencatatnya."
                        state = "gagal"
                    } else {
                        val payload = results.joinToString("\n\n") { (st, res) -> "[$st]\n$res" }
                        val capped = capPayload(payload, 3500)
                        result = AgentCore.execute(ctx, AgentAction.NoteSave(capped), agentId = agentId, navigate = navigate)
                    }
                }
                documentText != null && (lower.contains("dokumen") || lower.contains("isi file") || lower.contains("file ini")) -> {
                    result = documentStep(documentText, step, aiAnswer)
                    if (looksFailed(result)) state = "gagal"
                }
                isSummaryStep(step) -> {
                    if (results.isEmpty()) {
                        result = "Belum ada hasil untuk diringkas. Tambahkan langkah pengamatan dulu (mis. “baca layar”), lalu ringkas."
                        state = "gagal"
                    } else {
                        val payload = results.joinToString("\n\n") { (st, res) -> "[$st]\n$res" }
                        val summarized = try {
                            aiAnswer?.invoke(
                                "Ringkas hasil pekerjaan berikut dalam Bahasa Indonesia. " +
                                    "Tulis ringkasan yang padat dan setia pada hasil, tanpa menambah fakta baru.\n\n" +
                                    capPayload(payload, 5000)
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                        if (summarized.isNullOrBlank()) {
                            result = capPayload(payload, 1800)
                        } else {
                            result = summarized.trim()
                        }
                    }
                }
                else -> {
                    val action = AgentCore.parse(step)
                    when {
                        action is AgentAction.TaskChain && depth < 2 -> {
                            result = run(ctx, action.raw, navigate, aiAnswer, documentText, openBareApp, onProgress, plannerHint, agentId, depth + 1)
                        }
                        action is AgentAction.ForceCloud -> {
                            state = "dilewati"
                            result = "Langkah dilewati: perintah cloud tidak dijalankan di dalam tugas bertahap. Lepaskan awalan “tanya cloud:” agar bisa dikerjakan sebagai AI."
                        }
                        action != null -> {
                            val gated = action is AgentAction.DraftReply || action is AgentAction.TapTarget
                            result = AgentCore.execute(
                                ctx, action,
                                aiAnswer = aiAnswer,
                                documentText = documentText,
                                onProgress = null,
                                openBareApp = openBareApp,
                                plannerHint = plannerHint,
                                agentId = agentId,
                                navigate = navigate
                            )
                            if (action is AgentAction.OpenApp && looksFailed(result) && openBareApp != null) {
                                val alt = try { openBareApp.invoke(step) } catch (e: Exception) { null }
                                if (alt != null) result = alt
                            }
                            if (gated) {
                                state = "menunggu konfirmasi"
                                waitingConfirm = true
                            } else if (looksFailed(result)) {
                                state = "gagal"
                            }
                            if (action is AgentAction.EmergencyStop) stopAll = true
                        }
                        else -> {
                            val bare = try { openBareApp?.invoke(step) } catch (e: Exception) { null }
                            if (bare != null) {
                                result = bare
                            } else {
                                val prior = results.joinToString("\n\n") { (st, res) -> "[$st]\n$res" }
                                val aiRes = try {
                                    aiAnswer?.invoke(
                                        "Kerjakan langkah tugas berikut dalam Bahasa Indonesia dengan singkat dan jelas. " +
                                            "Langkah ini bukan perintah perangkat, jadi jawablah langsung. " +
                                            if (prior.isNotBlank()) "Hasil langkah sebelumnya:\n" + capPayload(prior, 3500) + "\n\n" else "\n" +
                                            "Langkah: " + step
                                    )
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    null
                                }
                                if (aiRes.isNullOrBlank()) {
                                    result = "Langkah dilewati: bukan perintah perangkat yang saya kenali untuk dijalankan otomatis."
                                    state = "dilewati"
                                } else {
                                    result = aiRes.trim()
                                }
                            }
                        }
                    }
                }
            }

            results.add(step to result)
            states.add(state)
            progress(index + 1)
            if (waitingConfirm || stopAll) break
        }

        val allDone = results.size >= steps.size && !waitingConfirm && !stopAll
        return composeFinal(ctx, goal, steps, results, states, waitingConfirm, allDone, aiAnswer)
    }

    private suspend fun composeFinal(
        ctx: Context,
        goal: String,
        steps: List<String>,
        results: List<Pair<String, String>>,
        states: List<String>,
        waitingConfirm: Boolean,
        allDone: Boolean,
        aiAnswer: AiAnswer?
    ): String {
        val checklist = buildString {
            steps.forEachIndexed { i, st ->
                val mark = when (states.getOrNull(i)) {
                    "selesai" -> "✓"
                    "gagal" -> "!"
                    "menunggu konfirmasi" -> "?"
                    "dilewati" -> "–"
                    null -> " "
                    else -> "•"
                }
                append(mark).append(" ").append(i + 1).append(". ").append(st)
                val res = results.firstOrNull { it.first == st }?.second
                if (res != null) append(" — ").append(res.take(220).replace("\n", " "))
                append("\n")
            }
        }.trim()

        if (waitingConfirm) {
            val last = results.lastOrNull()?.second.orEmpty()
            return "Tugas berhenti di langkah yang butuh konfirmasi:\n$last\n\n" +
                "Ketik “ya” (untuk ketukan) atau “kirim” (untuk balasan) untuk melanjutkan, atau “batal” untuk membatalkan. " +
                "Langkah setelahnya belum dijalankan — kirim ulang tugasnya setelah ini selesai."
        }
        if (!allDone) {
            return "Tugas berhenti sebelum selesai:\n$checklist"
        }

        // Synthesize a readable final answer when the task gathered real
        // observations; short deterministic chains keep the checklist.
        val rich = results.any { it.second.length > 160 } || steps.size >= 3
        if (aiAnswer != null && rich) {
            val payload = results.joinToString("\n\n") { (st, res) -> "Langkah: $st\nHasil: $res" }
            val answer = try {
                aiAnswer(
                    "Susun jawaban akhir untuk tugas pengguna berikut berdasarkan hasil langkah-langkah yang sudah dijalankan. " +
                        "Jawab dalam Bahasa Indonesia, utamakan hasil nyata tiap langkah, jangan mengarang, dan sebutkan bila ada langkah yang gagal. " +
                        "Sebutkan juga sumber/URL bila hasil langkah memuatnya.\n\nTujuan: $goal\n\n" + capPayload(payload, 6000)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (!answer.isNullOrBlank()) {
                return answer.trim() + "\n\n—\nRincian langkah:\n$checklist"
            }
        }
        return "Selesai. Berikut hasil tiap langkah:\n$checklist"
    }

    private suspend fun documentStep(text: String, step: String, aiAnswer: AiAnswer?): String {
        val lower = step.lowercase()
        val wantsSummary = lower.contains("ringkas") || lower.contains("rangkum") ||
            lower.contains("isi") || lower.contains("apa") || lower.contains("baca")
        if (!wantsSummary) {
            return DocumentReader.relevantExcerpts(text, step, 2500)
        }
        if (aiAnswer == null) {
            return DocumentReader.sampleForSummary(text, 2500)
        }
        val excerpt = DocumentReader.relevantExcerpts(text, step, 4500)
        val sampled = if (excerpt.length < text.length / 3) excerpt else DocumentReader.sampleForSummary(text, 6000)
        val ans = try {
            aiAnswer(
                "Jawab berdasarkan dokumen berikut dalam Bahasa Indonesia. " +
                    "Bila yang diminta ringkasan, buat ringkasan padat setia isi dokumen. Bila diminta hal spesifik, jawab dari kutipan itu. " +
                    "Akui bila jawabannya tidak ada di dokumen.\n\nPermintaan: $step\n\nDokumen:\n$sampled"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return if (ans.isNullOrBlank()) {
            "AI tidak tersedia untuk menjawab dari dokumen; berikut kutipan yang relevan:\n" + excerpt.take(2500)
        } else ans.trim()
    }

    private fun plannerPrompt(goal: String, plannerHint: String? = null): String =
        (if (!plannerHint.isNullOrBlank()) plannerHint + "\n" else "") +
        "Ubah tujuan pengguna menjadi rencana langkah perintah perangkat LightOS, MAKSIMAL ${MAX_STEPS} baris. " +
            "Setiap baris HANYA satu perintah pendek yang langsung bisa dijalankan, tanpa nomor, tanpa bullet, tanpa penjelasan.\n" +
            "Perintah yang tersedia persis seperti ini: baca layar; baca notifikasi; jadwal hari ini; jadwal besok; " +
            "cari di web <topik>; hitung <angka dan operator>; jam berapa sekarang; baterai berapa; " +
            "catat <teks>; lihat catatan; buka <nama aplikasi>; nyalakan senter; matikan senter; timer <angka> menit; " +
            "alarm jam <angka>; tampilkan bola ai; ringkas hasil sebelumnya; catat hasil ringkasan.\n" +
            "DILARANG membuat langkah: mengirim pesan/balasan, mengetuk layar, mengetik, memesan sesuatu, membuka pengaturan, atau langkah yang tidak ada di daftar.\n" +
            "Tujuan pengguna: $goal"

    private fun parsePlanLines(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val badStarts = listOf("berikut", "ini rencana", "rencana saya", "langkah-langkah", "langkahnya")
        return text.lines()
            .map { cleanStep(it) }
            .filter { it.length in 3..160 }
            .filter { line -> badStarts.none { line.lowercase().startsWith(it) } }
            .distinct()
            .take(MAX_STEPS)
    }

    private fun capPayload(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val head = (maxChars * 0.65).toInt()
        val tail = maxChars - head - 24
        return text.take(head) + "\n…[dipotong]…\n" + text.takeLast(tail.coerceAtLeast(0))
    }
    private fun lockSuffix(ctx: Context, agentId: String?): String {
        val notes = AgentProfiles.lockNotes(ctx, agentId ?: return "")
        return if (notes.isBlank()) "" else "\n" + notes
    }

    /**
     * Multi-agent chain (v1.2.60): Hermes plans, OpenClaw executes,
     * OpenBot checks/reports. "kerjakan berantai: <tujuan>".
     */
    suspend fun runChain(
        ctx: Context,
        rawGoal: String,
        navigate: (String) -> Unit,
        aiAnswer: AiAnswer?,
        documentText: String?,
        openBareApp: ((String) -> String?)?,
        onProgress: (suspend (String) -> Unit)?,
        plannerHint: String? = null,
        agentId: String? = null
    ): String {
        val goal = rawGoal.trim()
        suspend fun say(text: String) {
            try { onProgress?.invoke(text) } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        }
        var steps: List<String> = emptyList()
        if (aiAnswer != null) {
            say("Hermes Agent menyusun rencana…")
            val plan = try {
                aiAnswer(
                    "Kamu Hermes Agent, perencana LightOS. Pecah tujuan berikut menjadi rencana MAKSIMAL " + MAX_STEPS +
                        " baris, tiap baris HANYA satu perintah perangkat pendek tanpa nomor/penjelasan. " +
                        "Perintah yang boleh dipakai: baca layar; baca notifikasi; jadwal hari ini; jadwal besok; " +
                        "cari di web <topik>; hitung <ekspresi>; jam berapa sekarang; baterai berapa; catat <teks>; " +
                        "lihat catatan; buka <nama aplikasi>; nyalakan senter; matikan senter; timer <angka> menit; " +
                        "tampilkan bola ai; ringkas hasil sebelumnya; catat hasil ringkasan. " +
                        "Dilarang: mengirim pesan, mengetuk, mengetik, memesan, membuka pengaturan." +
                        lockSuffix(ctx, agentId) +
                        "\nTujuan: " + goal
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            steps = parsePlanLines(plan.orEmpty())
        }
        if (steps.isEmpty()) steps = splitSteps(goal)
        if (steps.isEmpty()) steps = listOf(goal)
        say("OpenClaw menjalankan " + steps.size + " langkah…")
        val execAgent = agentId ?: "openclaw"
        val result = run(
            ctx, steps.joinToString("\n"),
            navigate, aiAnswer, documentText, openBareApp,
            onProgress = { txt -> onProgress?.invoke("OpenClaw menjalankan tugas:\n" + txt) },
            plannerHint = AgentProfiles.plannerHint("openclaw") ?: plannerHint,
            agentId = execAgent,
            depth = 1
        )
        if (aiAnswer == null) return result
        say("OpenBot memeriksa hasil…")
        val botNote = try {
            aiAnswer(
                "Kamu OpenBot, pengendali perangkat LightOS. Periksa ringkas hasil kerja agen berikut dalam maksimal 3 kalimat Bahasa Indonesia: " +
                    "sebutkan apakah tugas tuntas, dan sebutkan tindakan kontrol perangkat lanjutan yang aman bila masih perlu (jangan mengarang sudah dilakukan).\n\nHasil:\n" +
                    capPayload(result, 3000)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return if (botNote.isNullOrBlank()) result else result + "\n\nOpenBot memeriksa: " + botNote.trim()
    }

}
