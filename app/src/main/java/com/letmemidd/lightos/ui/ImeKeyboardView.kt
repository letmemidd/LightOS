package com.letmemidd.lightos.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import android.text.style.ReplacementSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.letmemidd.lightos.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * v1.11.0: blinking preview cursor drawn at the insertion
 * point with ZERO advance width, at the preview font size.
 * The old glyph span occupied width, so every blink shifted
 * the following text right/left — it read as a space appearing
 * and disappearing after the cursor. Here the text layout is
 * identical in both blink phases; only the bar is drawn.
 */
private class ZeroWidthCursorSpan(
    private val color: Int,
    private val textSizePx: Float
) : ReplacementSpan() {
    override fun getSize(
        paint: Paint, text: CharSequence, start: Int, end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        if (fm != null) {
            val m = paint.fontMetrics
            fm.top = m.top.toInt()
            fm.ascent = m.ascent.toInt()
            fm.descent = m.descent.toInt()
            fm.bottom = m.bottom.toInt()
            fm.leading = m.leading.toInt()
        }
        return 0
    }

    override fun draw(
        canvas: Canvas, text: CharSequence, start: Int, end: Int,
        x: Float, top: Int, y: Int, bottom: Int, paint: Paint
    ) {
        val oldColor = paint.color
        val oldSize = paint.textSize
        paint.color = color
        paint.textSize = textSizePx
        canvas.drawText(text, start, end, x, y.toFloat(), paint)
        paint.color = oldColor
        paint.textSize = oldSize
    }
}

/**
 * Host callbacks for the system-IME keyboard (v1.2.81). All input
 * actions funnel through here into LightKeyboardService.
 */
interface ImePadHost {
    fun onInsert(text: String)
    fun onBackspace()
    fun onEnter()
    fun onSendEnter()
    fun onPaste()
    fun onVoiceToggle()
    fun onUndo()
    fun onSuggestion(word: String)
    fun onSnippet(text: String)
    fun onSnippetRemove(text: String)
    fun onGlideWord(word: String)
    fun onToggleGlide(on: Boolean)
    fun onToggleFloatMode()
    fun onMinimizeKeyboard()
    fun onHideKeyboard()
    fun onDragFloat(dxPx: Float, dyPx: Float)
    fun onDragFloatEnd()
    fun onCursorSteps(n: Int)
    fun onCursorLine(dir: Int)
    fun onEscape()
    fun onRedo()
    fun onCut()
    fun onCopy()
    fun onDeleteForward()
    fun onDeleteWordBack()
    fun onDeleteWordForward()
    fun onSwitchLayout(dir: Int)
    fun onOpenSettings()
    fun onTab()
    fun onSelectAll()
    fun onShowInputMethodPicker()
    fun onPreviewTap(fraction: Float)
}

