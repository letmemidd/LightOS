package com.letmemidd.lightos.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.roundToInt

/**
 * Shared keyboard pad (v1.2.63 in-app floating panel; v1.2.64 also as
 * a system IME in LightKeyboardService). Styled after Unexpected
 * Keyboard: QWERTY with edge/corner swipes — dragging a key toward a
 * corner inserts the small character printed there; a plain tap
 * inserts the main character. Improvements over Unexpected Keyboard:
 * emoji page, clipboard paste button (handle row), configurable
 * height/number-row/enter behaviour, and floating drag positioning.
 */
data class KbKey(
    val main: String,
    val tl: String = "",
    val tr: String = "",
    val bl: String = "",
    val br: String = ""
)

object KbLayout {
    // v1.2.87: exact upstream layout — Julow/Unexpected-Keyboard
    // srcs/layouts/latn_qwerty_us.xml corners (nw/ne/sw/se = tl/tr/
    // bl/br; "loc "-prefixed symbols are invisible placeholders and
    // are omitted), res/xml/number_row.xml for the number row, and
    // res/xml/bottom_row.xml widths (Ctrl 1.7 / Fn 1.1 / space 4.4 /
    // arrow cluster 1.1 / Enter 1.7). Row 2 keeps upstream's 0.5
    // leading shift.
    val numbers: List<KbKey> = listOf(
        KbKey("1", br = "!"), KbKey("2", br = "@"),
        KbKey("3", br = "#"), KbKey("4", br = "$"),
        KbKey("5", br = "%"), KbKey("6", bl = "^"),
        KbKey("7", bl = "&"), KbKey("8", bl = "*"),
        KbKey("9", bl = "("), KbKey("0", bl = ")")
    )

    val lettersRow1: List<KbKey> = listOf(
        KbKey("q", tr = "1"), KbKey("w", tl = "~", tr = "2", bl = "@"),
        KbKey("e", tl = "!", tr = "3", bl = "#"),
        KbKey("r", tr = "4", bl = "$"), KbKey("t", tr = "5", bl = "%"),
        KbKey("y", tr = "6", bl = "^"), KbKey("u", tr = "7", bl = "&"),
        KbKey("i", tr = "8", bl = "*"), KbKey("o", tr = "9", bl = "(", br = ")"),
        KbKey("p", tr = "0")
    )

    val lettersRow2: List<KbKey> = listOf(
        KbKey("a", tr = "`"),
        KbKey("s"), KbKey("d"), KbKey("f"),
        KbKey("g", tr = "-", bl = "_"), KbKey("h", tr = "=", bl = "+"),
        KbKey("j", bl = "{", br = "}"), KbKey("k", bl = "[", br = "]"),
        KbKey("l", tr = "|", bl = "\\")
    )

    val lettersRow3: List<KbKey> = listOf(
        KbKey("z"), KbKey("x"), KbKey("c", tr = "<", bl = "."),
        KbKey("v", tr = ">", bl = ","), KbKey("b", tr = "?", bl = "/"),
        KbKey("n", tr = ":", bl = ";"), KbKey("m", tr = "\"", bl = "'")
    )

    // v1.2.88: the user's own Unexpected Keyboard custom layout
    // (reference screenshot). Action corners (Esc, undo/redo, cut,
    // copy, clipboard, switch-layout) are tokens dispatched by
    // kbActionOf instead of typing their glyphs.
    val numbersCustom: List<KbKey> = listOf(
        KbKey("1", br = "!"), KbKey("2", br = "@"),
        KbKey("3", br = "#"), KbKey("4", br = "$"),
        KbKey("5", br = "%"), KbKey("6", bl = "^"),
        KbKey("7", bl = "&"), KbKey("8", bl = "*"),
        KbKey("9", bl = "("), KbKey("0", bl = ")")
    )

    val lettersRow1Custom: List<KbKey> = listOf(
        KbKey("q", br = "Esc"), KbKey("w", tl = "~"), KbKey("e"),
        KbKey("r"), KbKey("t"), KbKey("y", br = "↪"),
        KbKey("u"), KbKey("i"), KbKey("o"),
        KbKey("p")
    )

    val lettersRow2Custom: List<KbKey> = listOf(
        KbKey("a", tl = "⇄", tr = "`", bl = "▦", br = "£"),
        KbKey("s", br = "²"), KbKey("d", br = "º"),
        KbKey("f", bl = "_", br = "Sup"), KbKey("g", tr = "-", bl = "_", br = "Sub"),
        KbKey("h", tr = "=", bl = "+"), KbKey("j", bl = "{", br = "}"),
        KbKey("k", bl = "[", br = "]"), KbKey("l", tr = "|", bl = "\\")
    )

    val lettersRow3Custom: List<KbKey> = listOf(
        KbKey("z", br = "↩"), KbKey("x", br = "✂"), KbKey("c", tr = "<", bl = ".", br = "⧉"),
        KbKey("v", tr = ">", bl = ",", br = "▤"), KbKey("b", tr = "?", bl = "/"),
        KbKey("n", tr = ":", bl = ";"), KbKey("m", tr = "\"", bl = "'")
    )

    // Upstream latn_qwerty_gb.xml visible corners (loc omitted).
    val lettersRow1Gb: List<KbKey> = listOf(
        KbKey("q", tr = "1"), KbKey("w", tr = "2", bl = "\""),
        KbKey("e", tl = "!", tr = "3"),
        KbKey("r", tr = "4", bl = "$"), KbKey("t", tr = "5", bl = "%"),
        KbKey("y", tr = "6", bl = "^"), KbKey("u", tr = "7", bl = "&"),
        KbKey("i", tr = "8", bl = "*"), KbKey("o", tr = "9", bl = "(", br = ")"),
        KbKey("p", tr = "0")
    )

    val lettersRow2Gb: List<KbKey> = listOf(
        KbKey("a", tr = "`"),
        KbKey("s"), KbKey("d"), KbKey("f"),
        KbKey("g", tr = "-", bl = "_"), KbKey("h", tr = "=", bl = "+"),
        KbKey("j", bl = "{", br = "}"), KbKey("k", bl = "[", br = "]"),
        KbKey("l", tl = "#", tr = "~", bl = "'", br = "@")
    )

    val lettersRow3Gb: List<KbKey> = listOf(
        KbKey("z", tr = "|", bl = "\\"), KbKey("x"), KbKey("c", tr = "<"),
        KbKey("v", tr = ">"), KbKey("b", tr = "?", bl = "/"),
        KbKey("n", tr = ":", bl = ",", br = ";"), KbKey("m", bl = ".")
    )

    // Upstream res/xml/numpad.xml (4x4); the pad bottom row stays.
    val numpadRows: List<List<KbKey>> = listOf(
        listOf(KbKey("7"), KbKey("8"), KbKey("9"), KbKey("/")),
        listOf(KbKey("4"), KbKey("5"), KbKey("6"), KbKey("*")),
        listOf(KbKey("1"), KbKey("2"), KbKey("3"), KbKey("-")),
        listOf(KbKey("0"), KbKey("."), KbKey("="), KbKey("+"))
    )

    const val LAYOUT_US = 0
    const val LAYOUT_GB = 1
    const val LAYOUT_CUSTOM = 2

    fun numbersFor(style: Int): List<KbKey> =
        if (style == LAYOUT_CUSTOM) numbersCustom else numbers

    fun row1For(style: Int): List<KbKey> = when (style) {
        LAYOUT_US -> lettersRow1
        LAYOUT_GB -> lettersRow1Gb
        else -> lettersRow1Custom
    }

    fun row2For(style: Int): List<KbKey> = when (style) {
        LAYOUT_US -> lettersRow2
        LAYOUT_GB -> lettersRow2Gb
        else -> lettersRow2Custom
    }

    fun row3For(style: Int): List<KbKey> = when (style) {
        LAYOUT_US -> lettersRow3
        LAYOUT_GB -> lettersRow3Gb
        else -> lettersRow3Custom
    }

    val symbolsRow1: List<KbKey> = listOf(
        KbKey("!", tr = "1"), KbKey("@", tr = "2"), KbKey("#", tr = "3"),
        KbKey("$", tr = "4"), KbKey("%", tr = "5"), KbKey("^", tr = "6"),
        KbKey("&", tr = "7"), KbKey("*", tr = "8"), KbKey("(", tr = "9"),
        KbKey(")", tr = "0")
    )

    val symbolsRow2: List<KbKey> = listOf(
        KbKey("-", tr = "_"), KbKey("_", tr = "-"), KbKey("=", tr = "+"),
        KbKey("+", tr = "="), KbKey("[", tr = "{"), KbKey("]", tr = "}"),
        KbKey("{", tr = "["), KbKey("}", tr = "]"), KbKey("|", tr = "\\"),
        KbKey("\\", tr = "|")
    )

    val symbolsRow3: List<KbKey> = listOf(
        KbKey(";"), KbKey(":"), KbKey("'"), KbKey("\""), KbKey("<"),
        KbKey(">"), KbKey("/"), KbKey("?"), KbKey("~"), KbKey("`")
    )

    /** A compact set of everyday emoji (Unexpected Keyboard has none). */
    val emojis: List<String> = listOf(
        "😀", "😁", "😂", "🤣", "😊", "😍", "😘", "😎",
        "🤔", "😅", "😭", "😡", "🥺", "😴", "🤗", "🫡",
        "👍", "👎", "👏", "🙏", "👌", "✌️", "🤝", "💪",
        "❤", "💔", "🔥", "✨", "🎉", "💯", "✅", "⭐",
        "💡", "📌", "📚", "✏️", "📝", "💻", "📱", "⏰",
        "📅", "💰", "🎓", "🏫", "👨", "👩", "👦", "👧",
        "🧑", "👨‍🏫", "👩‍🏫", "🧮", "📐", "🔢", "➗", "➕",
        "➖", "✖️", "🟰", "📊", "📈", "🏆", "🎯", "🚀"
    )

    // v1.2.90: emoji picker categories (UK-style tabs) + larger set.
    val emojisAll: List<String> = emojis + listOf(
        "🐶", "🐱", "🐰", "🦊", "🐻", "🐼", "🐨", "🦁", "🐯", "🐮", "🐷", "🦄", "🐸", "🐵", "🐔", "🐧", "🦋", "🐢",
        "🍎", "🍌", "🍇", "🍓", "🍉", "🍋", "🍍", "🥭", "🍑", "🍒", "🍔", "🍟", "🍕", "🌭", "🍩", "🎂", "🍦", "☕", "🍺",
        "⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🏉", "🎱", "🏓", "🏸", "🥊", "🎮", "🎲",
        "👋", "👌", "✌️", "🤞", "🙏", "💪", "👆", "👇", "👈", "👉", "👏", "👐", "🤝",
        "🚗", "🚌", "🚆", "✈️", "🚢", "🏠", "🏫", "🏥", "🌍", "🌙", "☀️",
        "🇮🇩", "🇲🇾", "🇸🇬", "🇹🇭", "🇻🇳", "🇵🇭", "🇯🇵", "🇰🇷", "🇨🇳", "🇺🇸", "🇬🇧"
    )

    val emojiCategories: List<Pair<String, List<String>>> = listOf(
        "Semua" to emojisAll,
        "Wajah" to listOf("😀", "😁", "😂", "🤣", "😊", "😍", "😘", "😎", "🤔", "😅", "😭", "😡", "🥺", "😴", "🤗", "🫡", "😄", "😆", "🙂", "🙃", "😉", "😋", "😜", "🤪", "😐", "😑", "😶", "🙄", "😌", "😪", "🤤", "😷", "🥴", "😵", "🤯", "🥳", "😏", "😒", "😞", "😔", "😟", "😕", "🙁", "☹️", "😣", "😖", "😫", "😩", "😢", "😤", "😠", "🤬", "😈", "👿", "💀", "💩", "🤡", "👹", "👺", "👻", "👽", "🤖", "😺", "😸", "😹", "😻", "😼", "😽", "🙀", "😿", "😾"),
        "Tangan" to listOf("👍", "👎", "👏", "🙏", "👌", "✌️", "🤝", "💪", "👋", "🤞", "🤟", "🤘", "👆", "👇", "👈", "👉", "👐", "🫶", "👊", "✊", "🖐️", "✋", "🖖"),
        "Hewan" to listOf("🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐮", "🐷", "🦄", "🐸", "🐵", "🐔", "🐧", "🦋", "🐢", "🐙", "🦑", "🦀", "🐠", "🐬", "🦈", "🐳", "🐌", "🐞", "🐜", "🦟", "🦗", "🕷️", "🦂", "🐺", "🐗", "🐴", "🦓", "🦒", "🦘"),
        "Makanan" to listOf("🍎", "🍌", "🍇", "🍓", "🍉", "🍋", "🍍", "🥭", "🍑", "🍒", "🍔", "🍟", "🍕", "🌭", "🍩", "🎂", "🍦", "☕", "🍺", "🍷", "🍸", "🧋", "🍿", "🍫", "🍬", "🍭", "🥐", "🍞", "🧀", "🥚", "🍳", "🥓", "🍗", "🍖", "🌮", "🍜", "🍣", "🍤", "🍥", "🥮", "🍯"),
        "Kegiatan" to listOf("⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🏉", "🎱", "🏓", "🏸", "🥊", "🎮", "🎲", "🎯", "🏆", "🚀", "🎉", "🎊", "🎁", "🎈", "🏅", "🥇", "🚴", "🏊", "🏃", "🧘"),
        "Objek" to listOf("🚗", "🚌", "🚆", "✈️", "🚢", "🏠", "🏫", "🏥", "🌍", "🌙", "☀️", "⭐", "🔥", "💡", "📱", "💻", "🎵", "🎬", "📚", "✏️", "💰", "🎁", "⌚", "📷", "🔑", "💳", "📞", "🔔", "📌", "📎", "✂️", "🔨", "⚙️", "🎓", "💼", "👜"),
        "Simbol" to listOf("❤️", "💔", "💯", "✅", "⭐", "🔥", "💡", "💕", "💖", "💘", "💙", "💚", "💛", "🧡", "💜", "🖤", "🤍", "🤎", "💢", "💥", "💫", "💦", "💨", "💬", "♠️", "♥️", "♦️", "♣️", "🃏", "🔴", "🟠", "🟡", "🟢", "🔵", "🟣", "⚫", "⚪", "🟤", "🔺", "🔸", "🔹", "🔷", "💠", "✨", "❌", "⭕", "✔️", "➕", "➖", "➗", "✖️", "🟰", "∞", "©️", "®️"),
        "Bendera" to listOf("🇮🇩", "🇲🇾", "🇸🇬", "🇹🇭", "🇻🇳", "🇵🇭", "🇯🇵", "🇰🇷", "🇨🇳", "🇺🇸", "🇬🇧", "🇦🇺", "🇮🇳", "🇸🇦")
    )

    /**
     * Corner resolution for a swipe: quadrant-first (the corner
     * the finger headed to), axis fallback for blank corners.
     * Returns null for a tap (below threshold) or when no corner
     * on that side has a character.
     */
    fun resolveSwipe(key: KbKey, dx: Float, dy: Float, threshold: Float): String? {
        val adx = abs(dx)
        val ady = abs(dy)
        if (adx < threshold && ady < threshold) return null
        val quad = when {
            dx >= 0f && dy < 0f -> key.tr
            dx < 0f && dy < 0f -> key.tl
            dx < 0f && dy >= 0f -> key.bl
            else -> key.br
        }
        if (quad.isNotEmpty()) return quad
        val axis = if (adx >= ady) {
            if (dx >= 0f) key.tr else key.tl
        } else {
            if (dy < 0f) key.tr else key.br
        }
        return axis.ifEmpty { null }
    }
}

/** Corner tokens that perform an action instead of typing (v1.2.88). */
fun kbActionOf(token: String): String? = when (token) {
    "Esc" -> "esc"
    "↩" -> "undo"
    "↪" -> "redo"
    "✂" -> "cut"
    "⧉" -> "copy"
    "▤" -> "clipboard"
    "▦" -> "select_all"
    "⇄" -> "tab"
    "🎤" -> "voice"
    else -> null
}

private val KB_SUP_MAP = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾', 'n' to 'ⁿ', 'i' to 'ⁱ'
)
private val KB_SUB_MAP = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎'
)

/** One-shot superscript (mode 1) / subscript (mode 2) for Sup/Sub corners. */
fun kbApplyScript(token: String, mode: Int): String {
    if (mode == 0 || token.length != 1) return token
    val c = token[0]
    val mapped = if (mode == 1) KB_SUP_MAP[c] else KB_SUB_MAP[c]
    return mapped?.toString() ?: token
}

/** Vibration patterns (v1.2.91): index 0 = standard kb_vib_ms buzz. */
val KB_VIB_PATTERNS: List<Pair<String, LongArray>> = listOf(
    "Standar" to longArrayOf(25),
    "Denyut" to longArrayOf(35, 45, 35),
    "Ringan" to longArrayOf(12),
    "Berirama" to longArrayOf(20, 35, 20, 35, 20),
    "Panjang" to longArrayOf(90)
)

/** Emoji keyword search (v1.2.91): EMOJI_KEYWORDS + category names. */
fun kbEmojiSearch(query: String): List<String> {
    val toks = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (toks.isEmpty()) return emptyList()
    val kw = KbSuggest.emojiKeywordsForSearch()
    return KbLayout.emojisAll.filter { em ->
        toks.all { tok ->
            tok == em ||
                (kw[tok]?.contains(em) == true) ||
                KbLayout.emojiCategories.any { it.first.lowercase().contains(tok) && it.second.contains(em) }
        }
    }
}

/**
 * Lightweight Indonesian word completion (v1.2.65): a compact common-
 * word list kept on-device. Suggestions are derived from the trailing
 * partial word of the current text — no network, no model. This is a
 * deliberate step toward the autocorrect/suggestion features
 * Unexpected Keyboard lacks. v1.2.66 adds: a larger built-in list
 * (DICT2), words/pairs learned from the user's own typing (KbLearn,
 * on-device only), next-word prediction from learned pairs, glide
 * decoding (glideWord), and light autocorrect (edit distance).
 */
object KbSuggest {

