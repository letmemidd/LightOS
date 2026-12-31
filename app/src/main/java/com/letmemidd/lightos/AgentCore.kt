package com.letmemidd.lightos

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.app.PendingIntent
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import com.letmemidd.lightos.launcher.loadLauncherApps
import org.json.JSONArray
import java.util.Calendar

/**
 * Fase 1 agent foundation (v1.2.35): a deterministic Indonesian
 * command router plus a small tool registry the assistant can execute
 * directly (open pages/apps, timer, alarm, torch, calculate, notes,
 * battery/clock info). Unmatched input falls through to the normal
 * LLM/mock answering path, so chat behaviour is unchanged. A future
 * rung can let the LLM emit these same actions as structured output.
 */
sealed class AgentAction {
    data class Page(val id: String) : AgentAction()
    data class OpenApp(val query: String) : AgentAction()
    data class Timer(val seconds: Int) : AgentAction()
    data class Alarm(val hour: Int, val minute: Int) : AgentAction()
    data class Torch(val on: Boolean) : AgentAction()
    data class Calc(val expr: String) : AgentAction()
    data class NoteSave(val text: String) : AgentAction()
    object NoteList : AgentAction()
    object BatteryInfo : AgentAction()
    object TimeInfo : AgentAction()
    object DateInfo : AgentAction()
    object NotifList : AgentAction()
    object NotifSettings : AgentAction()
    data class DraftReply(val target: String, val message: String) : AgentAction()
    object ConfirmPending : AgentAction()
    object CancelPending : AgentAction()
    object ReadScreen : AgentAction()
    data class TapTarget(val query: String) : AgentAction()
    data class TypeText(val text: String) : AgentAction()
    object BackKey : AgentAction()
    object HomeKey : AgentAction()
    object A11ySettings : AgentAction()
    object StartMonitoring : AgentAction()
    object EmergencyStop : AgentAction()
    object ConfirmTap : AgentAction()
    object FloatShow : AgentAction()
    object FloatHide : AgentAction()
    data class ForceCloud(val question: String) : AgentAction()
}

object AgentCore {

    private data class PendingReply(
        val label: String,
        val draft: String,
        val intent: PendingIntent,
        val resultKey: String
    )

    private var pendingReply: PendingReply? = null

    private data class PendingTap(val query: String, val appLabel: String)

    private var pendingTap: PendingTap? = null

    /** Clears every confirmation-gated pending action (reply + tap). */
    fun clearPendings() {
        pendingReply = null
        pendingTap = null
    }

