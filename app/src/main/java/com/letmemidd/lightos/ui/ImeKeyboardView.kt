package com.letmemidd.lightos.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.letmemidd.lightos.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Host callbacks for the system-IME keyboard (v1.2.81). All input
 * actions funnel through here into LightKeyboardService.
 */
interface ImePadHost {
    fun onInsert(text: String)
    fun onBackspace()
    fun onEnter()
    fun onClose()
    fun onPaste()
    fun onVoiceToggle()
    fun onUndo()
    fun onSuggestion(word: String)
    fun onSnippet(text: String)
    fun onSnippetRemove(text: String)
    fun onGlideWord(word: String)
    fun onToggleGlide(on: Boolean)
    fun onToggleFloatMode()
    fun onDragFloat(dxPx: Float, dyPx: Float)
    fun onDragFloatEnd()
    fun onNudge(dir: Int)
    fun onNudgeEnd()
    fun onCursorSteps(n: Int)
    fun onShowInputMethodPicker()
    fun onPreviewTap()
}

/** Dynamic state pushed from the service into the pad. */
data class ImePadState(
    val previewText: String = "",
    val suggestions: List<String> = emptyList(),
    val snippets: List<String> = emptyList(),
    val voiceActive: Boolean = false,
    val glideOn: Boolean = true,
    val learnedWords: List<String> = emptyList()
)

/**
 * LightBoard as plain Android Views (v1.2.81).
 *
 * v1.2.64-1.2.80 hosted the IME pad as a ComposeView inside
 * InputMethodService. It rendered, but on the user's device no
 * button ever responded to touches (all Compose pointer-input
 * paths, including a unified manual handler in v1.2.80, stayed
 * dead while the UI drew fine). This pad therefore bypasses
 * Compose pointer input entirely: the root view intercepts every
 * MotionEvent in dispatchTouchEvent and hit-tests plain Views,
 * which is the same mechanism every classic IME keyboard uses and
 * works regardless of window type (docked input view or floating
 * TYPE_INPUT_METHOD window).
 *
 * Visuals mirror the Compose pad (KeyboardPad): single toolbar
 * row with preview, suggestion/snippet chips, QWERTY with corner
 * glyphs, bottom row with cursor arrows, symbols and emoji pages.
 * v1.2.81 additions: glide toggle button in the toolbar, up/down
 * nudge buttons on the right edge (slide the floating panel, or
 * resize when docked), long-press space for the IME picker, and
 * the full style/typing preference set read from SharedPreferences.
 */
class ImeKeyboardView(context: Context) : FrameLayout(context) {

    var host: ImePadHost? = null

    private val prefs = context.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    // ---- style (re-read in applyStyle) ----
    private var fontScalePref = 1f
    private var swipeDistPx = 26f
    private var longpressMs = 500L
    private var keyRepeatPref = true
    private var repeatMs = 50L
    private var shiftCapsPref = true
    private var spacePickerPref = true
    private var spaceSensPx = 32f
    private var radiusPx = 8f
    private var borderPx = 0.5f
    private var hMarginPx = 0f
    private var bottomMarginPx = 0f
    private var vSpacePx = 2f
    private var hSpacePx = 4f

    // ---- palette (from KbColors; alpha prefs applied in applyStyle) ----
    private var cKeyBg = 0
    private var cKeyBgSel = 0
    private var cKeyBorder = 0
    private var cKeyText = 0
    private var cKeyTextSel = 0
    private var cCorner = 0
    private var cCornerSel = 0
    private var cLabel = 0
    private var cPanel = 0
    private var cPanelBorder = 0
    private var cPrevBg = 0
    private var cPrevBorder = 0
    private var cPrevText = 0
    private var cPlaceholder = 0
    private var cChipBg = 0
    private var cChipText = 0
    private var cHandle = 0

    private var floatingChrome = false

    // ---- pad state ----
    private var page = 0 // 0 letters, 1 symbols, 2 emoji
    private var shift = 0 // 0 off, 1 once, 2 locked
    private var lastShiftTapMs = 0L
    private var glideOn = true
    private var curState: ImePadState? = null
    private var learnedNow: List<String> = emptyList()
    private var glidingNow = false

    // ---- views ----
    private lateinit var contentCol: LinearLayout
    private lateinit var toolbar: LinearLayout
    private lateinit var previewTv: TextView
    private lateinit var clipWrap: LinearLayout
    private lateinit var clipCol: LinearLayout
    private lateinit var clipScroll: ScrollView
    private lateinit var chipsRow: LinearLayout
    private lateinit var keysCol: LinearLayout
    private lateinit var pasteBtn: FrameLayout
    private lateinit var micBtn: FrameLayout
    private lateinit var micIcon: ImageView
    private lateinit var glideBtn: FrameLayout
    private lateinit var glideIcon: ImageView
    private lateinit var undoBtn: FrameLayout
    private lateinit var closeBtn: FrameLayout
    private lateinit var dragBtn: FrameLayout
    private lateinit var nudgeUpTv: TextView
    private lateinit var nudgeDnTv: TextView
    private var emojiScroll: ScrollView? = null

    private val iconViews = mutableListOf<ImageView>()

