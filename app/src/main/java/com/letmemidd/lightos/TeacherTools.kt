package com.letmemidd.lightos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Teacher helpers (v1.2.61): teaching journal ("jurnal mengajar"),
 * a personal question bank ("bank soal"), and deterministic grade /
 * attendance recaps computed from attached spreadsheet text (XLSX
 * extracted by [DocumentReader] or plain CSV). All computation for
 * grades is plain arithmetic here — never delegated to a model — and
 * student names stay on the device unless the user asks an AI about
 * the document themselves.
 */
object JournalStore {

    private const val KEY = "jurnal_v1"
    private const val MAX = 400

    data class Entry(val atMillis: Long, val text: String)

    fun load(ctx: Context): List<Entry> {
        val raw = AgentSchedules.prefs(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<Entry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val t = o.optString("x").trim()
                if (t.isEmpty()) continue
                out.add(Entry(o.optLong("t", 0L), t))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(ctx: Context, text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return "Isi jurnal kosong — tulis misalnya: catat jurnal: kelas XII-1 turunan, 2 siswa izin."
        val entries = load(ctx).toMutableList()
        entries.add(0, Entry(System.currentTimeMillis(), clean.take(2000)))
        val capped = entries.take(MAX)
        val arr = JSONArray()
        for (e in capped) arr.put(JSONObject().put("t", e.atMillis).put("x", e.text))
        AgentSchedules.prefs(ctx).edit().putString(KEY, arr.toString()).apply()
        val fmt = SimpleDateFormat("d MMM yyyy HH:mm", Locale.forLanguageTag("id-ID"))
        return "Jurnal tersimpan (" + fmt.format(java.util.Date(entries[0].atMillis)) + "): " + clean.take(300)
    }

    private fun isSameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR) &&
            ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR)
    }

    fun todayEntries(ctx: Context): List<Entry> {
        val now = System.currentTimeMillis()
        return load(ctx).filter { isSameDay(it.atMillis, now) }
    }

    /** One-line-per-entry rendering used by the morning briefing. */
    fun todayLines(ctx: Context): List<String> {
        val fmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))
        return todayEntries(ctx).map { fmt.format(java.util.Date(it.atMillis)) + " " + it.text }
    }

    fun list(ctx: Context, days: Int): String {
        val cutoff = System.currentTimeMillis() - days.toLong() * 24 * 60 * 60 * 1000
        val items = load(ctx).filter { it.atMillis >= cutoff }
        if (items.isEmpty()) {
            return "Belum ada jurnal " + (if (days <= 1) "hari ini" else days.toString() + " hari terakhir") +
                ". Mulai dengan: catat jurnal: <materi, kelas, siswa tidak masuk>."
        }
        val fmt = SimpleDateFormat("EEE d MMM HH:mm", Locale.forLanguageTag("id-ID"))
        val sb = StringBuilder("Jurnal mengajar (" + items.size + " catatan):")
        for (e in items) {
            sb.append("\n• ").append(fmt.format(java.util.Date(e.atMillis))).append(" — ").append(e.text)
        }
        return sb.toString().take(6000)
    }
}

object BankSoal {

    private const val KEY = "bank_soal_v1"
    private const val MAX = 200

    data class Item(val atMillis: Long, val text: String)