    private const val DICT =
        "yang dan di ke dari untuk dengan adalah ini itu tidak akan pada juga saya kamu dia kami kita mereka bisa lebih ada telah dapat oleh atau jika seperti sangat sudah harus ketika karena maka sehingga setiap namun serta lain hal memang mungkin hanya saja bahkan lagi masih pun para antara sebelum sesudah tentang dalam tanpa sampai melalui terhadap selama sambil sejak hingga sebagai menjadi membuat menggunakan dipakai dilakukan terjadi kemudian pertama kedua ketiga terakhir awal akhir mulai selesai datang pergi pulang langsung segera cepat lambat mudah sulit besar kecil panjang pendek tinggi rendah baik buruk baru lama pagi siang sore malam hari ini minggu bulan tahun waktu jam menit detik kemarin besok lusa sekarang nanti dulu tadi selalu sering kadang jarang pernah belum sudah sedang ingin mau perlu harus bisa sanggup mampu boleh silakan coba lihat dengar baca tulis kata bicara tanya jawab pikir ingat lupa tahu paham mengerti senang sedih marah takut lapar haus sehat sakit kuat lemah bersih kotor panas dingin terang gelap jauh dekat atas bawah depan belakang kiri kanan tengah luar semua banyak sedikit beberapa setiap lainnya orang teman keluarga ayah ibu anak kakak adik guru siswa murid sekolah kelas pelajaran matematika bahasa indonesia inggris buku pulpen pensil penghapus penggaris tas meja kursi papan papan tulis kapur spidol ujian soal jawaban latihan tugas materi contoh rumus hitung tambah kurang kali bagi hasil benar salah nilai angka satu dua tiga empat lima enam tujuh delapan sembilan sepuluh nol ratus ribu juta nol titik koma persen rumah jalan kota desa kantor pasar toko uang harga mahal murah beli jual makan minum nasi air teh kopi susu buah apel pisang mangga jeruk telur daging sayur beras masak dapur kamar mandi pintu jendela atap lantai dinding lampu kipas televisi telepon komputer laptop ponsel baterai layar tombol suara musik lagu film berita surat email pesan kirim terima telepon pesan singkat halo selamat pagi siang sore malam terima kasih sama sama maaf permisi tolong baik terima kasih ya tidak iya bukan benar salah mungkin tentu pasti harap semoga jangan lupa ingat selalu belajar mengajar membaca menulis mendengar berbicara bertanya menjawab berpikir bekerja bermain berjalan berlari duduk berdiri tidur bangun mandi makan minum pergi datang pulang singgah menunggu mencari menemukan membawa mengambil memberikan menerima menjawab memakai"

    private const val DICT2 =
        "melihat memperhatikan mengamati memeriksa menguji mencoba berusaha melakukan menyelesaikan mengerjakan menyiapkan menyediakan mengatur menyusun menyimpan menaruh meletakkan membawa mengambil mengangkat mendorong menarik membuka menutup mengunci menghidupkan mematikan menyalakan melanjutkan menghentikan memulai mengakhiri menghadiri mengikuti meninggalkan menunggu mencari menemukan membawa memberikan menerima menawarkan mengirimkan menerima menyerahkan menyambut menemani mengantar menjemput menyusul menyalip berhenti berjalan berlari melompat duduk berdiri bangun tidur beristirahat bekerja belajar bermain bernyanyi menari berolahraga berenang menggambar melukis memasak mencuci menjahit menanam menyiram memetik memotong membelah mengupas mengaduk menggoreng merebus membakar memanggang menyeduh menuang mengepel menyapu membersihkan merapikan menata mengajar mendidik membimbing melatih menilai mengevaluasi menerangkan menjelaskan menunjukkan membacakan menuliskan mencatat meringkas menghafal memahami menguasai mempraktikkan berlatih berdiskusi bertanya bercerita berpidato menguraikan membahas mengulas memuji menyalahkan mengakui menolak menyetujui menyarankan menganjurkan melarang membolehkan mengizinkan meminta memohon mengharapkan menantikan berharap berdoa beribadah bersyukur bersabar berani jujur rendah hati sopan santun ramah tamah mengendarai menyetir berangkat tiba mendarat lepas landas terbang berlayar berlabuh singgah transit berhenti berjalan kaki bersepeda bermotor naik turun masuk keluar pulang pergi mudik merantau berkunjung bertamu mengundang menjamu melayani membantu menolong menyelamatkan melindungi menjaga mengawasi mengintai menguntit mengejar menangkap melepaskan membebaskan mengikat melepaskan menyeret menyeret menggantung menggantung memanjat merayap merangkak berenang menyelam mengapung tenggelam rumah halaman teras pagar gerbang jalan gang lorong ruang dapur gudang garasi balkon tangga jendela pintu kunci gembok engsel tirai karpet lantai dinding atap genting plafon balok tiang fondasi sumur pompa kran bak ember gayung handuk sabun sikat pasta gigi sampo kepala rambut dahi mata alis hidung pipi mulut bibir gigi lidah dagu leher bahu lengan siku tangan jari kuku jempol telunjuk tengah manis kelingking dada punggung perut pinggang pusar kaki lutut betis paha tumit telapak betis otak jantung paru hati ginjal tulang otot kulit darah gunung bukit lembah sungai danau laut pantai pulau hutan rimba padang rumput savana gurun salju es embun kabut awan hujan badai petir kilat pelangi matahari bulan bintang komet meteor langit bumi antariksa planet mars venus jupiter saturnus bumi bulan kucing anjing burung ayam bebek angsa itik puyuh merpati elang rajawali ikan lele mas mujair bandeng tuna tongkol kakap hiu paus lumba singa harimau macan tutul singa kuda zebra jerapah gajah badak kerbau sapi banteng kambing domba babi monyet orangutan gorila simpanse beruang panda koala kanguru rusa kijang kelinci marmut tikus tupai bajing landak ular piton kobra kadal tokek cicak bunglon katak kodok kecebong kupu kumbang lebah tawon semut rayap belalang jangkrik nyamuk lalat capung laba laba kalajengking kelabang cacing lintah udang kepiting lobster cumi gurita ubur ubur kerang mutiara tiram bintang laut teripang nasi jagung singkong ubi kentang roti mie bihun bihun soun gandum beras tepung gula garam minyak kecap saus sambal terasi petis kerupuk emping kacang tanah kedelai hijau merah mete mede kemiri kelapa santan rendang soto bakso siomay batagor sate gule tongseng opor semur balado rica dendeng abon sambal lalapan lauk pauk sayur sop bayam kangkung wortel tomat cabai bawang merah putih jahe kunyit lengkuas serai kemangi ketimun terong labu pare oyong gambas buncis kacang panjang jagung muda tauge kubis kol sawi pakcoy selada seledri daun bawang apel pisang mangga jeruk anggur stroberi ceri persik pir melon semangka pepaya nanas durian rambutan manggis leci kelengkeng salak markisa sirsak jambu duku matoa sawo alpukat lemon jeruk nipis telur daging ayam sapi kambing bebek ikan udang susu keju mentega margarin yoghurt es krim cokelat permen kue bolu roti bakar donat lemper arem risoles pastel lumpia martabak terang bulan kue lapis klepon cenil ongol onde onde petani nelayan pedagang guru dosen dokter perawat bidan apoteker polisi tentara pelaut pilot masinis supir sopir kondektur pengusaha karyawan buruh kuli tukang bangunan arsitek insinyur pengacara hakim jaksa wartawan penulis penyair penyanyi pelukis seniman penari aktor aktris sutradara produser kamerawan fotografer nelayan pemburu peternak pedagang kaki lima pemilik toko kasir pelayan pelayan restoran koki juru masak penjahit tukang cukur tukang kayu tukang besi montir mekanik teknisi programer desainer sastrawan budayawan seniman sekolah madrasah universitas institut sekolah tinggi akademi politeknik perpustakaan laboratorium kelas ruangan kantor ruang guru ruang kepala ruang tata usaha aula lapangan upacara halaman parkir kantin koperasi uks masjid musala toilet kamar mandi gudang rumah sakit puskesmas klinik apotek pasar tradisional modern pertokoan mal plaza stasiun bandara pelabuhan terminal halte museum taman kebun binatang kebun raya sawah ladang tegal hutan kota desa kelurahan kecamatan kabupaten provinsi pulau semenanjung teluk selat samudra benua pagi siang sore malam dini tengah hari tengah malam subuh fajar senja magrib isya zuhur asar waktu saat tempo masa era zaman abad tahun bulan minggu hari jam menit detik milidetik sekarang nanti tadi kemarin besok lusa kini kini besar kecil panjang pendek tinggi rendah luas sempit dalam dangkal tebal tipis berat ringan keras lunak kasar halus tajam tumpul lurus bengkok miring tegak kuat lemah rapuh kokoh stabil goyah cepat lambat segera langsung tiba tiba perlahan pelan cepat kilat secepat hangat panas dingin sejuk segar pengap lembap kering basah beku cair padat gas uap asap api bara arang abu bara bening keruh jernih kotor bersih suci najis haram halal jujur sabar tawakal ikhlas syukur berdoa ibadah masjid gereja pura vihara kelenteng kitab suci alquran injil weda tripitaka tuhan allah dewa malaikat nabi rasul iman takwa dosa pahala surga neraka akhirat dunia setuju setuju tidak yakin ragu bimbang percaya tidak percaya sangsi optimis pesimis realistis idealis senang gembira bahagia sedih kecewa marah kesal jengkel takut cemas khawatir gelisah tenang santai tegang rileks bosan jenuh antusias bersemangat lesu ngantuk lapar kenyang haus segar lelah capek sehat sakit demam flu batuk pilek pusing mual muntah diare luka memar bengkak gatal perih nyeri aljabar geometri trigonometri kalkulus statistika probabilitas peluang persamaan pertidaksamaan fungsi grafik sudut segitiga lingkaran persegi panjang segiempat trapesium jajaran genjang belah ketupat layang layang segi banyak kubus balok prisma limas tabung kerucut bola volume luas keliling diameter jari radius busur tali busur juring tembereng kongruen sebangun sudut siku lancip tumpul refleks lurus berpenyiku berpelurus sejajar tegak lurus kemiringan gradien konstanta variabel koefisien suku suku sejenis diskriminan akar pangkat eksponen logaritma logaritmik natural bilangan bulat cacah asli prima komposit rasional irasional real imajiner kompleks desimal persen permil rasio perbandingan senilai berbalik nilai pecahan campuran persen vektor skalar matriks determinan invers transpos sudut elevasi depresi sinus kosinus tangen kotangen sekan kosekan identitas limit turunan diferensial integral antiturunan aplikasi integral mean median modus kuartil desil persentil jangkauan rentang simpangan variansi standar deviasi frekuensi relatif tabel histogram diagram batang garis lingkaran pencar ogive z skor baku kombinatorik permutasi kombinasi faktorial prinsip cacah kejadian saling lepas bebas bersyarat ekspektasi distribusi frekuensi kumulatif komputer laptop ponsel tablet televisi radio kamera printer proyektor pemindai layar keyboard tetikus pengeras suara mikrofon baterai kabel nirkabel sinyal jaringan internet wifi bluetooth data informasi perangkat lunak keras keras mobil motor sepeda bus kereta api pesawat kapal laut perahu feri becak andong ojek taksi angkot truk pikap jalan raya jembatan terowongan marka lampu lalu lintas rambu tanda peringatan persimpangan bundaran tol gerbang pengetahuan wawasan pengalaman kemampuan keterampilan kecakapan sikap perilaku karakter kepribadian watak emosi perasaan hati batin pikiran akal budi gagasan ide pendapat pandangan sudut pandang persepsi keyakinan kepercayaan prinsip nilai norma aturan hukum undang undang peraturan ketentuan syarat syarat kriteria standar ukuran takaran dosis takaran harapan impian cita cita tujuan sasaran target rencana strategi langkah tahapan cara metode teknik pendekatan prosedur proses tahapan urutan urutan hasil akibat dampak efek pengaruh peran tugas fungsi manfaat kegunaan guna keperluan kebutuhan kekurangan kelebihan kekurangan kekurangan kesalahan kekeliruan kebenaran fakta bukti data bukti nyata dugaan asumsi hipotesis teori dalil aksioma definisi pengertian makna arti maksud tujuan keadilan kesetaraan kebebasan kemerdekaan kedamaian ketertiban keamanan kenyamanan kerukunan persatuan kesatuan keselarasan keseimbangan stabilitas kemakmuran kesejahteraan kebahagiaan kesedihan kegembiraan kemarahan keberanian kejujuran kesabaran kesabaran kerendahan hati kesederhanaan kemewahan kekayaan kemiskinan kelaparan kekeringan banjir gempa tsunami gunung berapi letusan bahasa sastra puisi prosa pantun syair drama novel cerpen dongeng legenda mitos fabel hikayat epos lirik narasi dialog monolog narator tokoh watak alur tema amanat latar konflik klimaks antiklimaks resolution sejarah purba kuno modern kolonial penjajahan kemerdekaan revolusi reformasi kerajaan kesultanan empire geografi peta atlas globe benua samudra iklim cuaca musim hujan kemarau dingin sedang tropis lintang bujur khatulistiwa kutub utara selatan biologi sel jaringan organ sistem rangka otot saraf pencernaan pernapasan sirkulasi ekskresi reproduksi fotosintesis respirasi transpor tumbuhan hewan manusia bakteri virus jamur alga lumut pakis biji buah bunga fisika gerak gaya energi panas listrik magnet cahaya bunyi gelombang frekuensi amplitudo kecepatan percepatan momentum impuls tekanan massa berat volume massa jenis kimia unsur senyawa molekul atom proton neutron elektron ion asam basa garam oksida reduksi oksidasi larutan suspensi koloid perubahan kimia fisika olahraga sepak bola voli basket badminton tenis meja renang lari marathon tinju gulat angkat berat senam pencak silat karate judo taekwondo panahan berkuda layar dayung selancar selancar salju musik lagu nada ritme irama melodi harmoni not balok tangga nada mayor minor alat musik gitar piano biola seruling drum terompet saksofon gamelan angklung kecapi sasando seni lukis gambar sketsa warna corak tekstur komposisi perspektif bayangan cahaya gelap terang kontras budaya adat istiadat tradisi upacara ritual festival perayaan pakaian daerah rumah adat tarian lagu daerah bahasa daerah suku bangsa ras etnis ekonomi pasar permintaan penawaran harga inflasi deflasi investasi tabungan pinjaman bunga kredit debit modal usaha dagang ekspor impor neraca surplus defisit moneter fiskal politik pemerintah negara warga masyarakat sosial budaya hukum peradilan legislatif eksekutif yudikatif pemilu demokrasi partai oposisi koalisi meskipun walaupun agar supaya sehingga karena sebab akibat lalu kemudian setelah sebelum ketika saat sementara selama sampai sejak hingga oleh dengan tanpa untuk kepada pada di ke dari antara melalui terhadap tentang mengenai pertama kedua ketiga keempat kelima keenam ketujuh kedelapan kesembilan kesepuluh terakhir awal akhir berikutnya sebelumnya kemudian satu dua tiga empat lima enam tujuh delapan sembilan sepuluh sebelas dua belas nol ratus ribu juta miliar triliun matahari bulan bintang bumi planet mengambilkan membawakan mengirimkan menunjukkan menampakkan memperlihatkan menyelenggarakan mengadakan mengadakan melakukan melaksanakan menjalankan menempuh melewati melintasi menyeberangi mendaki menuruni mengelilingi menyusuri menjelajahi mengunjungi menyinggahi mendatangi menghadiri mengikuti menyaksikan melihat memperhatikan mengamati menonton menyimak mendengarkan menyerap memahami mengerti mengetahui menyadari menyimpulkan memutuskan menentukan menetapkan memastikan menjamin menjanjikan mengancam memperingatkan mengingatkan memberitahu kabari kabar berita kabar laporkan melaporkan mengabarkan mengumumkan memberitakan menyiarkan menerbitkan mencetak menuliskan mengetik mengetik menyalin menggandakan memfotokopi memindai menggambar melukis mewarnai melukis memahat mengukir membentuk mencetak merajut merenda menyulam menjahit membordir membaca membaca menulis menulis mendengar mendengar berbicara berbicara bertanya bertanya menjawab menjawab berpikir berpikir bekerja bekerja bermain bermain belajar belajar mengajar mengajar berdoa berdoa mengaji mengaji membaca membaca berjalan berjalan berlari berlari duduk duduk berdiri berdiri berbaring berbaring bangun bangun tidur tidur memasak memasak mencuci mencuci menjahit menjahit menanam menanam menyiram menyiram memetik memetik memotong memotong mengupas mengupas mengaduk mengaduk menggoreng menggoreng merebus merebus membakar membakar memanggang memanggang menyeduh menyeduh menuang menuang mengepel mengepel menyapu menyapu membersihkan membersihkan merapikan merapikan menata menata menyimpan menyimpan mengambil mengambil menaruh menaruh meletakkan meletakkan membawa membawa mengangkat mengangkat mendorong mendorong menarik menarik membuka membuka menutup menutup mengunci mengunci menghidupkan menghidupkan mematikan mematikan menyalakan menyalakan menerima menerima memberikan memberikan menawarkan menawarkan mengirimkan mengirimkan menyerahkan menyerahkan menyambut menyambut menemani menemani mengantar mengantar menjemput menjemput menyusul menyusul menyalip menyalip berhenti berhenti berangkat berangkat tiba tiba mendarat mendarat terbang terbang berlayar berlayar berlabuh berlabuh singgah singgah transit transit pulang pulang pergi pergi mudik mudik merantau merantau berkunjung berkunjung bertamu bertamu mengundang mengundang menjamu menjamu melayani melayani membantu membantu menolong menolong menyelamatkan menyelamatkan melindungi melindungi menjaga menjaga mengawasi mengawasi mengejar mengejar menangkap menangkap melepaskan melepaskan membebaskan membebaskan mengikat mengikat menyeret menyeret menggantung menggantung memanjat memanjat merayap merayap merangkak merangkak menyelam menyelam mengapung mengapung tenggelam tenggelam mencari mencari menemukan menemukan menunggu menunggu berpikir berpikir bertanya bertanya menjawab menjawab mengingat mengingat melupakan melupakan mengenang mengenang merindukan merindukan mengharapkan mengharapkan mencintai mencintai menyayangi menyayangi mengasihi mengasihi membenci membenci menyukai menyukai menggemari menggemari marah marah kesal kesal kecewa kecewa sedih sedih senang senang bahagia bahagia gembira gembira takut takut cemas cemas khawatir khawatir gelisah gelisah berani berani malu malu bangga bangga iri iri dengki dengki cemburu cemburu jujur jujur bohong bohong tulus tulus ikhlas ikhlas sabar sabar cepat cepat lambat lambat segera segera langsung langsung perlahan perlahan mudah mudah sulit sulit gampang gampang sukar sukar besar besar kecil kecil panjang panjang pendek pendek tinggi tinggi rendah rendah luas luas sempit sempit dalam dalam dangkal dangkal tebal tebal tipis tipis berat berat ringan ringan keras keras lunak lunak kasar kasar halus halus tajam tajam tumpul tumpul lurus lurus bengkok bengkok miring miring tegak tegak kuat kuat lemah lemah rapuh rapuh kokoh kokoh panas panas dingin dingin hangat hangat sejuk sejuk segar segar pengap pengap lembap lembap kering kering basah basah beku beku terang terang gelap gelap redup redup remang remang cerah cerah mendung mendung bening bening keruh keruh jernih jernih kotor kotor bersih bersih baru baru lama lama tua tua muda muda atas atas bawah bawah depan depan belakang belakang kiri kiri kanan kanan tengah tengah luar luar dalam dalam dekat dekat jauh jauh pagi pagi siang siang sore sore malam malam hari hari ini ini kemarin kemarin besok besok lusa lusa minggu minggu bulan bulan tahun tahun waktu waktu jam jam menit menit detik detik sekarang sekarang nanti nanti dulu dulu tadi tadi selalu selalu sering sering kadang kadang jarang jarang pernah pernah belum belum sudah sudah sedang sedang ingin ingin mau mau perlu perlu harus harus bisa bisa sanggup sanggup mampu mampu boleh boleh silakan silakan coba coba lihat lihat dengar dengar baca baca tulis tulis kata kata bicara bicara tanya tanya jawab jawab pikir pikir ingat ingat lupa lupa tahu tahu paham paham mengerti mengerti siswa siswa guru guru sekolah sekolah kelas kelas pelajaran pelajaran matematika matematika bahasa bahasa indonesia indonesia inggris inggris buku buku pulpen pulpen pensil pensil penghapus penghapus penggaris penggaris tas tas meja meja kursi kursi papan papan tulis tulis kapur kapur spidol spidol ujian ujian soal soal jawaban jawaban latihan latihan tugas tugas materi materi contoh contoh rumus rumus hitung hitung tambah tambah kurang kurang kali kali bagi bagi hasil hasil benar benar salah salah nilai nilai angka angka satu satu dua dua tiga tiga empat empat lima lima enam enam tujuh tujuh delapan delapan sembilan sembilan sepuluh sepuluh nol nol ratus ratus ribu ribu juta juta titik titik koma koma persen persen rumah rumah jalan jalan kota kota desa desa kantor kantor pasar pasar toko toko uang uang harga harga mahal mahal murah murah beli beli jual jual makan makan minum minum nasi nasi air air teh teh kopi kopi susu susu buah buah apel apel pisang pisang mangga mangga jeruk jeruk telur telur daging daging sayur sayur beras beras masak masak dapur dapur kamar kamar mandi mandi pintu pintu jendela jendela atap atap lantai lantai dinding dinding lampu lampu kipas kipas televisi televisi telepon telepon komputer komputer laptop laptop ponsel ponsel baterai baterai layar layar tombol tombol suara suara musik musik lagu lagu film film berita berita surat surat email email pesan pesan kirim kirim terima terima singkat singkat halo halo selamat selamat terima terima kasih kasih sama sama maaf maaf permisi permisi tolong tolong baik baik ya ya tidak tidak iya iya bukan bukan mungkin mungkin tentu tentu pasti pasti harap harap semoga semoga jangan jangan ayah ayah ibu ibu anak anak kakak kakak adik adik orang orang teman teman keluarga keluarga semua semua banyak banyak sedikit sedikit beberapa beberapa setiap setiap lainnya lainnya para para para"