    fun parse(raw: String): AgentAction? {
        val q = raw.trim()
        if (q.isEmpty()) return null
        val s = q.lowercase()

        // Pending reply confirmation takes precedence over commands.
        if (pendingReply != null) {
            if (s == "kirim" || s == "ya kirim" || s == "kirim sekarang" || s == "ok kirim" || s == "ya") {
                return AgentAction.ConfirmPending
            }
            if (s == "batal" || s == "batalkan" || s == "tidak" || s == "tidak jadi" || s == "jangan") {
                return AgentAction.CancelPending
            }
        }

        // Pending tap confirmation takes precedence over commands.
        if (pendingTap != null) {
            if (s == "ya" || s == "lanjut" || s == "ok" || s == "kerjakan" || s == "laksanakan") {
                return AgentAction.ConfirmTap
            }
            if (s == "batal" || s == "batalkan" || s == "tidak" || s == "tidak jadi" || s == "jangan") {
                return AgentAction.CancelPending
            }
        }

        // Emergency stop: always wins over other commands
        if (s == "berhenti" || s == "berhenti sekarang" || s == "stop" ||
            s == "stop sekarang" || s == "hentikan" || s == "darurat"
        ) return AgentAction.EmergencyStop

        // Force cloud AI: "tanya cloud: ...", "pakai cloud ..."
        val cloudMatch = Regex("""^(?:tanya cloud|pakai cloud|tanya ai cloud)\s*[:\-]?\s+(.+)$""", RegexOption.IGNORE_CASE).find(q)
        if (cloudMatch != null) {
            val cq = cloudMatch.groupValues[1].trim()
            if (cq.isNotEmpty()) return AgentAction.ForceCloud(cq)
        }

        // Torch
        if (s.contains("senter")) {
            if (s.contains("matikan") || s.contains("padamkan") ||
                s.contains("mati") || s.contains("off")
            ) return AgentAction.Torch(false)
            if (s.contains("nyalakan") || s.contains("hidupkan") ||
                s.contains("nyala") || s.contains("on")
            ) return AgentAction.Torch(true)
        }

        // Timer: "timer 5 menit", "pasang timer 30 detik", ...
        val timerMatch = Regex("""(?:timer|hitung mundur)[^0-9]*(\d+)\s*(detik|menit|jam)""").find(s)
        if (timerMatch != null) {
            val v = timerMatch.groupValues[1].toIntOrNull() ?: 0
            val sec = when (timerMatch.groupValues[2]) {
                "menit" -> v * 60
                "jam" -> v * 3600
                else -> v
            }
            if (sec in 1..86400) return AgentAction.Timer(sec)
        }

        // Alarm: "alarm jam 7 pagi", "alarm 06:30", "setel alarm pukul 5 sore"
        if (s.contains("alarm")) {
            val colon = Regex("""(\d{1,2})[:.](\d{2})""").find(s)
            val jam = Regex("""jam\s+(\d{1,2})(?:\s+(pagi|siang|sore|malam))?""").find(s)
            val bare = Regex("""alarm\s+(\d{1,2})(?!\d)""").find(s)
            var hour: Int? = null
            var minute = 0
            var period: String? = null
            if (colon != null) {
                hour = colon.groupValues[1].toIntOrNull()
                minute = colon.groupValues[2].toIntOrNull() ?: 0
                period = when {
                    s.contains("malam") -> "malam"
                    s.contains("sore") -> "sore"
                    s.contains("siang") -> "siang"
                    s.contains("pagi") -> "pagi"
                    else -> null
                }
            } else if (jam != null) {
                hour = jam.groupValues[1].toIntOrNull()
                period = jam.groupValues[2].takeIf { it.isNotEmpty() }
            } else if (bare != null) {
                hour = bare.groupValues[1].toIntOrNull()
            }
            if (hour != null) {
                var h = hour
                when (period) {
                    "malam" -> h = if (h == 12) 0 else if (h < 12) h + 12 else h
                    "sore", "siang" -> if (h < 12) h += 12
                    "pagi" -> if (h == 12) h = 0
                }
                if (h in 0..23 && minute in 0..59) return AgentAction.Alarm(h, minute)
            }
        }

        // Notes: list first, then save
        if (s.contains("catatan") &&
            (s.contains("lihat") || s.contains("tampilkan") || s.contains("daftar") || s.contains("apa saja"))
        ) {
            return AgentAction.NoteList
        }
        val noteMatch = Regex("""^(?:catat|tulis catatan)\s*[:\-]?\s+(.+)$""", RegexOption.IGNORE_CASE)
            .find(q)
        if (noteMatch != null) {
            val text = noteMatch.groupValues[1].trim()
            if (text.isNotEmpty()) return AgentAction.NoteSave(text)
        }

        // Notification settings
        if (s.contains("akses notifikasi") || s.contains("atur notifikasi") ||
            s.contains("izin notifikasi")
        ) return AgentAction.NotifSettings

        // Draft a notification reply: "balas Budi: halo ..." (confirm via "kirim")
        val draftMatch = Regex("""^balas\s+(.+?)\s*[:\-]\s*(.+)$""", RegexOption.IGNORE_CASE).find(q)
        if (draftMatch != null) {
            val target = draftMatch.groupValues[1].trim()
            val message = draftMatch.groupValues[2].trim()
            if (target.length >= 2 && message.isNotEmpty()) {
                return AgentAction.DraftReply(target, message)
            }
        }

        // Read/summarize notifications
        if (s.contains("notifikasi") &&
            (s.contains("baca") || s.contains("lihat") || s.contains("tampilkan") ||
                s.contains("daftar") || s.contains("apa saja") || s.contains("ringkas"))
        ) return AgentAction.NotifList

        // ---- Fase 4: accessibility screen agent ----
        // Open accessibility settings
        if (s.contains("aksesibilitas") &&
            (s.contains("aktif") || s.contains("atur") || s.contains("izin") ||
                s.contains("buka") || s.contains("pengaturan"))
        ) return AgentAction.A11ySettings

        // Resume screen monitoring after an emergency stop
        if ((s.contains("pantau layar") || s.contains("pemantauan")) &&
            (s.contains("mulai") || s.contains("aktif") || s.contains("lanjut") || s.contains("nyala"))
        ) return AgentAction.StartMonitoring

        // Read the current screen
        if (s.contains("baca layar") || s.contains("isi layar") ||
            (s.contains("layar") && s.contains("apa")) || s == "layar sekarang"
        ) return AgentAction.ReadScreen

        // Back / home navigation
        if (s == "kembali" || s == "tekan kembali" || s == "tombol kembali") return AgentAction.BackKey
        if (s == "ke beranda" || s == "kembali ke beranda" || s == "tombol beranda" || s == "ke home") {
            return AgentAction.HomeKey
        }

        // Floating AI bubble show/hide
        if (s.contains("bola ai") || s.contains("bola melayang") || s.contains("tombol melayang")) {
            return if (s.contains("matikan") || s.contains("sembunyi") ||
                s.contains("hilangkan") || s.contains("tutup")
            ) AgentAction.FloatHide else AgentAction.FloatShow
        }

        // Tap by visible text: "ketuk Kirim" (confirmation required)
        val tapMatch = Regex("""^(?:tolong\s+)?(?:ketuk|klik|tekan|pencet|tap)\s+(.+)$""", RegexOption.IGNORE_CASE).find(q)
        if (tapMatch != null) {
            var query = tapMatch.groupValues[1].trim().trimEnd('.', '!')
            query = query.removeSuffix(" dong").trim()
            if (query.isNotEmpty()) return AgentAction.TapTarget(query)
        }

        // Type into the focused field: "ketik halo semuanya"
        val typeMatch = Regex("""^(?:tolong\s+)?(?:ketik|tuliskan|tulis|masukkan)\s+(.+)$""", RegexOption.IGNORE_CASE).find(q)
        if (typeMatch != null) {
            val text = typeMatch.groupValues[1].trim()
            if (text.isNotEmpty()) return AgentAction.TypeText(text)
        }

        // Calculator: "hitung 12*8+3", "12 kali 8", "berapa 100 bagi 4"
        val calcExpr = extractCalc(s)
        if (calcExpr != null) return AgentAction.Calc(calcExpr)

        // Device info
        if (s.contains("baterai") &&
            (s.contains("berapa") || s.contains("level") || s.contains("persen") ||
                s.contains("%") || s.contains("isi"))
        ) return AgentAction.BatteryInfo
        if (s.contains("jam berapa") || s.contains("pukul berapa") ||
            s.contains("sekarang jam") || s.contains("jam sekarang")
        ) return AgentAction.TimeInfo
        if (s.contains("tanggal berapa") || s.contains("hari ini tanggal") ||
            s.contains("hari apa tanggal")
        ) return AgentAction.DateInfo

        // LightOS pages
        val opensLike = s.startsWith("buka ") || s.startsWith("bukakan ") ||
            s.startsWith("ke ") || s.startsWith("pergi ke ")
        if (opensLike && s.contains("pengaturan")) return AgentAction.Page("pengaturan")
        if (opensLike && s.contains("asisten")) return AgentAction.Page("asisten")

        // Open a device app: "buka whatsapp", "jalankan kamera"
        val openMatch = Regex("""^(?:buka|bukakan|jalankan|luncurkan|open)\s+(.+)$""").find(s)
        if (openMatch != null) {
            var query = openMatch.groupValues[1].trim()
            query = query.removePrefix("aplikasi ").trim()
            query = query.removeSuffix(" dong").trim().removeSuffix(" ya").trim()
            if (query.length >= 2) return AgentAction.OpenApp(query)
        }

        return null
    }