    fun load(ctx: Context): List<Item> {
        val raw = AgentSchedules.prefs(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<Item>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val t = o.optString("x").trim()
                if (t.isEmpty()) continue
                out.add(Item(o.optLong("t", 0L), t))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(ctx: Context, text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return "Soal kosong. Contoh: simpan soal: Jika f(x)=x²+2x, turunan pertamanya adalah…"
        val items = load(ctx).toMutableList()
        items.add(0, Item(System.currentTimeMillis(), clean.take(4000)))
        val arr = JSONArray()
        for (i in items.take(MAX)) arr.put(JSONObject().put("t", i.atMillis).put("x", i.text))
        AgentSchedules.prefs(ctx).edit().putString(KEY, arr.toString()).apply()
        return "Soal tersimpan di bank soal (total " + minOf(items.size, MAX) + "). Ambil lagi dengan: cari bank soal tentang <topik>."
    }

    fun list(ctx: Context): String {
        val items = load(ctx)
        if (items.isEmpty()) return "Bank soal masih kosong. Simpan dengan: simpan soal: <teks soal dan pembahasan>."
        val sb = StringBuilder("Bank soal (" + items.size + " soal):")
        items.take(30).forEachIndexed { idx, item ->
            sb.append("\n").append(idx + 1).append(". ").append(item.text.replace("\n", " ").take(220))
        }
        if (items.size > 30) sb.append("\n…dan ").append(items.size - 30).append(" lainnya. Pakai cari bank soal tentang <topik> untuk menyaring.")
        return sb.toString().take(6000)
    }

    fun search(ctx: Context, query: String): String {
        val q = query.trim()
        if (q.isEmpty()) return list(ctx)
        val items = load(ctx).filter { it.text.contains(q, ignoreCase = true) }
        if (items.isEmpty()) return "Tidak ada soal di bank tentang \u201c$q\u201d. Bank berisi " + load(ctx).size + " soal."
        val sb = StringBuilder("Soal tentang \u201c$q\u201d (" + items.size + " ditemukan):")
        items.take(10).forEachIndexed { idx, item ->
            sb.append("\n\n").append(idx + 1).append(". ").append(item.text.take(900))
        }
        return sb.toString().take(8000)
    }
}

/**
 * Deterministic recap of a grades/attendance sheet. Input is plain
 * text: XLSX extraction joins cells with " | ", CSV may use , ; or tab.
 * Header row must contain a name column (nama) plus a score column
 * (nilai/skor) and/or a status column (status/kehadiran/keterangan).
 */
object GradeRecap {

    fun compute(text: String, kkm: Int = 75): String {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return "Dokumen kosong — lampirkan berkas nilai/absennya dulu."
        val delims = listOf('|', ';', '\t', ',')
        var headerIdx = -1
        var delim = '|'
        var cells: List<String> = emptyList()
        for (d in delims) {
            for ((idx, line) in lines.withIndex()) {
                val parts = splitRow(line, d)
                if (parts.size < 2) continue
                val low = parts.map { it.lowercase() }
                val hasName = low.any { isNameHeader(it) }
                val hasScore = low.any { isScoreHeader(it) }
                val hasStatus = low.any { isStatusHeader(it) }
                if (hasName && (hasScore || hasStatus)) {
                    headerIdx = idx; delim = d; cells = parts
                    break
                }
            }
            if (headerIdx >= 0) break
        }
        if (headerIdx < 0) {
            return "Kolom tidak dikenali. Pastikan baris judul berisi misalnya: Nama | Nilai | Status " +
                "(atau Nama,Nilai,Status pada CSV). Untuk Excel, lampirkan berkas .xlsx atau simpan sebagai CSV."
        }
        val low = cells.map { it.lowercase() }
        val nameCol = low.indexOfFirst { isNameHeader(it) }.let { if (it < 0) 0 else it }
        val scoreCol = low.indexOfFirst { isScoreHeader(it) }
        val statusCol = low.indexOfFirst { isStatusHeader(it) }

        data class Row(val name: String, val score: Double?, val status: String)
        val rows = mutableListOf<Row>()
        for (i in headerIdx + 1 until lines.size) {
            val parts = splitRow(lines[i], delim)
            if (parts.size < 2 && scoreCol < 0 && statusCol < 0) continue
            fun cell(col: Int): String = if (col in parts.indices) parts[col].trim() else ""
            val name = cell(nameCol).ifBlank { if (parts.isNotEmpty()) parts[0].trim() else "" }
            if (name.isEmpty()) continue
            val score = if (scoreCol >= 0) parseNumber(cell(scoreCol)) else null
            val status = if (statusCol >= 0) cell(statusCol) else ""
            if (score == null && status.isEmpty() && scoreCol >= 0) {
                // Likely a footer/total row; skip unless it has a status.
                continue
            }
            rows.add(Row(name, score, status))
        }
        if (rows.isEmpty()) return "Tidak ada baris data terbaca di bawah baris judul. Periksa kembali berkasnya."

        val sb = StringBuilder()
        sb.append("Rekap dari ").append(rows.size).append(" baris data")
        if (scoreCol >= 0) sb.append(" (KKM ").append(kkm).append(")")

        val scored = rows.filter { it.score != null }
        if (scoreCol >= 0) {
            if (scored.isEmpty()) {
                sb.append(".\nNilai tidak terbaca: pastikan kolom nilai berisi angka (mis. 85 atau 85,5).")
            } else {
                val values = scored.map { it.score!! }.sorted()
                val mean = values.average()
                val median = if (values.size % 2 == 1) {
                    values[values.size / 2]
                } else {
                    (values[values.size / 2 - 1] + values[values.size / 2]) / 2.0
                }
                val top = scored.maxByOrNull { it.score!! }!!
                val bottom = scored.minByOrNull { it.score!! }!!
                val passed = scored.filter { it.score!! >= kkm }
                sb.append(":\n• Rata-rata: ").append(fmt1(mean))
                    .append("   • Median: ").append(fmt1(median))
                    .append("\n• Tertinggi: ").append(top.name).append(" (").append(fmt1(top.score!!)).append(")")
                    .append("   • Terendah: ").append(bottom.name).append(" (").append(fmt1(bottom.score!!)).append(")")
                    .append("\n• Tuntas (≥ ").append(kkm).append("): ").append(passed.size)
                    .append(" siswa (").append(fmt1(passed.size * 100.0 / scored.size)).append("%)")
                    .append("   • Belum tuntas: ").append(scored.size - passed.size)
                val remedial = scored.filter { it.score!! < kkm }.sortedBy { it.score!! }
                if (remedial.isNotEmpty()) {
                    sb.append("\nDaftar remedial (terendah dulu):")
                    remedial.take(25).forEach { sb.append("\n• ").append(it.name).append(" — ").append(fmt1(it.score!!)) }
                    if (remedial.size > 25) sb.append("\n…dan ").append(remedial.size - 25).append(" siswa lain belum tuntas.")
                }
                val top5 = scored.sortedByDescending { it.score!! }.take(5)
                sb.append("\nTeratas: ").append(top5.joinToString(", ") { it.name + " (" + fmt1(it.score!!) + ")" })
            }
        }

        if (statusCol >= 0) {
            val counts = linkedMapOf<String, Int>()
            for (r in rows) {
                val key = r.status.ifBlank { "(kosong)" }
                counts[key] = (counts[key] ?: 0) + 1
            }
            sb.append("\nStatus kehadiran:")
            for ((k, v) in counts) sb.append(" ").append(k).append(" ").append(v).append(";")
            val absent = rows.filter {
                val st = it.status.lowercase()
                st.isNotEmpty() && !st.contains("hadir") && !st.contains("masuk")
            }
            if (absent.isNotEmpty()) {
                sb.append("\nTidak hadir:")
                absent.take(25).forEach { sb.append("\n• ").append(it.name).append(" — ").append(it.status) }
                if (absent.size > 25) sb.append("\n…dan ").append(absent.size - 25).append(" siswa lain.")
            }
        }
        return sb.toString().take(7000)
    }

    private fun fmt1(v: Double): String {
        val s = String.format(Locale.US, "%.1f", v)
        return if (s.endsWith(".0")) s.dropLast(2) else s.replace('.', ',')
    }

    private fun splitRow(line: String, delim: Char): List<String> =
        line.split(delim).map { it.trim().trim('"') }

    private fun isNameHeader(h: String): Boolean =
        h == "nama" || h.contains("nama siswa") || h.endsWith("nama") || h == "siswa" || h == "name"

    private fun isScoreHeader(h: String): Boolean =
        h.contains("nilai") || h.contains("skor") || h == "hasil" || h.contains("hasil akhir") || h == "score"

    private fun isStatusHeader(h: String): Boolean =
        h.contains("status") || h.contains("kehadiran") || h == "keterangan" || h.contains("ket")

    /** Indonesian-friendly number parse: 85, 85.5, 85,5, 1.250,5 → Double. */
    fun parseNumber(cell: String): Double? {
        var t = cell.trim().replace(" ", "")
        if (t.isEmpty()) return null
        t = t.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }
        if (t.isEmpty() || t == "-") return null
        val hasDot = t.contains('.')
        val hasComma = t.contains(',')
        val v: String = when {
            hasDot && hasComma -> {
                // Last separator is the decimal one.
                if (t.lastIndexOf(',') > t.lastIndexOf('.')) t.replace(".", "").replace(',', '.')
                else t.replace(",", "")
            }
            hasComma -> {
                val parts = t.split(',')
                if (parts.size == 2 && parts[1].length in 1..2) t.replace(',', '.')
                else t.replace(",", "")
            }
            else -> t
        }
        return v.toDoubleOrNull()
    }
}
