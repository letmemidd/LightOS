package com.letmemidd.lightos.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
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
    val numbers: List<KbKey> = listOf(
        KbKey("1", tl = "!", tr = "@"), KbKey("2", tl = "#", tr = "$"),
        KbKey("3", tl = "%", tr = "^"), KbKey("4", tl = "&", tr = "*"),
        KbKey("5", tl = "-", tr = "+"), KbKey("6", tl = "=", tr = "/"),
        KbKey("7", tl = "\\", tr = ":"), KbKey("8", tl = ";", tr = "'"),
        KbKey("9", tl = "[", tr = "]"), KbKey("0", tl = "{", tr = "}")
    )

    val lettersRow1: List<KbKey> = listOf(
        KbKey("q", tr = "1"), KbKey("w", tr = "2"), KbKey("e", tr = "3"),
        KbKey("r", tr = "4"), KbKey("t", tr = "5"), KbKey("y", tr = "6"),
        KbKey("u", tr = "7"), KbKey("i", tr = "8"), KbKey("o", tr = "9"),
        KbKey("p", tr = "0")
    )

    val lettersRow2: List<KbKey> = listOf(
        KbKey("a", tr = "@"), KbKey("s", tr = "$"), KbKey("d", tr = "%"),
        KbKey("f", tr = "&"), KbKey("g", tr = "+"), KbKey("h", tr = "="),
        KbKey("j", tr = "-"), KbKey("k", tr = "/"), KbKey("l", tr = "~")
    )

    val lettersRow3: List<KbKey> = listOf(
        KbKey("z", tr = ":"), KbKey("x", tr = ";"), KbKey("c", tr = "["),
        KbKey("v", tr = "]"), KbKey("b", tr = "{"), KbKey("n", tr = "}"),
        KbKey("m", tr = "?", br = "!")
    )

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

    /**
     * Corner resolution for a swipe: dominant axis decides —
     * right/up → top-right corner char, left → top-left,
     * down → bottom-right. Returns null for a tap (below threshold)
     * or when that corner has no character.
     */
    fun resolveSwipe(key: KbKey, dx: Float, dy: Float, threshold: Float): String? {
        val adx = abs(dx)
        val ady = abs(dy)
        if (adx < threshold && ady < threshold) return null
        val chosen = if (adx >= ady) {
            if (dx >= 0f) key.tr else key.tl
        } else {
            if (dy < 0f) key.tr else key.br
        }
        return chosen.ifEmpty { null }
    }
}

/**
 * Lightweight Indonesian word completion (v1.2.65): a compact common-
 * word list kept on-device. Suggestions are derived from the trailing
 * partial word of the current text — no network, no model. This is a
 * deliberate small step toward the autocorrect/suggestion features
 * Unexpected Keyboard lacks; full glide typing remains future work.
 */
object KbSuggest {

    private const val DICT =
        "yang dan di ke dari untuk dengan adalah ini itu tidak akan pada juga saya kamu dia kami kita mereka bisa lebih ada telah dapat oleh atau jika seperti sangat sudah harus ketika karena maka sehingga setiap namun serta lain hal memang mungkin hanya saja bahkan lagi masih pun para antara sebelum sesudah tentang dalam tanpa sampai melalui terhadap selama sambil sejak hingga sebagai menjadi membuat menggunakan dipakai dilakukan terjadi kemudian pertama kedua ketiga terakhir awal akhir mulai selesai datang pergi pulang langsung segera cepat lambat mudah sulit besar kecil panjang pendek tinggi rendah baik buruk baru lama pagi siang sore malam hari ini minggu bulan tahun waktu jam menit detik kemarin besok lusa sekarang nanti dulu tadi selalu sering kadang jarang pernah belum sudah sedang ingin mau perlu harus bisa sanggup mampu boleh silakan coba lihat dengar baca tulis kata bicara tanya jawab pikir ingat lupa tahu paham mengerti senang sedih marah takut lapar haus sehat sakit kuat lemah bersih kotor panas dingin terang gelap jauh dekat atas bawah depan belakang kiri kanan tengah luar semua banyak sedikit beberapa setiap lainnya orang teman keluarga ayah ibu anak kakak adik guru siswa murid sekolah kelas pelajaran matematika bahasa indonesia inggris buku pulpen pensil penghapus penggaris tas meja kursi papan papan tulis kapur spidol ujian soal jawaban latihan tugas materi contoh rumus hitung tambah kurang kali bagi hasil benar salah nilai angka satu dua tiga empat lima enam tujuh delapan sembilan sepuluh nol ratus ribu juta nol titik koma persen rumah jalan kota desa kantor pasar toko uang harga mahal murah beli jual makan minum nasi air teh kopi susu buah apel pisang mangga jeruk telur daging sayur beras masak dapur kamar mandi pintu jendela atap lantai dinding lampu kipas televisi telepon komputer laptop ponsel baterai layar tombol suara musik lagu film berita surat email pesan kirim terima telepon pesan singkat halo selamat pagi siang sore malam terima kasih sama sama maaf permisi tolong baik terima kasih ya tidak iya bukan benar salah mungkin tentu pasti harap semoga jangan lupa ingat selalu belajar mengajar membaca menulis mendengar berbicara bertanya menjawab berpikir bekerja bermain berjalan berlari duduk berdiri tidur bangun mandi makan minum pergi datang pulang singgah menunggu mencari menemukan membawa mengambil memberikan menerima menjawab memakai"