    private inner class KeyHolder(
        val root: FrameLayout,
        val main: TextView,
        val key: KbKey,
        val kind: Int
    ) {
        var selected = false
        var isSpace = false
        var smallLabel = false
        var icon: ImageView? = null
        val corners = mutableListOf<TextView>()

        fun paint(pressed: Boolean) {
            val sel = pressed || selected
            root.background = keyDrawable(sel)
            main.setTextColor(
                when {
                    isSpace && sel -> cCornerSel
                    isSpace -> cLabel
                    sel -> cKeyTextSel
                    else -> cKeyText
                }
            )
            val cc = if (sel) cCornerSel else cCorner
            for (c in corners) c.setTextColor(cc)
            icon?.setColorFilter(if (sel) cKeyTextSel else cKeyText)
        }
    }

    private class Zone(
        val view: View,
        val kind: Int,
        val key: KbKey? = null,
        val text: String? = null,
        val holder: KeyHolder? = null
    )

    private val zones = mutableListOf<Zone>()
    private val keyHolders = mutableListOf<KeyHolder>()

    // ---- gesture state ----
    private var downZone: Zone? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var spaceBaseX = 0f
    private var dragging = false
    private var glided = false
    private var lpFired = false
    private val glidePath = mutableListOf<Char>()
    private var pressedHolder: KeyHolder? = null
    private var pressedBar: View? = null
    private var repeatRunnable: Runnable? = null
    private var lpRunnable: Runnable? = null
    private var toneGen: ToneGenerator? = null

    companion object {
        private const val Z_KEY = 1
        private const val Z_SHIFT = 2
        private const val Z_BACK = 3
        private const val Z_ENTER = 4
        private const val Z_PAGE = 5
        private const val Z_EMOJI = 6
        private const val Z_ARROW = 7
        private const val Z_PASTE = 10
        private const val Z_MIC = 11
        private const val Z_UNDO = 12
        private const val Z_CLOSE = 13
        private const val Z_DRAG = 14
        private const val Z_PREVIEW = 15
        private const val Z_GLIDE = 16
        private const val Z_NUDGE_UP = 17
        private const val Z_NUDGE_DN = 18
        private const val Z_CHIP_SUG = 20
        private const val Z_CHIP_SNIP = 21
    }

    init {
        buildAll()
    }

    private fun dp(v: Float): Int = (v * density).roundToInt()
    private fun dp(v: Int): Int = (v * density).roundToInt()

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (Color.alpha(color) * alpha.coerceIn(0f, 1f)).roundToInt()
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    // ================= public API =================

    fun setFloatingChrome(floating: Boolean) {
        floatingChrome = floating
        applyStyle()
    }

    fun resetForInput(initialPage: Int) {
        page = initialPage.coerceIn(0, 2)
        shift = 0
        lastShiftTapMs = 0L
        applyStyle()
        buildKeys()
    }

    fun refresh(state: ImePadState) {
        curState = state
        learnedNow = state.learnedWords
        glideOn = state.glideOn
        if (!glidingNow) refreshPreviewText()
        rebuildChips(state.snippets, state.suggestions)
        updateMicTint(state.voiceActive)
        updateGlideBtn()
    }

    // ================= style =================