    /** Indonesian keyword -> emojis, for emoji search in the
     * suggestion row (v1.2.69). */
    private val EMOJI_KEYWORDS: Map<String, List<String>> = mapOf(
        "senyum" to listOf("😊", "😄", "😁"),
        "senang" to listOf("😄", "😊", "🎉"),
        "sedih" to listOf("😢", "😭", "🥺"),
        "marah" to listOf("😡", "😠"),
        "ketawa" to listOf("😂", "🤣", "😅"),
        "cinta" to listOf("❤️", "😍", "💕"),
        "suka" to listOf("👍", "😊", "❤️"),
        "baik" to listOf("👍", "👌", "✅"),
        "buruk" to listOf("👎", "❌"),
        "api" to listOf("🔥"),
        "bintang" to listOf("⭐", "🌟"),
        "hati" to listOf("❤️", "💔", "💖"),
        "uang" to listOf("💰", "💵"),
        "hadiah" to listOf("🎁", "🎉"),
        "ultah" to listOf("🎂", "🎉", "🎈"),
        "tahun" to listOf("🎂", "🎉"),
        "buku" to listOf("📚", "📖"),
        "belajar" to listOf("📚", "✏️", "🎓"),
        "sekolah" to listOf("🏫", "🎓"),
        "guru" to listOf("👨‍🏫", "👩‍🏫"),
        "sakit" to listOf("🤒", "🤕"),
        "ngantuk" to listOf("😴", "🥱"),
        "lapar" to listOf("🍔", "🍚"),
        "makan" to listOf("🍚", "🍜", "🍔"),
        "minum" to listOf("☕", "🥤"),
        "kopi" to listOf("☕"),
        "teh" to listOf("🍵"),
        "susu" to listOf("🥛"),
        "buah" to listOf("🍎", "🍌", "🍊"),
        "apel" to listOf("🍎"),
        "pisang" to listOf("🍌"),
        "jeruk" to listOf("🍊"),
        "mangga" to listOf("🥭"),
        "kucing" to listOf("🐱"),
        "anjing" to listOf("🐶"),
        "ayam" to listOf("🐔"),
        "ikan" to listOf("🐟"),
        "burung" to listOf("🐦"),
        "bunga" to listOf("🌸", "🌹", "🌺"),
        "pohon" to listOf("🌳"),
        "hujan" to listOf("🌧️", "☔"),
        "matahari" to listOf("☀️", "🌞"),
        "bulan" to listOf("🌙"),
        "malam" to listOf("🌙", "✨"),
        "pagi" to listOf("☀️", "🌅"),
        "siang" to listOf("☀️"),
        "laut" to listOf("🌊", "🏖️"),
        "pantai" to listOf("🏖️", "🌊"),
        "gunung" to listOf("⛰️", "🏔️"),
        "mobil" to listOf("🚗"),
        "motor" to listOf("🏍️"),
        "sepeda" to listOf("🚲"),
        "pesawat" to listOf("✈️", "🛫"),
        "kapal" to listOf("🚢", "⛴️"),
        "kereta" to listOf("🚆"),
        "telepon" to listOf("📱", "☎️"),
        "komputer" to listOf("💻", "🖥️"),
        "musik" to listOf("🎵", "🎶", "🎧"),
        "lagu" to listOf("🎵", "🎤"),
        "film" to listOf("🎬", "🍿"),
        "bola" to listOf("⚽", "🏀"),
        "menang" to listOf("🏆", "🥇", "🎉"),
        "kalah" to listOf("😞", "🥺"),
        "takut" to listOf("😨", "😱"),
        "bingung" to listOf("🤔", "😕"),
        "pusing" to listOf("😵‍💫"),
        "malu" to listOf("😳", "🙈"),
        "bangga" to listOf("😌", "🏆"),
        "peluk" to listOf("🤗"),
        "cium" to listOf("😘"),
        "tidur" to listOf("😴", "🛌"),
        "bangun" to listOf("⏰", "🌅"),
        "kerja" to listOf("💼"),
        "rapat" to listOf("💼", "📋"),
        "catat" to listOf("📝", "✏️"),
        "tulis" to listOf("✏️", "📝"),
        "gambar" to listOf("🎨", "🖌️"),
        "warna" to listOf("🌈", "🎨"),
        "pelangi" to listOf("🌈"),
        "salju" to listOf("❄️", "☃️"),
        "panas" to listOf("🔥", "🥵"),
        "dingin" to listOf("🥶", "❄️"),
        "cepat" to listOf("⚡", "💨"),
        "lambat" to listOf("🐢"),
        "benar" to listOf("✅", "✔️"),
        "salah" to listOf("❌", "✖️"),
        "tanya" to listOf("❓", "🤔"),
        "jawab" to listOf("💬"),
        "halo" to listOf("👋"),
        "dadah" to listOf("👋"),
        "maaf" to listOf("🙏", "😔"),
        "tolong" to listOf("🙏"),
        "terima" to listOf("🙏", "❤️"),
        "selamat" to listOf("🎉", "🥳"),
        "pesta" to listOf("🎉", "🥳", "🎈"),
        "libur" to listOf("🏖️", "🌴"),
        "jalan" to listOf("🚶", "🛣️"),
        "rumah" to listOf("🏠"),
        "kantor" to listOf("🏢"),
        "pasar" to listOf("🛒"),
        "toko" to listOf("🛒", "🏪")
    )

    fun emojiKeywordsForSearch(): Map<String, List<String>> = EMOJI_KEYWORDS

    private fun emojiFor(partialLower: String): List<String> {
        if (partialLower.length < 2) return emptyList()
        val out = mutableListOf<String>()
        for ((kw, ems) in EMOJI_KEYWORDS) {
            if (kw.startsWith(partialLower) ||
                (partialLower.length >= 3 && kw.contains(partialLower))
            ) {
                for (e in ems) if (e !in out) out.add(e)
            }
        }
        return out
    }

    fun currentPartial(text: String): String {
        var i = text.length
        while (i > 0 && text[i - 1].isLetter()) i--
        return text.substring(i)
    }

    // v1.10.0: text before the host cursor (-1 = whole text).
    // Suggestions/tracking must be based on the word AT the
    // cursor, not the last word of the field — with the cursor
    // in an earlier word the old code suggested for the field
    // end (usually next-word picks after a trailing space).
    fun textBeforeCursor(text: String, cursor: Int): String =
        if (cursor in 0..text.length) text.substring(0, cursor) else text

    fun currentPartialAtCursor(text: String, cursor: Int): String =
        currentPartial(textBeforeCursor(text, cursor))

    private val WORDS: List<String> by lazy {
        (DICT + " " + DICT2).split(' ').filter { it.isNotEmpty() }.distinct()
    }

    // v1.6.0: companion English dictionary (common words).
    // English typing gets completions/corrections too, and
    // valid English words are treated as known so neither the
    // correction chip nor silent auto-correct rewrites them
    // into Indonesian near-neighbors.
    private val DICT_EN: String = """the of and a an to in is you that it he was for on are as with his they i at be this have from or one had by word but not what all were we when your can said there use each which she do how their if will up other about out many then them these so some her would make like him into time has look two more write go see number no way could people my than first water been call who oil its now find long down day did get come made may part over new sound take only little work know place year live me back give most very after thing our just name good sentence man think say great where help through much before line right too mean old any same tell boy follow came want show also around form three small set put end does another well large must big even such because turn here why ask went men read need land different home us move try kind hand picture again change off play spell air away animal house point page letter mother answer found study still learn should world high every near add food between own below country plant last school father keep tree never start city earth eye light thought head under story saw left few while along might close something seem next hard open example begin life always those both paper together got group often run hello hi thanks thank please sorry welcome morning afternoon evening night today tomorrow yesterday soon later sometimes usually happy glad fine nice beautiful sad angry tired hungry ready sure alright okay yes yeah friend friends family love miss hope wish pray god bless amazing awesome perfect wonderful excellent best better pretty sweet dear honey baby darling phone address message messages text email mail internet online website computer keyboard screen download upload file files photo photos video music song game games app apps application password account user users profile camera settings update install language english indonesian money price cost free cheap expensive buy sell pay market shop store bank room kitchen door window table chair bed mobile car bus train road street town village days week month years hour hours minute minutes second seconds early late fast slow quick easy difficult simple important third young short low hot cold warm bad busy full empty heavy strong weak thirsty awake asleep alive dead sick healthy ill doctor hospital medicine bring send receive done seen knew known gone took taken gave given told asked seemed feel felt tried leave called become became meant kept let began helped talk talked turned started showed hear heard played ran moved lived believe believed hold held brought happen happened wrote sit sat stand stood lose lost paid meet met include included continue continued learned changed lead led understand understood watch watched followed stop stopped create created speak spoke allow allowed added spend spent grow grew opened walk walked win won offer offered remember remembered loved consider considered appear appeared bought wait waited serve served sent expect expected build built stay stayed fall fell reach reached remain remained seems appears tries wants needs feels becomes leaves puts means keeps begins helps talks turns starts shows hears plays runs moves lives believes holds brings happens writes sits stands loses pays meets includes sets learns changes leads understands watches follows stops creates speaks reads allows adds spends grows opens walks wins offers remembers loves considers buys waits serves die dies sends expects builds stays falls cut cuts reaches kill kills remains person woman women child children kid kids girl boys girls sister brother book books class teacher student students lesson lessons question questions answers problem problems exam exams homework words stories pictures songs movie movies videos phones computers keyboards screens emails names numbers addresses prices rice coffee tea milk sugar bread fruit fruits meat chicken fish egg eggs vegetable vegetables markets shops stores banks"""

    private val WORDS_EN: List<String> by lazy {
        DICT_EN.split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()
    }

    private val WORDS_EN_SET: Set<String> by lazy { WORDS_EN.toSet() }
    private val WORDS_SET: Set<String> by lazy { WORDS.toSet() }

    // v1.6.0: is the recent context more English than
    // Indonesian? Counts the last 5 complete words that are
    // known exclusively in one dictionary; ties/neutral
    // context stays Indonesian-first.
    fun isEnglishContext(textBefore: String): Boolean {
        val words = textBefore.trim().split(Regex("\\s+"))
            .map { it.filter { ch -> ch.isLetter() }.lowercase() }
            .filter { it.length >= 2 }
            .takeLast(5)
        var en = 0
        var id = 0
        for (w in words) {
            val inEn = w in WORDS_EN_SET
            val inId = w in WORDS_SET
            if (inEn && !inId) en++
            else if (inId && !inEn) id++
        }
        return en > id
    }

    /**
     * Built-in next-word pairs for very common collocations, so
     * prediction works from day one; learned pairs (passed in as
     * [bigrams]) always rank ahead of these.
     */
    private val BUILTIN_NEXT: Map<String, List<String>> = mapOf(
        "saya" to listOf("mau", "ingin", "akan", "sudah", "tidak"),
        "terima" to listOf("kasih"),
        "selamat" to listOf("pagi", "siang", "sore", "malam"),
        "sama" to listOf("sama"),
        "tidak" to listOf("bisa", "ada", "tahu", "akan", "perlu"),
        "sudah" to listOf("makan", "selesai", "siap", "datang", "pergi"),
        "mau" to listOf("pergi", "makan", "belajar", "tidur", "pulang", "bertanya"),
        "ingin" to listOf("belajar", "pergi", "makan", "tahu", "bertanya"),
        "akan" to listOf("pergi", "belajar", "datang", "mulai", "segera"),
        "bisa" to listOf("belajar", "membantu", "membaca", "menulis", "menghitung"),
        "kamu" to listOf("mau", "bisa", "sudah", "ingin"),
        "dia" to listOf("pergi", "datang", "sudah", "tidak", "sedang"),
        "kami" to listOf("akan", "mau", "sudah", "pergi"),
        "kita" to listOf("akan", "belajar", "pergi", "harus"),
        "mereka" to listOf("akan", "sudah", "pergi", "sedang"),
        "guru" to listOf("menjelaskan", "mengajar", "bertanya", "memberi", "menulis"),
        "siswa" to listOf("belajar", "membaca", "menulis", "bertanya", "mengerjakan"),
        "hari" to listOf("ini", "kemarin", "besok"),
        "besok" to listOf("pagi", "kita", "akan", "saya"),
        "kemarin" to listOf("saya", "kami", "guru", "siswa", "dia"),
        "pagi" to listOf("ini", "hari", "yang", "kita", "saya"),
        "siang" to listOf("ini", "hari", "yang", "saya"),
        "sore" to listOf("ini", "hari", "yang", "saya"),
        "malam" to listOf("ini", "hari", "yang", "saya"),
        "ini" to listOf("adalah", "hari", "itu", "sudah", "bagus"),
        "itu" to listOf("adalah", "hari", "sangat", "bagus", "benar"),
        "yang" to listOf("terbaik", "benar", "sudah", "akan", "sangat"),
        "adalah" to listOf("guru", "siswa", "hari", "kata", "soal"),
        "untuk" to listOf("belajar", "saya", "kita", "semua", "hari"),
        "dengan" to listOf("hati", "senang", "baik", "guru", "teman"),
        "dari" to listOf("saya", "guru", "sekolah", "rumah", "pagi"),
        "ke" to listOf("sekolah", "rumah", "pasar", "kantor"),
        "di" to listOf("mana", "sekolah", "rumah", "kelas", "kantor"),
        "ada" to listOf("di", "yang", "beberapa", "banyak", "guru"),
        "dan" to listOf("teman", "saya", "guru", "lalu", "kemudian"),
        "atau" to listOf("teman", "guru", "besok", "nanti"),
        "jika" to listOf("hujan", "besok", "saya", "ada", "tidak"),
        "ketika" to listOf("saya", "hujan", "pagi", "datang", "pulang"),
        "saat" to listOf("ini", "pagi", "siang", "sore", "malam"),
        "setelah" to listOf("saya", "makan", "pulang", "belajar", "selesai"),
        "sebelum" to listOf("pulang", "makan", "belajar", "ujian", "besok"),
        "sampai" to listOf("jumpa", "besok", "nanti", "sore", "malam"),
        "jumpa" to listOf("lagi", "besok", "nanti"),
        "hati" to listOf("hati"),
        "jangan" to listOf("lupa", "khawatir", "takut", "sedih"),
        "selalu" to listOf("belajar", "semangat", "berdoa", "berusaha"),
        "harus" to listOf("belajar", "semangat", "berangkat", "pulang", "makan"),
        "perlu" to listOf("belajar", "bantuan", "waktu", "persiapan"),
        "sedang" to listOf("belajar", "membaca", "menulis", "bekerja", "bermain"),
        "hasil" to listOf("dari", "adalah", "yang", "belajar", "ujian"),
        "soal" to listOf("ini", "itu", "yang", "ujian", "latihan"),
        "ujian" to listOf("besok", "hari", "ini", "sudah", "selesai"),
        "pelajaran" to listOf("besok", "hari", "ini", "adalah", "matematika"),
        "matematika" to listOf("adalah", "itu", "hari", "besok"),
        "sekolah" to listOf("kita", "kami", "saya", "besok", "hari"),
        "rumah" to listOf("saya", "kami", "guru"),
        "buku" to listOf("ini", "itu", "saya", "guru", "yang"),
        "kata" to listOf("ini", "itu", "yang", "dari", "adalah"),
        "gambar" to listOf("ini", "yang", "itu", "adalah"),
        "cerita" to listOf("ini", "yang", "tentang", "adalah"),
        "teman" to listOf("saya", "kami", "guru", "kelas"),
        "kelas" to listOf("kita", "kami", "ini", "besok", "pelajaran"),
        "nanti" to listOf("saya", "kita", "guru", "akan", "saja"),
        "saja" to listOf("dulu", "nanti", "ya"),
        "dulu" to listOf("ya", "saja", "saya", "pernah"),
        "lagi" to listOf("ya", "dong", "saja", "tidak"),
        "juga" to listOf("tidak", "akan", "sudah", "sangat", "bisa"),
        "sangat" to listOf("baik", "besar", "penting", "mudah", "senang"),
        "lebih" to listOf("baik", "besar", "penting", "cepat", "mudah"),
        "paling" to listOf("baik", "besar", "penting", "cepat", "mudah"),
        "baik" to listOf("sekali", "saja", "lalu"),
        "sekali" to listOf("lagi", "ini", "itu", "saya"),
        "minta" to listOf("maaf", "tolong", "izin", "bantuan"),
        "maaf" to listOf("ya", "saya", "atas"),
        "tolong" to listOf("saya", "bantu", "ambillah", "jelaskan"),
        "permisi" to listOf("saya", "pak", "bu"),
        "halo" to listOf("teman", "semua", "pak", "bu"),
        "apa" to listOf("kabar", "itu", "ini", "yang", "saja"),
        "kabar" to listOf("baik", "saya", "kamu", "hari"),
        "bagaimana" to listOf("kabar", "harinya", "belajar", "cuaca"),
        "kapan" to listOf("besok", "nanti", "kita", "saya", "mulai"),
        "mana" to listOf("buku", "rumah", "sekolah", "guru", "teman"),
        "siapa" to listOf("guru", "dia", "namanya", "yang", "saja"),
        "kenapa" to listOf("kamu", "dia", "bisa", "tidak", "harus"),
        "mengapa" to listOf("kamu", "bisa", "harus", "dia"),
        "berapa" to listOf("harga", "banyak", "kali", "orang", "umur"),
        "harga" to listOf("ini", "itu", "yang", "adalah", "berapa"),
        "nomor" to listOf("satu", "dua", "telepon", "urut", "absen")
    )