    fun currentPartial(text: String): String {
        var i = text.length
        while (i > 0 && text[i - 1].isLetter()) i--
        return text.substring(i)
    }

    fun suggestionsFor(text: String): List<String> {
        val partial = currentPartial(text)
        if (partial.length < 2) return emptyList()
        val lower = partial.lowercase()
        val cap = partial.first().isUpperCase()
        return DICT.split(' ')
            .filter { it.length > lower.length && it.startsWith(lower) }
            .distinct()
            .take(3)
            .map { if (cap) it.replaceFirstChar { c -> c.uppercaseChar() } else it }
    }

    fun replaceLastWord(text: String, word: String): String {
        val start = text.length - currentPartial(text).length
        return text.substring(0, start) + word
    }
}

private fun kbChrome(selected: Boolean): Modifier = Modifier
    .clip(RoundedCornerShape(8.dp))
    .background(if (selected) Color.White else Color(0xFF1D1D21))
    .border(0.5.dp, Color.White.copy(alpha = if (selected) 0f else 0.14f), RoundedCornerShape(8.dp))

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
    onDragBy: ((dxPx: Float, dyPx: Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null
) {
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().height(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onPaste != null) {
                Box(
                    Modifier.size(width = 44.dp, height = 32.dp)
                        .pointerInput(Unit) { detectTapGestures(onTap = { onPaste() }) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("📋", fontSize = 14.sp, fontFamily = fontFamily)
                }
            }
            if (onVoice != null) {
                Box(
                    Modifier.size(width = 44.dp, height = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (voiceActive) Color(0xFF8E2434) else Color.Transparent)
                        .pointerInput(Unit) { detectTapGestures(onTap = { onVoice() }) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (voiceActive) "🔴" else "🎤", fontSize = 14.sp, fontFamily = fontFamily)
                }
            }
            Spacer(Modifier.weight(1f))
            if (onClose != null) {
                Box(
                    Modifier.size(width = 40.dp, height = 32.dp)
                        .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontFamily = fontFamily)
                }
            }
            Box(
                Modifier
                    .size(width = 48.dp, height = 32.dp)
                    .then(
                        if (onDragBy != null) {
                            Modifier.pointerInput(Unit) {
                                detectDragGestures(
                                    onDragEnd = { onDragEnd?.invoke() },
                                    onDragCancel = { onDragEnd?.invoke() }
                                ) { change, drag ->
                                    change.consume()
                                    onDragBy(drag.x, drag.y)
                                }
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("✥", color = Color.White, fontSize = 16.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
            }
        }
        if (showPreview) {
            val flat = previewText.replace("\n", " ").trim()
            val shown = when {
                flat.isEmpty() -> ""
                flat.length > 64 -> "\u2026" + flat.takeLast(64)
                else -> flat
            }
            Row(
                Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .then(if (onPreviewTap != null) Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onPreviewTap() }) } else Modifier)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (shown.isEmpty()) {
                        Text("ketikan muncul di sini", color = Color.White.copy(alpha = 0.35f), fontSize = 11.sp, fontFamily = fontFamily, maxLines = 1)
                    } else {
                        Text(shown, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (onSuggestion != null) {
                    for (sug in suggestions) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier.height(32.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                .pointerInput(sug) { detectTapGestures(onTap = { onSuggestion(sug) }) }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(sug, color = Color.White, fontSize = 12.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
        KeyboardKeysArea(
            Modifier.weight(1f),
            fontFamily,
            showNumbers,
            onInsert,
            onBackspace,
            onEnter
        )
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
    onEnter: () -> Unit
) {
    var shift by remember { mutableStateOf(0) } // 0 off, 1 once, 2 locked
    var page by remember { mutableStateOf(0) } // 0 letters, 1 symbols, 2 emoji

    fun typeText(text: String, isLetterMain: Boolean) {
        onInsert(text)
        if (isLetterMain && shift == 1) shift = 0
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 2.dp)) {
        when (page) {
            0 -> {
                if (showNumbers) {
                    KbRow(Modifier.weight(1f), KbLayout.numbers, fontFamily, shifted = false) { t, letter -> typeText(t, letter) }
                }
                KbRow(Modifier.weight(1f), KbLayout.lettersRow1, fontFamily, shifted = shift > 0) { t, letter -> typeText(t, letter) }
                KbRow(Modifier.weight(1f), KbLayout.lettersRow2, fontFamily, shifted = shift > 0) { t, letter -> typeText(t, letter) }
                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp)) {
                    KbShiftKey(shift, fontFamily, Modifier.weight(1.5f).fillMaxHeight()) {
                        shift = when (shift) { 0 -> 1; 1 -> 2; else -> 0 }
                    }
                    Spacer(Modifier.width(4.dp))
                    KbRowKeys(KbLayout.lettersRow3, 1f, fontFamily, shifted = shift > 0, modifier = Modifier.weight(7f)) { t, letter -> typeText(t, letter) }
                    Spacer(Modifier.width(4.dp))
                    KbBackspaceKey(fontFamily, onBackspace, Modifier.weight(1.5f).fillMaxHeight())
                }
            }
            1 -> {
                KbRow(Modifier.weight(1f), KbLayout.symbolsRow1, fontFamily, shifted = false) { t, letter -> typeText(t, letter) }
                KbRow(Modifier.weight(1f), KbLayout.symbolsRow2, fontFamily, shifted = false) { t, letter -> typeText(t, letter) }
                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp)) {
                    KbRowKeys(KbLayout.symbolsRow3, 1f, fontFamily, shifted = false, modifier = Modifier.weight(10f)) { t, letter -> typeText(t, letter) }
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    modifier = Modifier.fillMaxWidth().weight(3f).padding(4.dp)
                ) {
                    items(KbLayout.emojis) { emoji ->
                        Box(
                            Modifier.aspectRatio(1f).padding(2.dp)
                                .then(kbChrome(false))
                                .pointerInput(emoji) { detectTapGestures(onTap = { onInsert(emoji) }) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 20.sp, fontFamily = fontFamily)
                        }
                    }
                }
            }
        }
        // Bottom row on every page.
        Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp)) {
            Box(
                Modifier.weight(1.4f).fillMaxHeight()
                    .then(kbChrome(page == 1))
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { page = if (page == 1) 0 else 1 })
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (page == 1) "ABC" else "?123",
                    color = if (page == 1) Color.Black else Color.White,
                    fontSize = 13.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .then(kbChrome(page == 2))
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { page = if (page == 2) 0 else 2 })
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("😀", fontSize = 15.sp, fontFamily = fontFamily)
            }
            Spacer(Modifier.width(4.dp))
            KbKeyView(
                key = KbKey(" ", bl = ",", br = "."),
                baseModifier = Modifier.weight(5f).fillMaxHeight(),
                fontFamily = fontFamily,
                shifted = false,
                centerLabel = "space"
            ) { t, letter -> typeText(t, letter) }
            Spacer(Modifier.width(4.dp))
            if (page != 0) {
                KbBackspaceKey(fontFamily, onBackspace, Modifier.weight(1.4f).fillMaxHeight())
                Spacer(Modifier.width(4.dp))
            }
            Box(
                Modifier.weight(1.4f).fillMaxHeight()
                    .then(kbChrome(false))
                    .pointerInput(Unit) { detectTapGestures(onTap = { onEnter() }) },
                contentAlignment = Alignment.Center
            ) {
                Text("↵", color = Color.White, fontSize = 16.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** In-app floating panel (v1.2.63): same pad, positioned/dragged here. */
@Composable
fun FloatingKeyboard(
    fontFamily: FontFamily,
    heightFraction: Float,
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
    onSuggestion: ((String) -> Unit)? = null
) {
    var offX by remember { mutableStateOf(initialOffX.dp) }
    var offY by remember { mutableStateOf(initialOffY.dp) }
    val ctx = LocalContext.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val kbH = screenH * heightFraction.coerceIn(0.18f, 0.62f)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(offX.roundToPx(), offY.roundToPx()) }
                .width(screenW - 16.dp)
                .height(kbH)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0E0E10).copy(alpha = 0.97f))
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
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
                onPaste = { clipboardText(ctx)?.let(onInsert) },
                onVoice = onVoice,
                previewText = previewText,
                showPreview = showPreview,
                suggestions = suggestions,
                onSuggestion = onSuggestion,
                onDragBy = { dx, dy ->
                    // dx/dy arrive in px; convert through the density of this composition.
                    val density = ctx.resources.displayMetrics.density
                    offX = (offX + (dx / density).dp).coerceIn(-maxX, maxX)
                    offY = (offY + (dy / density).dp).coerceIn(minY, 0.dp)
                },
                onDragEnd = { onMoved(offX.value, offY.value) }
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
    onTyped: (String, Boolean) -> Unit
) {
    Row(modifier.padding(vertical = 2.dp)) {
        KbRowKeys(keys, 1f, fontFamily, shifted, Modifier.fillMaxWidth()) { t, letter -> onTyped(t, letter) }
    }
}

@Composable
private fun KbRowKeys(
    keys: List<KbKey>,
    keyWeight: Float,
    fontFamily: FontFamily,
    shifted: Boolean,
    modifier: Modifier,
    onTyped: (String, Boolean) -> Unit
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        keys.forEachIndexed { idx, key ->
            if (idx > 0) Spacer(Modifier.width(4.dp))
            KbKeyView(
                key = key,
                baseModifier = Modifier.weight(keyWeight).fillMaxHeight(),
                fontFamily = fontFamily,
                shifted = shifted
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
    onTyped: (String, Boolean) -> Unit
) {
    val displayMain = if (shifted && key.main.length == 1 && key.main[0].isLetter()) {
        key.main.uppercase()
    } else {
        key.main
    }
    val isLetterMain = key.main.length == 1 && key.main[0].isLetter()
    BoxWithConstraints(
        baseModifier
            .then(kbChrome(false))
            .pointerInput(key, displayMain) {
                detectTapGestures(onTap = { onTyped(displayMain, isLetterMain) })
            }
            .pointerInput(key) {
                var totalX = 0f
                var totalY = 0f
                detectDragGestures(
                    onDragStart = { totalX = 0f; totalY = 0f },
                    onDragEnd = {
                        val hit = KbLayout.resolveSwipe(key, totalX, totalY, 26.dp.toPx())
                        if (hit != null) onTyped(hit, false)
                    },
                    onDragCancel = { totalX = 0f; totalY = 0f }
                ) { change, drag ->
                    change.consume()
                    totalX += drag.x
                    totalY += drag.y
                }
            }
    ) {
        val mainSp = (maxHeight.value * 0.40f).coerceAtLeast(11f).sp
        val cornerSp = (maxHeight.value * 0.24f).coerceAtLeast(8f).sp
        if (key.tl.isNotEmpty()) {
            Text(key.tl, color = Color.White.copy(alpha = 0.45f), fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp))
        }
        if (key.tr.isNotEmpty()) {
            Text(key.tr, color = Color.White.copy(alpha = 0.45f), fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 2.dp))
        }
        if (key.bl.isNotEmpty()) {
            Text(key.bl, color = Color.White.copy(alpha = 0.45f), fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 2.dp))
        }
        if (key.br.isNotEmpty()) {
            Text(key.br, color = Color.White.copy(alpha = 0.45f), fontSize = cornerSp, fontFamily = fontFamily,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
        }
        Text(
            centerLabel ?: displayMain,
            color = if (centerLabel != null) Color.White.copy(alpha = 0.5f) else Color.White,
            fontSize = if (centerLabel != null) cornerSp else mainSp,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
private fun KbShiftKey(shift: Int, fontFamily: FontFamily, modifier: Modifier, onTap: () -> Unit) {
    Box(
        modifier
            .then(kbChrome(shift > 0))
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "⇧",
            color = if (shift > 0) Color.Black else Color.White,
            fontSize = 15.sp,
            fontFamily = fontFamily,
            fontWeight = if (shift == 2) FontWeight.ExtraBold else FontWeight.Bold
        )
    }
}

@Composable
private fun KbBackspaceKey(fontFamily: FontFamily, onBackspace: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .then(kbChrome(false))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent()
                        val pressed = down.changes.any { it.pressed && !it.previousPressed }
                        if (!pressed) continue
                        onBackspace()
                        val start = System.currentTimeMillis()
                        var released = false
                        while (!released) {
                            val ev = withTimeoutOrNull(50) { awaitPointerEvent() }
                            if (System.currentTimeMillis() - start > 380) onBackspace()
                            if (ev != null && ev.changes.any { it.previousPressed && !it.pressed }) released = true
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text("⌫", color = Color.White, fontSize = 15.sp, fontFamily = fontFamily)
    }
}

private fun Dp.coerceIn(min: Dp, max: Dp): Dp = when {
    this < min -> min
    this > max -> max
    else -> this
}