    /**
     * Fase 2 heuristic self-learning: extracts a durable fact from a
     * first-person Indonesian statement, ready to store as a lesson.
     * Deliberately conservative: statements only, never questions.
     */
    fun extractFact(raw: String): String? {
        val q = raw.trim()
        if (q.isEmpty() || q.contains("?")) return null
        fun clean(t: String): String {
            var v = t.trim().trimEnd('.', '!', ',')
            if (v.length > 80) v = v.take(80).trim()
            return v
        }
        val patterns = listOf(
            Regex("""^nama saya\s+(.+)$""", RegexOption.IGNORE_CASE) to "Nama pengguna: %s",
            Regex("""^saya tinggal di\s+(.+)$""", RegexOption.IGNORE_CASE) to "Tempat tinggal pengguna: %s",
            Regex("""^tempat tinggal saya\s+(.+)$""", RegexOption.IGNORE_CASE) to "Tempat tinggal pengguna: %s",
            Regex("""^saya tidak suka\s+(.+)$""", RegexOption.IGNORE_CASE) to "Pengguna tidak suka %s",
            Regex("""^saya benci\s+(.+)$""", RegexOption.IGNORE_CASE) to "Pengguna tidak suka %s",
            Regex("""^saya suka\s+(.+)$""", RegexOption.IGNORE_CASE) to "Pengguna suka %s",
            Regex("""^makanan favorit saya\s+(.+)$""", RegexOption.IGNORE_CASE) to "Makanan favorit pengguna: %s",
            Regex("""^favorit saya\s+(.+)$""", RegexOption.IGNORE_CASE) to "Favorit pengguna: %s",
            Regex("""^pekerjaan saya\s+(.+)$""", RegexOption.IGNORE_CASE) to "Pekerjaan pengguna: %s",
            Regex("""^saya bekerja sebagai\s+(.+)$""", RegexOption.IGNORE_CASE) to "Pekerjaan pengguna: %s",
            Regex("""^saya adalah seorang\s+(.+)$""", RegexOption.IGNORE_CASE) to "Pekerjaan pengguna: %s"
        )
        for ((re, tpl) in patterns) {
            val m = re.find(q)
            if (m != null) {
                val v = clean(m.groupValues[1])
                if (v.length >= 2) return tpl.format(v)
            }
        }
        val age = Regex("""^umur saya\s+(\d{1,3})\b""", RegexOption.IGNORE_CASE).find(q)
        if (age != null) return "Umur pengguna: " + age.groupValues[1] + " tahun"
        val remember = Regex("""^ingat(?:lah)?\s*[:\-]?\s+(.+)$""", RegexOption.IGNORE_CASE).find(q)
        if (remember != null) {
            val v = clean(remember.groupValues[1])
            if (v.length >= 3) return v.replaceFirstChar { it.uppercase() }
        }
        return null
    }