    private fun capped(w: String, cap: Boolean): String =
        if (cap) w.replaceFirstChar { c -> c.uppercaseChar() } else w

    // v1.6.0: built-in English next-word pairs (ranked below
    // learned triples/pairs, above the frequent-word filler).
    private val BUILTIN_NEXT_EN: Map<String, List<String>> = mapOf(
        "the" to listOf("best", "same", "most", "first", "next", "new", "good"),
        "i" to listOf("am", "have", "will", "think", "love", "want", "need"),
        "you" to listOf("are", "have", "will", "can", "want", "need", "should"),
        "thank" to listOf("you", "god"),
        "thanks" to listOf("you"),
        "good" to listOf("morning", "afternoon", "night", "luck", "job", "idea"),
        "how" to listOf("are", "is", "do", "much", "many", "about"),
        "what" to listOf("is", "are", "do", "you", "time"),
        "this" to listOf("is", "isn", "was", "will"),
        "that" to listOf("is", "was", "will", "would"),
        "it" to listOf("is", "was", "will", "would", "seems"),
        "we" to listOf("are", "have", "will", "can", "should"),
        "they" to listOf("are", "have", "will", "can", "were"),
        "he" to listOf("is", "was", "has", "will", "can"),
        "she" to listOf("is", "was", "has", "will", "can"),
        "my" to listOf("name", "friend", "family", "phone", "house", "school"),
        "your" to listOf("name", "phone", "friend", "family", "help"),
        "happy" to listOf("birthday", "to", "with"),
        "see" to listOf("you", "it", "the"),
        "let" to listOf("me", "us", "know"),
        "will" to listOf("be", "have", "do", "come", "go"),
        "can" to listOf("you", "we", "be", "do"),
        "do" to listOf("you", "not", "it", "have"),
        "have" to listOf("to", "a", "been", "good"),
        "want" to listOf("to", "you", "it", "more"),
        "need" to listOf("to", "you", "help", "more"),
        "love" to listOf("you", "it", "to")
    )

    fun isKnown(word: String, learned: List<String> = emptyList()): Boolean {
        val w = word.lowercase()
        if (w.length < 2) return false
        if (w in WORDS) return true
        // v1.6.0: known English words are never corrected.
        if (w in WORDS_EN_SET) return true
        return learned.any { it.lowercase() == w }
    }

    /** True when [beforeText] ends a sentence (or is empty), so the
     * next letter may be auto-capitalised. */
    fun isSentenceStart(beforeText: String): Boolean {
        // v1.3.4: capital after a newline too, not only .!?
        if (beforeText.endsWith("\n")) return true
        val t = beforeText.trimEnd()
        return t.isEmpty() || t.last() in ".!?"
    }

    fun suggestionsFor(
        text: String,
        learned: List<String> = emptyList(),
        bigrams: Map<String, List<String>> = emptyMap(),
        trigrams: Map<String, List<String>> = emptyMap(),
        cursor: Int = -1,
        phrases: Map<String, Int> = emptyMap()
    ): List<String> {
        val effectiveText = textBeforeCursor(text, cursor)
        val partial = currentPartial(effectiveText)
        if (partial.isEmpty()) {
            // Next-word prediction: only right after a space. Order:
            // most specific first — learned triples (two previous
            // words), then learned pairs, then built-in collocations.
            if (!effectiveText.endsWith(" ") && !effectiveText.endsWith("\n")) return emptyList()
            val words = effectiveText.trimEnd().split(Regex("\\s+"))
                .map { it.filter { ch -> ch.isLetter() }.lowercase() }
                .filter { it.isNotEmpty() }
            val prev = words.lastOrNull().orEmpty()
            if (prev.length < 2) return emptyList()
            val prev2 = words.getOrNull(words.size - 2).orEmpty()
            val tri = if (prev2.length >= 2) trigrams["$prev2 $prev"].orEmpty() else emptyList()
            // v1.5.0: when context gives few predictions, fill
            // with the user's most frequent learned words so
            // suggestions still appear after unknown words
            // (learned list is count-sorted by KbLearn).
            val frequent = learned.filter { it.length >= 3 }.take(5)
            // v1.6.0: collocations in the context's language
            // first (English context -> English pairs first).
            val builtin = if (isEnglishContext(effectiveText)) {
                BUILTIN_NEXT_EN[prev].orEmpty() + BUILTIN_NEXT[prev].orEmpty()
            } else {
                BUILTIN_NEXT[prev].orEmpty() + BUILTIN_NEXT_EN[prev].orEmpty()
            }
            // v1.11.0: frequent-phrase continuations lead
            // (multi-word remainders from learned phrases).
            val phraseNexts = phraseContinuations(words, phrases)
            val nexts = (phraseNexts + tri + bigrams[prev].orEmpty() + builtin + frequent)
                .filter { it.length >= 2 }
                .distinct()
            return nexts.take(3)
        }
        if (partial.length < 2) return emptyList()
        val lower = partial.lowercase()
        val cap = partial.first().isUpperCase()
        val learnedHits = learned
            .filter { it.length > lower.length && it.lowercase().startsWith(lower) }
        val idHits = WORDS.filter { it.length > lower.length && it.startsWith(lower) }
        val enHits = WORDS_EN.filter { it.length > lower.length && it.startsWith(lower) }
        // v1.6.0: rank dictionary hits by the language of the
        // words before this partial (e.g. "say" after English
        // words prefers English hits over Indonesian "saya").
        val beforePartial = effectiveText.dropLast(partial.length)
        val dictHits = if (isEnglishContext(beforePartial)) enHits + idHits else idHits + enHits
        // v1.11.0: context-aware completions first — candidates
        // that follow the previous word(s) in learned pairs/
        // triples, and frequent-phrase completions, outrank
        // generic dictionary prefix hits.
        val contextWords = beforePartial.lowercase().split(Regex("\\s+"))
            .map { it.filter { ch -> ch.isLetter() } }
            .filter { it.isNotEmpty() }
        val prevForPartial = contextWords.lastOrNull().orEmpty()
        val prev2ForPartial = contextWords.getOrNull(contextWords.size - 2).orEmpty()
        val triHits = if (prev2ForPartial.length >= 2) trigrams["$prev2ForPartial $prevForPartial"].orEmpty() else emptyList()
        val contextHits = (triHits + bigrams[prevForPartial].orEmpty())
            .filter { it.length >= lower.length && it.lowercase().startsWith(lower) }
            .map { capped(it.lowercase(), cap) }
        val phraseHits = phraseCompletions(contextWords, lower, phrases).map { capped(it, cap) }
        val wordHits = (phraseHits + contextHits + learnedHits + dictHits)
            .distinctBy { it.lowercase() }
            .map { capped(it, cap) }
        val emojiHits = emojiFor(lower)
        val out = mutableListOf<String>()
        out.addAll(wordHits.take(3))
        // v1.3.6: correction candidates for mistyped partials
        // (prefix search alone finds nothing for "sekola",
        // "belajarr", transpositions, ...).
        if (partial.length >= 3) {
            val maxD = if (partial.length >= 6) 2 else 1
            val wordLower = wordHits.map { it.lowercase() }.toSet()
            val corr = (learned + WORDS + WORDS_EN)
                .filter { cand -> cand.length >= 3 && cand.first() == lower.first() && kotlin.math.abs(cand.length - lower.length) <= maxD }
                .map { cand -> cand.lowercase() to editDistance(lower, cand.lowercase()) }
                .filter { it.second in 1..maxD }
                .sortedBy { it.second }
                .map { capped(it.first, cap) }
                .filter { it.lowercase() !in wordLower }
                .distinctBy { it.lowercase() }
                .take(2)
            out.addAll(corr)
        }
        // v1.3.4: the exact word being typed leads the chip row —
        // tapping it completes the word and saves it to the
        // learned dictionary (replaceSuggestion learns on tap).
        // v1.6.0: reserve a guaranteed slot for emoji hits —
        // bilingual completions/corrections otherwise push
        // emoji out of the returned list entirely (test "sed").
        val head = (listOf(partial) + out).distinctBy { it.lowercase() }
        return (head.take(4) + emojiHits).distinctBy { it.lowercase() }.take(6)
    }

    // v1.11.0: multi-word remainders of frequent learned
    // phrases. Continuations: phrases whose first k words
    // equal the last k context words -> the rest of the
    // phrase. Completions: phrases continuing the context
    // whose next word starts with the partial -> that word
    // plus any following phrase words.
    private fun phraseContinuations(
        contextWords: List<String>,
        phrases: Map<String, Int>,
        limit: Int = 3
    ): List<String> {
        if (phrases.isEmpty() || contextWords.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        for (k in minOf(4, contextWords.size) downTo 1) {
            val prefix = contextWords.takeLast(k)
            val cands = phrases.entries.mapNotNull { (phrase, count) ->
                val pw = phrase.split(' ')
                if (pw.size > k && pw.subList(0, k) == prefix) {
                    pw.drop(k).joinToString(" ") to count
                } else null
            }.sortedWith(
                compareByDescending<Pair<String, Int>> { it.second }
                    .thenBy { it.first.split(' ').size }
                    .thenBy { it.first }
            )
            for ((rem, _) in cands) {
                if (rem.isNotBlank() && rem !in out) out.add(rem)
                if (out.size >= limit) return out
            }
        }
        return out
    }

    private fun phraseCompletions(
        contextWords: List<String>,
        partialLower: String,
        phrases: Map<String, Int>,
        limit: Int = 2
    ): List<String> {
        if (phrases.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        for (k in minOf(3, contextWords.size) downTo 0) {
            val suffix = if (k == 0) emptyList() else contextWords.takeLast(k)
            val cands = phrases.entries.mapNotNull { (phrase, count) ->
                val pw = phrase.split(' ')
                if (pw.size > k && pw.subList(0, k) == suffix && pw[k].startsWith(partialLower)) {
                    pw.drop(k).joinToString(" ") to count
                } else null
            }.sortedWith(
                compareByDescending<Pair<String, Int>> { it.second }
                    .thenBy { it.first.split(' ').size }
                    .thenBy { it.first }
            )
            for ((rem, _) in cands) {
                if (rem.isNotBlank() && rem !in out) out.add(rem)
                if (out.size >= limit) return out
            }
        }
        return out
    }

    private fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        var prevRow = IntArray(b.length + 1) { it }
        var curRow = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curRow[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curRow[j] = minOf(prevRow[j] + 1, curRow[j - 1] + 1, prevRow[j - 1] + cost)
            }
            val tmp = prevRow; prevRow = curRow; curRow = tmp
        }
        return prevRow[b.length]
    }

    /**
     * Light autocorrect: if [word] (length >= 4) is not known, return the
     * closest dictionary/learned word within edit distance 1 (2 for long
     * words), or null when nothing is close enough. Capitalisation of the
     * original word is preserved.
     */
    fun autocorrect(word: String, learned: List<String> = emptyList()): String? {
        val w = word.lowercase().filter { it.isLetter() }
        if (w.length < 4) return null
        if (isKnown(w, learned)) return null
        val maxD = if (w.length >= 6) 2 else 1
        var best: String? = null
        var bestD = maxD + 1
        fun consider(cand: String, sameFirstOnly: Boolean) {
            val c = cand.lowercase()
            if (c.length < 3) return
            if (sameFirstOnly && c.firstOrNull() != w.firstOrNull()) return
            if (kotlin.math.abs(c.length - w.length) > maxD) return
            val d = editDistance(w, c)
            if (d in 1..maxD && d < bestD) { bestD = d; best = c }
        }
        // v1.11.0: same-first-letter candidates win ties over
        // dictionary order (learned words still considered
        // first); any-first-letter is only a fallback pass.
        for (cand in learned) consider(cand, true)
        for (cand in WORDS) consider(cand, true)
        for (cand in WORDS_EN) consider(cand, true)
        if (best == null) {
            for (cand in learned) consider(cand, false)
            for (cand in WORDS) consider(cand, false)
            for (cand in WORDS_EN) consider(cand, false)
        }
        val found = best ?: return null
        return capped(found, word.firstOrNull()?.isUpperCase() == true)
    }

    /**
     * v1.5.0: confident correction for silent auto-apply —
     * stricter than the suggestion chip (autocorrect): same
     * first letter, a UNIQUE candidate at the best distance,
     * and distance 2 only for words of 7+ letters. Returns
     * null when anything is ambiguous.
     */
    fun autocorrectAuto(word: String, learned: List<String> = emptyList()): String? {
        val w = word.lowercase().filter { it.isLetter() }
        if (w.length < 4 || isKnown(w, learned)) return null
        val maxD = if (w.length >= 6) 2 else 1
        var best: String? = null
        var bestD = maxD + 1
        var tied = false
        fun consider(cand: String) {
            val c = cand.lowercase()
            if (c.length < 3 || c.firstOrNull() != w.firstOrNull()) return
            if (kotlin.math.abs(c.length - w.length) > maxD) return
            val d = editDistance(w, c)
            if (d !in 1..maxD) return
            if (d < bestD) { bestD = d; best = c; tied = false }
            else if (d == bestD && best != c) tied = true
        }
        for (cand in learned) consider(cand)
        for (cand in WORDS) consider(cand)
        for (cand in WORDS_EN) consider(cand)
        val found = best ?: return null
        if (tied) return null
        if (bestD == 2 && w.length < 6) return null
        return capped(found, word.firstOrNull()?.isUpperCase() == true)
    }

    // v1.7.0: spoken punctuation commands for Indonesian
    // dictation ("titik", "koma", "tanda tanya", "baris baru",
    // plus a few English ones). Multi-word commands first.
    private val SPOKEN_PUNCT: List<Pair<Regex, String>> = listOf(
        Regex("(?i)\\btanda tanya\\b") to "? ",
        Regex("(?i)\\btanda seru\\b") to "! ",
        Regex("(?i)\\btitik dua\\b") to ": ",
        Regex("(?i)\\bbaris baru\\b") to "\n",
        Regex("(?i)\\bparagraf baru\\b") to "\n\n",
        Regex("(?i)\\bquestion mark\\b") to "? ",
        Regex("(?i)\\bnew line\\b") to "\n",
        Regex("(?i)\\bexclamation mark\\b") to "! ",
        Regex("(?i)\\btitik\\b") to ". ",
        Regex("(?i)\\bkoma\\b") to ", ",
        Regex("(?i)\\bperiod\\b") to ". ",
        Regex("(?i)\\bcomma\\b") to ", "
    )

    /** v1.7.0: turn dictated words into punctuated text:
     * spoken commands become real punctuation (hugging the
     * previous word), newlines are tidy, and the letter after
     * a sentence ender inside the dictation is capitalized.
     * The first letter is left to the caller's autocap logic. */
    fun applySpokenPunctuation(text: String): String {
        var out = text
        for ((re, repl) in SPOKEN_PUNCT) out = re.replace(out, repl)
        out = out.replace(Regex(" +([.,!?;:])")) { m -> m.groupValues[1] }
        out = out.replace(Regex(" *\n *"), "\n")
        out = out.replace(Regex("[ \t]{2,}"), " ")
        val sb = StringBuilder(out)
        var capNext = false
        for (i in sb.indices) {
            val c = sb[i]
            if (capNext && c.isLetter()) {
                sb.setCharAt(i, c.uppercaseChar())
                capNext = false
            } else if (c == '.' || c == '!' || c == '?' || c == '\n') {
                capNext = true
            } else if (c != ' ' && c != '\t') {
                capNext = false
            }
        }
        return sb.toString().trim()
    }

    /**
     * Decode a glide path (letters touched while sliding across the
     * letter rows, consecutive duplicates already expected) into the
     * most likely word: candidates must start/end like the path and
     * have all their letters in order along the path; learned words
     * win ties, then closest length. Falls back to small edit distance.
     */
    fun glideWord(path: String, learned: List<String> = emptyList()): String? {
        val sb = StringBuilder()
        for (c in path.lowercase()) {
            if (c.isLetter() && (sb.isEmpty() || sb[sb.length - 1] != c)) sb.append(c)
        }
        val p = sb.toString()
        if (p.length < 3) return null
        val learnedLower = learned.map { it.lowercase().filter { ch -> ch.isLetter() } }
            .filter { it.length >= 3 }.distinct()
        val pool = (learnedLower + WORDS).distinct()
        fun isSubseq(w: String): Boolean {
            var i = 0
            for (c in p) {
                if (i < w.length && c == w[i]) i++
            }
            return i == w.length
        }
        val subs = pool.filter {
            it.length >= 3 && it.first() == p.first() && it.last() == p.last() && isSubseq(it)
        }
        if (subs.isNotEmpty()) {
            val learnedSet = learnedLower.toSet()
            return subs.sortedWith(
                compareBy<String>(
                    { if (it in learnedSet) 0 else 1 },
                    { kotlin.math.abs(it.length - p.length) },
                    { it.length }
                )
            ).first()
        }
        var best: String? = null
        var bestD = 3
        for (w in pool) {
            if (w.length < 4 || w.first() != p.first() || w.last() != p.last()) continue
            if (kotlin.math.abs(w.length - p.length) > 2) continue
            val d = editDistance(p, w)
            if (d < bestD) { bestD = d; best = w }
        }
        return best
    }

    fun replaceLastWord(text: String, word: String): String {
        val start = text.length - currentPartial(text).length
        return text.substring(0, start) + word
    }
}

/**
 * Words and word-pairs learned from the user's own typing (v1.2.66):
 * every completed word is counted; consecutive completed words form
 * pairs used for next-word prediction. Stored only on-device in the
 * shared "lightos_prefs" file (the same file the app UI uses), capped
 * at 3000 words / 4000 pairs, best counts kept.
 */