    private fun applyStyle() {
        val p = prefs
        val light = p.getBoolean("kb_theme_light", false)
        fontScalePref = p.getFloat("kb_font_scale", 1f).coerceIn(0.7f, 1.6f)
        swipeDistPx = p.getInt("kb_swipe_dist", 26).coerceIn(8, 80) * density
        longpressMs = p.getInt("kb_longpress_ms", 500).coerceIn(250, 1200).toLong()
        keyRepeatPref = p.getBoolean("kb_keyrepeat", true)
        repeatMs = p.getInt("kb_repeat_ms", 50).coerceIn(20, 200).toLong()
        shiftCapsPref = p.getBoolean("kb_shift_caps", true)
        spacePickerPref = p.getBoolean("kb_space_picker", true)
        spaceSensPx = p.getInt("kb_space_sens", 32).coerceIn(12, 80) * density
        val panelA = p.getFloat("kb_panel_alpha", 1f).coerceIn(0.5f, 1f)
        val keyA = p.getFloat("kb_key_alpha", 1f).coerceIn(0.3f, 1f)
        val pressedA = p.getFloat("kb_pressed_alpha", 1f).coerceIn(0.3f, 1f)
        val labelA = p.getFloat("kb_label_alpha", 1f).coerceIn(0.3f, 1f)
        radiusPx = p.getInt("kb_radius", 8).coerceIn(0, 24) * density
        borderPx = p.getFloat("kb_border", 0.5f).coerceIn(0f, 4f) * density
        hMarginPx = p.getInt("kb_hmargin", 0).coerceIn(0, 48) * density
        bottomMarginPx = p.getInt("kb_margin_bottom", 0).coerceIn(0, 96) * density
        vSpacePx = p.getInt("kb_vspace", 2).coerceIn(0, 16) * density
        hSpacePx = p.getInt("kb_hspace", 4).coerceIn(0, 20) * density

        var panelBase: Int
        var keyBgBase: Int
        var keyBgSelBase: Int
        var cornerBase: Int
        var cornerSelBase: Int
        var labelBase: Int
        if (light) {
            panelBase = Color.argb(0xF7, 0xF2, 0xF2, 0xF5)
            cPanelBorder = Color.argb(0x2E, 0, 0, 0)
            keyBgBase = Color.WHITE
            keyBgSelBase = Color.rgb(0x11, 0x11, 0x13)
            cKeyBorder = Color.argb(0x24, 0, 0, 0)
            cKeyText = Color.rgb(0x11, 0x11, 0x13)
            cKeyTextSel = Color.WHITE
            cornerBase = Color.argb(0x73, 0, 0, 0)
            cornerSelBase = Color.argb(0x80, 0xFF, 0xFF, 0xFF)
            labelBase = Color.argb(0x80, 0, 0, 0)
            cPrevBg = Color.argb(0x0F, 0, 0, 0)
            cPrevBorder = Color.argb(0x29, 0, 0, 0)
            cPrevText = Color.argb(0xDE, 0, 0, 0)
            cPlaceholder = Color.argb(0x59, 0, 0, 0)
            cChipBg = Color.argb(0x17, 0, 0, 0)
            cChipText = Color.rgb(0x11, 0x11, 0x13)
            cHandle = Color.rgb(0x11, 0x11, 0x13)
        } else {
            panelBase = Color.argb(0xF7, 0x0E, 0x0E, 0x10)
            cPanelBorder = Color.argb(0x47, 0xFF, 0xFF, 0xFF)
            keyBgBase = Color.rgb(0x1D, 0x1D, 0x21)
            keyBgSelBase = Color.WHITE
            cKeyBorder = Color.argb(0x24, 0xFF, 0xFF, 0xFF)
            cKeyText = Color.WHITE
            cKeyTextSel = Color.BLACK
            cornerBase = Color.argb(0x73, 0xFF, 0xFF, 0xFF)
            cornerSelBase = Color.argb(0x73, 0, 0, 0)
            labelBase = Color.argb(0x80, 0xFF, 0xFF, 0xFF)
            cPrevBg = Color.argb(0x12, 0xFF, 0xFF, 0xFF)
            cPrevBorder = Color.argb(0x26, 0xFF, 0xFF, 0xFF)
            cPrevText = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
            cPlaceholder = Color.argb(0x59, 0xFF, 0xFF, 0xFF)
            cChipBg = Color.argb(0x24, 0xFF, 0xFF, 0xFF)
            cChipText = Color.WHITE
            cHandle = Color.WHITE
        }
        cPanel = withAlpha(panelBase, panelA)
        cKeyBg = withAlpha(keyBgBase, keyA)
        cKeyBgSel = withAlpha(keyBgSelBase, pressedA)
        cCorner = withAlpha(cornerBase, labelA)
        cCornerSel = withAlpha(cornerSelBase, labelA)
        cLabel = withAlpha(labelBase, labelA)

        background = if (floatingChrome) {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(cPanel)
                setStroke(dp(1), cPanelBorder)
            }
        } else {
            ColorDrawable(cPanel)
        }
        if (::contentCol.isInitialized) {
            contentCol.setPadding(hMarginPx.toInt(), dp(2), hMarginPx.toInt(), bottomMarginPx.toInt())
        }
        for (iv in iconViews) iv.setColorFilter(cHandle)
        if (::previewTv.isInitialized) {
            previewTv.background = previewDrawable()
            previewTv.visibility = if (prefs.getBoolean("kb_preview", true)) View.VISIBLE else View.GONE
            if (!glidingNow) refreshPreviewText()
        }
        for (h in keyHolders) h.paint(false)
        curState?.let { rebuildChips(it.snippets, it.suggestions) }
        if (::micBtn.isInitialized) updateMicTint(curState?.voiceActive ?: false)
        if (::glideBtn.isInitialized) updateGlideBtn()
        if (::nudgeUpTv.isInitialized) {
            nudgeUpTv.background = nudgeDrawable()
            nudgeDnTv.background = nudgeDrawable()
            nudgeUpTv.setTextColor(cHandle)
            nudgeDnTv.setTextColor(cHandle)
        }
    }

    private fun keyDrawable(selected: Boolean): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = radiusPx
        d.setColor(if (selected) cKeyBgSel else cKeyBg)
        if (!selected && borderPx > 0.5f) {
            d.setStroke(borderPx.roundToInt().coerceAtLeast(1), cKeyBorder)
        }
        return d
    }

    private fun previewDrawable(): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = dp(8).toFloat()
        d.setColor(cPrevBg)
        d.setStroke(dp(0.5f).coerceAtLeast(1), cPrevBorder)
        return d
    }

    private fun chipDrawable(): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = dp(13).toFloat()
        d.setColor(cChipBg)
        d.setStroke(dp(0.5f).coerceAtLeast(1), cPrevBorder)
        return d
    }

    private fun barPressedDrawable(): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = dp(8).toFloat()
        d.setColor(cChipBg)
        return d
    }

    private fun nudgeDrawable(): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        val base = if (prefs.getBoolean("kb_theme_light", false)) Color.BLACK else Color.WHITE
        d.setColor(withAlpha(base, 0.16f))
        d.setStroke(dp(0.5f).coerceAtLeast(1), cPrevBorder)
        return d
    }

    // ================= construction =================

    private fun buildAll() {
        val holder = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        contentCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        holder.addView(
            contentCol,
            LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        )

        toolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        toolbar.layoutParams = LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, dp(34)
        )
        contentCol.addView(toolbar)
        buildToolbarButtons()

        clipWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(cPrevBg)
                setStroke(dp(0.5f).coerceAtLeast(1), cPrevBorder)
            }
        }
        val clipLp = LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        )
        clipLp.setMargins(dp(8), dp(2), dp(8), dp(2))
        clipWrap.layoutParams = clipLp
        clipScroll = ScrollView(context)
        clipScroll.layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(170))
        clipCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        clipScroll.addView(clipCol)
        clipWrap.addView(clipScroll)
        contentCol.addView(clipWrap)

        chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        chipsRow.layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(28))
        chipsRow.setPadding(dp(8), 0, dp(8), 0)
        contentCol.addView(chipsRow)

        keysCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        keysCol.setPadding(dp(3), 0, dp(3), 0)
        contentCol.addView(
            keysCol,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val nudgeCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        nudgeUpTv = nudgeButton("↑")
        nudgeDnTv = nudgeButton("↓")
        val dnLp = LinearLayout.LayoutParams(dp(34), dp(34))
        dnLp.topMargin = dp(10)
        nudgeDnTv.layoutParams = dnLp
        nudgeCol.addView(nudgeUpTv)
        nudgeCol.addView(nudgeDnTv)
        holder.addView(
            nudgeCol,
            LinearLayout.LayoutParams(dp(38), LayoutParams.MATCH_PARENT)
        )
        zones.add(Zone(nudgeUpTv, Z_NUDGE_UP))
        zones.add(Zone(nudgeDnTv, Z_NUDGE_DN))

        addView(holder, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        applyStyle()
        buildKeys()
    }

    private fun nudgeButton(glyph: String): TextView {
        val tv = TextView(context).apply {
            text = glyph
            gravity = Gravity.CENTER
            setTextColor(cHandle)
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            includeFontPadding = false
        }
        tv.layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
        return tv
    }

    private fun toolbarButton(iconRes: Int, widthDp: Float): Pair<FrameLayout, ImageView> {
        val f = FrameLayout(context)
        f.layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(34))
        val iv = ImageView(context)
        iv.setImageDrawable(context.getDrawable(iconRes))
        iv.scaleType = ImageView.ScaleType.CENTER_INSIDE
        iv.setColorFilter(cHandle)
        f.addView(iv, FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER))
        iconViews.add(iv)
        return f to iv
    }

    private fun buildToolbarButtons() {
        toolbar.removeAllViews()
        iconViews.clear()
        val (paste, _) = toolbarButton(R.drawable.ic_kb_paste, 42f).also { pasteBtn = it.first }
        toolbar.addView(paste)
        zones.add(Zone(paste, Z_PASTE))
        val (mic, micIv) = toolbarButton(R.drawable.ic_kb_mic, 42f).also { micBtn = it.first; micIcon = it.second }
        toolbar.addView(mic)
        zones.add(Zone(mic, Z_MIC))

        previewTv = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                leftMargin = dp(4); rightMargin = dp(4)
            }
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            textSize = 12f
            setPadding(dp(8), 0, dp(8), 0)
            background = previewDrawable()
        }
        toolbar.addView(previewTv)
        zones.add(Zone(previewTv, Z_PREVIEW))

        val (glide, glideIv) = toolbarButton(R.drawable.ic_kb_glide, 40f).also { glideBtn = it.first; glideIcon = it.second }
        toolbar.addView(glide)
        zones.add(Zone(glide, Z_GLIDE))

        val (undo, _) = toolbarButton(R.drawable.ic_kb_undo, 40f).also { undoBtn = it.first }
        toolbar.addView(undo)
        zones.add(Zone(undo, Z_UNDO))

        val (close, _) = toolbarButton(R.drawable.ic_kb_close, 40f).also { closeBtn = it.first }
        toolbar.addView(close)
        zones.add(Zone(close, Z_CLOSE))

        val (drag, _) = toolbarButton(R.drawable.ic_kb_move, 46f).also { dragBtn = it.first }
        toolbar.addView(drag)
        zones.add(Zone(drag, Z_DRAG))
    }

    private fun updateMicTint(active: Boolean) {
        if (!::micBtn.isInitialized) return
        if (active) {
            micBtn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(Color.rgb(0x8E, 0x24, 0x34))
            }
            micIcon.setColorFilter(Color.WHITE)
        } else {
            micBtn.background = null
            micIcon.setColorFilter(cHandle)
        }
    }

    private fun updateGlideBtn() {
        if (!::glideBtn.isInitialized) return
        glideBtn.background = if (pressedBar === glideBtn) barPressedDrawable()
            else if (glideOn) chipDrawable() else null
        glideIcon.setColorFilter(withAlpha(cHandle, if (glideOn) 1f else 0.45f))
    }

    private fun refreshPreviewText() {
        if (!::previewTv.isInitialized) return
        val raw = (curState?.previewText ?: "").replace("\n", " ").trim()
        val shown = if (raw.length > 64) "…" + raw.takeLast(64) else raw
        if (shown.isEmpty()) {
            previewTv.text = "ketikan muncul di sini"
            previewTv.setTextColor(cPlaceholder)
        } else {
            previewTv.text = shown
            previewTv.setTextColor(cPrevText)
        }
    }

    // ================= chips =================

    private fun rebuildChips(snippets: List<String>, suggestions: List<String>) {
        chipsRow.removeAllViews()
        zones.removeAll { it.kind >= Z_CHIP_SUG }
        var count = 0
        for (s in snippets.take(2)) {
            chipsRow.addView(chipView(s, Z_CHIP_SNIP))
            count++
        }
        for (s in suggestions) {
            chipsRow.addView(chipView(s, Z_CHIP_SUG))
            count++
        }
        chipsRow.visibility = if (count > 0) View.VISIBLE else View.GONE
    }

    private fun chipView(text: String, kind: Int): TextView {
        val tv = TextView(context).apply {
            this.text = text
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(cChipText)
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = chipDrawable()
            setPadding(dp(10), 0, dp(10), 0)
            maxWidth = dp(170)
            includeFontPadding = false
        }
        val lp = LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, dp(24)
        )
        lp.marginEnd = dp(6)
        tv.layoutParams = lp
        zones.add(Zone(tv, kind, text = text))
        return tv
    }

    // ================= clipboard panel =================

    private fun openClipPanel() {
        val items = try { KbClip.load(context) } catch (e: Exception) { emptyList() }
        if (items.isEmpty()) {
            host?.onPaste()
            return
        }
        clipCol.removeAllViews()
        for (item in items) clipCol.addView(clipItemView(item))
        val closeTv = TextView(context).apply {
            text = "✕ tutup riwayat"
            setTextColor(cChipText)
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        closeTv.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_UP) closeClipPanel()
            true
        }
        clipCol.addView(closeTv)
        clipWrap.visibility = View.VISIBLE
    }

    private fun closeClipPanel() {
        clipWrap.visibility = View.GONE
    }

    private fun clipItemView(item: String): TextView {
        val tv = TextView(context).apply {
            text = item.replace("\n", " ").trim()
            setTextColor(cPrevText)
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        var downX = 0f
        var downY = 0f
        tv.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y
                    v.background = chipDrawable()
                }
                MotionEvent.ACTION_UP -> {
                    v.background = null
                    if (abs(ev.x - downX) < touchSlop && abs(ev.y - downY) < touchSlop) {
                        closeClipPanel()
                        try { KbClip.record(context, item) } catch (e: Exception) { }
                        host?.onInsert(item)
                    }
                }
                MotionEvent.ACTION_CANCEL -> v.background = null
            }
            true
        }
        return tv
    }

    // ================= keys =================

    private fun displayMain(key: KbKey): String {
        val m = key.main
        return if (page == 0 && shift > 0 && m.length == 1 && m[0] in 'a'..'z') m.uppercase() else m
    }

    private fun makeKey(
        key: KbKey,
        weight: Float,
        kind: Int = Z_KEY,
        glyph: String? = null,
        selected: Boolean = false,
        smallLabel: Boolean = false
    ): KeyHolder {
        val root = FrameLayout(context)
        root.layoutParams = LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, weight
        )
        val main = TextView(context).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            includeFontPadding = false
        }
        root.addView(main, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val holder = KeyHolder(root, main, key, kind)
        holder.selected = selected
        holder.smallLabel = smallLabel
        if (key.main == " ") {
            holder.isSpace = true
            main.text = "space"
        } else {
            main.text = glyph ?: displayMain(key)
        }
        if (kind == Z_SHIFT && shift == 2) main.paint.isFakeBoldText = true
        // corner labels
        val cornerSpecs = listOf(
            Triple(key.tl, Gravity.TOP or Gravity.START, true),
            Triple(key.tr, Gravity.TOP or Gravity.END, false),
            Triple(key.bl, Gravity.BOTTOM or Gravity.START, true),
            Triple(key.br, Gravity.BOTTOM or Gravity.END, false)
        )
        for ((txt, grav, isStart) in cornerSpecs) {
            if (txt.isEmpty()) continue
            val tv = TextView(context).apply {
                text = txt
                setTextColor(cCorner)
                includeFontPadding = false
            }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                grav
            )
            if (isStart) lp.leftMargin = dp(4) else lp.rightMargin = dp(4)
            if (grav and Gravity.TOP == Gravity.TOP) lp.topMargin = dp(2) else lp.bottomMargin = dp(2)
            tv.layoutParams = lp
            root.addView(tv)
            holder.corners.add(tv)
        }
        keyHolders.add(holder)
        zones.add(Zone(root, kind, key, null, holder))
        holder.paint(false)
        return holder
    }

    private fun makeIconKey(
        kind: Int,
        iconRes: Int,
        weight: Float,
        selected: Boolean
    ): KeyHolder {
        val holder = makeKey(KbKey(""), weight, kind, glyph = "", selected = selected)
        val iv = ImageView(context)
        iv.setImageDrawable(context.getDrawable(iconRes))
        iv.scaleType = ImageView.ScaleType.CENTER_INSIDE
        holder.root.addView(
            iv,
            FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER)
        )
        holder.icon = iv
        holder.paint(false)
        return holder
    }

    private fun applyRowGaps(row: LinearLayout) {
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            val lp = child.layoutParams as? LinearLayout.LayoutParams ?: continue
            lp.rightMargin = if (i == row.childCount - 1) 0 else hSpacePx.toInt()
            child.layoutParams = lp
        }
    }

    private fun rowOf(keys: List<KbKey>): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val lp = LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f
        )
        lp.bottomMargin = (vSpacePx / 2).toInt()
        row.layoutParams = lp
        for (k in keys) row.addView(makeKey(k, 1f).root)
        applyRowGaps(row)
        return row
    }

    private fun buildKeys() {
        keysCol.removeAllViews()
        keyHolders.clear()
        zones.removeAll { it.kind in 1..7 }
        emojiScroll = null
        when (page) {
            2 -> buildEmojiPage()
            1 -> {
                keysCol.addView(rowOf(KbLayout.symbolsRow1))
                keysCol.addView(rowOf(KbLayout.symbolsRow2))
                keysCol.addView(rowOf(KbLayout.symbolsRow3))
            }
            else -> {
                if (prefs.getBoolean("kb_numbers", true)) {
                    keysCol.addView(rowOf(KbLayout.numbers))
                }
                keysCol.addView(rowOf(KbLayout.lettersRow1))
                keysCol.addView(rowOf(KbLayout.lettersRow2))
                val row3 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                val lp3 = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
                lp3.bottomMargin = (vSpacePx / 2).toInt()
                row3.layoutParams = lp3
                row3.addView(makeKey(KbKey(""), 1.5f, Z_SHIFT, glyph = "⇧", selected = shift > 0).root)
                for (k in KbLayout.lettersRow3) row3.addView(makeKey(k, 1f).root)
                row3.addView(makeKey(KbKey(""), 1.5f, Z_BACK, glyph = "⌫").root)
                applyRowGaps(row3)
                keysCol.addView(row3)
            }
        }
        keysCol.addView(bottomRow())
        post { collectTextSizes() }
    }

    private fun bottomRow(): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        row.layoutParams = lp
        // ?123 / ABC
        row.addView(
            makeKey(
                KbKey(""), 1.4f, Z_PAGE,
                glyph = if (page == 1) "ABC" else "?123",
                selected = page == 1, smallLabel = true
            ).root
        )
        // emoji face
        row.addView(makeIconKey(Z_EMOJI, R.drawable.ic_kb_face, 1f, page == 2).root)
        // space (corners , and .)
        row.addView(makeKey(KbKey(" ", "", "", ",", "."), 4f).root)
        // cursor arrows
        row.addView(makeKey(KbKey(""), 0.9f, Z_ARROW, glyph = "←").also { it.root.tag = "L" }.root)
        row.addView(makeKey(KbKey(""), 0.9f, Z_ARROW, glyph = "→").also { it.root.tag = "R" }.root)
        // backspace on non-letter pages (mirrors the Compose pad)
        if (page != 0) {
            row.addView(makeKey(KbKey(""), 1.4f, Z_BACK, glyph = "⌫").root)
        }
        // enter
        row.addView(makeKey(KbKey(""), 1.4f, Z_ENTER, glyph = "↵").root)
        applyRowGaps(row)
        return row
    }

    private fun buildEmojiPage() {
        val scroll = ScrollView(context).apply { isFillViewport = true }
        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        for (chunk in KbLayout.emojis.chunked(8)) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (em in chunk) {
                row.addView(emojiCell(em), LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            for (i in chunk.size until 8) {
                row.addView(View(context), LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            grid.addView(row)
        }
        scroll.addView(grid)
        keysCol.addView(
            scroll,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        )
        emojiScroll = scroll
    }

    private fun emojiCell(em: String): TextView {
        val tv = TextView(context).apply {
            text = em
            gravity = Gravity.CENTER
            textSize = 21f * fontScalePref
            includeFontPadding = false
        }
        var downX = 0f
        var downY = 0f
        tv.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y
                    v.background = chipDrawable()
                }
                MotionEvent.ACTION_UP -> {
                    v.background = null
                    if (abs(ev.x - downX) < touchSlop && abs(ev.y - downY) < touchSlop) {
                        feedback()
                        host?.onInsert(em)
                    }
                }
                MotionEvent.ACTION_CANCEL -> v.background = null
            }
            true
        }
        return tv
    }

    private fun collectTextSizes() {
        if (keysCol.height <= 0) return
        val rows = keysCol.childCount.coerceAtLeast(1)
        val rowH = keysCol.height.toFloat() / rows
        val mainSp = (rowH * 0.40f / scaledDensity * fontScalePref).coerceAtLeast(11f * fontScalePref)
        val cornerSp = (rowH * 0.24f / scaledDensity * fontScalePref).coerceAtLeast(8f * fontScalePref)
        val smallSp = 13f * fontScalePref
        for (h in keyHolders) {
            h.main.textSize = when {
                h.smallLabel -> smallSp
                h.isSpace -> cornerSp
                else -> mainSp
            }
            for (c in h.corners) c.textSize = cornerSp
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        collectTextSizes()
    }

    // ================= feedback =================

    private fun feedback() {
        try {
            val p = prefs
            if (p.getBoolean("kb_vibrate", false)) {
                val ms = p.getInt("kb_vib_ms", 25).coerceIn(1, 300).toLong()
                val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vib?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            if (p.getBoolean("kb_sound", false)) {
                val tg = toneGen ?: ToneGenerator(AudioManager.STREAM_MUSIC, 30).also { toneGen = it }
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 25)
            }
        } catch (e: Exception) { }
    }

    // ================= touch handling =================

    private fun containsRaw(v: View?, rawX: Float, rawY: Float): Boolean {
        if (v == null || v.visibility != View.VISIBLE) return false
        val r = Rect()
        if (!v.getGlobalVisibleRect(r)) return false
        return r.contains(rawX.toInt(), rawY.toInt())
    }

    private fun hitZone(x: Float, y: Float): Zone? {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val sx = loc[0] + x
        val sy = loc[1] + y
        val r = Rect()
        for (i in zones.indices.reversed()) {
            val z = zones[i]
            if (z.view.getGlobalVisibleRect(r) && r.contains(sx.toInt(), sy.toInt())) return z
        }
        return null
    }

    private var nativeStream = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val act = ev.actionMasked
        if (act == MotionEvent.ACTION_DOWN) {
            // Emoji grid / clipboard history scroll natively: the
            // whole gesture stream stays with the child scroll view.
            nativeStream = containsRaw(emojiScroll, ev.rawX, ev.rawY) ||
                (clipWrap.visibility == View.VISIBLE && containsRaw(clipScroll, ev.rawX, ev.rawY))
            if (nativeStream) return super.dispatchTouchEvent(ev)
        }
        if (nativeStream) {
            val handled = super.dispatchTouchEvent(ev)
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) nativeStream = false
            return handled
        }
        return when (act) {
            MotionEvent.ACTION_DOWN -> onDownTouch(ev)
            MotionEvent.ACTION_MOVE -> onMoveTouch(ev)
            MotionEvent.ACTION_UP -> {
                onUpTouch(ev, false); true
            }
            MotionEvent.ACTION_CANCEL -> {
                onUpTouch(ev, true); true
            }
            else -> true
        }
    }

    private fun holderFor(zone: Zone): KeyHolder? {
        zone.holder?.let { return it }
        for (h in keyHolders) if (h.root === zone.view) return h
        return null
    }

    private fun setBarPressed(view: View) {
        clearBarPressed()
        pressedBar = view
        view.background = when (view) {
            nudgeUpTv, nudgeDnTv -> GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(withAlpha(cHandle, 0.35f))
            }
            else -> barPressedDrawable()
        }
    }

    private fun clearBarPressed() {
        val v = pressedBar ?: return
        pressedBar = null
        when (v) {
            glideBtn -> updateGlideBtn()
            micBtn -> updateMicTint(curState?.voiceActive ?: false)
            nudgeUpTv, nudgeDnTv -> v.background = nudgeDrawable()
            else -> v.background = null
        }
    }

    private fun scheduleRepeat(delayMs: Long, intervalMs: Long, action: () -> Unit) {
        cancelRepeat()
        val r = object : Runnable {
            override fun run() {
                action()
                handler.postDelayed(this, intervalMs)
            }
        }
        repeatRunnable = r
        handler.postDelayed(r, delayMs)
    }

    private fun cancelRepeat() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
    }

    private fun scheduleLongPress(ms: Long, action: () -> Unit) {
        cancelLongPress()
        val r = Runnable {
            lpFired = true
            action()
        }
        lpRunnable = r
        handler.postDelayed(r, ms)
    }

    private fun cancelLongPress() {
        lpRunnable?.let { handler.removeCallbacks(it) }
        lpRunnable = null
    }

    private fun showGlidePreview() {
        val pathStr = glidePath.joinToString("")
        val cand = try { KbSuggest.glideWord(pathStr, learnedNow) } catch (e: Exception) { null }
        previewTv.text = cand ?: pathStr
        previewTv.setTextColor(cPrevText)
    }

    private fun clearGlide() {
        glided = false
        glidingNow = false
        glidePath.clear()
        refreshPreviewText()
    }

    private fun onDownTouch(ev: MotionEvent): Boolean {
        val zone = hitZone(ev.x, ev.y) ?: return false
        downZone = zone
        downX = ev.x; downY = ev.y
        lastX = ev.x; lastY = ev.y
        spaceBaseX = ev.x
        dragging = false
        glided = false
        lpFired = false
        glidePath.clear()
        cancelRepeat()
        cancelLongPress()

        val holder = holderFor(zone)
        if (holder != null) {
            pressedHolder = holder
            holder.paint(true)
        } else {
            setBarPressed(zone.view)
        }

        val key = zone.key
        if (zone.kind == Z_KEY && key != null && key.main.length == 1 && key.main[0] in 'a'..'z' && page == 0 && glideOn) {
            glidePath.add(key.main[0])
        }
        when (zone.kind) {
            Z_BACK -> {
                feedback()
                host?.onBackspace()
                if (keyRepeatPref) {
                    val delay = (longpressMs * 0.75).toLong().coerceAtLeast(200L)
                    scheduleRepeat(delay, repeatMs) { host?.onBackspace() }
                }
            }
            Z_NUDGE_UP -> {
                host?.onNudge(1)
                scheduleRepeat(280L, 120L) { host?.onNudge(1) }
            }
            Z_NUDGE_DN -> {
                host?.onNudge(-1)
                scheduleRepeat(280L, 120L) { host?.onNudge(-1) }
            }
            Z_ARROW -> {
                val dir = if (zone.view.tag == "L") -1 else 1
                host?.onCursorSteps(dir)
                scheduleRepeat(320L, 110L) { host?.onCursorSteps(dir) }
            }
            Z_PASTE -> {
                scheduleLongPress(longpressMs) { openClipPanel() }
            }
            Z_CHIP_SNIP -> {
                val snip = zone.text
                if (snip != null) scheduleLongPress(longpressMs) { host?.onSnippetRemove(snip) }
            }
            Z_KEY -> {
                if (key != null && key.main == " ") {
                    scheduleLongPress(longpressMs) {
                        if (spacePickerPref && abs(lastX - downX) < touchSlop && abs(lastY - downY) < touchSlop) {
                            feedback()
                            host?.onShowInputMethodPicker()
                        }
                    }
                }
            }
        }
        return true
    }

    private fun onMoveTouch(ev: MotionEvent): Boolean {
        val zone = downZone ?: return true
        val x = ev.x
        val y = ev.y
        val dxTotal = x - downX
        val dyTotal = y - downY
        when (zone.kind) {
            Z_DRAG -> {
                if (!dragging && Math.hypot(dxTotal.toDouble(), dyTotal.toDouble()) > touchSlop) {
                    dragging = true
                }
                if (dragging) host?.onDragFloat(x - lastX, y - lastY)
            }
            Z_KEY -> {
                val key = zone.key
                if (page == 0 && glideOn && !lpFired && Math.hypot(dxTotal.toDouble(), dyTotal.toDouble()) > touchSlop * 1.5f) {
                    val under = hitZone(x, y)
                    val uk = under?.key
                    if (under != null && under.kind == Z_KEY && uk != null && uk.main.length == 1 && uk.main[0] in 'a'..'z') {
                        val c = uk.main[0]
                        if (glidePath.lastOrNull() != c) {
                            glidePath.add(c)
                            if (glidePath.size >= 2) {
                                glided = true
                                glidingNow = true
                                showGlidePreview()
                            }
                        }
                    }
                } else if (key != null && key.main == " " && !lpFired) {
                    var steps = ((x - spaceBaseX) / spaceSensPx).toInt()
                    if (steps != 0) {
                        host?.onCursorSteps(steps)
                        spaceBaseX += steps * spaceSensPx
                        steps = 0
                    }
                }
            }
        }
        lastX = x
        lastY = y
        return true
    }

    private fun onUpTouch(ev: MotionEvent, canceled: Boolean) {
        cancelRepeat()
        cancelLongPress()
        pressedHolder?.paint(false)
        pressedHolder = null
        clearBarPressed()
        val zone = downZone
        downZone = null
        if (zone == null) {
            if (glidingNow) clearGlide()
            return
        }
        if (canceled) {
            if (glidingNow) clearGlide()
            return
        }
        val dx = ev.x - downX
        val dy = ev.y - downY
        val dist = Math.hypot(dx.toDouble(), dy.toDouble())
        val key = zone.key
        when (zone.kind) {
            Z_DRAG -> {
                if (dragging) host?.onDragFloatEnd() else host?.onToggleFloatMode()
            }
            Z_NUDGE_UP, Z_NUDGE_DN -> host?.onNudgeEnd()
            Z_PASTE -> if (!lpFired) host?.onPaste()
            Z_MIC -> host?.onVoiceToggle()
            Z_UNDO -> host?.onUndo()
            Z_CLOSE -> host?.onClose()
            Z_GLIDE -> {
                glideOn = !glideOn
                feedback()
                host?.onToggleGlide(glideOn)
                updateGlideBtn()
            }
            Z_PREVIEW -> host?.onPreviewTap()
            Z_CHIP_SUG -> zone.text?.let { host?.onSuggestion(it) }
            Z_CHIP_SNIP -> if (!lpFired) zone.text?.let { host?.onSnippet(it) }
            Z_SHIFT -> if (dist < touchSlop) shiftTap()
            Z_BACK, Z_ARROW -> { /* acted on down (+repeat) */ }
            Z_ENTER -> if (dist < touchSlop) {
                feedback()
                host?.onEnter()
            }
            Z_PAGE -> if (dist < touchSlop) {
                feedback()
                page = if (page == 1) 0 else 1
                buildKeys()
            }
            Z_EMOJI -> if (dist < touchSlop) {
                feedback()
                page = if (page == 2) 0 else 2
                buildKeys()
            }
            Z_KEY -> {
                if (glided && glidePath.size >= 2) {
                    val pathStr = glidePath.joinToString("")
                    val cand = try { KbSuggest.glideWord(pathStr, learnedNow) } catch (e: Exception) { null } ?: pathStr
                    val out = if (shift > 0) {
                        cand.replaceFirstChar { if (it.isLowerCase()) it.uppercaseChar() else it }
                    } else cand
                    if (shift == 1) shift = 0
                    feedback()
                    host?.onGlideWord(out)
                    clearGlide()
                    if (page == 0) buildKeys()
                } else if (key != null && key.main == " ") {
                    when {
                        lpFired -> { /* picker shown */ }
                        dist < touchSlop -> {
                            feedback()
                            host?.onInsert(" ")
                        }
                        abs(dx) > abs(dy) -> { /* cursor drag already moved it */ }
                        else -> {
                            val hit = KbLayout.resolveSwipe(key, dx, dy, swipeDistPx)
                            if (hit != null) {
                                feedback()
                                host?.onInsert(hit)
                            }
                        }
                    }
                } else if (key != null) {
                    if (dist < touchSlop) {
                        tapKey(key)
                    } else if (!glided) {
                        val hit = KbLayout.resolveSwipe(key, dx, dy, swipeDistPx)
                        if (hit != null) {
                            feedback()
                            host?.onInsert(hit)
                        }
                    }
                }
            }
        }
        if (glidingNow) clearGlide()
    }

    private fun tapKey(key: KbKey) {
        feedback()
        val m = key.main
        val isLetter = m.length == 1 && m[0] in 'a'..'z'
        if (isLetter && shift > 0) host?.onInsert(m.uppercase()) else host?.onInsert(m)
        if (isLetter && shift == 1) {
            shift = 0
            buildKeys()
        }
    }

    private fun shiftTap() {
        feedback()
        val now = SystemClock.uptimeMillis()
        shift = if (shiftCapsPref && now - lastShiftTapMs < longpressMs) {
            if (shift == 2) 0 else 2
        } else {
            when (shift) {
                0 -> 1
                1 -> 0
                else -> 0
            }
        }
        lastShiftTapMs = now
        buildKeys()
    }
}