    private fun extractCalc(s: String): String? {
        var e = s.trim()
        val prefixes = listOf("hitunglah", "hitung", "kalkulasi", "berapa hasil", "berapa")
        for (p in prefixes) {
            if (e.startsWith("$p ")) {
                e = e.removePrefix(p).trim()
                break
            }
        }
        e = e.replace(" kali ", "*").replace(" tambah ", "+")
            .replace(" kurang ", "-").replace(" bagi ", "/")
            .replace("×", "*").replace("÷", "/").replace("−", "-")
        // Decimal comma between digits -> dot
        e = Regex("""(\d),(\d)""").replace(e) { m -> m.groupValues[1] + "." + m.groupValues[2] }
        if (!Regex("""^[0-9][0-9.+\-*/() ]*[+\-*/][0-9.+\-*/() ]*$""").matches(e)) return null
        // Require at least one binary operator with operands on both sides
        if (!Regex("""\d\s*[+\-*/]\s*[\d(]""").containsMatchIn(e)) return null
        // Reject obvious non-expressions (long digit runs with dashes, e.g. phone numbers)
        if (e.count { it == '-' } >= 2 && e.none { it == '+' || it == '*' || it == '/' }) return null
        return e
    }

    private fun listenerGranted(ctx: Context): Boolean {
        return try {
            val enabled = Settings.Secure.getString(
                ctx.contentResolver, "enabled_notification_listeners"
            ) ?: ""
            enabled.contains(ctx.packageName)
        } catch (e: Exception) { false }
    }