object KbLearn {

    private const val PREFS = "lightos_prefs"
    private const val KEY_WORDS = "kb_words_v1"
    private const val KEY_PAIRS = "kb_pairs_v1"
    private const val KEY_TRIPLES = "kb_triples_v1"
    private const val KEY_PHRASES = "kb_phrases_v1"
    private const val MAX_WORDS = 3000
    private const val MAX_PAIRS = 4000
    private const val MAX_TRIPLES = 4000
    private const val MAX_PHRASES = 2000

    private var wordsCache: MutableMap<String, Int>? = null
    private var pairsCache: MutableMap<String, Int>? = null
    private var triplesCache: MutableMap<String, Int>? = null
    private var phrasesCache: MutableMap<String, Int>? = null

    private fun norm(s: String): String = s.lowercase().filter { it.isLetter() }

    private fun words(ctx: Context): MutableMap<String, Int> {
        wordsCache?.let { return it }
        val m = mutableMapOf<String, Int>()
        try {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_WORDS, "") ?: ""
            for (line in raw.split('\n')) {
                val idx = line.lastIndexOf(':')
                if (idx > 0) {
                    val c = line.substring(idx + 1).toIntOrNull() ?: 1
                    m[line.substring(0, idx)] = c
                }
            }
        } catch (e: Exception) { }
        wordsCache = m
        return m
    }

    private fun pairs(ctx: Context): MutableMap<String, Int> {
        pairsCache?.let { return it }
        val m = mutableMapOf<String, Int>()
        try {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PAIRS, "") ?: ""
            for (line in raw.split('\n')) {
                val idx = line.lastIndexOf(':')
                if (idx > 0) {
                    val c = line.substring(idx + 1).toIntOrNull() ?: 1
                    m[line.substring(0, idx)] = c
                }
            }
        } catch (e: Exception) { }
        pairsCache = m
        return m
    }

    fun loadWords(ctx: Context): List<String> =
        words(ctx).entries.sortedByDescending { it.value }.map { it.key }

    // v1.5.0: word -> times-learned map for the dictionary
    // manager UI in settings.
    fun loadWordCounts(ctx: Context): Map<String, Int> = words(ctx).toMap()

    // v1.5.0: forget one learned word (dictionary manager UI).
    fun removeWord(ctx: Context, word: String): Boolean {
        val w = norm(word)
        val m = words(ctx)
        if (m.remove(w) == null) return false
        try {
            val text = m.entries.sortedByDescending { it.value }
                .joinToString("\n") { "${it.key}:${it.value}" }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_WORDS, text).apply()
        } catch (e: Exception) { }
        return true
    }

    fun recordWord(ctx: Context, word: String) {
        val w = norm(word)
        if (w.length < 2) return
        val m = words(ctx)
        m[w] = (m[w] ?: 0) + 1
        try {
            val top = m.entries.sortedByDescending { it.value }.take(MAX_WORDS)
            val text = top.joinToString("\n") { "${it.key}:${it.value}" }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_WORDS, text).apply()
            if (m.size > MAX_WORDS) {
                val keep = top.map { it.key }.toSet()
                m.keys.retainAll(keep)
            }
        } catch (e: Exception) { }
    }

    /** Forget everything learned (words, pairs, triples). */
    // v1.4.0: drop cached maps so the next load re-reads prefs
    // (words learned/imported by another process — e.g. the
    // settings import in the app process — become visible to
    // this long-lived IME service process).
    fun invalidateCache() {
        wordsCache = null
        pairsCache = null
        triplesCache = null
        phrasesCache = null
    }

    fun clearAll(ctx: Context) {
        wordsCache = mutableMapOf()
        pairsCache = mutableMapOf()
        triplesCache = mutableMapOf()
        phrasesCache = mutableMapOf()
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_WORDS).remove(KEY_PAIRS).remove(KEY_TRIPLES).remove(KEY_PHRASES).apply()
        } catch (e: Exception) { }
    }

    private fun triples(ctx: Context): MutableMap<String, Int> {
        triplesCache?.let { return it }
        val m = mutableMapOf<String, Int>()
        try {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_TRIPLES, "") ?: ""
            for (line in raw.split('\n')) {
                val idx = line.lastIndexOf(':')
                if (idx > 0) {
                    val c = line.substring(idx + 1).toIntOrNull() ?: 1
                    m[line.substring(0, idx)] = c
                }
            }
        } catch (e: Exception) { }
        triplesCache = m
        return m
    }

    fun loadTrigrams(ctx: Context): Map<String, List<String>> {
        val grouped = mutableMapOf<String, MutableList<Pair<String, Int>>>()
        for ((k, c) in triples(ctx)) {
            val i = k.indexOf('>')
            if (i > 0) {
                val prevs = k.substring(0, i)
                val next = k.substring(i + 1)
                grouped.getOrPut(prevs) { mutableListOf() }.add(next to c)
            }
        }
        val out = mutableMapOf<String, List<String>>()
        for ((prevs, list) in grouped) {
            out[prevs] = list.sortedByDescending { it.second }.map { it.first }.take(3)
        }
        return out
    }

    fun recordTriple(ctx: Context, w1: String, w2: String, w3: String) {
        val a = norm(w1)
        val b = norm(w2)
        val c = norm(w3)
        if (a.length < 2 || b.length < 2 || c.length < 2) return
        if (a == b && b == c) return
        val m = triples(ctx)
        val key = "$a $b>$c"
        m[key] = (m[key] ?: 0) + 1
        try {
            val top = m.entries.sortedByDescending { it.value }.take(MAX_TRIPLES)
            val text = top.joinToString("\n") { "${it.key}:${it.value}" }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TRIPLES, text).apply()
            if (m.size > MAX_TRIPLES) {
                val keep = top.map { it.key }.toSet()
                m.keys.retainAll(keep)
            }
        } catch (e: Exception) { }
    }

    // v1.11.0: frequent phrases (2-4 word sequences the user
    // actually typed, counted). Stored as "w1 w2 ...:count"
    // lines; offered by KbSuggest as completions/continuations.
    private fun phrases(ctx: Context): MutableMap<String, Int> {
        phrasesCache?.let { return it }
        val m = mutableMapOf<String, Int>()
        try {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PHRASES, "") ?: ""
            for (line in raw.split('\n')) {
                val idx = line.lastIndexOf(':')
                if (idx > 0) {
                    val phrase = line.substring(0, idx).trim()
                    val c = line.substring(idx + 1).toIntOrNull() ?: 1
                    if (phrase.isNotBlank()) m[phrase] = c
                }
            }
        } catch (e: Exception) { }
        phrasesCache = m
        return m
    }

    fun loadPhrases(ctx: Context): Map<String, Int> = phrases(ctx).toMap()

    /** Count every 2-4 gram ENDING at the last word of [recent]. */
    fun recordPhrasesEndingAt(ctx: Context, recent: List<String>) {
        val words = recent.map { norm(it) }.filter { it.length >= 2 }
        if (words.size < 2) return
        val m = phrases(ctx)
        var changed = false
        val maxN = if (words.size < 4) words.size else 4
        for (n in 2..maxN) {
            val gram = words.takeLast(n)
            if (gram.distinct().size < 2) continue
            val key = gram.joinToString(" ")
            m[key] = (m[key] ?: 0) + 1
            changed = true
        }
        if (!changed) return
        try {
            val top = m.entries.sortedByDescending { it.value }.take(MAX_PHRASES)
            val text = top.joinToString("\n") { "${it.key}:${it.value}" }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_PHRASES, text).apply()
            if (m.size > MAX_PHRASES) {
                val keep = top.map { it.key }.toSet()
                m.keys.retainAll(keep)
            }
        } catch (e: Exception) { }
    }

    /** Parse an imported word list: lowercase letter-runs of length >= 2. */
    fun parseImport(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z]+")).filter { it.length >= 2 }

    /** All learned words as plain text (one per line), best first. */
    fun exportText(ctx: Context): String = loadWords(ctx).joinToString("\n")

    /** Merge imported words into the learned set; returns how many
     * distinct words were imported. */
    fun importWords(ctx: Context, text: String): Int {
        val parsed = parseImport(text)
        if (parsed.isEmpty()) return 0
        val m = words(ctx)
        for (w in parsed) m[w] = (m[w] ?: 0) + 1
        try {
            val top = m.entries.sortedByDescending { it.value }.take(MAX_WORDS)
            val joined = top.joinToString("\n") { "${it.key}:${it.value}" }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_WORDS, joined).apply()
            if (m.size > MAX_WORDS) {
                val keep = top.map { it.key }.toSet()
                m.keys.retainAll(keep)
            }
        } catch (e: Exception) { }
        return parsed.distinct().size
    }

    fun loadBigrams(ctx: Context): Map<String, List<String>> {
        val grouped = mutableMapOf<String, MutableList<Pair<String, Int>>>()
        for ((k, c) in pairs(ctx)) {
            val i = k.indexOf('>')
            if (i > 0) {
                val prev = k.substring(0, i)
                val next = k.substring(i + 1)
                grouped.getOrPut(prev) { mutableListOf() }.add(next to c)
            }
        }
        val out = mutableMapOf<String, List<String>>()
        for ((prev, list) in grouped) {
            out[prev] = list.sortedByDescending { it.second }.map { it.first }.take(3)
        }
        return out
    }

    fun recordPair(ctx: Context, prev: String, next: String) {
        val a = norm(prev)
        val b = norm(next)
        if (a.length < 2 || b.length < 2 || a == b) return
        val m = pairs(ctx)
        val key = "$a>$b"
        m[key] = (m[key] ?: 0) + 1
        try {
            val top = m.entries.sortedByDescending { it.value }.take(MAX_PAIRS)
            val text = top.joinToString("\n") { "${it.key}:${it.value}" }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_PAIRS, text).apply()
            if (m.size > MAX_PAIRS) {
                val keep = top.map { it.key }.toSet()
                m.keys.retainAll(keep)
            }
        } catch (e: Exception) { }
    }
}

/**
 * Clipboard history for the paste button (v1.2.67): texts pasted via
 * the keyboard are remembered (max 10, on-device only). Tapping the
 * paste button pastes the current clipboard (and records it);
 * long-pressing cycles through history entries.
 */
object KbClip {

    private const val PREFS = "lightos_prefs"
    private const val KEY = "kb_clip_v1"
    private const val MAX = 10
    private const val SEP = "\u001E"
    private const val TS_SEP = "\u001F"

    private var lastServed: String? = null

    fun encode(list: List<Pair<Long, String>>): String =
        list.joinToString(SEP) { "${it.first}$TS_SEP${it.second.replace(SEP, "").replace(TS_SEP, "").take(500)}" }

    fun decode(raw: String): List<Pair<Long, String>> {
        if (raw.isEmpty()) return emptyList()
        return raw.split(SEP).mapNotNull { part ->
            val i = part.indexOf(TS_SEP)
            if (i > 0) {
                val ts = part.substring(0, i).toLongOrNull()
                val txt = part.substring(i + 1)
                if (ts != null && txt.isNotBlank()) ts to txt else null
            } else null
        }
    }

    /**
     * v1.2.81: clipboard retention (kb_clip_ttl): 0 = forever,
     * 1 = 1 hour, 2 = 24 hours, 3 = until the app process stops
     * (entries older than this process's start stamp expire).
     * Legacy entries without a timestamp are dropped when a finite
     * retention is selected (default is forever, so nothing is lost
     * on upgrade unless the user picks a finite retention).
     */
    private fun loadPairs(ctx: Context): List<Pair<Long, String>> = try {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ttl = p.getInt("kb_clip_ttl", 0)
        val now = System.currentTimeMillis()
        val cutoff = when (ttl) {
            1 -> now - 3600_000L
            2 -> now - 24L * 3600_000L
            3 -> p.getLong("kb_clip_boot", 0L)
            else -> 0L
        }
        decode(p.getString(KEY, "") ?: "").filter { it.first >= cutoff }
    } catch (e: Exception) {
        emptyList()
    }

    fun load(ctx: Context): List<String> = loadPairs(ctx).map { it.second }

    fun record(ctx: Context, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val list = loadPairs(ctx).toMutableList()
        list.removeAll { it.second == t }
        list.add(0, System.currentTimeMillis() to t)
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, encode(list.take(MAX))).apply()
        } catch (e: Exception) { }
        lastServed = null
    }

    /** Next history entry in cycle order, or null when empty. */
    fun next(ctx: Context): String? {
        val list = load(ctx)
        if (list.isEmpty()) return null
        val idx = lastServed?.let {
            val i = list.indexOf(it)
            if (i >= 0) (i + 1) % list.size else 0
        } ?: 0
        val t = list[idx]
        lastServed = t
        return t
    }
}

/**
 * User-defined quick phrases (v1.2.69): shown as chips in the
 * keyboard's suggestion row; tap to insert, long-press a chip to
 * delete it. Managed in Pengaturan; stored on-device only.
 */
object KbSnippets {

    private const val PREFS = "lightos_prefs"
    private const val KEY = "kb_snippets_v1"
    private const val MAX = 20
    private const val SEP = "\u001E"

    fun encode(list: List<String>): String =
        list.joinToString(SEP) { it.replace(SEP, "").take(200) }

    fun decode(raw: String): List<String> =
        if (raw.isEmpty()) emptyList() else raw.split(SEP).filter { it.isNotBlank() }

    fun load(ctx: Context): List<String> = try {
        decode(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: "")
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(ctx: Context, list: List<String>): Boolean = try {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, encode(list)).apply()
        true
    } catch (e: Exception) {
        false
    }

    /** Add a phrase (trimmed, max 200 chars). False when blank/duplicate. */
    fun add(ctx: Context, text: String): Boolean {
        val t = text.trim().take(200)
        if (t.isEmpty()) return false
        val list = load(ctx).toMutableList()
        if (list.any { it.equals(t, ignoreCase = true) }) return false
        list.add(0, t)
        return save(ctx, list.take(MAX))
    }

    fun remove(ctx: Context, text: String): Boolean {
        val list = load(ctx).toMutableList()
        if (!list.remove(text)) return false
        return save(ctx, list)
    }
}

/** Shared flag: true while a glide gesture owns the current drag. */
private class KbGlideSession {
    var active: Boolean = false
}

/** Keyboard colour themes (v1.2.69): dark (default) and light. */
data class KbColors(
    val keyBg: Color,
    val keyBgSel: Color,
    val keyBorder: Color,
    val keyText: Color,
    val keyTextSel: Color,
    val cornerText: Color,
    val labelText: Color,
    val panelBg: Color,
    val panelBorder: Color,
    val previewBg: Color,
    val previewBorder: Color,
    val previewText: Color,
    val placeholderText: Color,
    val chipBg: Color,
    val chipText: Color,
    val handleText: Color
)

val KbDarkColors = KbColors(
    keyBg = Color(0xFF0A0A0A), keyBgSel = Color.White,
    keyBorder = Color.White.copy(alpha = 0.30f),
    keyText = Color.White, keyTextSel = Color.Black,
    cornerText = Color.White.copy(alpha = 0.55f),
    labelText = Color.White.copy(alpha = 0.5f),
    panelBg = Color(0xFF000000).copy(alpha = 0.97f),
    panelBorder = Color.White.copy(alpha = 0.20f),
    previewBg = Color.White.copy(alpha = 0.05f),
    previewBorder = Color.White.copy(alpha = 0.15f),
    previewText = Color.White.copy(alpha = 0.9f),
    placeholderText = Color.White.copy(alpha = 0.35f),
    chipBg = Color.White.copy(alpha = 0.10f),
    chipText = Color.White,
    handleText = Color.White
)

private val KbLightColors = KbColors(
    keyBg = Color.White, keyBgSel = Color(0xFF111113),
    keyBorder = Color.Black.copy(alpha = 0.14f),
    keyText = Color(0xFF111113), keyTextSel = Color.White,
    cornerText = Color.Black.copy(alpha = 0.45f),
    labelText = Color.Black.copy(alpha = 0.5f),
    panelBg = Color(0xFFF2F2F5).copy(alpha = 0.97f),
    panelBorder = Color.Black.copy(alpha = 0.18f),
    previewBg = Color.Black.copy(alpha = 0.06f),
    previewBorder = Color.Black.copy(alpha = 0.16f),
    previewText = Color.Black.copy(alpha = 0.87f),
    placeholderText = Color.Black.copy(alpha = 0.35f),
    chipBg = Color.Black.copy(alpha = 0.09f),
    chipText = Color(0xFF111113),
    handleText = Color(0xFF111113)
)

// v1.9.0: Material You palette from the Android 12+ system
// dynamic colours (wallpaper-derived accent/neutral ramps).
// Returns null below API 31 so callers fall back to the
// built-in dark/light palettes.
internal fun kbDynamicColors(ctx: Context, dark: Boolean): KbColors? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return kbDynamicColorsApi31(ctx, dark)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun kbDynamicColorsApi31(ctx: Context, dark: Boolean): KbColors {
    fun sys(id: Int) = Color(ctx.getColor(id))
    return if (dark) {
        KbColors(
            keyBg = sys(android.R.color.system_neutral1_800),
            keyBgSel = sys(android.R.color.system_accent1_300),
            keyBorder = sys(android.R.color.system_neutral1_400).copy(alpha = 0.35f),
            keyText = sys(android.R.color.system_neutral1_50),
            keyTextSel = sys(android.R.color.system_neutral1_900),
            cornerText = sys(android.R.color.system_neutral1_200).copy(alpha = 0.65f),
            labelText = sys(android.R.color.system_neutral1_300).copy(alpha = 0.60f),
            panelBg = sys(android.R.color.system_neutral1_900).copy(alpha = 0.97f),
            panelBorder = sys(android.R.color.system_neutral1_300).copy(alpha = 0.35f),
            previewBg = sys(android.R.color.system_accent1_800).copy(alpha = 0.32f),
            previewBorder = sys(android.R.color.system_accent1_300).copy(alpha = 0.45f),
            previewText = sys(android.R.color.system_neutral1_50),
            placeholderText = sys(android.R.color.system_neutral1_300).copy(alpha = 0.65f),
            chipBg = sys(android.R.color.system_accent1_500).copy(alpha = 0.38f),
            chipText = sys(android.R.color.system_neutral1_50),
            handleText = sys(android.R.color.system_accent1_200)
        )
    } else {
        KbColors(
            keyBg = sys(android.R.color.system_neutral1_100),
            keyBgSel = sys(android.R.color.system_accent1_600),
            keyBorder = sys(android.R.color.system_neutral1_400).copy(alpha = 0.35f),
            keyText = sys(android.R.color.system_neutral1_900),
            keyTextSel = sys(android.R.color.system_neutral1_50),
            cornerText = sys(android.R.color.system_neutral1_600).copy(alpha = 0.65f),
            labelText = sys(android.R.color.system_accent2_700).copy(alpha = 0.65f),
            panelBg = sys(android.R.color.system_neutral1_50).copy(alpha = 0.97f),
            panelBorder = sys(android.R.color.system_neutral1_300).copy(alpha = 0.45f),
            previewBg = sys(android.R.color.system_accent2_100),
            previewBorder = sys(android.R.color.system_accent1_500).copy(alpha = 0.45f),
            previewText = sys(android.R.color.system_neutral1_900),
            placeholderText = sys(android.R.color.system_neutral1_500).copy(alpha = 0.70f),
            chipBg = sys(android.R.color.system_accent1_200),
            chipText = sys(android.R.color.system_neutral1_900),
            handleText = sys(android.R.color.system_accent1_700)
        )
    }
}

