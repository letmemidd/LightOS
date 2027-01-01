package com.letmemidd.lightos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.haptic.HapticFeedbackType
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating on-screen keyboard (v1.2.63) styled after Unexpected
 * Keyboard: QWERTY with edge/corner swipes — dragging a key toward a
 * corner inserts the small character printed in that corner; a plain
 * tap inserts the main character. The panel floats over the bottom of
 * the screen (height configurable in settings), can be dragged with
 * the move handle at its top-right corner, and closes with the ✕.
 * Text goes to the caller's input field (append/backspace at end,
 * which matches the chat field's behaviour).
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

private fun kbChrome(selected: Boolean): Modifier = Modifier
    .clip(RoundedCornerShape(8.dp))
    .background(if (selected) Color.White else Color(0xFF1D1D21))
    .border(0.5.dp, Color.White.copy(alpha = if (selected) 0f else 0.14f), RoundedCornerShape(8.dp))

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
    onClose: () -> Unit
) {
    var shift by remember { mutableStateOf(0) } // 0 off, 1 once, 2 locked
    var symbolsPage by remember { mutableStateOf(false) }
    var offX by remember { mutableStateOf(initialOffX.dp) }
    var offY by remember { mutableStateOf(initialOffY.dp) }

    fun typeText(text: String, isLetterMain: Boolean) {
        onInsert(text)
        if (isLetterMain && shift == 1) shift = 0
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val kbH = screenH * heightFraction.coerceIn(0.18f, 0.62f)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(offX.roundToPx(), offY.roundToPx()) }
                .width(screenW - 16.dp)
                .height(kbH)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0E0E10).copy(alpha = 0.97f))
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
        ) {
            // Handle row: close (left of handle) + move handle at top-right.
            Row(
                Modifier.fillMaxWidth().height(32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(width = 40.dp, height = 32.dp)
                        .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontFamily = fontFamily)
                }
                Box(
                    Modifier
                        .size(width = 48.dp, height = 32.dp)
                        .pointerInput(screenW, screenH) {
                            detectDragGestures(
                                onDragEnd = { onMoved(offX.value, offY.value) },
                                onDragCancel = { onMoved(offX.value, offY.value) }
                            ) { change, drag ->
                                change.consume()
                                val maxX = screenW * 0.10f
                                val minY = -(screenH * 0.55f)
                                offX = (offX + drag.x.toDp()).coerceIn(-maxX, maxX)
                                offY = (offY + drag.y.toDp()).coerceIn(minY, 0.dp)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✥", color = Color.White, fontSize = 16.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
                }
            }

            Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 5.dp, vertical = 2.dp)) {
                if (!symbolsPage && showNumbers) {
                    KbRow(KbLayout.numbers, 1f, fontFamily, shifted = false) { t, letter -> typeText(t, letter) }
                }
                if (!symbolsPage) {
                    KbRow(KbLayout.lettersRow1, 1f, fontFamily, shifted = shift > 0) { t, letter -> typeText(t, letter) }
                    KbRow(KbLayout.lettersRow2, 1f, fontFamily, shifted = shift > 0) { t, letter -> typeText(t, letter) }
                    Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp)) {
                        KbShiftKey(shift, fontFamily) {
                            shift = when (shift) { 0 -> 1; 1 -> 2; else -> 0 }
                        }
                        KbRowKeys(KbLayout.lettersRow3, 1f, fontFamily, shifted = shift > 0, modifier = Modifier.weight(7f)) { t, letter -> typeText(t, letter) }
                        KbBackspaceKey(fontFamily, onBackspace)
                    }
                } else {
                    KbRow(KbLayout.symbolsRow1, 1f, fontFamily, shifted = false) { t, letter -> typeText(t, letter) }
                    KbRow(KbLayout.symbolsRow2, 1f, fontFamily, shifted = false) { t, letter -> typeText(t, letter) }
                    Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp)) {
                        KbRowKeys(KbLayout.symbolsRow3, 1f, fontFamily, shifted = false, modifier = Modifier.weight(10f)) { t, letter -> typeText(t, letter) }
                    }
                }
                // Bottom row: page toggle, space, enter / backspace on symbols page.
                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp)) {
                    Box(
                        Modifier.weight(1.6f).fillMaxHeight()
                            .then(kbChrome(false))
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { symbolsPage = !symbolsPage })
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (symbolsPage) "ABC" else "?123", color = Color.White, fontSize = 13.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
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
                    if (symbolsPage) {
                        KbBackspaceKey(fontFamily, onBackspace, Modifier.weight(1.6f).fillMaxHeight())
                        Spacer(Modifier.width(4.dp))
                    }
                    Box(
                        Modifier.weight(1.6f).fillMaxHeight()
                            .then(kbChrome(false))
                            .pointerInput(Unit) { detectTapGestures(onTap = { onEnter() }) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("↵", color = Color.White, fontSize = 16.sp, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun KbRow(
    keys: List<KbKey>,
    rowWeight: Float,
    fontFamily: FontFamily,
    shifted: Boolean,
    onTyped: (String, Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth().weight(rowWeight).padding(vertical = 2.dp)) {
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
    val haptic = LocalHapticFeedback.current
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
                detectTapGestures(onTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTyped(displayMain, isLetterMain)
                })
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
private fun KbShiftKey(shift: Int, fontFamily: FontFamily, onTap: () -> Unit) {
    Box(
        Modifier.weight(1.5f).fillMaxHeight()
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
private fun KbBackspaceKey(fontFamily: FontFamily, onBackspace: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        (if (modifier == Modifier) Modifier.weight(1.5f).fillMaxHeight() else modifier)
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