/** Dynamic state pushed from the service into the pad. */
data class ImePadState(
    val previewText: String = "",
    val hintText: String = "",
    val cursorOffset: Int = -1,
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
 * Compose pointer input entirely: every key and toolbar button is
 * a plain View with its own OnTouchListener feeding one shared
 * gesture machine in pad coordinates (v1.2.83; v1.2.81 tried root
 * interception in dispatchTouchEvent, which never fired on the
 * user's device). The root only counts ACTION_DOWN arrivals
 * ("sentuhan masuk: N" in the preview placeholder) so a dead pad
 * can be told apart from a touch-delivery failure.
 *
 * Visuals mirror the Compose pad (KeyboardPad): single toolbar
 * row with preview, suggestion/snippet chips, QWERTY with corner
 * glyphs, bottom row with cursor arrows, symbols and emoji pages.
 * v1.2.81 additions: glide toggle button in the toolbar and
 * long-press space for the IME picker. v1.2.82: the close button
 * and the right-edge up/down nudge buttons were removed at the
 * user's request — the keyboard is moved only by dragging the
 * four-way arrow handle. Feedback (vibration/sound) fires on
 * every ACTION_DOWN that hits a zone.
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
    private var keyPreviewPref = false
    private var swipeDistPx = 26f
    private var longpressMs = 500L
    private var keyRepeatPref = true
    private var repeatMs = 50L
    private var shiftCapsPref = true
    private var spacePickerPref = true
    private var spaceLayoutPref = true
    private var scriptMode = 0
    private var cursorMode = true
    private var emojiCat = 0
    private var emojiSearchActive = false
    private var emojiQuery = ""
    private var numpadPref = false
    private var spaceSensPx = 32f
    private var radiusPx = 8f
    private var borderPx = 0.5f
    private var hMarginPx = 0f
    private var bottomMarginPx = 0f

    // v1.3.8: blinking preview cursor, like a real text field
    // (visible ~530ms / hidden ~530ms, the Android caret
    // cadence). Only the cursor span's color toggles — the
    // glyph and the text layout stay exactly where they are.
    private var cursorVisible = true
    private var previewMultiline = false

    // v1.7.0: switch the preview box between single-line
    // (ellipsized tail) and multi-line (real Enter breaks).
    private fun setPreviewMultiline(on: Boolean) {
        if (previewMultiline == on || !::previewTv.isInitialized) return
        previewMultiline = on
        previewTv.setSingleLine(!on)
        previewTv.maxLines = if (on) 3 else 1
        previewTv.ellipsize = if (on) null else TextUtils.TruncateAt.START
    }

    private val blinkRunnable: Runnable = object : Runnable {
        override fun run() {
            cursorVisible = !cursorVisible
            refreshPreviewText(fromBlink = true)
            postDelayed(this, 530L)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(blinkRunnable)
        postDelayed(blinkRunnable, 530L)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(blinkRunnable)
        super.onDetachedFromWindow()
    }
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
    // v1.3.9: last rendered chip lists (skip no-op rebuilds).
    private var lastChipSnips: List<String> = emptyList()
    private var lastChipSugs: List<String> = emptyList()
    private var chipsStampInit = false
    private val chipPool = ArrayDeque<android.widget.TextView>()
    private lateinit var keysCol: LinearLayout
    private lateinit var keyPreviewTv: TextView
    private lateinit var pasteBtn: FrameLayout
    private lateinit var micBtn: FrameLayout
    private lateinit var micIcon: ImageView
    private lateinit var glideBtn: FrameLayout
    private lateinit var glideIcon: ImageView
    private lateinit var undoBtn: FrameLayout
    private lateinit var dragBtn: FrameLayout
    private lateinit var minimizeGlyph: TextView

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
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var spaceBaseX = 0f
    private var dragging = false
    private var lastDragTapUpMs = 0L
    private var glided = false
    private var lpFired = false
    private val glidePath = mutableListOf<Char>()
    private var pressedHolder: KeyHolder? = null
    private var pressedBar: View? = null
    private var repeatRunnable: Runnable? = null
    private var lpRunnable: Runnable? = null
    private var toneGen: ToneGenerator? = null
    private var downCount = 0
    private var lastDownHit: Boolean? = null

    companion object {
        private const val Z_KEY = 1
        private const val Z_SHIFT = 2
        private const val Z_BACK = 3
        private const val Z_ENTER = 4
        private const val Z_PAGE = 5
        private const val Z_EMOJI = 6
        private const val Z_ARROW = 7
        private const val Z_ARROWS = 8
        private const val Z_PASTE = 10
        private const val Z_MIC = 11
        private const val Z_UNDO = 12
        private const val Z_DRAG = 14
        private const val Z_PREVIEW = 15
        private const val Z_GLIDE = 16
        private const val Z_MINIMIZE = 17
        private const val Z_TOP_DRAG = 18
        private const val Z_CHIP_SUG = 20
        private const val Z_CHIP_SNIP = 21
        private const val Z_EMOJI_CAT = 9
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

    // v1.4.0: signature of everything buildKeys() depends on,
    // so reset/refresh can skip rebuilding identical keys
    // (full rebuild on every field focus used to flash).
    private var builtPage = -1
    private var builtSignature: String? = null

    private fun keysSignature(): String {
        val p = prefs
        return listOf(
            p.getInt("kb_layout", KbLayout.LAYOUT_CUSTOM),
            p.getBoolean("kb_numbers", true),
            p.getBoolean("kb_numpad", false),
            p.getFloat("kb_font_scale", 1f),
            p.getInt("kb_vspace", 2),
            p.getInt("kb_hspace", 4)
        ).joinToString("|")
    }

    fun resetForInput(initialPage: Int) {
        page = initialPage.coerceIn(0, 2)
        shift = 0
        lastShiftTapMs = 0L
        // v1.4.0: clear stale shift/caps paint on existing
        // holders so skipping the rebuild below cannot leave
        // the previous field's caps-lock highlight behind.
        for (h in keyHolders) {
            if (h.kind == Z_SHIFT) {
                h.selected = false
                h.main.paint.isFakeBoldText = false
            }
        }
        applyStyle()
        if (builtPage != page || builtSignature != keysSignature()) buildKeys()
    }

    /** v1.2.86: re-read all style prefs and rebuild keys in place
     * (invoked by the service when a keyboard setting changes,
     * so settings apply immediately, even while visible). */
    fun refreshStyleLive() {
        applyStyle()
        // v1.4.0: colors/alpha/radius repaint in applyStyle;
        // rebuild keys only when a build-affecting pref changed.
        if (builtPage != page || builtSignature != keysSignature()) buildKeys()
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
        keyPreviewPref = p.getBoolean("kb_key_preview", false)
        swipeDistPx = p.getInt("kb_swipe_dist", 26).coerceIn(8, 80) * density
        longpressMs = p.getInt("kb_longpress_ms", 500).coerceIn(250, 1200).toLong()
        keyRepeatPref = p.getBoolean("kb_keyrepeat", true)
        repeatMs = p.getInt("kb_repeat_ms", 50).coerceIn(20, 200).toLong()
        shiftCapsPref = p.getBoolean("kb_shift_caps", true)
        spacePickerPref = p.getBoolean("kb_space_picker", true)
        spaceLayoutPref = p.getBoolean("kb_space_layout", true)
        numpadPref = p.getBoolean("kb_numpad", false)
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
            panelBase = Color.argb(0xFF, 0x00, 0x00, 0x00)
            cPanelBorder = Color.argb(0x47, 0xFF, 0xFF, 0xFF)
            keyBgBase = Color.rgb(0x0A, 0x0A, 0x0A)
            keyBgSelBase = Color.WHITE
            cKeyBorder = Color.argb(0x4D, 0xFF, 0xFF, 0xFF)
            cKeyText = Color.WHITE
            cKeyTextSel = Color.BLACK
            cornerBase = Color.argb(0x8C, 0xFF, 0xFF, 0xFF)
            cornerSelBase = Color.argb(0x73, 0, 0, 0)
            labelBase = Color.argb(0x80, 0xFF, 0xFF, 0xFF)
            cPrevBg = Color.argb(0x12, 0xFF, 0xFF, 0xFF)
            cPrevBorder = Color.argb(0x26, 0xFF, 0xFF, 0xFF)
            cPrevText = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
            cPlaceholder = Color.argb(0x59, 0xFF, 0xFF, 0xFF)
            cChipBg = Color.argb(0x1A, 0xFF, 0xFF, 0xFF)
            cChipText = Color.WHITE
            cHandle = Color.WHITE
        }
        // v1.9.0: Material You — same palette as the Compose
        // pad (FloatingKeyboard.kbDynamicColors), following
        // the wallpaper colours + system light/dark mode.
        if (p.getBoolean("kb_theme_dynamic", false)) {
            val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            kbDynamicColors(context, night)?.let { dyn ->
                panelBase = dyn.panelBg.toArgb()
                cPanelBorder = dyn.panelBorder.toArgb()
                keyBgBase = dyn.keyBg.toArgb()
                keyBgSelBase = dyn.keyBgSel.toArgb()
                cKeyBorder = dyn.keyBorder.toArgb()
                cKeyText = dyn.keyText.toArgb()
                cKeyTextSel = dyn.keyTextSel.toArgb()
                cornerBase = dyn.cornerText.toArgb()
                cornerSelBase = dyn.cornerText.copy(alpha = 0.85f).toArgb()
                labelBase = dyn.labelText.toArgb()
                cPrevBg = dyn.previewBg.toArgb()
                cPrevBorder = dyn.previewBorder.toArgb()
                cPrevText = dyn.previewText.toArgb()
                cPlaceholder = dyn.placeholderText.toArgb()
                cChipBg = dyn.chipBg.toArgb()
                cChipText = dyn.chipText.toArgb()
                cHandle = dyn.handleText.toArgb()
            }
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
            // v1.3.8: no reserved nav-bar strip anymore — the
            // floating window ends above the navigation bar, so
            // the only bottom padding is the user's own margin
            // (default 0). The empty area below the keys is gone.
            val bottomPadPx = bottomMarginPx.toInt()
            contentCol.setPadding(hMarginPx.toInt(), dp(2), hMarginPx.toInt(), bottomPadPx)
        }
        // v1.3.5: key-width slider also drives the side padding
        // of the keys column (wider keys -> padding shrinks to
        // 0; narrower -> up to 36dp). At 100% this is the old 3dp.
        if (::keysCol.isInitialized) {
            val wScale = p.getFloat("kb_key_w", 1f).coerceIn(0.5f, 1.5f)
            val sideDp = ((1f - wScale) * 36f + 3f).coerceIn(0f, 36f)
            val sidePx = (sideDp * density).toInt()
            keysCol.setPadding(sidePx, 0, sidePx, 0)
        }
        for (iv in iconViews) iv.setColorFilter(cHandle)
        if (::minimizeGlyph.isInitialized) minimizeGlyph.setTextColor(cHandle)
        if (::previewTv.isInitialized) {
            previewTv.background = previewDrawable()
            previewTv.visibility = if (prefs.getBoolean("kb_preview", true)) View.VISIBLE else View.GONE
            if (!glidingNow) refreshPreviewText()
        }
        for (h in keyHolders) h.paint(false)
        curState?.let { rebuildChips(it.snippets, it.suggestions) }
        if (::micBtn.isInitialized) updateMicTint(curState?.voiceActive ?: false)
        if (::glideBtn.isInitialized) updateGlideBtn()
        if (::keyPreviewTv.isInitialized) {
            if (!keyPreviewPref) keyPreviewTv.visibility = View.GONE
            keyPreviewTv.setTextColor(cKeyTextSel)
            keyPreviewTv.setTextSize(26f * fontScalePref)
            keyPreviewTv.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(cKeyBgSel)
                setStroke(dp(0.5f).coerceAtLeast(1), cKeyBorder)
            }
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
            LayoutParams.MATCH_PARENT, dp(52)
        )
        contentCol.addView(toolbar)
        // v1.10.0: the toolbar background is a drag area —
        // drag the pad from anywhere in the top strip, not
        // only the small move handle. Child zones (buttons,
        // preview) still win via the hierarchy hit-test.
        toolbar.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
        zones.add(Zone(toolbar, Z_TOP_DRAG))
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
            visibility = View.VISIBLE
        }
        chipsRow.layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
        chipsRow.setPadding(dp(8), 0, dp(8), 0)
        // v1.3.6: chips row is horizontally scrollable so more
        // suggestions are reachable than fit on screen.
        val chipsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(28))
        }
        chipsScroll.addView(chipsRow)
        // v1.10.0: empty areas of the chips strip also drag
        // the pad (vertical drags; chips themselves still tap).
        chipsRow.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
        chipsScroll.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
        zones.add(Zone(chipsRow, Z_TOP_DRAG))
        zones.add(Zone(chipsScroll, Z_TOP_DRAG))
        contentCol.addView(chipsScroll)

        keysCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        keysCol.setPadding(dp(3), 0, dp(3), 0)
        contentCol.addView(
            keysCol,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        )
        // v1.2.90: suggestions sit above the top bar.
        contentCol.removeView(chipsScroll)
        contentCol.addView(chipsScroll, 0)

        addView(holder, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // v1.12.0: key-press preview bubble (optional,
        // kb_key_preview). Shown above the pressed key while
        // the finger is down; never intercepts the gesture.
        keyPreviewTv = TextView(context).apply {
            visibility = View.GONE
            gravity = Gravity.CENTER
            includeFontPadding = false
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        addView(keyPreviewTv, FrameLayout.LayoutParams(dp(48), dp(48)))

        applyStyle()
        buildKeys()
    }

    private fun toolbarButton(iconRes: Int, widthDp: Float): Pair<FrameLayout, ImageView> {
        val f = FrameLayout(context)
        f.layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(34))
        val iv = ImageView(context)
        iv.setImageDrawable(context.getDrawable(iconRes))
        iv.scaleType = ImageView.ScaleType.CENTER_INSIDE
        iv.setColorFilter(cHandle)
        f.addView(iv, FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER))
        f.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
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
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(4); rightMargin = dp(4)
            }
            // v1.7.0: the box grows to fit up to 3 preview lines
            // (real Enter line breaks); the 52dp toolbar rows
            // already give it room without growing the pad.
            minHeight = dp(26)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setSingleLine(true)
            // v1.3.5: clip from the START so the end of the line
            // (last word / cursor) stays visible instead of
            // being ellipsized away.
            ellipsize = TextUtils.TruncateAt.START
            textSize = 12f
            setPadding(dp(8), 0, dp(8), 0)
            background = previewDrawable()
        }
        toolbar.addView(previewTv)
        previewTv.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
        zones.add(Zone(previewTv, Z_PREVIEW))

        val (glide, glideIv) = toolbarButton(R.drawable.ic_kb_glide, 40f).also { glideBtn = it.first; glideIcon = it.second }
        toolbar.addView(glide)
        zones.add(Zone(glide, Z_GLIDE))


        val (drag, _) = toolbarButton(R.drawable.ic_kb_move, 46f).also { dragBtn = it.first }
        (drag.layoutParams as LinearLayout.LayoutParams).height = dp(30)
        // v1.3.4: minimize button stacked directly above the
        // move handle; tapping it collapses the pad to the
        // floating keyboard-glyph button (service overlay).
        val rightCluster = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        rightCluster.layoutParams = LinearLayout.LayoutParams(dp(46), dp(52))
        val minGlyph = TextView(context).apply {
            text = "▾"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(cHandle)
            includeFontPadding = false
        }
        minimizeGlyph = minGlyph
        val minBtn = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(20))
            addView(minGlyph, FrameLayout.LayoutParams(dp(46), dp(20), Gravity.CENTER))
            setOnTouchListener { v, ev -> feedTouch(v, ev); true }
        }
        rightCluster.addView(minBtn)
        rightCluster.addView(drag)
        toolbar.addView(rightCluster)
        zones.add(Zone(minBtn, Z_MINIMIZE))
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

    private fun previewFraction(x: Float): Float {
        if (!::previewTv.isInitialized || previewTv.width <= 0) return 0f
        var leftOff = previewTv.left
        var par = previewTv.parent as? View
        while (par != null && par !== this) { leftOff += par.left; par = par.parent as? View }
        return ((x - leftOff) / previewTv.width.toFloat()).coerceIn(0f, 1f)
    }

    private fun refreshPreviewText(fromBlink: Boolean = false) {
        if (!::previewTv.isInitialized) return
        if (!fromBlink) {
            // v1.3.8: fresh text/typing shows a solid cursor and
            // restarts the blink cycle, like a real text field.
            cursorVisible = true
            removeCallbacks(blinkRunnable)
            postDelayed(blinkRunnable, 530L)
        }
        val full = curState?.previewText ?: ""
        if (full.trim().isEmpty()) {
            setPreviewMultiline(false)
            // v1.3.3: while the target field is empty, the
            // preview mirrors that field's own placeholder text
            // (EditorInfo.hintText from the host app) instead of
            // our generic diagnostic line.
            val hint = (curState?.hintText ?: "").replace("\n", " ").trim()
            previewTv.text = when {
                hint.isNotEmpty() -> hint
                downCount > 0 -> "sentuhan masuk: $downCount" + when (lastDownHit) { true -> " ✓"; false -> " ✗"; null -> "" }
                else -> "ketikan muncul di sini"
            }
            previewTv.setTextColor(cPlaceholder)
            return
        }
        // v1.7.0: the window surrounds the cursor — up to 12
        // chars after it stay visible, so placing the cursor
        // in an earlier word still shows the words already
        // typed around it. Typing at the end keeps the v1.3.5
        // last-word behavior. Real Enter line breaks are
        // preserved: at most two lines of context are shown.
        val end = full.length
        val cursorPos0 = curState?.cursorOffset ?: -1
        val cur = if (cursorPos0 in 0..end) cursorPos0 else end
        val winEnd = minOf(end, cur + 12)
        var winStart = maxOf(0, winEnd - 48)
        var shownRaw = full.substring(winStart, winEnd)
        // v1.7.1: keep up to THREE lines of context (was two —
        // after Enter the box then showed only "…" + an empty
        // current line, which read as an empty box).
        while (shownRaw.count { it == '\n' } > 2) {
            val nl = shownRaw.indexOf('\n')
            if (nl < 0) break
            winStart += nl + 1
            shownRaw = shownRaw.substring(nl + 1)
        }
        // A leading break left by the window edge would put a
        // blank first line in the box — drop it.
        if (shownRaw.startsWith("\n")) {
            winStart += 1
            shownRaw = shownRaw.substring(1)
        }
        val multiline = shownRaw.contains('\n')
        setPreviewMultiline(multiline)
        // v1.3.4: draw the host selection as a block cursor
        // inside the mirrored text. v1.3.8: the cursor BLINKS
        // (only its span color toggles). v1.7.0: thinner,
        // smaller glyph (▏ at 80%) — ▍ read too large.
        if (cursorPos0 >= 0) {
            val at = (cur - winStart).coerceIn(0, shownRaw.length)
            val sb = android.text.SpannableStringBuilder()
            // v1.7.1: "…" only marks single-line truncation;
            // multi-line windows start cleanly at a line
            // boundary (a lone "…" line read as an empty box).
            if (winStart > 0 && !multiline && shownRaw.isNotEmpty()) sb.append("…")
            sb.append(shownRaw.substring(0, at))
            // v1.11.0: zero-width cursor at full font size —
            // blinking toggles only the drawn bar, never the
            // text layout, so no phantom "space" appears or
            // vanishes after the cursor in either phase.
            if (cursorVisible) {
                sb.append(
                    "▏",
                    ZeroWidthCursorSpan(cPrevText, previewTv.textSize),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            sb.append(shownRaw.substring(at))
            previewTv.text = sb
        } else {
            previewTv.text = if (winStart > 0 && !multiline && shownRaw.isNotEmpty()) "…" + shownRaw else shownRaw
        }
        previewTv.setTextColor(cPrevText)
    }

    // ================= chips =================

    private fun rebuildChips(snippets: List<String>, suggestions: List<String>) {
        // v1.3.9: skip teardown/rebuild when nothing changed
        // (every state push and style refresh calls this);
        // recreating all chip views each time made the row
        // flicker while typing.
        val snips = snippets.take(1)
        if (chipsStampInit && snips == lastChipSnips && suggestions == lastChipSugs) return
        chipsStampInit = true
        lastChipSnips = snips
        lastChipSugs = suggestions
        zones.removeAll { it.kind >= Z_CHIP_SUG }
        // v1.4.0: recycle chip views by position — existing
        // children are reused (text updated in place), spares
        // go to a small pool, new views are created only when
        // the row grows. Previously every chip view was
        // destroyed/recreated on each keystroke.
        val targets = mutableListOf<Pair<String, Int>>()
        for (s in snips) targets.add(s to Z_CHIP_SNIP)
        for (s in suggestions) targets.add(s to Z_CHIP_SUG)
        val existing = mutableListOf<android.widget.TextView>()
        for (i in 0 until chipsRow.childCount) {
            (chipsRow.getChildAt(i) as? android.widget.TextView)?.let { existing.add(it) }
        }
        chipsRow.removeAllViews()
        for (idx in targets.indices) {
            val txt = targets[idx].first
            val kind = targets[idx].second
            val tv = when {
                idx < existing.size -> existing[idx]
                chipPool.isNotEmpty() -> chipPool.removeFirst()
                else -> chipView(txt, kind)
            }
            if (tv.text?.toString() != txt) tv.text = txt
            tv.setTextColor(cChipText)
            tv.background = chipDrawable()
            // chipView() registers a zone at creation; normalize
            // so new and recycled chips alike have exactly one.
            zones.removeAll { it.view === tv }
            zones.add(Zone(tv, kind, text = txt))
            chipsRow.addView(tv)
        }
        for (i in targets.size until existing.size) {
            if (chipPool.size < 8) chipPool.addLast(existing[i])
        }
        // v1.2.99: always reserve the fixed 28dp chips strip.
        // Collapsing it when empty made the whole pad jump
        // up/down by 28dp whenever suggestions appeared or
        // vanished (user: "layar berkedip naik turun terus").
        chipsRow.visibility = View.VISIBLE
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
        tv.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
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
        root.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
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

    private fun rowOf(keys: List<KbKey>, lead: Float = 0f): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val lp = LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f
        )
        lp.bottomMargin = (vSpacePx / 2).toInt()
        row.layoutParams = lp
        if (lead > 0f) row.addView(View(context), LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, lead))
        for (k in keys) row.addView(makeKey(k, 1f).root)
        applyRowGaps(row)
        return row
    }

    private fun buildKeys() {
        val kbStyle = prefs.getInt("kb_layout", KbLayout.LAYOUT_CUSTOM)
        keysCol.removeAllViews()
        keyHolders.clear()
        zones.removeAll { it.kind in 1..9 }
        when (page) {
            2 -> buildEmojiPage()
            3 -> buildNumPadPage()
            1 -> {
                keysCol.addView(rowOf(KbLayout.symbolsRow1))
                keysCol.addView(rowOf(KbLayout.symbolsRow2))
                keysCol.addView(rowOf(KbLayout.symbolsRow3))
            }
            else -> {
                if (prefs.getBoolean("kb_numbers", true)) {
                    keysCol.addView(rowOf(KbLayout.numbersFor(kbStyle)))
                }
                keysCol.addView(rowOf(KbLayout.row1For(kbStyle)))
                keysCol.addView(rowOf(KbLayout.row2For(kbStyle), 0.5f))
                val row3 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                val lp3 = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
                lp3.bottomMargin = (vSpacePx / 2).toInt()
                row3.layoutParams = lp3
                row3.addView(makeKey(KbKey("", "", "⇪"), 1.5f, Z_SHIFT, glyph = "⇧", selected = shift > 0).root)
                for (k in KbLayout.row3For(kbStyle)) row3.addView(makeKey(k, 1f).root)
                row3.addView(makeKey(KbKey("", "", "⌦", "W", "W"), 1.5f, Z_BACK, glyph = "⌫").root)
                applyRowGaps(row3)
                keysCol.addView(row3)
            }
        }
        keysCol.addView(bottomRow(if (page == 2) 0.55f else 1f))
        builtPage = page
        builtSignature = keysSignature()
        post { collectTextSizes() }
    }

    private fun bottomRow(weight: Float = 1f): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, weight)
        row.layoutParams = lp
        // ?123 / ABC
        row.addView(
            makeKey(
                KbKey("", bl = "▤", br = "123+"), 1.7f, Z_PAGE,
                glyph = if (page == 1) "ABC" else "Ctrl",
                selected = page == 1, smallLabel = true
            ).root
        )
        // emoji face
        row.addView(makeKey(KbKey("", tr = "⌨", bl = "☺", br = "⚙"), 1.1f, Z_EMOJI, glyph = "Fn", selected = page == 2, smallLabel = true).root)
        // space (corners , and .)
        row.addView(makeKey(KbKey(" ", "", "", "←", "→"), 4.4f).root)
        // cursor arrows
        row.addView(makeKey(KbKey("", "↖", "→", "↙"), 1.1f, Z_ARROWS, glyph = if (cursorMode) "↕" else "⊘").root)
        // backspace on non-letter pages (mirrors the Compose pad)
        if (page != 0) {
            row.addView(makeKey(KbKey(""), 1.4f, Z_BACK, glyph = "⌫").root)
        }
        // enter
        row.addView(makeKey(KbKey("", "🎤"), 1.7f, Z_ENTER, glyph = "↵").root)
        applyRowGaps(row)
        return row
    }

    private fun loadEmojiRecents(): List<String> =
        try { prefs.getString("kb_emoji_recent", "")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList() }
        catch (e: Exception) { emptyList() }

    private fun emojiCategoriesNow(): List<Pair<String, List<String>>> {
        val rec = loadEmojiRecents()
        return if (rec.isEmpty()) KbLayout.emojiCategories
        else listOf("Terakhir" to rec) + KbLayout.emojiCategories
    }

    private fun recordEmojiRecent(em: String) {
        val next = (listOf(em) + loadEmojiRecents()).distinct().take(16)
        try { prefs.edit().putString("kb_emoji_recent", next.joinToString(",")).apply() } catch (e: Exception) { }
    }

    private var emojiPreviewView: TextView? = null

    private fun showEmojiPreview(em: String) {
        try {
            emojiPreviewView?.let { (it.parent as? ViewGroup)?.removeView(it) }
            val tv = TextView(context).apply {
                text = em
                textSize = 64f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setBackgroundColor(android.graphics.Color.parseColor("#CC000000"))
            }
            emojiPreviewView = tv
            tv.setOnTouchListener { v, _ ->
                try { (v.parent as? ViewGroup)?.removeView(v) } catch (e: Exception) { }
                if (emojiPreviewView === v) emojiPreviewView = null
                true
            }
            addView(tv, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            tv.postDelayed({
                try { (tv.parent as? ViewGroup)?.removeView(tv) } catch (e: Exception) { }
                if (emojiPreviewView === tv) emojiPreviewView = null
            }, 1400L)
        } catch (e: Exception) { }
    }

    private fun buildNumPadPage() {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        for (rowKeys in KbLayout.numpadRows) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            lp.bottomMargin = (vSpacePx / 2).toInt()
            row.layoutParams = lp
            for (k in rowKeys) row.addView(makeKey(k, 1f).root)
            applyRowGaps(row)
            col.addView(row)
        }
        keysCol.addView(col, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun buildEmojiPage() {
        val cats = emojiCategoriesNow()
        val catIdx = emojiCat.coerceIn(0, cats.lastIndex)
        val rootCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        // Category chips + search toggle (v1.2.90/91).
        val hsv = HorizontalScrollView(context)
        val chipRowLocal = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for ((idx, cat) in cats.withIndex()) {
            val tv = TextView(context).apply {
                text = cat.first
                textSize = 12f * fontScalePref
                setTextColor(if (idx == catIdx) cPrevText else cPlaceholder)
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(3), dp(10), dp(3))
                if (idx == catIdx) background = chipDrawable()
            }
            val lp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
            lp.rightMargin = dp(6)
            tv.layoutParams = lp
            tv.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
            zones.add(Zone(tv, Z_EMOJI_CAT, null, cat.first))
            chipRowLocal.addView(tv)
        }
        val searchTv = TextView(context).apply {
            text = if (emojiSearchActive) "✕ Tutup" else "🔍 Cari"
            textSize = 12f * fontScalePref
            setTextColor(cPrevText)
            includeFontPadding = false
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(3), dp(10), dp(3))
            if (emojiSearchActive) background = chipDrawable()
        }
        val slp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
        slp.rightMargin = dp(6)
        searchTv.layoutParams = slp
        searchTv.setOnTouchListener { v, ev -> feedTouch(v, ev); true }
        zones.add(Zone(searchTv, Z_EMOJI_CAT, null, "__search"))
        chipRowLocal.addView(searchTv)
        hsv.addView(chipRowLocal)
        rootCol.addView(hsv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(34)))
        if (emojiSearchActive) {
            val ql = TextView(context).apply {
                text = if (emojiQuery.isEmpty()) "Ketik kata kunci…" else emojiQuery
                textSize = 14f * fontScalePref
                setTextColor(cPrevText)
                includeFontPadding = false
                setSingleLine(true)
                setPadding(dp(8), dp(2), dp(8), dp(2))
            }
            rootCol.addView(ql, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(26)))
            val scroll = ScrollView(context).apply { isFillViewport = true }
            val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            for (chunk in kbEmojiSearch(emojiQuery).chunked(8)) {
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
            stretchEmojiGrid(scroll, grid)
            rootCol.addView(scroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1.4f))
            val st = prefs.getInt("kb_layout", KbLayout.LAYOUT_CUSTOM)
            for (keys in listOf(KbLayout.numbersFor(st), KbLayout.row1For(st), KbLayout.row2For(st))) {
                val r = rowOf(keys)
                (r.layoutParams as LinearLayout.LayoutParams).weight = 0.55f
                rootCol.addView(r)
            }
            val row3 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val lp3 = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.55f)
            lp3.bottomMargin = (vSpacePx / 2).toInt()
            row3.layoutParams = lp3
            row3.addView(makeKey(KbKey("", "", "⇪"), 1.5f, Z_SHIFT, glyph = "⇧", selected = shift > 0).root)
            for (k in KbLayout.row3For(st)) row3.addView(makeKey(k, 1f).root)
            row3.addView(makeKey(KbKey("", "", "⌦", "W", "W"), 1.5f, Z_BACK, glyph = "⌫").root)
            applyRowGaps(row3)
            rootCol.addView(row3)
        } else {
            val scroll = ScrollView(context).apply { isFillViewport = true }
            val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            for (chunk in cats[catIdx].second.chunked(8)) {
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
            stretchEmojiGrid(scroll, grid)
            rootCol.addView(scroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }
        keysCol.addView(rootCol, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, if (emojiSearchActive) 2.4f else 5f))
    }

    // v1.3.3: short emoji lists (flags, recents, few search
    // hits) stretched their rows to the viewport height so the
    // emoji page has no blank tail under the last row.
    private fun stretchEmojiGrid(scroll: ScrollView, grid: LinearLayout) {
        scroll.post {
            val vh = scroll.height
            val rows = grid.childCount
            if (vh > 0 && rows > 0) {
                val minRowH = dp(48)
                if (rows * minRowH < vh) {
                    val rowH = (vh / rows).coerceAtLeast(minRowH)
                    for (i in 0 until rows) {
                        val lp = grid.getChildAt(i).layoutParams as? LinearLayout.LayoutParams
                        if (lp != null) lp.height = rowH
                    }
                    grid.requestLayout()
                }
            }
        }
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
        var downT = 0L
        tv.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y; downT = SystemClock.uptimeMillis()
                    v.background = chipDrawable()
                }
                MotionEvent.ACTION_UP -> {
                    v.background = null
                    if (abs(ev.x - downX) < touchSlop && abs(ev.y - downY) < touchSlop) {
                        if (SystemClock.uptimeMillis() - downT > 450L) {
                            showEmojiPreview(em)
                        } else {
                            feedback()
                            recordEmojiRecent(em)
                            host?.onInsert(em)
                        }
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
            if (p.getBoolean("kb_vibrate", true)) {
                // v1.3.4: system haptic tap first (felt even
                // where custom vibration effects are throttled),
                // then the custom waveform below.
                try { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING) } catch (e: Exception) { }
                // v1.3.3: VibratorManager on API31+; explicit
                // amplitude 255 (DEFAULT_AMPLITUDE was inaudible
                // on some devices); patterns are on/off segments
                // starting with ON, so prepend a 0ms delay and
                // alternate 255/0 amplitudes — the old raw
                // waveform treated the first segment as a delay,
                // making single-segment patterns ("Ringan",
                // "Panjang") vibrate not at all.
                val vib: Vibrator? = if (android.os.Build.VERSION.SDK_INT >= 31) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
                } else {
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib != null && vib.hasVibrator()) {
                    val patIdx = p.getInt("kb_vib_pattern", 0)
                    if (patIdx > 0 && patIdx < KB_VIB_PATTERNS.size) {
                        val base = KB_VIB_PATTERNS[patIdx].second
                        val timings = LongArray(base.size + 1) { if (it == 0) 0L else base[it - 1] }
                        // v1.4.0: amplitudes must ALTERNATE 0/255
                        // (off segments need amp 0); the previous
                        // all-255 array turned multi-pulse patterns
                        // into one continuous buzz.
                        val amps = IntArray(timings.size) { if (it % 2 == 1) 255 else 0 }
                        vib.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
                    } else {
                        // v1.4.0: 35ms floor — shorter pulses are
                        // below perception on many motors (the
                        // "not felt" complaint) even at amp 255.
                        val ms = p.getInt("kb_vib_ms", 25).coerceIn(35, 300).toLong()
                        vib.vibrate(VibrationEffect.createOneShot(ms, 255))
                    }
                }
            }
            if (p.getBoolean("kb_sound", false)) {
                val tg = toneGen ?: ToneGenerator(AudioManager.STREAM_MUSIC, 30).also { toneGen = it }
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 25)
            }
        } catch (e: Exception) { }
    }

    // ================= touch handling =================

    private fun deepestAt(parent: ViewGroup, x: Float, y: Float): View {
        for (i in parent.childCount - 1 downTo 0) {
            val c = parent.getChildAt(i)
            if (c.visibility != View.VISIBLE) continue
            val lx = x - c.left
            val ly = y - c.top
            if (lx >= 0f && ly >= 0f && lx < c.width && ly < c.height) {
                return if (c is ViewGroup) deepestAt(c, lx, ly) else c
            }
        }
        return parent
    }

    // v1.2.85: hierarchy walk (deepest visible view at the point,
    // then up to its registered zone view). The previous
    // getGlobalVisibleRect screen-rect test apparently missed
    // every zone on the user's device even though touches
    // demonstrably arrived at the pad ("sentuhan masuk" rose).
    private fun hitZone(x: Float, y: Float): Zone? {
        if (x < 0f || y < 0f || x >= width || y >= height) return null
        var v: View = deepestAt(this, x, y)
        val byView = HashMap<View, Zone>(zones.size)
        for (z in zones) byView[z.view] = z
        while (v !== this) {
            byView[v]?.let { return it }
            v = (v.parent as? View) ?: break
        }
        return null
    }

    // v1.2.83: standard distribution. The root only counts how
    // many ACTION_DOWNs reach the pad at all (diagnostic shown in
    // the preview placeholder); keys/buttons handle touches via
    // their own OnTouchListeners -> feedTouch.
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            downCount++
            if ((curState?.previewText ?: "").isEmpty()) refreshPreviewText()
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun feedTouch(from: View, ev: MotionEvent) {
        val a = IntArray(2)
        from.getLocationOnScreen(a)
        val b = IntArray(2)
        getLocationOnScreen(b)
        val x = ev.x + (a[0] - b[0])
        val y = ev.y + (a[1] - b[1])
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDownTouch(x, y, ev.rawX, ev.rawY)
            MotionEvent.ACTION_MOVE -> onMoveTouch(x, y, ev.rawX, ev.rawY)
            MotionEvent.ACTION_UP -> onUpTouch(x, y, false)
            MotionEvent.ACTION_CANCEL -> onUpTouch(x, y, true)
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
        view.background = barPressedDrawable()
    }

    private fun clearBarPressed() {
        val v = pressedBar ?: return
        pressedBar = null
        when (v) {
            glideBtn -> updateGlideBtn()
            micBtn -> updateMicTint(curState?.voiceActive ?: false)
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
        cancelLpTimer()
        val r = Runnable {
            lpFired = true
            action()
        }
        lpRunnable = r
        handler.postDelayed(r, ms)
    }

    private fun cancelLpTimer() {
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

    private fun showKeyPreview(holder: KeyHolder) {
        if (!keyPreviewPref || !::keyPreviewTv.isInitialized) return
        val label = holder.main.text?.toString().orEmpty()
        if (label.isBlank()) return
        val root = holder.root
        var left = root.left
        var top = root.top
        var par = root.parent as? View
        while (par != null && par !== this) {
            left += par.left
            top += par.top
            par = par.parent as? View
        }
        keyPreviewTv.text = label
        val bw = maxOf(dp(48), root.width)
        val bh = maxOf(dp(48), root.height)
        val tx = (left + (root.width - bw) / 2).coerceIn(0, maxOf(0, width - bw))
        var ty = top - bh - dp(6)
        if (ty < 0) ty = top + root.height + dp(6)
        ty = ty.coerceIn(0, maxOf(0, height - bh))
        keyPreviewTv.layoutParams = FrameLayout.LayoutParams(bw, bh).apply {
            leftMargin = tx
            topMargin = ty
        }
        keyPreviewTv.visibility = View.VISIBLE
    }

    private fun hideKeyPreview() {
        if (::keyPreviewTv.isInitialized) keyPreviewTv.visibility = View.GONE
    }

    private fun onDownTouch(x: Float, y: Float, rawX: Float, rawY: Float): Boolean {
        val zone = hitZone(x, y)
        lastDownHit = zone != null
        if ((curState?.previewText ?: "").isEmpty()) refreshPreviewText()
        if (zone == null) return false
        downZone = zone
        downX = x; downY = y
        lastX = x; lastY = y
        downRawX = rawX; downRawY = rawY
        lastRawX = rawX; lastRawY = rawY
        spaceBaseX = x
        dragging = false
        glided = false
        lpFired = false
        glidePath.clear()
        cancelRepeat()
        cancelLpTimer()

        val holder = holderFor(zone)
        if (holder != null) {
            pressedHolder = holder
            holder.paint(true)
            showKeyPreview(holder)
        } else if (zone.kind != Z_TOP_DRAG) {
            setBarPressed(zone.view)
        }
        // v1.2.82: tactile feedback on every pressed zone (down),
        // so a missing vibration means the touch never reached us.
        feedback()

        val key = zone.key
        if (zone.kind == Z_KEY && key != null && key.main.length == 1 && key.main[0] in 'a'..'z' && page == 0 && glideOn) {
            glidePath.add(key.main[0])
        }
        when (zone.kind) {
            Z_BACK -> {
                if (page == 2 && emojiSearchActive) {
                    if (emojiQuery.isNotEmpty()) {
                        emojiQuery = emojiQuery.dropLast(1)
                        buildKeys()
                    }
                } else {
                    host?.onBackspace()
                    if (keyRepeatPref) {
                        val delay = (longpressMs * 0.75).toLong().coerceAtLeast(200L)
                        scheduleRepeat(delay, repeatMs) { host?.onBackspace() }
                    }
                }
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
                            host?.onShowInputMethodPicker()
                        }
                    }
                }
            }
        }
        return true
    }

    private fun onMoveTouch(x: Float, y: Float, rawX: Float, rawY: Float): Boolean {
        val zone = downZone ?: return true
        val dxTotal = x - downX
        val dyTotal = y - downY
        // v1.10.0: a clearly vertical drag starting anywhere
        // in the top strip (empty toolbar/chips areas, the
        // preview box, or a chip) moves the whole pad instead
        // of scrubbing/tapping. Horizontal preview scrubbing
        // and chip taps are untouched below the threshold.
        if (zone.kind == Z_TOP_DRAG || zone.kind == Z_PREVIEW ||
            zone.kind == Z_CHIP_SUG || zone.kind == Z_CHIP_SNIP) {
            val rawDx = rawX - downRawX
            val rawDy = rawY - downRawY
            if (!dragging && abs(rawDy) > touchSlop * 1.5f && abs(rawDy) > abs(rawDx)) {
                dragging = true
            }
            if (dragging) {
                host?.onDragFloat(rawX - lastRawX, rawY - lastRawY)
                lastX = x; lastY = y
                lastRawX = rawX; lastRawY = rawY
                return true
            }
        }
        // v1.12.0: once the gesture becomes a swipe/glide,
        // the tap preview gives way to the corner/glide logic.
        if (pressedHolder != null && zone.kind == Z_KEY &&
            Math.hypot(dxTotal.toDouble(), dyTotal.toDouble()) > touchSlop * 1.5f) {
            hideKeyPreview()
        }
        when (zone.kind) {
            Z_DRAG -> {
                // v1.3.4 ROOT-CAUSE FIX for drag stutter: use RAW
                // screen deltas. Pad-relative deltas vanish as the
                // window follows the finger (relative x stays
                // constant while the window moves), so the pad
                // lagged, stalled, then jumped.
                if (!dragging && Math.hypot((rawX - downRawX).toDouble(), (rawY - downRawY).toDouble()) > touchSlop) {
                    dragging = true
                }
                if (dragging) host?.onDragFloat(rawX - lastRawX, rawY - lastRawY)
            }
            Z_PREVIEW -> {
                // v1.3.4: scrub the host cursor inside preview.
                host?.onPreviewTap(previewFraction(x))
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
                                hideKeyPreview()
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
        lastRawX = rawX
        lastRawY = rawY
        return true
    }

    private fun onUpTouch(x: Float, y: Float, canceled: Boolean) {
        cancelRepeat()
        cancelLpTimer()
        pressedHolder?.paint(false)
        pressedHolder = null
        clearBarPressed()
        hideKeyPreview()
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
        val dx = x - downX
        val dy = y - downY
        val dist = Math.hypot(dx.toDouble(), dy.toDouble())
        val key = zone.key
        when (zone.kind) {
            Z_MINIMIZE -> if (dist < touchSlop) host?.onMinimizeKeyboard()
            Z_DRAG -> {
                if (dragging) {
                    host?.onDragFloatEnd()
                } else {
                    // v1.3.0: double-tap ✳ closes the keyboard;
                    // single tap still toggles float/dock mode.
                    val now = SystemClock.uptimeMillis()
                    if (now - lastDragTapUpMs < 300L) {
                        lastDragTapUpMs = 0L
                        host?.onHideKeyboard()
                    } else {
                        lastDragTapUpMs = now
                        host?.onToggleFloatMode()
                    }
                }
            }
            Z_PASTE -> if (!lpFired) host?.onPaste()
            Z_MIC -> host?.onVoiceToggle()
            Z_UNDO -> host?.onUndo()
            Z_GLIDE -> {
                glideOn = !glideOn
                host?.onToggleGlide(glideOn)
                updateGlideBtn()
            }
            Z_TOP_DRAG -> if (dragging) host?.onDragFloatEnd()
            Z_PREVIEW -> if (dragging) host?.onDragFloatEnd() else host?.onPreviewTap(previewFraction(x))
            Z_EMOJI_CAT -> {
                if (zone.text == "__search") {
                    emojiSearchActive = !emojiSearchActive
                    if (!emojiSearchActive) emojiQuery = ""
                    buildKeys()
                } else {
                    val cats = emojiCategoriesNow()
                    val idx = cats.indexOfFirst { it.first == zone.text }
                    if (idx >= 0) {
                        emojiCat = idx
                        buildKeys()
                    }
                }
            }
            Z_CHIP_SUG -> if (!dragging) zone.text?.let { host?.onSuggestion(it) }
            Z_CHIP_SNIP -> if (!dragging && !lpFired) zone.text?.let { host?.onSnippet(it) }
            Z_SHIFT -> {
                if (dist < touchSlop) shiftTap()
                else if (dx > 0f && dy < 0f) { shiftTap(); shiftTap() }
            }
            Z_ARROWS -> {
                if (dist < touchSlop) {
                    cursorMode = !cursorMode
                    buildKeys()
                } else if (cursorMode) {
                    if (abs(dx) >= abs(dy)) host?.onCursorSteps(if (dx >= 0f) 1 else -1)
                    else host?.onCursorLine(if (dy >= 0f) 1 else -1)
                }
            }
            Z_BACK -> {
                if (dist >= touchSlop) {
                    when {
                        dx < 0f && dy >= 0f -> host?.onDeleteWordBack()
                        dx >= 0f && dy >= 0f -> host?.onDeleteWordForward()
                        dx >= 0f && dy < 0f -> host?.onDeleteForward()
                        else -> host?.onDeleteWordBack()
                    }
                }
            }
            Z_ARROW -> { /* acted on down (+repeat) */ }
            Z_ENTER -> {
                if (page == 2 && emojiSearchActive) {
                    emojiSearchActive = false
                    buildKeys()
                } else if (dist < touchSlop) host?.onEnter()
                // v1.7.0: swipe right on Enter = send/submit.
                else if (dx > touchSlop * 2 && dx > kotlin.math.abs(dy)) host?.onSendEnter()
                else if (dy < 0f) host?.onVoiceToggle()
            }
            Z_PAGE -> {
                if (dist < touchSlop || dx > touchSlop * 2) {
                    page = if (page == 1) 0 else 1
                    buildKeys()
                } else if (dx < 0f && dy >= 0f) {
                    host?.onPaste()
                }
            }
            Z_EMOJI -> {
                when {
                    dist < touchSlop || dx < 0f -> {
                        page = when {
                            page == 2 && numpadPref -> 3
                            page == 3 -> 0
                            page == 2 -> 0
                            else -> 2
                        }
                        buildKeys()
                    }
                    dx > 0f && dy < 0f -> host?.onShowInputMethodPicker()
                    dx > 0f -> host?.onOpenSettings()
                }
            }
            Z_KEY -> {
                if (glided && glidePath.size >= 2) {
                    val pathStr = glidePath.joinToString("")
                    val cand = try { KbSuggest.glideWord(pathStr, learnedNow) } catch (e: Exception) { null } ?: pathStr
                    val out = if (shift > 0) {
                        cand.replaceFirstChar { if (it.isLowerCase()) it.uppercaseChar() else it }
                    } else cand
                    if (shift == 1) shift = 0
                    host?.onGlideWord(out)
                    clearGlide()
                    if (page == 0) buildKeys()
                } else if (key != null && key.main == " ") {
                    when {
                        lpFired -> { /* picker shown */ }
                        dist < touchSlop -> {
                            host?.onInsert(" ")
                        }
                        abs(dx) > abs(dy) -> { /* cursor drag already moved it */ }
                        else -> {
                            if (dy < 0f) {
                                if (spaceLayoutPref) {
                                    host?.onSwitchLayout(1)
                                    buildKeys()
                                } else {
                                    val hit = KbLayout.resolveSwipe(key, dx, dy, swipeDistPx)
                                    if (hit != null) {
                                        host?.onInsert(hit)
                                    }
                                }
                            } else if (spaceLayoutPref) {
                                host?.onSwitchLayout(-1)
                                buildKeys()
                            }
                        }
                    }
                } else if (key != null) {
                    if (dist < touchSlop) {
                        tapKey(key)
                    } else if (!glided && !(page == 2 && emojiSearchActive)) {
                        val hit = KbLayout.resolveSwipe(key, dx, dy, swipeDistPx)
                        if (hit != null && !dispatchToken(hit)) {
                            val out = kbApplyScript(hit, scriptMode)
                            if (scriptMode != 0) scriptMode = 0
                            host?.onInsert(out)
                        }
                    }
                }
            }
        }
        if (glidingNow) clearGlide()
    }

    /** Consumes Sup/Sub/action corner tokens; true if handled. */
    private fun dispatchToken(token: String): Boolean {
        when (token) {
            "Sup" -> { scriptMode = 1; return true }
            "Sub" -> { scriptMode = 2; return true }
        }
        return when (kbActionOf(token)) {
            "esc" -> { host?.onEscape(); true }
            "undo" -> { host?.onUndo(); true }
            "redo" -> { host?.onRedo(); true }
            "cut" -> { host?.onCut(); true }
            "copy" -> { host?.onCopy(); true }
            "clipboard" -> { host?.onPaste(); true }
            "tab" -> { host?.onTab(); true }
            "select_all" -> { host?.onSelectAll(); true }
            "voice" -> { host?.onVoiceToggle(); true }
            else -> false
        }
    }

    private fun tapKey(key: KbKey) {
        if (page == 2 && emojiSearchActive) {
            val q0 = key.main
            if (q0.length == 1 && (q0[0].isLetterOrDigit() || q0 == " ")) {
                emojiQuery = (emojiQuery + q0).lowercase().take(40)
                buildKeys()
            }
            return
        }
        val m0 = key.main
        val m = kbApplyScript(m0, scriptMode)
        if (scriptMode != 0) scriptMode = 0
        val isLetter = m0.length == 1 && m0[0] in 'a'..'z'
        if (isLetter && shift > 0) host?.onInsert(m.uppercase()) else host?.onInsert(m)
        if (isLetter && shift == 1) {
            shift = 0
            buildKeys()
        }
    }

    private fun shiftTap() {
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