private fun kbColorsFor(light: Boolean, ctx: Context? = null): KbColors {
    var base = if (light) KbLightColors else KbDarkColors
    if (ctx == null) return base
    val p = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    // v1.9.0: Material You — when enabled, the palette follows
    // the wallpaper-derived system colours and the system
    // light/dark mode (the Gelap/Terang choice is bypassed).
    if (p.getBoolean("kb_theme_dynamic", false)) {
        val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        kbDynamicColors(ctx, night)?.let { base = it }
    }
    val panelA = p.getFloat("kb_panel_alpha", 1f).coerceIn(0.5f, 1f)
    val keyA = p.getFloat("kb_key_alpha", 1f).coerceIn(0.3f, 1f)
    val pressedA = p.getFloat("kb_pressed_alpha", 1f).coerceIn(0.3f, 1f)
    val labelA = p.getFloat("kb_label_alpha", 1f).coerceIn(0.3f, 1f)
    base = base.copy(
        panelBg = base.panelBg.copy(alpha = base.panelBg.alpha * panelA),
        keyBg = base.keyBg.copy(alpha = base.keyBg.alpha * keyA),
        keyBgSel = base.keyBgSel.copy(alpha = base.keyBgSel.alpha * pressedA),
        cornerText = base.cornerText.copy(alpha = (base.cornerText.alpha * labelA).coerceIn(0f, 1f)),
        labelText = base.labelText.copy(alpha = (base.labelText.alpha * labelA).coerceIn(0f, 1f))
    )
    return base
}

@Composable
private fun kbChrome(selected: Boolean, colors: KbColors): Modifier {
    val ctx = LocalContext.current
    val p = remember(ctx) { ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE) }
    val radius = p.getInt("kb_radius", 8).coerceIn(0, 24).dp
    val borderW = p.getFloat("kb_border", 0.5f).coerceIn(0f, 4f).dp
    return Modifier
        .clip(RoundedCornerShape(radius))
        .background(if (selected) colors.keyBgSel else colors.keyBg)
        .border(borderW, if (selected) Color.Transparent else colors.keyBorder, RoundedCornerShape(radius))
}

/**
 * v1.2.80: single manual tap handler (down -> up within touch slop).
 * Replaces detectTapGestures on pad buttons/keys: chained gesture
 * detectors could cancel each other in the IME window so taps never
 * registered ("keyboard shows but cannot type"). The callback is read
 * through rememberUpdatedState so the handler never goes stale.
 */
@Composable
private fun Modifier.kbTap(onTap: () -> Unit): Modifier {
    val current by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        awaitEachGesture {
            val downEvent = awaitPointerEvent(PointerEventPass.Main)
            val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                ?: return@awaitEachGesture
            val start = down.position
            var last = start
            var up = false
            while (!up) {
                val ev = awaitPointerEvent(PointerEventPass.Main)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                last = ch.position
                if (!ch.pressed && ch.previousPressed) up = true
                ch.consume()
            }
            if (up) {
                val dx = last.x - start.x
                val dy = last.y - start.y
                if (sqrt(dx * dx + dy * dy) < viewConfiguration.touchSlop) current()
            }
        }
    }
}

/**
 * v1.10.0: drag the whole pad by its top area (chips strip +
 * toolbar rows), not only the small move handle. Observes in
 * the Initial pass without consuming: taps on chips/buttons/
 * preview still work; once a movement is clearly vertical the
 * drag takes over (consumes the rest) and reports deltas.
 */
@Composable
private fun Modifier.kbTopDrag(
    onDragBy: ((Float, Float) -> Unit)?,
    onDragEnd: (() -> Unit)?,
    excludeRight: Boolean = false
): Modifier {
    val dragByState = rememberUpdatedState(onDragBy)
    val dragEndState = rememberUpdatedState(onDragEnd)
    if (onDragBy == null) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val downEvent = awaitPointerEvent(PointerEventPass.Initial)
            val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                ?: return@awaitEachGesture
            val start = down.position
            // The move handle (right edge of the toolbar) owns
            // its drags — never double-report them from here.
            if (excludeRight && down.position.x > size.width - 56.dp.toPx()) return@awaitEachGesture
            var last = start
            var draggingNow = false
            var up = false
            while (!up) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                val dxTotal = ch.position.x - start.x
                val dyTotal = ch.position.y - start.y
                if (!draggingNow && abs(dyTotal) > viewConfiguration.touchSlop && abs(dyTotal) > abs(dxTotal)) {
                    draggingNow = true
                }
                if (draggingNow) {
                    dragByState.value?.invoke(ch.position.x - last.x, ch.position.y - last.y)
                    ch.consume()
                }
                last = ch.position
                if (!ch.pressed && ch.previousPressed) up = true
            }
            if (up && draggingNow) dragEndState.value?.invoke()
        }
    }
}

/**
 * Keyboard height fraction (v1.2.82: restored to the pre-1.2.81
 * key and values at the user's request — kb_height_frac, default
 * 0.38 = the old "Sedang", which occupies only the bottom area of
 * the screen). kb_height_frac2 from v1.2.81 is ignored.
 */
fun kbHeightFraction(ctx: Context): Float {
    val p = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    return p.getFloat("kb_height_frac", 0.38f).coerceIn(0.18f, 0.62f)
}

/** v1.10.0: overall keyboard width fraction (kb_width_frac). */
fun kbWidthFraction(ctx: Context): Float {
    val p = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    return p.getFloat("kb_width_frac", 1f).coerceIn(0.6f, 1f)
}

/** Reads the clipboard primary text (capped), or null when empty. */
fun clipboardText(ctx: Context): String? {
    return try {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip: ClipData = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        clip.getItemAt(0).coerceToText(ctx)?.toString()?.trim()?.take(1000)?.ifEmpty { null }
    } catch (e: Exception) {
        null
    }
}

/**
 * Handle row + keys area. The move handle (top-right, ✥) reports drag
 * deltas in px through [onDragBy]; visibility of close/paste/voice
 * buttons depends on which callbacks are provided.
 */