    private fun notifList(ctx: Context): String {
        val entries = NotificationStore.entries
        if (entries.isEmpty()) {
            return if (listenerGranted(ctx)) "Belum ada notifikasi masuk yang saya lihat."
            else "Akses notifikasi belum aktif. Ketik \u201caktifkan akses notifikasi\u201d untuk membuka pengaturannya."
        }
        val sb = StringBuilder("Notifikasi terakhir (${entries.size}):")
        for (e in entries.takeLast(8).reversed()) {
            val sender = e.title.ifBlank { e.pkg }
            val body = e.text.ifBlank { "(tanpa teks)" }
            val shortBody = if (body.length > 90) body.take(90) + "\u2026" else body
            sb.append("\n\u2022 $sender: $shortBody")
        }
        return sb.toString()
    }

    private fun notifSettings(ctx: Context): String {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.startActivity(intent)
            "Membuka pengaturan Akses Notifikasi. Aktifkan LightOS di sana, lalu kembali ke sini."
        } catch (e: Exception) {
            "Tidak bisa membuka pengaturan notifikasi."
        }
    }

    private fun draftReply(ctx: Context, target: String, message: String): String {
        val entries = NotificationStore.entries
        val t = target.lowercase()
        val match = entries.reversed().firstOrNull { e ->
            e.replyIntent != null && e.replyKey != null &&
                (e.title.lowercase().contains(t) || e.pkg.lowercase().contains(t))
        }
        if (match == null) {
            val anyMatch = entries.reversed().firstOrNull { e ->
                e.title.lowercase().contains(t) || e.pkg.lowercase().contains(t)
            }
            return if (anyMatch != null) "Notifikasi dari \u201c$target\u201d tidak menyediakan aksi balasan."
            else "Tidak ada notifikasi dari \u201c$target\u201d yang saya lihat. Periksa apakah Akses Notifikasi sudah aktif, atau minta pengirimnya mengirim pesan lagi."
        }
        val label = match.title.ifBlank { match.pkg }
        pendingTap = null
        pendingReply = PendingReply(label, message, match.replyIntent!!, match.replyKey!!)
        return "Siap membalas ke $label:\n\u201c$message\u201d\nKetik \u201ckirim\u201d untuk mengirim, atau \u201cbatal\u201d untuk membatalkan."
    }

    private fun confirmPending(ctx: Context): String {
        val p = pendingReply ?: return "Tidak ada balasan yang menunggu."
        pendingReply = null
        return try {
            val results = Bundle()
            results.putCharSequence(p.resultKey, p.draft)
            val fillIn = Intent().putExtras(results)
            p.intent.send(ctx, 0, fillIn)
            "Balasan terkirim ke ${p.label}."
        } catch (e: Exception) {
            "Gagal mengirim balasan: " + (e.message ?: "notifikasi sudah hilang") + "."
        }
    }

    private fun cancelPending(): String {
        val hadTap = pendingTap != null
        clearPendings()
        return if (hadTap) "Aksi ketuk dibatalkan." else "Balasan dibatalkan."
    }

    // ---- Fase 4: accessibility screen agent ----

    private fun a11yDisabledMsg(): String =
        "Layanan Aksesibilitas LightOS belum aktif, jadi saya belum bisa membaca layar atau mengetuk. " +
            "Ketik “aktifkan aksesibilitas” untuk membuka pengaturannya, lalu aktifkan LightOS di sana."

    private fun a11yStoppedMsg(): String =
        "Pemantauan layar sedang berhenti. Ketik “aktifkan pemantauan layar” untuk mengaktifkan lagi."

    /** Returns an error string when the screen agent cannot act, else null. */
    private fun a11yGuard(): String? {
        if (!AccessibilityStore.connected()) return a11yDisabledMsg()
        if (!AccessibilityStore.monitoringEnabled) return a11yStoppedMsg()
        return null
    }

    private fun appLabelOf(ctx: Context, pkg: String): String {
        if (pkg.isEmpty()) return "layar ini"
        return try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { pkg }
    }

    private fun readScreen(ctx: Context): String {
        a11yGuard()?.let { return it }
        val svc = AccessibilityStore.service ?: return a11yDisabledMsg()
        val (pkg, text) = svc.readScreenLive()
        val label = appLabelOf(ctx, pkg)
        if (text.isBlank()) return "Layar $label terlihat kosong atau tidak terbaca."
        val shown = if (text.length > 1500) text.take(1500) + "…" else text
        return "Di layar $label saat ini:\n$shown"
    }

    private fun proposeTap(ctx: Context, query: String): String {
        a11yGuard()?.let { return it }
        val svc = AccessibilityStore.service ?: return a11yDisabledMsg()
        if (!svc.hasTarget(query)) {
            return "Saya tidak menemukan “$query” di layar saat ini. Coba “baca layar” dulu untuk melihat isi layar."
        }
        val (pkgNow, _) = svc.readScreenLive()
        val label = appLabelOf(ctx, pkgNow)
        pendingReply = null
        pendingTap = PendingTap(query, label)
        return "Saya akan mengetuk “$query” di $label.\nKetik “ya” untuk melanjutkan, atau “batal” untuk membatalkan."
    }

    private fun confirmTap(ctx: Context): String {
        val p = pendingTap ?: return "Tidak ada ketukan yang menunggu."
        pendingTap = null
        a11yGuard()?.let { return it }
        val svc = AccessibilityStore.service ?: return a11yDisabledMsg()
        return if (svc.tapByText(p.query)) "Sudah saya ketuk “${p.query}” di ${p.appLabel}."
        else "Gagal mengetuk “${p.query}” — mungkin layar sudah berubah. Coba “baca layar” lagi."
    }

    private fun typeTextNow(ctx: Context, text: String): String {
        a11yGuard()?.let { return it }
        val svc = AccessibilityStore.service ?: return a11yDisabledMsg()
        return if (svc.typeText(text)) "Sudah saya ketik: “$text”"
        else "Tidak ada kolom isian yang bisa saya isi di layar ini. Ketuk kolomnya dulu, lalu minta saya mengetik lagi."
    }

    private fun backNow(ctx: Context): String {
        a11yGuard()?.let { return it }
        val svc = AccessibilityStore.service ?: return a11yDisabledMsg()
        return if (svc.goBack()) "Kembali." else "Tidak bisa kembali dari layar ini."
    }

    private fun homeNow(ctx: Context): String {
        a11yGuard()?.let { return it }
        val svc = AccessibilityStore.service ?: return a11yDisabledMsg()
        return if (svc.goHome()) "Ke beranda." else "Tidak bisa ke beranda."
    }

    private fun a11ySettings(ctx: Context): String {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.startActivity(intent)
            "Membuka pengaturan Aksesibilitas. Aktifkan LightOS di sana, lalu kembali ke sini."
        } catch (e: Exception) {
            "Tidak bisa membuka pengaturan aksesibilitas."
        }
    }

    private fun startMonitoring(ctx: Context): String {
        val svc = AccessibilityStore.service ?: return a11yDisabledMsg()
        AccessibilityStore.monitoringEnabled = true
        try { svc.showIndicator() } catch (e: Exception) {}
        return "Pemantauan layar aktif lagi."
    }

    private fun emergencyStopExec(ctx: Context): String {
        AccessibilityStore.emergencyStop(ctx)
        return "Berhenti. Pemantauan layar saya matikan, dan semua aksi yang tertunda dibatalkan."
    }

    // ---- Fase 5: floating AI bubble ----

    private fun floatShow(ctx: Context): String {
        if (!FloatingAi.canShow(ctx)) {
            openOverlayPermission(ctx)
            return "Bola AI butuh izin tampil di atas aplikasi lain. Saya buka pengaturannya — izinkan LightOS di sana, lalu minta lagi “tampilkan bola ai”."
        }
        FloatingAi.start(ctx)
        return "Bola AI melayang sudah aktif. Seret untuk memindahkan, ketuk untuk membuka panel AI."
    }

    private fun floatHide(ctx: Context): String {
        FloatingAi.stop(ctx)
        return "Bola AI melayang dimatikan."
    }

    private fun openOverlayPermission(ctx: Context) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:" + ctx.packageName)
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            ctx.startActivity(intent)
        } catch (e: Exception) {}
    }

    // ---- execution ----

    fun execute(ctx: Context, action: AgentAction, navigate: (String) -> Unit): String {
        return when (action) {
            is AgentAction.Page -> {
                navigate(action.id)
                if (action.id == "pengaturan") "Membuka Pengaturan." else "Membuka Asisten."
            }
            is AgentAction.OpenApp -> openApp(ctx, action.query)
            is AgentAction.Timer -> setTimer(ctx, action.seconds)
            is AgentAction.Alarm -> setAlarm(ctx, action.hour, action.minute)
            is AgentAction.Torch -> setTorch(ctx, action.on)
            is AgentAction.Calc -> {
                val v = evalCalc(action.expr)
                if (v == null) "Maaf, hitungan itu tidak bisa saya kerjakan."
                else "Hasilnya ${formatNumber(v)}."
            }
            is AgentAction.NoteSave -> saveNote(ctx, action.text)
            AgentAction.NoteList -> listNotes(ctx)
            AgentAction.BatteryInfo -> batteryInfo(ctx)
            AgentAction.TimeInfo -> timeInfo()
            AgentAction.DateInfo -> dateInfo()
            AgentAction.NotifList -> notifList(ctx)
            AgentAction.NotifSettings -> notifSettings(ctx)
            is AgentAction.DraftReply -> draftReply(ctx, action.target, action.message)
            AgentAction.ConfirmPending -> confirmPending(ctx)
            AgentAction.CancelPending -> cancelPending()
            AgentAction.ReadScreen -> readScreen(ctx)
            is AgentAction.TapTarget -> proposeTap(ctx, action.query)
            AgentAction.ConfirmTap -> confirmTap(ctx)
            is AgentAction.TypeText -> typeTextNow(ctx, action.text)
            AgentAction.BackKey -> backNow(ctx)
            AgentAction.HomeKey -> homeNow(ctx)
            AgentAction.A11ySettings -> a11ySettings(ctx)
            AgentAction.StartMonitoring -> startMonitoring(ctx)
            AgentAction.EmergencyStop -> emergencyStopExec(ctx)
            AgentAction.FloatShow -> floatShow(ctx)
            AgentAction.FloatHide -> floatHide(ctx)
            is AgentAction.ForceCloud -> "" // handled by the UI before execute (needs a network call)
        }
    }

    private fun openApp(ctx: Context, query: String): String {
        val apps = loadLauncherApps(ctx)
        val found = apps.firstOrNull { it.label.equals(query, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.startsWith(query, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.contains(query, ignoreCase = true) }
            ?: return "Aplikasi \u201c$query\u201d tidak ditemukan."
        val intent = ctx.packageManager.getLaunchIntentForPackage(found.packageName)
            ?: return "Aplikasi ${found.label} tidak bisa dibuka."
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(intent)
            "Membuka ${found.label}."
        } catch (e: Exception) {
            "Aplikasi ${found.label} tidak bisa dibuka."
        }
    }

    private fun durLabel(sec: Int): String {
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        val parts = mutableListOf<String>()
        if (h > 0) parts.add("$h jam")
        if (m > 0) parts.add("$m menit")
        if (s > 0 || parts.isEmpty()) parts.add("$s detik")
        return parts.joinToString(" ")
    }

    private fun setTimer(ctx: Context, seconds: Int): String {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Timer LightOS")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.startActivity(intent)
            "Timer ${durLabel(seconds)} dimulai."
        } catch (e: Exception) {
            "Tidak bisa memasang timer di perangkat ini."
        }
    }

    private fun setAlarm(ctx: Context, hour: Int, minute: Int): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.startActivity(intent)
            "Alarm disetel pukul ${String.format("%02d:%02d", hour, minute)}."
        } catch (e: Exception) {
            "Tidak bisa menyetel alarm di perangkat ini."
        }
    }

    private fun setTorch(ctx: Context, on: Boolean): String {
        return try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            var chosen: String? = null
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
                if (!hasFlash) continue
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    chosen = id
                    break
                }
                if (chosen == null) chosen = id
            }
            val camId = chosen ?: return "Perangkat ini tidak punya lampu senter."
            cm.setTorchMode(camId, on)
            if (on) "Senter dinyalakan." else "Senter dimatikan."
        } catch (e: Exception) {
            "Senter gagal " + if (on) "dinyalakan" else "dimatikan" + " (" +
                (e.message ?: "kamera sedang dipakai") + ")."
        }
    }

    // ---- notes (local prefs) ----

    private fun notesPrefs(ctx: Context) =
        ctx.getSharedPreferences("lightos_agent", Context.MODE_PRIVATE)

    private fun loadNotes(ctx: Context): MutableList<String> {
        val raw = notesPrefs(ctx).getString("notes", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (e: Exception) { JSONArray() }
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) out.add(arr.optString(i))
        return out
    }

    private fun saveNote(ctx: Context, text: String): String {
        val notes = loadNotes(ctx)
        notes.add(text)
        while (notes.size > 50) notes.removeAt(0)
        val arr = JSONArray()
        for (n in notes) arr.put(n)
        notesPrefs(ctx).edit().putString("notes", arr.toString()).apply()
        val shown = if (text.length > 80) text.take(80) + "…" else text
        return "Dicatat: $shown"
    }

    private fun listNotes(ctx: Context): String {
        val notes = loadNotes(ctx)
        if (notes.isEmpty()) return "Belum ada catatan."
        val sb = StringBuilder("Catatanmu:")
        notes.forEachIndexed { idx, n -> sb.append("\n${idx + 1}. $n") }
        return sb.toString()
    }

    // ---- device info ----

    private fun batteryInfo(ctx: Context): String {
        val sticky = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        if (level < 0 || scale <= 0) return "Level baterai tidak terbaca."
        val pct = level * 100 / scale
        val st = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "sedang mengisi daya"
            BatteryManager.BATTERY_STATUS_FULL -> "penuh"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "sedang dipakai"
            else -> if (pct <= 20) "lemah" else "normal"
        }
        return "Baterai saat ini $pct% ($st)."
    }

    private fun timeInfo(): String {
        val cal = Calendar.getInstance()
        return "Sekarang pukul ${String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))}."
    }

    private fun dateInfo(): String {
        val days = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
        val months = listOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember"
        )
        val cal = Calendar.getInstance()
        val dayName = days[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
        val monthName = months[cal.get(Calendar.MONTH).coerceIn(0, 11)]
        return "Hari ini $dayName, ${cal.get(Calendar.DAY_OF_MONTH)} $monthName ${cal.get(Calendar.YEAR)}."
    }

    // ---- calculator ----

    private class CalcParser(private val s: String) {
        var pos = 0
        private fun peek(): Char = if (pos < s.length) s[pos] else ' '
        fun skip() {
            while (pos < s.length && s[pos] == ' ') pos++
        }
        fun parseExpr(): Double {
            var v = parseTerm()
            while (true) {
                skip()
                when (peek()) {
                    '+' -> { pos++; v += parseTerm() }
                    '-' -> { pos++; v -= parseTerm() }
                    else -> return v
                }
            }
        }
        fun parseTerm(): Double {
            var v = parseFactor()
            while (true) {
                skip()
                when (peek()) {
                    '*' -> { pos++; v *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        v = if (d == 0.0) Double.NaN else v / d
                    }
                    else -> return v
                }
            }
        }
        fun parseFactor(): Double {
            skip()
            return when (peek()) {
                '(' -> {
                    pos++
                    val v = parseExpr()
                    skip()
                    if (peek() == ')') pos++
                    v
                }
                '-' -> { pos++; -parseFactor() }
                '+' -> { pos++; parseFactor() }
                else -> {
                    val start = pos
                    while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                    s.substring(start, pos).toDoubleOrNull() ?: Double.NaN
                }
            }
        }
    }

    private fun evalCalc(expr: String): Double? {
        val p = CalcParser(expr)
        val v = p.parseExpr()
        p.skip()
        if (p.pos != expr.length) return null
        if (v.isNaN() || v.isInfinite()) return null
        return v
    }

    private fun formatNumber(v: Double): String {
        val asLong = v.toLong()
        if (v == asLong.toDouble() && kotlin.math.abs(v) < 1e15) return asLong.toString()
        var t = String.format(java.util.Locale.US, "%.4f", v)
        if (t.contains(".")) t = t.trimEnd('0').trimEnd('.')
        return t
    }
}
