package com.letmemidd.lightos

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.app.PendingIntent
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.letmemidd.lightos.launcher.loadLauncherApps
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Fase 1 agent foundation (v1.2.35): a deterministic Indonesian
 * command router plus a small tool registry the assistant can execute
 * directly (open pages/apps, timer, alarm, torch, calculate, notes,
 * battery/clock info, calendar agenda/create, live web search, attached
 * documents, and ordered multi-step task chains — v1.2.58). Unmatched input falls through to the normal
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
    data class WebSearch(val query: String) : AgentAction()
    data class CalendarAgenda(val startOffsetDays: Int, val spanDays: Int, val query: String = "") : AgentAction()
    data class CalendarCreate(
        val title: String,
        val beginMillis: Long,
        val endMillis: Long,
        val location: String = "",
        val description: String = ""
    ) : AgentAction()
    object DocumentSummary : AgentAction()
    data class DocumentAsk(val question: String) : AgentAction()
    data class TaskChain(val raw: String) : AgentAction()
    data class AgentChain(val raw: String) : AgentAction()
    data class JournalSave(val text: String) : AgentAction()
    data class JournalList(val days: Int) : AgentAction()
    data class BankSave(val text: String) : AgentAction()
    object BankList : AgentAction()
    data class BankSearch(val query: String) : AgentAction()
    data class GradeRecap(val kkm: Int) : AgentAction()
    object EmailList : AgentAction()
    data class EmailSearch(val query: String) : AgentAction()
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

        // Multi-step task prefix: "kerjakan bertahap: A lalu B ..."
        AgentTasks.taskGoalOrNull(q)?.let { return AgentAction.TaskChain(it) }

        // Multi-agent chain: "kerjakan berantai: ..." (Hermes -> OpenClaw -> OpenBot)
        for (cp in listOf("kerjakan berantai:", "tugas berantai:", "rantai agen:", "multi agen:")) {
            if (s.startsWith(cp)) {
                val goal = q.substring(cp.length).trim()
                if (goal.isNotEmpty()) return AgentAction.AgentChain(goal)
            }
        }

        // Force cloud AI: "tanya cloud: ...", "pakai cloud ..."
        val cloudMatch = Regex("""^(?:tanya cloud|pakai cloud|tanya ai cloud)\s*[:\-]?\s+(.+)$""", RegexOption.IGNORE_CASE).find(q)
        if (cloudMatch != null) {
            val cq = cloudMatch.groupValues[1].trim()
            if (cq.isNotEmpty()) return AgentAction.ForceCloud(cq)
        }

        // Live web search (v1.2.58): explicit web requests, breaking
        // news and current prices go to the web, not model memory.
        // Teacher tools (v1.2.61): journal, question bank, grade recap.
        // Before web/calendar so "catat jurnal: ..." is not read as a
        // calendar event and "rekap ..." stays deterministic.
        parseTeacherCommand(q, s)?.let { return it }

        parseWebSearch(q, s)?.let { return it }

        // Calendar: create first ("jadwalkan ..."), then read agendas.
        parseCalendarCreate(q, s)?.let { return it }
        parseCalendarRead(q, s)?.let { return it }

        // Email (IMAP, v1.2.60): "baca email", "cari email tentang ...".
        parseEmailCommand(q, s)?.let { return it }

        // Attached document: summary or a direct question about it.
        parseDocumentCommand(q, s)?.let { return it }

        // Implicit multi-step chain: two or more known commands joined
        // by "lalu"/"kemudian"/";" run as one ordered task.
        val chainParts = AgentTasks.splitSteps(q)
        if (chainParts.size >= 2) {
            var known = 0
            for (part in chainParts) {
                if (parse(part) != null || AgentTasks.isSummaryStep(part) || AgentTasks.isSaveResultStep(part)) known++
            }
            if (known >= 2) return AgentAction.TaskChain(q)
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

    // ---- v1.2.58: web search / calendar / documents parsing ----

    private fun cleanQuery(text: String): String {
        var t = text.trim().trimEnd('.', '!', ',')
        t = t.removeSuffix(" dong").trim().removeSuffix(" ya").trim()
        return t.trim()
    }

    private fun parseWebSearch(q: String, s: String): AgentAction.WebSearch? {
        val explicit = Regex(
            "^(?:tolong\\s+)?(?:cari|carikan|carilah|search|telusuri|googling)\\s+(?:di\\s+)?(?:web|internet|online)\\s*[:\\-]?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(q)
        if (explicit != null) {
            val query = cleanQuery(explicit.groupValues[1])
            if (query.length >= 2) return AgentAction.WebSearch(query)
        }
        val carikan = Regex("^(?:tolong\\s+)?(?:carikan|carilah)\\s+(.+)$", RegexOption.IGNORE_CASE).find(q)
        if (carikan != null) {
            val query = cleanQuery(carikan.groupValues[1])
            // "carikan rute/alamat" is navigation, not web search.
            if (query.length >= 2 && !query.lowercase().startsWith("rute") && !query.lowercase().startsWith("alamat")) {
                return AgentAction.WebSearch(query)
            }
        }
        if (s == "berita hari ini" || s == "berita terbaru" || s == "berita terkini") {
            return AgentAction.WebSearch("Berita Indonesia hari ini")
        }
        val berita = Regex(
            "^berita\\s+(?:terbaru|terkini|hari ini)(?:\\s+(?:tentang|soal|mengenai))?\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(q)
        if (berita != null) {
            val topic = cleanQuery(berita.groupValues[1])
            if (topic.isNotEmpty()) return AgentAction.WebSearch("Berita terbaru tentang $topic")
        }
        // Live prices/currency can only come from the web.
        if ((s.contains("harga") || s.startsWith("kurs")) &&
            (s.contains("hari ini") || s.contains("terbaru") || s.contains("sekarang"))
        ) {
            return AgentAction.WebSearch(cleanQuery(q))
        }
        return null
    }

    private val WEEKDAYS_ID = listOf(
        "minggu" to Calendar.SUNDAY, "senin" to Calendar.MONDAY,
        "selasa" to Calendar.TUESDAY, "rabu" to Calendar.WEDNESDAY,
        "kamis" to Calendar.THURSDAY, "jumat" to Calendar.FRIDAY, "sabtu" to Calendar.SATURDAY
    )

    private val MONTHS_ID = mapOf(
        "januari" to 1, "jan" to 1, "februari" to 2, "feb" to 2,
        "maret" to 3, "mar" to 3, "april" to 4, "apr" to 4, "mei" to 5,
        "juni" to 6, "jun" to 6, "juli" to 7, "jul" to 7,
        "agustus" to 8, "agu" to 8, "september" to 9, "sep" to 9,
        "oktober" to 10, "okt" to 10, "november" to 11, "nov" to 11,
        "desember" to 12, "des" to 12
    )

    private fun adjustHour(hour: Int, period: String?): Int {
        if (period == null) return hour
        return when (period) {
            "pagi" -> if (hour == 12) 0 else hour
            "siang" -> hour
            "sore", "malam" -> if (hour == 12) 0 else if (hour < 12) hour + 12 else hour
            else -> hour
        }
    }

    private fun nextWeekdayOffset(targetDow: Int, aheadOnly: Boolean): Int {
        val todayDow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        var off = (targetDow - todayDow + 7) % 7
        if (off == 0 && aheadOnly) off = 7
        return off
    }

    private fun parseCalendarCreate(q: String, s: String): AgentAction.CalendarCreate? {
        val trigger = Regex(
            "^(?:tolong\\s+)?(?:buatkan|buat|tambahkan|tambah|jadwalkan|catatkan|catat)\\s+(?:acara|jadwal|event|pengingat)?\\s*[:\\-]?\\s*",
            RegexOption.IGNORE_CASE
        )
        if (!trigger.containsMatchIn(q)) return null
        // "catat <teks>" without any date/time hint stays a plain note.
        val hasDateHint = s.contains("besok") || s.contains("lusa") || s.contains("hari ini") ||
            s.contains("jam") || s.contains("pukul") || Regex("\\d{1,2}[/\\-.]\\d{1,2}").containsMatchIn(s) ||
            WEEKDAYS_ID.any { s.contains(" " + it.first + " ") || s.endsWith(" " + it.first) } ||
            Regex("\\d{1,2}\\s+(" + MONTHS_ID.keys.joinToString("|") + ")\\b").containsMatchIn(s)
        if (!hasDateHint) return null

        val cal = Calendar.getInstance()
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val baseDay = cal.get(Calendar.DAY_OF_YEAR)
        val baseYear = cal.get(Calendar.YEAR)

        val numeric = Regex("\\b(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?\\b").find(s)
        val dayMonth = Regex("\\b(\\d{1,2})\\s+(" + MONTHS_ID.keys.joinToString("|") + ")\\b").find(s)
        when {
            numeric != null -> {
                val day = numeric.groupValues[1].toIntOrNull() ?: 1
                val month = numeric.groupValues[2].toIntOrNull() ?: 1
                var year = numeric.groupValues[3].toIntOrNull() ?: baseYear
                if (year < 100) year += 2000
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month - 1)
                cal.set(Calendar.DAY_OF_MONTH, day)
                if (year == baseYear && cal.get(Calendar.DAY_OF_YEAR) < baseDay && numeric.groupValues[3].isEmpty()) {
                    cal.add(Calendar.YEAR, 1)
                }
            }
            dayMonth != null -> {
                val day = dayMonth.groupValues[1].toIntOrNull() ?: 1
                val month = MONTHS_ID[dayMonth.groupValues[2]] ?: 1
                cal.set(Calendar.MONTH, month - 1)
                cal.set(Calendar.DAY_OF_MONTH, day)
                if (cal.get(Calendar.DAY_OF_YEAR) < baseDay) cal.add(Calendar.YEAR, 1)
            }
            s.contains("besok") -> cal.add(Calendar.DAY_OF_YEAR, 1)
            s.contains("lusa") -> cal.add(Calendar.DAY_OF_YEAR, 2)
            else -> {
                val wd = WEEKDAYS_ID.firstOrNull { s.contains(it.first) }
                if (wd != null && !s.contains("minggu ini")) {
                    cal.add(Calendar.DAY_OF_YEAR, nextWeekdayOffset(wd.second, s.contains("depan")))
                }
            }
        }

        var hour = 9
        var minute = 0
        val colon = Regex("(\\d{1,2})[:.](\\d{2})\\s*(pagi|siang|sore|malam)?").find(s)
        val jam = Regex("(?:jam|pukul)\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(pagi|siang|sore|malam)?").find(s)
        val bare = Regex("\\b(\\d{1,2})\\s+(pagi|siang|sore|malam)\\b").find(s)
        when {
            colon != null -> {
                hour = adjustHour(colon.groupValues[1].toIntOrNull() ?: 9, colon.groupValues[3].ifEmpty { null })
                minute = colon.groupValues[2].toIntOrNull() ?: 0
            }
            jam != null -> {
                hour = adjustHour(jam.groupValues[1].toIntOrNull() ?: 9, jam.groupValues[3].ifEmpty { null })
                minute = jam.groupValues[2].toIntOrNull() ?: 0
            }
            bare != null -> {
                hour = adjustHour(bare.groupValues[1].toIntOrNull() ?: 9, bare.groupValues[2])
            }
        }
        cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))

        var durationMin = 60
        val dur = Regex("(?:selama|durasi)\\s*(\\d+)\\s*(menit|jam)").find(s)
        if (dur != null) {
            val v = dur.groupValues[1].toIntOrNull() ?: 60
            durationMin = if (dur.groupValues[2] == "jam") v * 60 else v
        }
        durationMin = durationMin.coerceIn(5, 24 * 60)

        // Title: original text minus trigger, date/time/duration phrases.
        var t = trigger.replace(q, "").trim()
        var location = ""
        val locMatch = Regex("\\s+di\\s+([^,;]+)$").find(t)
        if (locMatch != null) {
            val cand = locMatch.groupValues[1].trim()
            if (cand.split(Regex("\\s+")).size <= 4 && !cand.any { it.isDigit() }) {
                location = cand
                t = t.substring(0, locMatch.range.first).trim()
            }
        }
        t = Regex("\\b(?:tanggal\\s+)?\\d{1,2}[/-]\\d{1,2}(?:[/-]\\d{2,4})?\\b", RegexOption.IGNORE_CASE).replace(t, " ")
        t = Regex("\\b\\d{1,2}\\s+(?:" + MONTHS_ID.keys.joinToString("|") + ")\\b", RegexOption.IGNORE_CASE).replace(t, " ")
        for ((name, _) in WEEKDAYS_ID) {
            t = Regex("\\b$name(?:\\s+depan|\\s+ini)?\\b", RegexOption.IGNORE_CASE).replace(t, " ")
        }
        t = Regex("\\b(?:besok|lusa|hari ini)\\b", RegexOption.IGNORE_CASE).replace(t, " ")
        t = Regex("(?:jam|pukul)\\s*\\d{1,2}(?:[:.]\\d{2})?\\s*(?:pagi|siang|sore|malam)?", RegexOption.IGNORE_CASE).replace(t, " ")
        t = Regex("\\b\\d{1,2}[:.]\\d{2}\\s*(?:pagi|siang|sore|malam)?\\b", RegexOption.IGNORE_CASE).replace(t, " ")
        t = Regex("\\b\\d{1,2}\\s+(?:pagi|siang|sore|malam)\\b", RegexOption.IGNORE_CASE).replace(t, " ")
        t = Regex("\\b(?:selama|durasi)\\s*\\d+\\s*(?:menit|jam)\\b", RegexOption.IGNORE_CASE).replace(t, " ")
        t = t.replace(Regex("\\s+"), " ").trim().trim(' ', ',', ';', ':', '-', '.')
        t = Regex("^(?:pada|di|jam|pukul)\\s+", RegexOption.IGNORE_CASE).replace(t, "").trim()
        if (t.lowercase().startsWith("acara ")) t = t.substring(6).trim()
        if (t.isBlank()) t = "Acara"

        val begin = cal.timeInMillis
        return AgentAction.CalendarCreate(t, begin, begin + durationMin * 60_000L, location)
    }

    private fun parseCalendarRead(q: String, s: String): AgentAction.CalendarAgenda? {
        val createLike = s.startsWith("buatkan") || s.startsWith("buat ") || s.startsWith("tambah") || s.startsWith("jadwalkan")
        if (createLike) return null
        val wants = s.contains("agenda") ||
            (s.contains("jadwal") && !s.contains("jadwal belajar") && !s.contains("jadwalkan")) ||
            (s.contains("acara") && (s.contains("hari ini") || s.contains("besok") || s.contains("lusa") ||
                s.contains("saya") || s.contains("ku") || s.contains("apa")))
        if (!wants) return null

        var offset = 0
        var span = 1
        when {
            s.contains("lusa") -> { offset = 2; span = 1 }
            s.contains("besok") -> { offset = 1; span = 1 }
            s.contains("minggu ini") || s.contains("seminggu") || s.contains("7 hari") -> { offset = 0; span = 7 }
            else -> {
                val wd = WEEKDAYS_ID.firstOrNull { (name, _) ->
                    Regex("\\b$name\\b").containsMatchIn(s)
                }
                if (wd != null) {
                    offset = nextWeekdayOffset(wd.second, s.contains("depan"))
                    span = 1
                }
            }
        }
        if (s.contains("hari ini")) { offset = 0; span = if (span == 7) 7 else 1 }

        var query = ""
        val about = Regex("(?:tentang|soal)\\s+(.+)$", RegexOption.IGNORE_CASE).find(q)
        if (about != null) query = cleanQuery(about.groupValues[1])
        return AgentAction.CalendarAgenda(offset, span, query)
    }

    private fun parseDocumentCommand(q: String, s: String): AgentAction? {
        val ask = Regex(
            "^(?:tolong\\s+)?(?:tanya|tanyakan)\\s+(?:tentang\\s+)?(?:isi\\s+)?(?:dokumen|file)(?:\\s+ini)?\\s*[:\\-]\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(q)
        if (ask != null) {
            val question = cleanQuery(ask.groupValues[1])
            if (question.isNotEmpty()) return AgentAction.DocumentAsk(question)
        }
        val mentionsDoc = s.contains("dokumen") || s.contains("file ini") || s == "isi dokumen"
        if (mentionsDoc && (s.contains("ringkas") || s.contains("rangkum") || s.contains("isi") ||
                s.contains("apa") || s.contains("baca") || s.contains("tentang"))
        ) {
            return AgentAction.DocumentSummary
        }
        return null
    }

    // ---- v1.2.58: web / calendar / document execution ----

    private suspend fun webSearchText(query: String, aiAnswer: AiAnswer?): String {
        val research = try {
            WebSearch.research(query)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            WebSearch.Research(query, emptyList())
        }
        if (research.results.isEmpty()) {
            return "Pencarian web tidak menemukan hasil untuk \u201c$query\u201d. Periksa koneksi internet lalu coba lagi."
        }
        val sources = WebSearch.formatSources(research.results)
        if (aiAnswer == null) return "Hasil pencarian web untuk \u201c$query\u201d:\n\n$sources"
        val context = WebSearch.formatContext(research, 4500)
        val prompt = "Pertanyaan pengguna: $query\n\nHasil pencarian web terbaru:\n$context\n\n" +
            "Jawab pertanyaan itu dalam Bahasa Indonesia berdasarkan hasil pencarian di atas. " +
            "Sebutkan sumbernya (judul dan URL) untuk klaim penting. " +
            "Bila hasil pencarian tidak cukup untuk menjawab, akui dengan jujur."
        val answer = try {
            aiAnswer(prompt)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (answer.isNullOrBlank()) return "Hasil pencarian web untuk \u201c$query\u201d:\n\n$sources"
        val shortSources = research.results.take(5).joinToString("\n") { r ->
            "\u2022 " + r.title.ifBlank { r.url } + " \u2014 " + r.url
        }
        return answer.trim() + "\n\nSumber:\n$shortSources"
    }

    private fun startOfDayMillis(offsetDays: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return cal.timeInMillis
    }

    private fun calendarAgendaText(ctx: Context, action: AgentAction.CalendarAgenda): String {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return "Izin Kalender belum aktif. Buka Pengaturan > Perizinan > Kalender, aktifkan izinya, lalu minta lagi \u201cjadwal hari ini\u201d."
        }
        val idLocale = Locale.forLanguageTag("id-ID")
        val begin = startOfDayMillis(action.startOffsetDays)
        val calEnd = Calendar.getInstance()
        calEnd.timeInMillis = begin
        calEnd.add(Calendar.DAY_OF_YEAR, action.spanDays)
        val end = calEnd.timeInMillis
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(begin.toString()).appendPath(end.toString()).build()
        val proj = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY
        )
        val fmtFull = SimpleDateFormat("EEEE, d MMM yyyy HH:mm", idLocale)
        val fmtDay = SimpleDateFormat("EEEE, d MMM yyyy", idLocale)
        val fmtTime = SimpleDateFormat("HH:mm", idLocale)
        val lines = mutableListOf<String>()
        var total = 0
        try {
            ctx.contentResolver.query(uri, proj, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                val iTitle = c.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val iBegin = c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val iEnd = c.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val iLoc = c.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                val iAllDay = c.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                while (c.moveToNext()) {
                    val title = c.getString(iTitle).orEmpty()
                    val b = c.getLong(iBegin)
                    val e = c.getLong(iEnd)
                    val loc = if (iLoc >= 0) c.getString(iLoc).orEmpty() else ""
                    val allDay = iAllDay >= 0 && c.getInt(iAllDay) != 0
                    val q = action.query.trim()
                    if (q.isNotEmpty() && !title.contains(q, ignoreCase = true) && !loc.contains(q, ignoreCase = true)) continue
                    total++
                    if (lines.size >= 20) continue
                    val whenText = if (allDay) {
                        fmtDay.format(Date(b))
                    } else {
                        val sameDay = fmtDay.format(Date(b)) == fmtDay.format(Date(e))
                        if (sameDay) fmtFull.format(Date(b)) + "\u2013" + fmtTime.format(Date(e))
                        else fmtFull.format(Date(b)) + " \u2013 " + fmtFull.format(Date(e))
                    }
                    lines.add("\u2022 $whenText \u2014 " + title.ifBlank { "(tanpa judul)" } +
                        if (loc.isNotBlank()) " ($loc)" else "")
                }
            }
        } catch (e: SecurityException) {
            return "Izin Kalender belum aktif. Buka Pengaturan > Perizinan > Kalender, aktifkan izinya, lalu minta lagi."
        } catch (e: Exception) {
            return "Kalender tidak bisa dibaca: " + (e.message ?: "error") + "."
        }
        val header = when {
            action.startOffsetDays == 1 && action.spanDays == 1 -> "Jadwal besok"
            action.startOffsetDays == 2 && action.spanDays == 1 -> "Jadwal lusa"
            action.spanDays >= 7 -> "Jadwal 7 hari ke depan"
            action.startOffsetDays == 0 && action.spanDays == 1 -> "Jadwal hari ini"
            else -> "Jadwal"
        }
        if (total == 0) {
            return if (action.query.isNotBlank()) "$header tidak ditemukan untuk \u201c${action.query}\u201d."
            else "$header kosong — tidak ada acara pada rentang itu."
        }
        val sb = StringBuilder("$header ($total acara):")
        for (line in lines) sb.append("\n").append(line)
        if (total > lines.size) sb.append("\n\u2026dan ").append(total - lines.size).append(" acara lain.")
        return sb.toString()
    }

    private fun calendarCreateText(ctx: Context, action: AgentAction.CalendarCreate): String {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return "Izin Kalender belum aktif. Buka Pengaturan > Perizinan > Kalender, aktifkan izinya, lalu minta lagi membuat acaranya."
        }
        var fallbackId = -1L
        var writableId = -1L
        try {
            val proj = arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.VISIBLE,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
            )
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
                val iId = c.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val iVis = c.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)
                val iAccess = c.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
                while (c.moveToNext()) {
                    if (c.getInt(iVis) == 0) continue
                    val id = c.getLong(iId)
                    if (fallbackId < 0L) fallbackId = id
                    if (c.getInt(iAccess) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) {
                        writableId = id
                        break
                    }
                }
            }
        } catch (e: Exception) {
            return "Kalender tidak bisa dibuka: " + (e.message ?: "error") + "."
        }
        val calId = if (writableId >= 0L) writableId else fallbackId
        if (calId < 0L) {
            return "Tidak ada kalender yang bisa ditulis di perangkat ini. Buat atau aktifkan kalender dulu di aplikasi Kalender."
        }
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.TITLE, action.title)
            put(CalendarContract.Events.DTSTART, action.beginMillis)
            put(CalendarContract.Events.DTEND, action.endMillis)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
            put(CalendarContract.Events.DESCRIPTION, action.description.ifBlank { "Dibuat oleh agen LightOS" })
            if (action.location.isNotBlank()) put(CalendarContract.Events.EVENT_LOCATION, action.location)
        }
        return try {
            val uri = ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: return "Acara gagal ditambahkan ke kalender."
            val fmt = SimpleDateFormat("EEEE, d MMM yyyy HH:mm", Locale.forLanguageTag("id-ID"))
            val fmtTime = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))
            "Acara \u201c${action.title}\u201d ditambahkan pada " + fmt.format(Date(action.beginMillis)) +
                "\u2013" + fmtTime.format(Date(action.endMillis)) +
                if (action.location.isNotBlank()) " di ${action.location}." else "."
        } catch (e: SecurityException) {
            "Izin Kalender belum aktif. Buka Pengaturan > Perizinan > Kalender, aktifkan izinya, lalu coba lagi."
        } catch (e: Exception) {
            "Acara gagal ditambahkan: " + (e.message ?: "error") + "."
        }
    }

    private suspend fun documentSummaryText(documentText: String?, aiAnswer: AiAnswer?): String {
        if (documentText.isNullOrBlank()) {
            return "Belum ada dokumen yang dilampirkan. Buka aplikasi Agen lalu ketuk tombol \u201c+\u201d di samping kotak Tujuan, pilih berkasnya, lalu minta ringkasannya."
        }
        if (aiAnswer == null) {
            return "AI tidak tersedia untuk merangkum dokumen saat ini; berikut awal dokumen:\n" + documentText.take(1800)
        }
        val sample = DocumentReader.sampleForSummary(documentText, 9000)
        val ans = try {
            aiAnswer(
                "Ringkas dokumen berikut dalam Bahasa Indonesia yang padat dan setia pada isi. " +
                    "Pertahankan poin, nama, angka dan tanggal penting.\n\nDokumen:\n$sample"
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (ans.isNullOrBlank()) return "AI tidak tersedia untuk merangkum dokumen saat ini; berikut awal dokumen:\n" + documentText.take(1800)
        return ans.trim()
    }

    private suspend fun documentAskText(documentText: String?, question: String, aiAnswer: AiAnswer?): String {
        if (documentText.isNullOrBlank()) {
            return "Belum ada dokumen yang dilampirkan. Buka aplikasi Agen lalu ketuk tombol \u201c+\u201d di samping kotak Tujuan, pilih berkasnya, lalu tanyakan isinya."
        }
        val excerpts = DocumentReader.relevantExcerpts(documentText, question, 4500)
        if (aiAnswer == null) {
            return "Bagian dokumen yang relevan dengan pertanyaanmu:\n" + excerpts
        }
        val ans = try {
            aiAnswer(
                "Jawab pertanyaan berikut HANYA berdasarkan kutipan dokumen ini, dalam Bahasa Indonesia. " +
                    "Bila jawabannya tidak ada di kutipan, akui dengan jujur.\n\nPertanyaan: $question\n\nKutipan dokumen:\n$excerpts"
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (ans.isNullOrBlank()) return "Bagian dokumen yang relevan dengan pertanyaanmu:\n" + excerpts
        return ans.trim()
    }

    // ---- v1.2.60: email (IMAP) parsing + execution ----

    private fun parseEmailCommand(q: String, s: String): AgentAction? {
        val mentions = s.contains("email") || s.contains("inbox") || s.contains("kotak masuk")
        if (!mentions) return null
        val search = Regex(
            "^(?:tolong\\s+)?(?:cari|carikan|search)\\s+(?:di\\s+)?(?:email|inbox|kotak masuk)(?:\\s+(?:tentang|soal|mengenai))?\\s*[:\\-]?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(q)
        if (search != null) {
            val query = cleanQuery(search.groupValues[1])
            if (query.length >= 2) return AgentAction.EmailSearch(query)
        }
        val readVerb = s.contains("baca") || s.contains("cek") || s.contains("lihat") ||
            s.contains("ringkas") || s.contains("rangkum") || s.contains("tampilkan") ||
            s.contains("terbaru") || s.contains("ada email") || s == "email" ||
            s == "inbox" || s.contains("kotak masuk")
        // "buka email/gmail" stays an app-open command, not a read.
        if (readVerb && !s.startsWith("buka ") && !s.startsWith("bukakan ")) {
            return AgentAction.EmailList
        }
        return null
    }

    private suspend fun emailText(ctx: Context, query: String?, aiAnswer: AiAnswer?): String {
        if (!EmailTools.isOn(ctx)) {
            return "Email belum aktif. Isi akun IMAP-mu di Pengaturan Asisten > Email, aktifkan saklarnya, lalu minta lagi."
        }
        if (!EmailTools.loadAccount(ctx).configured || !EmailTools.hasPassword(ctx)) {
            return "Akun email belum diatur. Buka Pengaturan Asisten > Email, isi alamat, server, dan kata sandi aplikasi, lalu ketuk Uji Email."
        }
        val messages = try {
            if (query.isNullOrBlank()) EmailTools.fetchRecent(ctx, 8) else EmailTools.search(ctx, query, 5)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return "Email gagal dibaca: " + (e.message ?: "error") + "."
        }
        if (messages.isEmpty()) {
            return if (query.isNullOrBlank()) "Tidak ada email di kotak masuk."
            else "Tidak ada email yang cocok dengan \u201c$query\u201d."
        }
        val sb = StringBuilder()
        sb.append(if (query.isNullOrBlank()) "Email terbaru (${messages.size}):" else "Email tentang \u201c$query\u201d (${messages.size}):")
        for (m in messages) {
            sb.append("\n\u2022 ").append(m.from.ifBlank { "(pengirim ?)" })
            sb.append(" \u2014 ").append(m.subject.ifBlank { "(tanpa subjek)" })
            if (m.dateText.isNotBlank()) sb.append(" (").append(m.dateText).append(")")
            if (m.body.isNotBlank()) sb.append("\n  ").append(m.body.take(240).replace("\n", " "))
        }
        val listText = sb.toString()
        if (aiAnswer == null) return listText
        val bodies = messages.joinToString("\n\n---\n\n") { m ->
            "Dari: " + m.from + "\nSubjek: " + m.subject + "\nTanggal: " + m.dateText + "\nIsi:\n" + m.body.take(2600)
        }
        val ans = try {
            aiAnswer(
                "Ringkas email-email berikut dalam Bahasa Indonesia: siapa mengirim apa, hal penting dan tenggat bila ada. " +
                    "Jangan mengarang isi di luar email.\n\n" + bodies.take(9000)
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (ans.isNullOrBlank()) return listText
        return ans.trim() + "\n\nDaftar email:\n" + listText.take(1400)
    }

    // ---- v1.2.61: teacher commands (journal, bank soal, grade recap) ----

    private fun parseTeacherCommand(q: String, s: String): AgentAction? {
        // Grade/attendance recap from the attached sheet.
        if (s.contains("rekap") && (s.contains("nilai") || s.contains("absen") || s.contains("excel") ||
                s.contains("dokumen") || s.contains("data") || s == "rekap") ||
            s.startsWith("statistik nilai") || s.startsWith("statistik absen")
        ) {
            val kkm = Regex("kkm\\s*(\\d{1,3})").find(s)?.groupValues?.get(1)?.toIntOrNull() ?: 75
            return AgentAction.GradeRecap(kkm.coerceIn(0, 100))
        }
        // Teaching journal.
        val journalSave = Regex(
            "^(?:catat|tulis|simpan)\\s+jurnal\\s*[:\\-]?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(q)
        if (journalSave != null) {
            val text = journalSave.groupValues[1].trim()
            if (text.isNotEmpty()) return AgentAction.JournalSave(text)
        }
        if (s == "jurnal hari ini" || s == "jurnal hari ini dong") return AgentAction.JournalList(1)
        if (s.contains("jurnal") && (s.contains("minggu ini") || s.contains("tampilkan jurnal") ||
                s.contains("lihat jurnal") || s.contains("jurnal 7 hari"))) {
            return AgentAction.JournalList(7)
        }
        // Question bank.
        for (prefix in listOf("simpan soal:", "simpan ke bank soal:", "tambahkan soal:", "tambahkan ke bank soal:", "simpan di bank soal:")) {
            if (s.startsWith(prefix)) {
                val text = q.substring(prefix.length).trim()
                if (text.isNotEmpty()) return AgentAction.BankSave(text)
            }
        }
        if (s == "bank soal" || s == "daftar soal" || s == "tampilkan bank soal" ||
            s == "lihat bank soal" || s == "isi bank soal"
        ) {
            return AgentAction.BankList
        }
        val bankSearch = Regex(
            "^(?:cari|search)\\s+(?:di\\s+)?bank soal\\s*(?:tentang|soal)?\\s*[:\\-]?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(q)
        if (bankSearch != null) {
            val query = cleanQuery(bankSearch.groupValues[1])
            if (query.length >= 2) return AgentAction.BankSearch(query)
        }
        return null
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

    suspend fun execute(
        ctx: Context,
        action: AgentAction,
        aiAnswer: AiAnswer? = null,
        documentText: String? = null,
        onProgress: (suspend (String) -> Unit)? = null,
        openBareApp: ((String) -> String?)? = null,
        plannerHint: String? = null,
        agentId: String? = null,
        navigate: (String) -> Unit
    ): String {
        // Capability locks (v1.2.60): per-agent profile switches enforced here.
        val lockedKind = when (action) {
            is AgentAction.WebSearch -> "web"
            is AgentAction.ReadScreen, is AgentAction.TapTarget, is AgentAction.TypeText,
            is AgentAction.BackKey, is AgentAction.HomeKey, is AgentAction.StartMonitoring,
            is AgentAction.ConfirmTap -> "layar"
            is AgentAction.DraftReply, is AgentAction.ConfirmPending -> "kirim"
            else -> null
        }
        if (lockedKind != null && AgentProfiles.isLocked(ctx, agentId, lockedKind)) {
            val what = when (lockedKind) {
                "web" -> "riset web"
                "kirim" -> "draf balasan"
                else -> "aksi layar"
            }
            return "Aksi $what dikunci di profil agen ini. Aktifkan lagi di halaman Agen > Agen terpilih > Atur tugas."
        }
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
            is AgentAction.WebSearch -> webSearchText(action.query, aiAnswer)
            is AgentAction.CalendarAgenda -> calendarAgendaText(ctx, action)
            is AgentAction.CalendarCreate -> calendarCreateText(ctx, action)
            AgentAction.DocumentSummary -> documentSummaryText(documentText, aiAnswer)
            is AgentAction.DocumentAsk -> documentAskText(documentText, action.question, aiAnswer)
            is AgentAction.TaskChain -> AgentTasks.run(
                ctx, action.raw,
                navigate = navigate,
                aiAnswer = aiAnswer,
                documentText = documentText,
                openBareApp = openBareApp,
                onProgress = onProgress,
                plannerHint = plannerHint,
                agentId = agentId
            )
            is AgentAction.AgentChain -> AgentTasks.runChain(
                ctx, action.raw,
                navigate = navigate,
                aiAnswer = aiAnswer,
                documentText = documentText,
                openBareApp = openBareApp,
                onProgress = onProgress,
                plannerHint = plannerHint,
                agentId = agentId
            )
            AgentAction.EmailList -> emailText(ctx, null, aiAnswer)
            is AgentAction.EmailSearch -> emailText(ctx, action.query, aiAnswer)
            is AgentAction.JournalSave -> JournalStore.add(ctx, action.text)
            is AgentAction.JournalList -> JournalStore.list(ctx, action.days)
            is AgentAction.BankSave -> BankSoal.add(ctx, action.text)
            AgentAction.BankList -> BankSoal.list(ctx)
            is AgentAction.BankSearch -> BankSoal.search(ctx, action.query)
            is AgentAction.GradeRecap -> if (documentText.isNullOrBlank()) {
                "Lampirkan dulu berkas nilai/absennya (Excel .xlsx, CSV, atau foto tabel) lewat tombol \u201c+\u201d di samping kotak Tujuan halaman Agen, lalu minta rekap lagi."
            } else {
                GradeRecap.compute(documentText, action.kkm)
            }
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