@Composable
fun KeyboardPad(
    modifier: Modifier,
    fontFamily: FontFamily,
    showNumbers: Boolean,
    onInsert: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onClose: (() -> Unit)? = null,
    onPaste: (() -> Unit)? = null,
    onVoice: (() -> Unit)? = null,
    previewText: String = "",
    showPreview: Boolean = true,
    suggestions: List<String> = emptyList(),
    onSuggestion: ((String) -> Unit)? = null,
    onPreviewTap: (() -> Unit)? = null,
    voiceActive: Boolean = false,
    learnedWords: List<String> = emptyList(),
    onGlideWord: ((String) -> Unit)? = null,
    onPasteNext: (() -> Unit)? = null,
    onCursorLeft: (() -> Unit)? = null,
    onCursorRight: (() -> Unit)? = null,
    onCursorUp: (() -> Unit)? = null,
    onCursorDown: (() -> Unit)? = null,
    onGlidePreview: ((String?) -> Unit)? = null,
    lightTheme: Boolean = false,
    fontScale: Float = 1f,
    onUndo: (() -> Unit)? = null,
    snippets: List<String> = emptyList(),
    onSnippet: ((String) -> Unit)? = null,
    onSnippetRemove: ((String) -> Unit)? = null,
    onDragBy: ((dxPx: Float, dyPx: Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onToggleFloat: (() -> Unit)? = null,
    glideOn: Boolean = true,
    onToggleGlide: (() -> Unit)? = null,
    layoutStyle: Int = KbLayout.LAYOUT_CUSTOM,
    onRedo: (() -> Unit)? = null,
    onCut: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onDeleteWordBack: (() -> Unit)? = null,
    onDeleteWordForward: (() -> Unit)? = null,
    onDeleteForward: (() -> Unit)? = null,
    onSwitchLayout: ((Int) -> Unit)? = null,
    onOpenKbSettings: (() -> Unit)? = null,
    onSelectAll: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val colors = kbColorsFor(lightTheme, ctx)
    val dragByState = rememberUpdatedState(onDragBy)
    val dragEndState = rememberUpdatedState(onDragEnd)
    val toggleFloatState = rememberUpdatedState(onToggleFloat)
    val closeState = rememberUpdatedState(onClose)
    var clipOpen by remember { mutableStateOf(false) }
    var clipItems by remember { mutableStateOf<List<String>>(emptyList()) }
    var kbDowns by remember { mutableStateOf(0) }
    val flatPreview = previewText.replace("\n", " ").trim()
    val shownBase = when {
        flatPreview.isEmpty() -> ""
        flatPreview.length <= 30 -> flatPreview
        else -> {
            // v1.3.5: show whole trailing words (last word always
            // complete) within ~30 chars so the preview box
            // always contains the last word.
            val words = flatPreview.split(" ")
            var tail = words.last()
            var i = words.size - 2
            while (i >= 0 && tail.length + 1 + words[i].length <= 30) {
                tail = words[i] + " " + tail
                i--
            }
            "…" + if (tail.length > 30) tail.takeLast(30) else tail
        }
    }
    // v1.2.85 diagnostic: incoming-touch counter in the preview
    // (touches reaching this pad), mirrors the IME pad meter.
    val shown = if (kbDowns > 0) "⌁$kbDowns " + shownBase else shownBase
    // v1.4.0: blinking block cursor at the end of the preview
    // text (Android caret cadence), parity with the IME pad.
    var cursorBlinkOn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(530)
            cursorBlinkOn = !cursorBlinkOn
        }
    }
    val shownWithCursor = buildAnnotatedString {
        append(shown)
        if (cursorBlinkOn) withStyle(SpanStyle(color = colors.previewText, fontSize = 12.sp)) { append("▏") }
    }
    Box(modifier.then(Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.changes.any { it.pressed && !it.previousPressed }) kbDowns++
            }
        }
    })) {
    Column(Modifier.fillMaxSize()) {
        // Suggestion/snippet chips (v1.2.80: slim row under the toolbar;
        // the preview text itself now lives in the toolbar row).
        // v1.2.99: chips strip always keeps its fixed 28dp
        // height so the pad layout never jumps when the
        // suggestions/snippet chips appear or vanish.
        Row(
                Modifier.fillMaxWidth().height(28.dp).then(Modifier.kbTopDrag(onDragBy, onDragEnd)).padding(horizontal = 8.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onSnippet != null) {
                    for (snip in snippets.take(2)) {
                        Box(
                            Modifier.height(26.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(colors.chipBg)
                                .border(0.5.dp, colors.previewBorder, RoundedCornerShape(13.dp))
                                .pointerInput(snip) {
                                    detectTapGestures(
                                        onTap = {
                                            onSnippet(if (snip.endsWith(" ")) snip else snip + " ")
                                        },
                                        onLongPress = { onSnippetRemove?.invoke(snip) }
                                    )
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val label = if (snip.length > 18) snip.take(18) + "…" else snip
                            Text(label, color = colors.chipText, fontSize = 12.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                }
                if (onSuggestion != null) {
                    for (sug in suggestions) {
                        Box(
                            Modifier.height(26.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(colors.chipBg)
                                .border(0.5.dp, colors.previewBorder, RoundedCornerShape(13.dp))
                                .then(Modifier.kbTap { onSuggestion(sug) })
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(sug, color = colors.chipText, fontSize = 12.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                }
            }
        Row(
            Modifier.fillMaxWidth().height(34.dp).then(Modifier.kbTopDrag(onDragBy, onDragEnd, excludeRight = true)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onPaste != null) {
                Box(
                    Modifier.size(width = 44.dp, height = 32.dp)
                        .pointerInput(onPasteNext) {
                            detectTapGestures(
                                onTap = { onPaste() },
                                onLongPress = {
                                    if (onPasteNext != null) {
                                        val items = KbClip.load(ctx)
                                        if (items.isEmpty()) {
                                            onPaste()
                                        } else {
                                            clipItems = items
                                            clipOpen = true
                                        }
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "Tempel", tint = colors.handleText, modifier = Modifier.size(18.dp))
                }
            }
            if (onVoice != null) {
                Box(
                    Modifier.size(width = 44.dp, height = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (voiceActive) Color(0xFF8E2434) else Color.Transparent)
                        .then(Modifier.kbTap { onVoice() }),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "Suara", tint = if (voiceActive) Color.White else colors.handleText, modifier = Modifier.size(18.dp))
                }
            }
            if (showPreview) {
                Box(
                    Modifier.weight(1f).height(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.previewBg)
                        .border(0.5.dp, colors.previewBorder, RoundedCornerShape(8.dp))
                        .then(if (onPreviewTap != null) Modifier.kbTap { onPreviewTap() } else Modifier)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (shown.isEmpty()) {
                        Text("ketikan muncul di sini", color = colors.placeholderText, fontSize = 11.sp, fontFamily = fontFamily, maxLines = 1)
                    } else {
                        Text(shownWithCursor, color = colors.previewText, fontSize = 12.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(6.dp))
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (onToggleGlide != null) {
                Box(
                    Modifier.size(width = 40.dp, height = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (glideOn) colors.chipBg else Color.Transparent)
                        .then(Modifier.kbTap { onToggleGlide() }),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Gesture,
                        contentDescription = "Glide",
                        tint = colors.handleText.copy(alpha = if (glideOn) 1f else 0.45f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Box(
                Modifier
                    .size(width = 48.dp, height = 32.dp)
                    .then(
                        if (onDragBy != null || onToggleFloat != null) {
                            Modifier.pointerInput(Unit) {
                                var lastTapUpMs = 0L
                                awaitEachGesture {
                                    val downEvent = awaitPointerEvent(PointerEventPass.Main)
                                    val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                                        ?: return@awaitEachGesture
                                    val start = down.position
                                    var last = start
                                    var moved = false
                                    var up = false
                                    while (!up) {
                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        val dxTotal = ch.position.x - start.x
                                        val dyTotal = ch.position.y - start.y
                                        if (!moved && sqrt(dxTotal * dxTotal + dyTotal * dyTotal) > viewConfiguration.touchSlop) {
                                            moved = true
                                        }
                                        if (moved) {
                                            dragByState.value?.invoke(ch.position.x - last.x, ch.position.y - last.y)
                                        }
                                        last = ch.position
                                        if (!ch.pressed && ch.previousPressed) up = true
                                        ch.consume()
                                    }
                                    if (up && !moved) {
                                        // v1.3.0: double-tap \u2733 closes the pad;
                                        // single tap still toggles float mode.
                                        val nowTap = System.currentTimeMillis()
                                        if (nowTap - lastTapUpMs < 300L) {
                                            lastTapUpMs = 0L
                                            closeState.value?.invoke()
                                        } else {
                                            lastTapUpMs = nowTap
                                            toggleFloatState.value?.invoke()
                                        }
                                    }
                                    if (up && moved) dragEndState.value?.invoke()
                                }
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.OpenWith, contentDescription = "Pindah / beralih melayang", tint = colors.handleText, modifier = Modifier.size(18.dp))
            }
        }
        if (clipOpen) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 170.dp)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.previewBg)
                    .border(0.5.dp, colors.previewBorder, RoundedCornerShape(10.dp))
                    .verticalScroll(rememberScrollState())
            ) {
                for (item in clipItems) {
                    Box(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .then(Modifier.kbTap {
                                clipOpen = false
                                KbClip.record(ctx, item)
                                onInsert(item)
                            })
                    ) {
                        val flat = item.replace("\n", " ").trim()
                        Text(
                            flat,
                            color = colors.previewText,
                            fontSize = 12.sp,
                            fontFamily = fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .then(Modifier.kbTap { clipOpen = false })
                ) {
                    Text("✕ tutup riwayat", color = colors.chipText, fontSize = 12.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
                }
            }
        }
        KeyboardKeysArea(
            Modifier.weight(1f),
            fontFamily,
            showNumbers,
            onInsert,
            onBackspace,
            onEnter,
            learnedWords = learnedWords,
            onGlideWord = onGlideWord,
            onCursorLeft = onCursorLeft,
            onCursorRight = onCursorRight,
            onCursorUp = onCursorUp,
            onCursorDown = onCursorDown,
            layoutStyle = layoutStyle,
            onClose = onClose,
            onUndo = onUndo,
            onRedo = onRedo,
            onCut = onCut,
            onCopy = onCopy,
            onPaste = onPaste,
            onDeleteWordBack = onDeleteWordBack,
            onDeleteWordForward = onDeleteWordForward,
            onDeleteForward = onDeleteForward,
            onSwitchLayout = onSwitchLayout,
            onOpenKbSettings = onOpenKbSettings,
            onVoice = onVoice,
            onSelectAll = onSelectAll,
            onGlidePreview = onGlidePreview,
            colors = colors,
            fontScale = fontScale
        )
    }
    }
}

/** Letter/symbol/emoji pages plus the bottom row. */
@Composable
fun KeyboardKeysArea(
    modifier: Modifier,
    fontFamily: FontFamily,
    showNumbers: Boolean,
    onInsert: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    learnedWords: List<String> = emptyList(),
    onGlideWord: ((String) -> Unit)? = null,
    onCursorLeft: (() -> Unit)? = null,
    onCursorRight: (() -> Unit)? = null,
    onCursorUp: (() -> Unit)? = null,
    onCursorDown: (() -> Unit)? = null,
    onGlidePreview: ((String?) -> Unit)? = null,
    colors: KbColors = KbDarkColors,
    fontScale: Float = 1f,
    layoutStyle: Int = KbLayout.LAYOUT_CUSTOM,
    onClose: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    onCut: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onPaste: (() -> Unit)? = null,
    onDeleteWordBack: (() -> Unit)? = null,
    onDeleteWordForward: (() -> Unit)? = null,
    onDeleteForward: (() -> Unit)? = null,
    onSwitchLayout: ((Int) -> Unit)? = null,
    onOpenKbSettings: (() -> Unit)? = null,
    onVoice: (() -> Unit)? = null,
    onSelectAll: (() -> Unit)? = null
) {
    var shift by remember { mutableStateOf(0) } // 0 off, 1 once, 2 locked
    var lastShiftTapMs by remember { mutableStateOf(0L) }
    var page by remember { mutableStateOf(0) } // 0 letters, 1 symbols, 2 emoji
    val glideSession = remember { KbGlideSession() }
    val glideCb by rememberUpdatedState(onGlideWord)
    val learnedNow by rememberUpdatedState(learnedWords)
    val shiftNow by rememberUpdatedState(shift)
    val glidePreviewCb by rememberUpdatedState(onGlidePreview)
    val fbCtx = LocalContext.current
    val fbView = LocalView.current
    val kbHSpaceDp = fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getInt("kb_hspace", 4).dp
    val kbSpaceLayoutOn = fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getBoolean("kb_space_layout", true)
    val kbNumpadOn = fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getBoolean("kb_numpad", false)
    val kbVPadDp = (fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getInt("kb_vspace", 2) / 2f).dp
    var toneGen by remember { mutableStateOf<android.media.ToneGenerator?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            try { toneGen?.release() } catch (e: Exception) { }
        }
    }
    fun kbFeedback() {
        try {
            val p = fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            if (p.getBoolean("kb_vibrate", true)) {
                // v1.4.0: system haptic tap first (parity with
                // the IME pad) — felt on devices where custom
                // waveform effects are swallowed/throttled.
                try { fbView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING) } catch (e: Exception) { }
                // v1.3.3: same fix as the IME pad — explicit
                // amplitude + patterns treated as on/off starting
                // with ON (the raw waveform's first segment is a
                // delay, so single-segment patterns never buzzed).
                val vib: android.os.Vibrator? = if (android.os.Build.VERSION.SDK_INT >= 31) {
                    (fbCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
                } else {
                    fbCtx.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                }
                if (vib != null && vib.hasVibrator()) {
                    val patIdx = p.getInt("kb_vib_pattern", 0)
                    if (patIdx > 0 && patIdx < KB_VIB_PATTERNS.size) {
                        val base = KB_VIB_PATTERNS[patIdx].second
                        val timings = LongArray(base.size + 1) { if (it == 0) 0L else base[it - 1] }
                        // v1.4.0: amplitudes must ALTERNATE 0/255
                        // (off segments need amp 0).
                        val amps = IntArray(timings.size) { if (it % 2 == 1) 255 else 0 }
                        vib.vibrate(android.os.VibrationEffect.createWaveform(timings, amps, -1))
                    } else {
                        // v1.4.0: 35ms floor (see IME pad).
                        val ms = p.getInt("kb_vib_ms", 25).coerceIn(35, 300).toLong()
                        vib.vibrate(android.os.VibrationEffect.createOneShot(ms, 255))
                    }
                }
            }
            if (p.getBoolean("kb_sound", false)) {
                val tg = toneGen ?: android.media.ToneGenerator(
                    android.media.AudioManager.STREAM_MUSIC, 30
                ).also { toneGen = it }
                tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 25)
            }
        } catch (e: Exception) { }
    }

    var scriptMode by remember { mutableStateOf(0) } // 0 none, 1 sup, 2 sub
    var cursorMode by remember { mutableStateOf(true) } // cluster tap toggles
    var emojiCat by remember { mutableStateOf(0) }
    var emojiSearch by remember { mutableStateOf(false) }
    var emojiQuery by remember { mutableStateOf("") }
    var emojiPreview by remember { mutableStateOf<String?>(null) }
    var emojiRecents by remember {
        mutableStateOf(
            try {
                fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
                    .getString("kb_emoji_recent", "")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()
            } catch (e: Exception) { emptyList() }
        )
    }

    fun recordEmoji(em: String) {
        emojiRecents = (listOf(em) + emojiRecents).distinct().take(16)
        try {
            fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
                .edit().putString("kb_emoji_recent", emojiRecents.joinToString(",")).apply()
        } catch (e: Exception) { }
    }

    fun typeText(text: String, isLetterMain: Boolean) {
        kbFeedback()
        if (page == 2 && emojiSearch) {
            when {
                text == "↵" -> { emojiSearch = false; return }
                text.length == 1 && (text[0].isLetterOrDigit() || text[0] == ' ') -> {
                    emojiQuery = (emojiQuery + text).lowercase().take(40)
                    return
                }
                else -> return
            }
        }
        if (text == "↕" || text == "⊘") { cursorMode = !cursorMode; return }
        if (text == "↖" || text == "↙" || text == "→") return
        when (text) {
            "Sup" -> { scriptMode = 1; return }
            "Sub" -> { scriptMode = 2; return }
        }
        when (kbActionOf(text)) {
            "esc" -> { onClose?.invoke(); return }
            "undo" -> { onUndo?.invoke(); return }
            "redo" -> { onRedo?.invoke(); return }
            "cut" -> { onCut?.invoke(); return }
            "copy" -> { onCopy?.invoke(); return }
            "clipboard" -> { onPaste?.invoke(); return }
            "tab" -> { onInsert("\t"); return }
            "select_all" -> { onSelectAll?.invoke(); return }
            "voice" -> { onVoice?.invoke(); return }
        }
        if (text == "↵") { onEnter(); return }
        val out = kbApplyScript(text, scriptMode)
        if (scriptMode != 0) scriptMode = 0
        onInsert(out)
        if (isLetterMain && shift == 1) shift = 0
    }

    fun kbBackspaceAction() {
        if (page == 2 && emojiSearch && emojiQuery.isNotEmpty()) {
            emojiQuery = emojiQuery.dropLast(1)
            return
        }
        onBackspace()
    }

    // Map a position in this area to the nearest letter key (letters
    // page only); rows are equal-weight bands over the area height.
    fun letterAt(w: Int, h: Int, x: Float, y: Float): Char? {
        if (w <= 0 || h <= 0) return null
        val rows = if (showNumbers) 5 else 4
        val rowIdx = (y / (h.toFloat() / rows)).toInt() - if (showNumbers) 1 else 0
        if (rowIdx !in 0..2) return null
        val fx = x / w.toFloat()
        return when (rowIdx) {
            0 -> "qwertyuiop"[(fx * 10).toInt().coerceIn(0, 9)]
            1 -> "asdfghjkl"[(fx * 9).toInt().coerceIn(0, 8)]
            else -> {
                // Row 3: shift (1.5) + letters (7) + backspace (1.5) of 10.
                val lx = (fx - 0.15f) / 0.70f
                if (lx < 0f || lx > 1f) null else "zxcvbnm"[(lx * 7).toInt().coerceIn(0, 6)]
            }
        }
    }

    Box(
        modifier.pointerInput(page, onGlideWord != null) {
            if (page == 0 && onGlideWord != null) {
                // Glide observer: tracks positions in the Initial pass
                // without consuming anything, so taps and corner swipes
                // keep working. When a real glide ends, the session
                // flag (set here, before the Main pass of the up event)
                // suppresses the starting key's corner-swipe insert.
                awaitPointerEventScope {
                    val path = mutableListOf<Char>()
                    val slop2 = (viewConfiguration.touchSlop * 1.5f).let { it * it }
                    while (true) {
                        val downEv = awaitPointerEvent(PointerEventPass.Initial)
                        val first = downEv.changes.firstOrNull() ?: continue
                        if (!first.pressed || first.previousPressed) continue
                        glideSession.active = false
                        path.clear()
                        glidePreviewCb?.invoke(null)
                        letterAt(size.width, size.height, first.position.x, first.position.y)
                            ?.let { path.add(it) }
                        val start = first.position
                        var moved = false
                        var released = false
                        while (!released) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull() ?: break
                            if (c.pressed) {
                                val dx = c.position.x - start.x
                                val dy = c.position.y - start.y
                                if (dx * dx + dy * dy > slop2) moved = true
                                var grew = false
                                letterAt(size.width, size.height, c.position.x, c.position.y)
                                    ?.let {
                                        if (path.lastOrNull() != it) {
                                            path.add(it)
                                            grew = true
                                        }
                                    }
                                if (grew && path.size >= 3) {
                                    // Live glide candidate for the preview bar.
                                    val cand = KbSuggest.glideWord(path.joinToString(""), learnedNow)
                                    val shown = when {
                                        cand == null -> null
                                        shiftNow > 0 -> cand.replaceFirstChar { ch -> ch.uppercaseChar() }
                                        else -> cand
                                    }
                                    glidePreviewCb?.invoke(shown)
                                }
                            } else {
                                released = true
                            }
                        }
                        glidePreviewCb?.invoke(null)
                        if (moved && path.size >= 3) {
                            glideSession.active = true
                            val cand = KbSuggest.glideWord(path.joinToString(""), learnedNow)
                            val cb = glideCb
                            if (cand != null && cb != null) {
                                val out = if (shiftNow > 0) {
                                    cand.replaceFirstChar { it.uppercaseChar() }
                                } else cand
                                if (shiftNow == 1) shift = 0
                                cb(out)
                            }
                        }
                    }
                }
            }
        }
    ) {
    Column(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 2.dp)) {
        when (page) {
            0 -> {
                if (showNumbers) {
                    KbRow(Modifier.weight(1f), KbLayout.numbersFor(layoutStyle), fontFamily, shifted = false, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                }
                KbRow(Modifier.weight(1f), KbLayout.row1For(layoutStyle), fontFamily, shifted = shift > 0, glideSession = glideSession, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                KbRow(Modifier.weight(1f), KbLayout.row2For(layoutStyle), fontFamily, shifted = shift > 0, glideSession = glideSession, colors = colors, fontScale = fontScale, leadWeight = 0.5f) { t, letter -> typeText(t, letter) }
                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = kbVPadDp)) {
                    KbShiftKey(shift, fontFamily, Modifier.weight(1.5f).fillMaxHeight(), colors = colors, fontScale = fontScale) {
                        kbFeedback()
                        val kbPrefsNow = fbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
                        val nowMs = System.currentTimeMillis()
                        val capsOn = kbPrefsNow.getBoolean("kb_shift_caps", true)
                        val lpWindow = kbPrefsNow.getInt("kb_longpress_ms", 500).toLong()
                        shift = if (capsOn && nowMs - lastShiftTapMs < lpWindow) {
                            if (shift == 2) 0 else 2
                        } else {
                            when (shift) { 0 -> 1; 1 -> 0; else -> 0 }
                        }
                        lastShiftTapMs = nowMs
                    }
                    Spacer(Modifier.width(kbHSpaceDp))
                    KbRowKeys(KbLayout.row3For(layoutStyle), 1f, fontFamily, shifted = shift > 0, modifier = Modifier.weight(7f), glideSession = glideSession, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                    Spacer(Modifier.width(kbHSpaceDp))
                    KbBackspaceKey(fontFamily, { kbFeedback(); kbBackspaceAction() }, Modifier.weight(1.5f).fillMaxHeight(), onDeleteWordBack = onDeleteWordBack, onDeleteWordForward = onDeleteWordForward, onDeleteForward = onDeleteForward, colors = colors, fontScale = fontScale)
                }
            }
            1 -> {
                KbRow(Modifier.weight(1f), KbLayout.symbolsRow1, fontFamily, shifted = false, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                KbRow(Modifier.weight(1f), KbLayout.symbolsRow2, fontFamily, shifted = false, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = kbVPadDp)) {
                    KbRowKeys(KbLayout.symbolsRow3, 1f, fontFamily, shifted = false, modifier = Modifier.weight(10f), colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                }
            }
            3 -> {
                Column(Modifier.fillMaxWidth().weight(3f)) {
                    KbLayout.numpadRows.forEach { rowKeys ->
                        KbRow(Modifier.weight(1f), rowKeys, fontFamily, shifted = false, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                    }
                }
            }
            else -> {
                val emojiCats = if (emojiRecents.isEmpty()) KbLayout.emojiCategories
                    else listOf("Terakhir" to emojiRecents) + KbLayout.emojiCategories
                val emojiCatIdx = emojiCat.coerceIn(0, emojiCats.lastIndex)
                Column(Modifier.fillMaxWidth().weight(3f)) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        emojiCats.forEachIndexed { idx, cat ->
                            Box(
                                Modifier.height(28.dp).clip(RoundedCornerShape(14.dp))
                                    .background(if (idx == emojiCatIdx) colors.keyBgSel else colors.chipBg)
                                    .border(0.5.dp, colors.previewBorder, RoundedCornerShape(14.dp))
                                    .then(Modifier.kbTap { kbFeedback(); emojiCat = idx })
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(cat.first, color = colors.chipText, fontSize = 12.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Box(
                            Modifier.height(28.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (emojiSearch) colors.keyBgSel else colors.chipBg)
                                .border(0.5.dp, colors.previewBorder, RoundedCornerShape(14.dp))
                                .then(Modifier.kbTap {
                                    kbFeedback()
                                    emojiSearch = !emojiSearch
                                    if (!emojiSearch) emojiQuery = ""
                                })
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (emojiSearch) "✕ Tutup" else "🔍 Cari", color = colors.chipText, fontSize = 12.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    emojiPreview?.let { big ->
                        Box(
                            Modifier.fillMaxWidth().height(84.dp).padding(4.dp)
                                .clip(RoundedCornerShape(12.dp)).background(colors.previewBg)
                                .border(0.5.dp, colors.previewBorder, RoundedCornerShape(12.dp))
                                .then(Modifier.kbTap { emojiPreview = null }),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(big, fontSize = 56.sp, fontFamily = fontFamily)
                        }
                    }
                    if (emojiSearch) {
                        Text(
                            if (emojiQuery.isEmpty()) "Ketik kata kunci…" else emojiQuery,
                            color = colors.previewText, fontSize = 15.sp, fontFamily = fontFamily,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), maxLines = 1
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(8),
                            modifier = Modifier.fillMaxWidth().weight(2.2f).padding(4.dp)
                        ) {
                            items(kbEmojiSearch(emojiQuery)) { emoji ->
                                Box(
                                    Modifier.aspectRatio(1f).padding(2.dp)
                                        .then(kbChrome(false, colors))
                                        .pointerInput(emoji) {
                                            detectTapGestures(
                                                onTap = {
                                                    kbFeedback()
                                                    recordEmoji(emoji)
                                                    onInsert(emoji)
                                                },
                                                onLongPress = { emojiPreview = emoji }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(emoji, fontSize = 20.sp, fontFamily = fontFamily)
                                }
                            }
                        }
                        KbRow(Modifier.weight(0.55f), KbLayout.numbersFor(layoutStyle), fontFamily, shifted = false, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                        KbRow(Modifier.weight(0.55f), KbLayout.row1For(layoutStyle), fontFamily, shifted = shift > 0, glideSession = glideSession, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                        KbRow(Modifier.weight(0.55f), KbLayout.row2For(layoutStyle), fontFamily, shifted = shift > 0, glideSession = glideSession, colors = colors, fontScale = fontScale, leadWeight = 0.5f) { t, letter -> typeText(t, letter) }
                        KbRowKeys(KbLayout.row3For(layoutStyle), 1f, fontFamily, shifted = shift > 0, modifier = Modifier.weight(0.55f), glideSession = glideSession, colors = colors, fontScale = fontScale) { t, letter -> typeText(t, letter) }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(8),
                            modifier = Modifier.fillMaxWidth().weight(2.2f).padding(4.dp)
                        ) {
                            items(emojiCats[emojiCatIdx].second) { emoji ->
                                Box(
                                    Modifier.aspectRatio(1f).padding(2.dp)
                                        .then(kbChrome(false, colors))
                                        .pointerInput(emoji) {
                                            detectTapGestures(
                                                onTap = {
                                                    kbFeedback()
                                                    recordEmoji(emoji)
                                                    onInsert(emoji)
                                                },
                                                onLongPress = { emojiPreview = emoji }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(emoji, fontSize = 20.sp, fontFamily = fontFamily)
                                }
                            }
                        }
                    }
                }
            }
        }
        // Bottom row on every page.
        Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = kbVPadDp)) {
            Box(
                Modifier.weight(1.7f).fillMaxHeight()
                    .then(kbChrome(page == 1, colors))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val downEvent = awaitPointerEvent(PointerEventPass.Main)
                            val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: return@awaitEachGesture
                            val start = down.position
                            var last = start
                            var up = false
                            while (!up) {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                last = ch.position
                                if (!ch.pressed && ch.previousPressed) up = true
                                ch.consume()
                            }
                            if (up) {
                                val dx = last.x - start.x
                                val dy = last.y - start.y
                                val thr = 26.dp.toPx()
                                when {
                                    dx < -thr && dy > 0f -> { kbFeedback(); onPaste?.invoke() }
                                    sqrt(dx * dx + dy * dy) < viewConfiguration.touchSlop -> {
                                        kbFeedback(); page = if (page == 1) 0 else 1
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (page == 1) "ABC" else "Ctrl",
                    color = if (page == 1) colors.keyTextSel else colors.keyText,
                    fontSize = (13f * fontScale).sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold
                )
                Text("▤", color = colors.cornerText, fontSize = (10f * fontScale).sp, fontFamily = fontFamily,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 2.dp))
                Text("123+", color = colors.cornerText, fontSize = (10f * fontScale).sp, fontFamily = fontFamily,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
            }
            Spacer(Modifier.width(kbHSpaceDp))
            Box(
                Modifier.weight(1.1f).fillMaxHeight()
                    .then(kbChrome(page == 2 || page == 3, colors))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val downEvent = awaitPointerEvent(PointerEventPass.Main)
                            val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: return@awaitEachGesture
                            val start = down.position
                            var last = start
                            var up = false
                            while (!up) {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                last = ch.position
                                if (!ch.pressed && ch.previousPressed) up = true
                                ch.consume()
                            }
                            if (up) {
                                val dx = last.x - start.x
                                val dy = last.y - start.y
                                val thr = 26.dp.toPx()
                                when {
                                    dx > thr && dy > 0f -> { kbFeedback(); onOpenKbSettings?.invoke() }
                                    dx > thr && dy < 0f -> { kbFeedback(); onOpenKbSettings?.invoke() }
                                    dx < -thr && dy > 0f -> { kbFeedback(); page = 2 }
                                    sqrt(dx * dx + dy * dy) < viewConfiguration.touchSlop -> {
                                        kbFeedback()
                                        page = when {
                                            page == 2 && kbNumpadOn -> 3
                                            page == 3 -> 0
                                            page == 2 -> 0
                                            else -> 2
                                        }
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Fn",
                    color = if (page == 2 || page == 3) colors.keyTextSel else colors.keyText,
                    fontSize = (13f * fontScale).sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold
                )
                Text("⌨", color = colors.cornerText, fontSize = (10f * fontScale).sp, fontFamily = fontFamily,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 2.dp))
                Text("☺", color = colors.cornerText, fontSize = (11f * fontScale).sp, fontFamily = fontFamily,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 2.dp))
                Text("⚙", color = colors.cornerText, fontSize = (10f * fontScale).sp, fontFamily = fontFamily,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
            }
            Spacer(Modifier.width(kbHSpaceDp))
            KbKeyView(
                key = KbKey(" ", bl = "←", br = "→"),
                baseModifier = Modifier.weight(4.4f).fillMaxHeight(),
                fontFamily = fontFamily,
                shifted = false,
                centerLabel = "space",
                onSwipeLeft = onCursorLeft,
                onSwipeRight = onCursorRight,
                onSwipeUp = if (kbSpaceLayoutOn) ({ onSwitchLayout?.invoke(1) }) else null,
                onSwipeDown = if (kbSpaceLayoutOn) ({ onSwitchLayout?.invoke(-1) }) else null,
                colors = colors,
                fontScale = fontScale
            ) { t, letter -> typeText(t, letter) }
            Spacer(Modifier.width(kbHSpaceDp))
            KbKeyView(
                key = KbKey(if (cursorMode) "↕" else "⊘", tl = "↖", tr = "→", bl = "↙"),
                baseModifier = Modifier.weight(1.1f).fillMaxHeight(),
                fontFamily = fontFamily,
                shifted = false,
                onSwipeLeft = if (cursorMode) onCursorLeft else null,
                onSwipeRight = if (cursorMode) onCursorRight else null,
                onSwipeUp = if (cursorMode) onCursorUp else null,
                onSwipeDown = if (cursorMode) onCursorDown else null,
                colors = colors,
                fontScale = fontScale
            ) { t, letter -> typeText(t, letter) }
            Spacer(Modifier.width(kbHSpaceDp))
            if (page != 0) {
                KbBackspaceKey(fontFamily, { kbFeedback(); kbBackspaceAction() }, Modifier.weight(1.4f).fillMaxHeight(), onDeleteWordBack = onDeleteWordBack, onDeleteWordForward = onDeleteWordForward, onDeleteForward = onDeleteForward, colors = colors, fontScale = fontScale)
                Spacer(Modifier.width(kbHSpaceDp))
            }
            KbKeyView(
                key = KbKey("↵", tl = "🎤"),
                baseModifier = Modifier.weight(1.7f).fillMaxHeight(),
                fontFamily = fontFamily,
                shifted = false,
                colors = colors,
                fontScale = fontScale
            ) { t, letter -> typeText(t, letter) }
        }
    }
    }
}

/** In-app floating panel (v1.2.63): same pad, positioned/dragged here. */
@Composable
fun FloatingKeyboard(
    fontFamily: FontFamily,
    heightFraction: Float,
    widthFraction: Float = 1f,
    showNumbers: Boolean,
    initialOffX: Float,
    initialOffY: Float,
    onMoved: (Float, Float) -> Unit,
    onInsert: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onClose: () -> Unit,
    onVoice: (() -> Unit)? = null,
    previewText: String = "",
    showPreview: Boolean = true,
    suggestions: List<String> = emptyList(),
    onSuggestion: ((String) -> Unit)? = null,
    learnedWords: List<String> = emptyList(),
    onGlideWord: ((String) -> Unit)? = null,
    onGlidePreview: ((String?) -> Unit)? = null,
    onCursorLeft: (() -> Unit)? = null,
    onCursorRight: (() -> Unit)? = null,
    onCursorUp: (() -> Unit)? = null,
    onCursorDown: (() -> Unit)? = null,
    oneHandMode: Int = 0,
    lightTheme: Boolean = false,
    fontScale: Float = 1f,
    onUndo: (() -> Unit)? = null,
    snippets: List<String> = emptyList(),
    onSnippet: ((String) -> Unit)? = null,
    onSnippetRemove: ((String) -> Unit)? = null,
    glideOn: Boolean = true,
    onToggleGlide: (() -> Unit)? = null,
    layoutStyle: Int = KbLayout.LAYOUT_CUSTOM,
    onRedo: (() -> Unit)? = null,
    onCut: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onDeleteWordBack: (() -> Unit)? = null,
    onDeleteWordForward: (() -> Unit)? = null,
    onDeleteForward: (() -> Unit)? = null,
    onSwitchLayout: ((Int) -> Unit)? = null,
    onOpenKbSettings: (() -> Unit)? = null,
    onSelectAll: (() -> Unit)? = null
) {
    var offX by remember { mutableStateOf(initialOffX.dp) }
    var offY by remember { mutableStateOf(initialOffY.dp) }
    val ctx = LocalContext.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val kbH = screenH * heightFraction.coerceIn(0.18f, 0.62f)
        val colors = kbColorsFor(lightTheme, ctx)
        Box(
            Modifier
                .align(
                    when (oneHandMode) {
                        1 -> Alignment.BottomStart
                        2 -> Alignment.BottomEnd
                        else -> Alignment.BottomCenter
                    }
                )
                .offset { IntOffset(offX.roundToPx(), offY.roundToPx()) }
                .width((screenW - 16.dp) * widthFraction.coerceIn(0.6f, 1f) * if (oneHandMode != 0) 0.72f else 1f)
                .height(kbH)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.panelBg)
                .border(1.dp, colors.panelBorder, RoundedCornerShape(18.dp))
        ) {
            val maxX = screenW * 0.10f
            val minY = -(screenH * 0.55f)
            KeyboardPad(
                Modifier.fillMaxSize(),
                fontFamily = fontFamily,
                showNumbers = showNumbers,
                onInsert = onInsert,
                onBackspace = onBackspace,
                onEnter = onEnter,
                onClose = onClose,
                onPaste = {
                    clipboardText(ctx)?.let {
                        KbClip.record(ctx, it)
                        onInsert(it)
                    }
                },
                onPasteNext = {
                    val t = KbClip.next(ctx)
                        ?: clipboardText(ctx)?.also { KbClip.record(ctx, it) }
                    if (t != null) onInsert(t)
                },
                onVoice = onVoice,
                previewText = previewText,
                showPreview = showPreview,
                suggestions = suggestions,
                onSuggestion = onSuggestion,
                learnedWords = learnedWords,
                onGlideWord = onGlideWord,
                onGlidePreview = onGlidePreview,
                lightTheme = lightTheme,
                fontScale = fontScale,
                onUndo = onUndo,
                snippets = snippets,
                onSnippet = onSnippet,
                onSnippetRemove = onSnippetRemove,
                onCursorLeft = onCursorLeft,
                onCursorRight = onCursorRight,
                onCursorUp = onCursorUp,
                onCursorDown = onCursorDown,
                layoutStyle = layoutStyle,
                onRedo = onRedo,
                onCut = onCut,
                onCopy = onCopy,
                onDeleteWordBack = onDeleteWordBack,
                onDeleteWordForward = onDeleteWordForward,
                onDeleteForward = onDeleteForward,
                onSwitchLayout = onSwitchLayout,
                onOpenKbSettings = onOpenKbSettings,
                onSelectAll = onSelectAll,
                onDragBy = { dx, dy ->
                    // dx/dy arrive in px; convert through the density of this composition.
                    val density = ctx.resources.displayMetrics.density
                    offX = (offX + (dx / density).dp).coerceIn(-maxX, maxX)
                    offY = (offY + (dy / density).dp).coerceIn(minY, 0.dp)
                },
                onDragEnd = { onMoved(offX.value, offY.value) },
                glideOn = glideOn,
                onToggleGlide = onToggleGlide
            )
        }
    }
}

@Composable
private fun KbRow(
    modifier: Modifier,
    keys: List<KbKey>,
    fontFamily: FontFamily,
    shifted: Boolean,
    glideSession: KbGlideSession? = null,
    colors: KbColors = KbDarkColors,
    fontScale: Float = 1f,
    leadWeight: Float = 0f,
    onTyped: (String, Boolean) -> Unit
) {
    val kbVPad = (LocalContext.current.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getInt("kb_vspace", 2) / 2f).dp
    Row(modifier.padding(vertical = kbVPad)) {
        KbRowKeys(
            keys, 1f, fontFamily, shifted, Modifier.fillMaxWidth(),
            glideSession = glideSession, colors = colors, fontScale = fontScale,
            leadWeight = leadWeight
        ) { t, letter -> onTyped(t, letter) }
    }
}

@Composable
private fun KbRowKeys(
    keys: List<KbKey>,
    keyWeight: Float,
    fontFamily: FontFamily,
    shifted: Boolean,
    modifier: Modifier,
    glideSession: KbGlideSession? = null,
    colors: KbColors = KbDarkColors,
    fontScale: Float = 1f,
    leadWeight: Float = 0f,
    onTyped: (String, Boolean) -> Unit
) {
    val kbHSpaceDp = LocalContext.current.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getInt("kb_hspace", 4).dp
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (leadWeight > 0f) Spacer(Modifier.weight(leadWeight).fillMaxHeight())
        keys.forEachIndexed { idx, key ->
            if (idx > 0) Spacer(Modifier.width(kbHSpaceDp))
            KbKeyView(
                key = key,
                baseModifier = Modifier.weight(keyWeight).fillMaxHeight(),
                fontFamily = fontFamily,
                shifted = shifted,
                glideSession = glideSession,
                colors = colors,
                fontScale = fontScale
            ) { t, letter -> onTyped(t, letter) }
        }
    }
}

@Composable
private fun KbKeyView(
    key: KbKey,
    baseModifier: Modifier,
    fontFamily: FontFamily,
    shifted: Boolean,
    centerLabel: String? = null,
    glideSession: KbGlideSession? = null,
    colors: KbColors = KbDarkColors,
    fontScale: Float = 1f,
    onSwipeLeft: (() -> Unit)? = null,
    onSwipeRight: (() -> Unit)? = null,
    onSwipeUp: (() -> Unit)? = null,
    onSwipeDown: (() -> Unit)? = null,
    swipeOnly: Boolean = false,
    onTyped: (String, Boolean) -> Unit
) {
    val displayMain = if (shifted && key.main.length == 1 && key.main[0].isLetter()) {
        key.main.uppercase()
    } else {
        key.main
    }
    val isLetterMain = key.main.length == 1 && key.main[0].isLetter()
    val kbSwipeDistPx = with(LocalDensity.current) {
        LocalContext.current.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getInt("kb_swipe_dist", 26).dp.toPx()
    }
    var pressed by remember(key, displayMain) { mutableStateOf(false) }
    // v1.12.0: optional key-press preview bubble while pressed.
    val keyPreviewOn = with(LocalDensity.current) {
        LocalContext.current.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getBoolean("kb_key_preview", false)
    }
    var previewVisible by remember(key, displayMain) { mutableStateOf(false) }
    val typedState = rememberUpdatedState(onTyped)
    val swipeLeftState = rememberUpdatedState(onSwipeLeft)
    val swipeRightState = rememberUpdatedState(onSwipeRight)
    val swipeUpState = rememberUpdatedState(onSwipeUp)
    val swipeDownState = rememberUpdatedState(onSwipeDown)
    BoxWithConstraints(
        baseModifier
            .then(kbChrome(pressed, colors))
            .pointerInput(key, displayMain, glideSession, keyPreviewOn) {
                // v1.2.80: ONE manual gesture handler per key (tap +
                // corner swipe) instead of separate tap/drag detectors,
                // which could cancel each other out in the IME window so
                // taps never registered. Glide typing is tracked by the
                // parent area observer (Initial pass) and suppresses the
                // starting key's corner insert via glideSession.
                awaitEachGesture {
                    val downEvent = awaitPointerEvent(PointerEventPass.Main)
                    val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?: return@awaitEachGesture
                    pressed = true
                    previewVisible = keyPreviewOn && glideSession?.active != true
                    val start = down.position
                    var last = start
                    var up = false
                    while (!up) {
                        val ev = awaitPointerEvent(PointerEventPass.Main)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        last = ch.position
                        if (sqrt((last.x - start.x) * (last.x - start.x) + (last.y - start.y) * (last.y - start.y)) > viewConfiguration.touchSlop) {
                            previewVisible = false
                        }
                        if (!ch.pressed && ch.previousPressed) up = true
                        ch.consume()
                    }
                    pressed = false
                    previewVisible = false
                    if (up) {
                        val dx = last.x - start.x
                        val dy = last.y - start.y
                        if (sqrt(dx * dx + dy * dy) < viewConfiguration.touchSlop) {
                            if (!swipeOnly) typedState.value(displayMain, isLetterMain)
                        } else if (glideSession?.active != true) {
                            // A glide gesture owns this drag: no corner char.
                            val thr = kbSwipeDistPx
                            val leftSwipe = swipeLeftState.value
                            val rightSwipe = swipeRightState.value
                            val upSwipe = swipeUpState.value
                            val downSwipe = swipeDownState.value
                            when {
                                leftSwipe != null && dx < -thr && abs(dx) > abs(dy) ->
                                    leftSwipe.invoke()
                                rightSwipe != null && dx > thr && abs(dx) > abs(dy) ->
                                    rightSwipe.invoke()
                                upSwipe != null && dy < -thr && abs(dy) > abs(dx) ->
                                    upSwipe.invoke()
                                downSwipe != null && dy > thr && abs(dy) > abs(dx) ->
                                    downSwipe.invoke()
                                else -> {
                                    if (!(key.main == " " && dy > 0f)) {
                                        val hit = KbLayout.resolveSwipe(key, dx, dy, thr)
                                        if (hit != null) typedState.value(hit, false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
    ) {
        val mainSp = (maxHeight.value * 0.40f * fontScale).coerceAtLeast(11f * fontScale).sp
        val cornerSp = (maxHeight.value * 0.24f * fontScale).coerceAtLeast(8f * fontScale).sp
        if (key.tl.isNotEmpty()) {
            Text(key.tl, color = colors.cornerText, fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp))
        }
        if (key.tr.isNotEmpty()) {
            Text(key.tr, color = colors.cornerText, fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 2.dp))
        }
        if (key.bl.isNotEmpty()) {
            Text(key.bl, color = colors.cornerText, fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 2.dp))
        }
        if (key.br.isNotEmpty()) {
            Text(key.br, color = colors.cornerText, fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
        }
        Text(
            centerLabel ?: displayMain,
            color = if (centerLabel != null) colors.labelText else colors.keyText,
            fontSize = if (centerLabel != null) cornerSp else mainSp,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center)
        )
        if (previewVisible) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-54).dp)
                    .size(width = maxWidth.coerceAtLeast(48.dp), height = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.keyBgSel)
                    .border(0.5.dp, colors.keyBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    centerLabel ?: displayMain,
                    color = colors.keyTextSel,
                    fontSize = (mainSp.value * 1.6f).sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun KbShiftKey(
    shift: Int,
    fontFamily: FontFamily,
    modifier: Modifier,
    colors: KbColors = KbDarkColors,
    fontScale: Float = 1f,
    onTap: () -> Unit
) {
    Box(
        modifier
            .then(kbChrome(shift > 0, colors))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val downEvent = awaitPointerEvent(PointerEventPass.Main)
                    val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?: return@awaitEachGesture
                    val start = down.position
                    var last = start
                    var up = false
                    while (!up) {
                        val ev = awaitPointerEvent(PointerEventPass.Main)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        last = ch.position
                        if (!ch.pressed && ch.previousPressed) up = true
                        ch.consume()
                    }
                    if (!up) return@awaitEachGesture
                    val dx = last.x - start.x
                    val dy = last.y - start.y
                    val thr = 26.dp.toPx()
                    when {
                        dx > thr * 0.5f && dy < -thr * 0.5f -> { onTap(); onTap() }
                        sqrt(dx * dx + dy * dy) < viewConfiguration.touchSlop -> onTap()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "⇧",
            color = if (shift > 0) colors.keyTextSel else colors.keyText,
            fontSize = (15f * fontScale).sp,
            fontFamily = fontFamily,
            fontWeight = if (shift == 2) FontWeight.ExtraBold else FontWeight.Bold
        )
        Text("⇪", color = colors.cornerText, fontSize = (10f * fontScale).sp, fontFamily = fontFamily,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 2.dp))
    }
}

@Composable
private fun KbBackspaceKey(
    fontFamily: FontFamily,
    onBackspace: () -> Unit,
    modifier: Modifier,
    onDeleteWordBack: (() -> Unit)? = null,
    onDeleteWordForward: (() -> Unit)? = null,
    onDeleteForward: (() -> Unit)? = null,
    colors: KbColors = KbDarkColors,
    fontScale: Float = 1f
) {
    val kbCtx = LocalContext.current
    val kbPrefs = remember(kbCtx) { kbCtx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE) }
    val repeatOnState = rememberUpdatedState(kbPrefs.getBoolean("kb_keyrepeat", true))
    val repeatMsState = rememberUpdatedState(kbPrefs.getInt("kb_repeat_ms", 50).toLong().coerceIn(20L, 200L))
    val longpressState = rememberUpdatedState(kbPrefs.getInt("kb_longpress_ms", 500).toLong())
    val backCb = rememberUpdatedState(onBackspace)
    val wordBackCb = rememberUpdatedState(onDeleteWordBack)
    val wordFwdCb = rememberUpdatedState(onDeleteWordForward)
    val fwdCb = rememberUpdatedState(onDeleteForward)
    Box(
        modifier
            .then(kbChrome(false, colors))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent()
                        val pressedDown = down.changes.any { it.pressed && !it.previousPressed }
                        if (!pressedDown) continue
                        val downPos = down.changes.firstOrNull { it.pressed && !it.previousPressed }?.position
                        var lastPos = downPos
                        backCb.value()
                        val start = System.currentTimeMillis()
                        val delayMs = (longpressState.value * 0.75).toLong().coerceAtLeast(200L)
                        var lastRep = start
                        var released = false
                        while (!released) {
                            val ev = withTimeoutOrNull(25) { awaitPointerEvent() }
                            val nowMs = System.currentTimeMillis()
                            if (repeatOnState.value && nowMs - start > delayMs && nowMs - lastRep >= repeatMsState.value) {
                                backCb.value()
                                lastRep = nowMs
                            }
                            if (ev != null) {
                                ev.changes.firstOrNull()?.let { lastPos = it.position }
                                if (ev.changes.any { it.previousPressed && !it.pressed }) released = true
                            }
                        }
                        // Corner actions (v1.2.88): W word-delete / forward delete.
                        if (downPos != null && lastPos != null) {
                            val dx = lastPos.x - downPos.x
                            val dy = lastPos.y - downPos.y
                            val thr = 26.dp.toPx()
                            when {
                                dx < -thr && dy >= 0f -> wordBackCb.value?.invoke()
                                dx >= 0f && dy >= 0f && (dx > thr || dy > thr) -> wordFwdCb.value?.invoke()
                                dx > 0f && dy < -thr -> fwdCb.value?.invoke()
                                dx < -thr -> wordBackCb.value?.invoke()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text("⌫", color = colors.keyText, fontSize = (15f * fontScale).sp, fontFamily = fontFamily)
        Text("⌦", color = colors.cornerText, fontSize = (9f * fontScale).sp, fontFamily = fontFamily,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 2.dp))
        Text("W", color = colors.cornerText, fontSize = (9f * fontScale).sp, fontFamily = fontFamily,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 2.dp))
        Text("W", color = colors.cornerText, fontSize = (9f * fontScale).sp, fontFamily = fontFamily,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
    }
}

private fun Dp.coerceIn(min: Dp, max: Dp): Dp = when {
    this < min -> min
    this > max -> max
    else -> this
}
