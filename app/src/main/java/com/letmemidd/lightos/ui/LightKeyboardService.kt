package com.letmemidd.lightos.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.inputmethod.ExtractedTextRequest
import com.letmemidd.lightos.MainActivity
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * System keyboard (v1.2.64): LightOS as a regular Android IME, so it
 * can be enabled in system settings and chosen as the default
 * keyboard for every app. Two modes share the app's keyboard settings:
 *  - Floating (optional): the IME's own input view is a 2dp strip and
 *    the real keyboard lives in a TYPE_INPUT_METHOD floating window
 *    anchored at the bottom, draggable via its ✥ handle.
 *  - Docked (default, like a standard Android keyboard): the pad is
 *    the input view itself, pinned to the bottom;
 *    dragging the handle vertically resizes it.
 */
class LightKeyboardService : InputMethodService() {

    // v1.2.76: must be lazy, not a lateinit assigned in onCreate().
    // InputMethodService.onCreate() (super) calls onCreateInputView()
    // before our onCreate() body runs, and onCreateInputView() reads
    // prefs via useFloating() -> UninitializedPropertyAccessException
    // crashed the process every time the keyboard was first shown.
    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    }
    private var wm: WindowManager? = null
    private var floatView: ComposeView? = null
    private var floatOwners: ImeOwners? = null
    private var floatLp: WindowManager.LayoutParams? = null
    private var inputOwners: ImeOwners? = null
    private var floatingFailed = false
    private var createdInputView: View? = null
    private var previewState by mutableStateOf("")
    private var voiceState by mutableStateOf(false)
    private var glidePreviewState by mutableStateOf("")
    private var snippetsState by mutableStateOf<List<String>>(emptyList())
    private val imeUndoStack = mutableListOf<ImeUndo>()
    private var learnedState by mutableStateOf<List<String>>(emptyList())
    private var bigramsState by mutableStateOf<Map<String, List<String>>>(emptyMap())
    private var trigramsState by mutableStateOf<Map<String, List<String>>>(emptyMap())
    private var pendingCorr by mutableStateOf<String?>(null)
    private var pendingCorrLen = 0
    private var curWord = ""
    private var prevWord = ""
    private var prevPrevWord = ""
    private var lastChar = ' '
    private var sentenceStart = true
    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as? WindowManager
        learnedState = KbLearn.loadWords(this)
        bigramsState = KbLearn.loadBigrams(this)
        trigramsState = KbLearn.loadTrigrams(this)
        snippetsState = KbSnippets.load(this)
    }

    private fun useFloating(): Boolean =
        !floatingFailed && prefs.getBoolean("kb_sys_floating", false)

    private fun heightFraction(): Float =
        prefs.getFloat("kb_height_frac", 0.32f).coerceIn(0.18f, 0.62f)

    private fun density(): Float = resources.displayMetrics.density

    override fun onCreateInputView(): View {
        val view: View = if (useFloating()) {
            val (cv, owners) = imeComposeView(this) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Transparent))
            }
            trackInputOwners(owners)
            cv
        } else {
            dockedView()
        }
        createdInputView = view
        return view
    }

    private fun trackInputOwners(owners: ImeOwners) {
        val old = inputOwners
        inputOwners = owners
        // v1.2.79: ComposeView creates its window recomposer from the
        // IME window's root view (LinearLayout parentPanel) and looks
        // up the ViewTreeLifecycleOwner from that root upward. Owners
        // set only on the ComposeView itself are below the root and
        // are never found there ("ViewTreeLifecycleOwner not found
        // from ... parentPanel"). Mirror the owners onto the window
        // decor view before the input view is attached.
        installOwnersOnImeWindow(owners)
        if (old != null && old !== owners) {
            try { old.destroy() } catch (ignored: Exception) { }
        }
    }

    private fun installOwnersOnImeWindow(owners: ImeOwners) {
        try {
            val decor = window?.window?.decorView ?: return
            decor.setViewTreeLifecycleOwner(owners)
            decor.setViewTreeSavedStateRegistryOwner(owners)
            decor.setViewTreeViewModelStoreOwner(owners)
        } catch (ignored: Exception) {
        }
    }

    override fun onDestroy() {
        hideFloating()
        try {
            val decor = window?.window?.decorView
            decor?.setViewTreeLifecycleOwner(null)
            decor?.setViewTreeSavedStateRegistryOwner(null)
            decor?.setViewTreeViewModelStoreOwner(null)
        } catch (ignored: Exception) {
        }
        try { inputOwners?.destroy() } catch (ignored: Exception) { }
        inputOwners = null
        super.onDestroy()
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        inputOwners?.let { installOwnersOnImeWindow(it) }
        super.onStartInputView(info, restarting)
        refreshPreview()
        learnedState = KbLearn.loadWords(this)
        bigramsState = KbLearn.loadBigrams(this)
        trigramsState = KbLearn.loadTrigrams(this)
        snippetsState = KbSnippets.load(this)
        pendingCorr = null
        resetTracker()
        if (useFloating()) showFloating()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        hideFloating()
        super.onFinishInputView(finishingInput)
    }

    override fun onWindowHidden() {
        hideFloating()
        super.onWindowHidden()
    }

    private fun dockedView(): ComposeView {
        val (view, owners) = imeComposeView(this) { ImeDockedPad() }
        trackInputOwners(owners)
        return view
    }

    private fun dummyInputView(): ComposeView {
        val (cv, owners) = imeComposeView(this) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Transparent))
        }
        trackInputOwners(owners)
        return cv
    }

    /** v1.2.80: tap on the move handle toggles docked <-> floating. */
    private fun toggleFloatMode() {
        val target = !prefs.getBoolean("kb_sys_floating", false)
        prefs.edit().putBoolean("kb_sys_floating", target).commit()
        floatingFailed = false
        if (target) {
            try {
                val dummy = dummyInputView()
                createdInputView = dummy
                setInputView(dummy)
            } catch (ignored: Exception) { }
            if (floatView == null && !floatingFailed) showFloating()
        } else {
            hideFloating()
            try { setInputView(dockedView()) } catch (ignored: Exception) { }
        }
    }

    private fun showFloating() {
        if (floatView != null) return
        val manager = wm ?: return
        try {
            val dm = resources.displayMetrics
            val fullW = (dm.widthPixels - 16 * dm.density).toInt().coerceAtLeast(1)
            val oneHandMode = prefs.getInt("kb_onehand", 0)
            val widthPx = if (oneHandMode != 0) (fullW * 0.72f).toInt().coerceAtLeast(1) else fullW
            val heightPx = (dm.heightPixels * heightFraction()).toInt().coerceAtLeast(1)
            val (view, owners) = imeComposeView(this) { ImeFloatingPad() }
            // v1.2.80: a TYPE_INPUT_METHOD window without a valid IME
            // token may render but never receive touches on some OEMs
            // (keyboard visible, keys dead). Require the token and fall
            // back to docked when it is missing.
            val imeToken = window?.window?.decorView?.windowToken ?: createdInputView?.windowToken
            if (imeToken == null) {
                floatingFailed = true
                try { setInputView(dockedView()) } catch (ignored: Exception) { }
                return
            }
            val lp = WindowManager.LayoutParams(
                widthPx, heightPx,
                WindowManager.LayoutParams.TYPE_INPUT_METHOD,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or when (oneHandMode) {
                    1 -> Gravity.START
                    2 -> Gravity.END
                    else -> Gravity.CENTER_HORIZONTAL
                }
                x = (prefs.getFloat("kb_ime_off_x", 0f) * dm.density).toInt()
                y = (prefs.getFloat("kb_ime_off_y", 0f) * dm.density).toInt()
                token = imeToken
            }
            manager.addView(view, lp)
            floatView = view
            floatOwners = owners
            floatLp = lp
        } catch (e: Exception) {
            // Some OEMs reject IME-token windows; fall back to docked.
            floatingFailed = true
            try { setInputView(dockedView()) } catch (ignored: Exception) { }
        }
    }

    private fun hideFloating() {
        releaseRecognizer()
        val view = floatView ?: return
        val owners = floatOwners
        floatView = null
        floatOwners = null
        floatLp = null
        try { wm?.removeView(view) } catch (e: Exception) { }
        // The floating pad view is discarded after removal, so its
        // lifecycle may be destroyed here (unlike the IME input view,
        // which the system reuses on the next show).
        try { owners?.destroy() } catch (ignored: Exception) { }
    }

    private fun moveFloatBy(dxPx: Float, dyPx: Float) {
        val lp = floatLp ?: return
        val view = floatView ?: return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels * 0.10f).toInt()
        val maxY = (dm.heightPixels * 0.55f).toInt()
        lp.x = (lp.x + dxPx.toInt()).coerceIn(-maxX, maxX)
        lp.y = (lp.y - dyPx.toInt()).coerceIn(0, maxY)
        try { wm?.updateViewLayout(view, lp) } catch (e: Exception) { }
    }

    private fun persistFloatOffset() {
        val lp = floatLp ?: return
        val d = density()
        prefs.edit()
            .putFloat("kb_ime_off_x", lp.x / d)
            .putFloat("kb_ime_off_y", lp.y / d)
            .apply()
    }

    private fun hideKeyboard() {
        try { requestHideSelf(0) } catch (e: Exception) { }
    }

    // ---- preview / suggestions / voice ----

    private fun refreshPreview() {
        try {
            val ic = currentInputConnection ?: return
            val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
            val et = ic.getExtractedText(req, 0)
            val text = et?.text?.toString()
            if (!text.isNullOrEmpty()) previewState = text
        } catch (e: Exception) { }
    }

    private fun scheduleRefresh() {
        mainHandler.postDelayed({ refreshPreview() }, 150)
    }

    private fun replaceSuggestion(word: String) {
        val ic = currentInputConnection ?: return
        val partial = KbSuggest.currentPartial(previewState)
        try {
            if (partial.isNotEmpty()) ic.deleteSurroundingText(partial.length, 0)
            ic.commitText(word + " ", 1)
            curWord = ""
            learnWord(word)
        } catch (e: Exception) { }
        scheduleRefresh()
    }

    // ---- word learning / tracking (v1.2.66) ----

    private fun resetTracker() {
        curWord = KbSuggest.currentPartial(previewState)
        val toks = previewState.trim().split(Regex("\\s+"))
            .filter { it.any { c -> c.isLetter() } }
            .map { it.filter { c -> c.isLetter() }.lowercase() }
        val completed = if (curWord.isEmpty()) toks else toks.dropLast(1)
        prevWord = completed.lastOrNull() ?: ""
        prevPrevWord = completed.getOrNull(completed.size - 2) ?: ""
        val before = previewState.dropLast(curWord.length)
        sentenceStart = KbSuggest.isSentenceStart(before)
        lastChar = before.lastOrNull() ?: ' '
    }

    private fun learnWord(w: String) {
        val word = w.lowercase()
        if (word.length < 2) return
        KbLearn.recordWord(this, word)
        if (prevWord.isNotBlank() && prevWord != word) {
            KbLearn.recordPair(this, prevWord, word)
        }
        if (prevWord.isNotBlank() && prevPrevWord.isNotBlank()) {
            KbLearn.recordTriple(this, prevPrevWord, prevWord, word)
        }
        prevPrevWord = prevWord
        prevWord = word
        learnedState = KbLearn.loadWords(this)
        bigramsState = KbLearn.loadBigrams(this)
        trigramsState = KbLearn.loadTrigrams(this)
    }

    /** Undo the last captured deletion/correction (v1.2.69). */
    private fun imeUndo() {
        if (imeUndoStack.isEmpty()) return
        val u = imeUndoStack.removeAt(imeUndoStack.size - 1)
        pendingCorr = null
        val ic = currentInputConnection ?: return
        try {
            when (u.kind) {
                0 -> ic.commitText(u.text, 1)
                else -> {
                    ic.deleteSurroundingText(u.len, 0)
                    ic.commitText(if (u.text.endsWith(" ")) u.text else u.text + " ", 1)
                }
            }
        } catch (e: Exception) { }
        mainHandler.postDelayed({ refreshPreview(); resetTracker() }, 200)
    }

    /** Accept the pending safe-autocorrect chip (v1.2.68): replace the
     * mistyped word (plus its trailing space) with the correction. */
    private fun acceptCorrection() {
        val corr = pendingCorr ?: return
        val ic = currentInputConnection ?: return
        var wrong = ""
        try {
            val req = ExtractedTextRequest().apply {
                token = (SystemClock.uptimeMillis() % 100000).toInt()
            }
            val et = ic.getExtractedText(req, 0)
            if (et != null && et.selectionStart > 0) {
                val upto = et.text.substring(0, minOf(et.selectionStart, et.text.length)).trimEnd()
                wrong = upto.split(Regex("\\s+")).lastOrNull()
                    ?.filter { c -> c.isLetter() } ?: ""
            }
        } catch (e: Exception) { }
        if (wrong.isNotEmpty()) {
            imeUndoStack.add(ImeUndo(1, wrong, pendingCorrLen + 1))
            while (imeUndoStack.size > 20) imeUndoStack.removeAt(0)
        }
        try {
            ic.deleteSurroundingText(pendingCorrLen + 1, 0)
            ic.commitText(corr + " ", 1)
        } catch (e: Exception) { }
        KbLearn.recordWord(this, corr.lowercase())
        learnedState = KbLearn.loadWords(this)
        pendingCorr = null
        pendingCorrLen = 0
        prevWord = corr.lowercase()
        curWord = ""
        lastChar = ' '
        sentenceStart = false
        scheduleRefresh()
    }

    /**
     * Insert text like the pads request, learning completed words.
     * A lone space completes the current word (with optional
     * autocorrect); text containing spaces (glide/suggestion/voice/
     * paste) learns each word in sequence.
     */
    private fun typeInsert(text: String) {
        when {
            text == " " -> {
                // Safe autocorrect (v1.2.68): never rewrite silently —
                // offer the correction as a suggestion chip instead.
                pendingCorr = null
                val word = curWord
                if (word.isNotEmpty()) {
                    if (prefs.getBoolean("kb_autocorrect", false) && word.length >= 4) {
                        val corr = KbSuggest.autocorrect(word, learnedState)
                        if (corr != null) {
                            pendingCorr = corr
                            pendingCorrLen = word.length
                        }
                    }
                    learnWord(word)
                }
                sentenceStart = lastChar in ".!?"
                commitText(" ")
                lastChar = ' '
                curWord = ""
            }
            text.contains(" ") -> {
                pendingCorr = null
                var ins = text
                if (prefs.getBoolean("kb_autocap", true) && sentenceStart) {
                    ins = ins.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercaseChar() else c }
                }
                commitText(ins)
                val ws = ins.split(Regex("\\s+"))
                    .map { it.filter { c -> c.isLetter() }.lowercase() }
                    .filter { it.length >= 2 }
                for (x in ws) learnWord(x)
                curWord = KbSuggest.currentPartial(ins)
                lastChar = ins.lastOrNull() ?: lastChar
                sentenceStart = ins.endsWith(" ") &&
                    (ins.trimEnd().lastOrNull()?.let { it in ".!?" } == true)
            }
            else -> {
                pendingCorr = null
                var ins = text
                if (prefs.getBoolean("kb_autocap", true) && text.length == 1 &&
                    text[0].isLetter() && text[0].isLowerCase() && sentenceStart
                ) {
                    ins = text.uppercase()
                }
                if (!ins.all { it.isLetter() } && curWord.isNotEmpty()) learnWord(curWord)
                commitText(ins)
                curWord = if (ins.all { it.isLetter() }) curWord + ins else ""
                lastChar = ins.firstOrNull() ?: lastChar
                if (ins.all { it.isLetter() }) sentenceStart = false
            }
        }
    }

    private fun releaseRecognizer() {
        voiceState = false
        try { recognizer?.stopListening() } catch (e: Exception) { }
        try { recognizer?.destroy() } catch (e: Exception) { }
        recognizer = null
    }

    private fun toggleVoice() {
        if (voiceState) {
            releaseRecognizer()
            scheduleRefresh()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            try {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { }
            return
        }
        try {
            val rec = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { }
                override fun onBeginningOfSpeech() { }
                override fun onRmsChanged(rmsdB: Float) { }
                override fun onBufferReceived(buffer: ByteArray?) { }
                override fun onEndOfSpeech() { }
                override fun onError(error: Int) {
                    voiceState = false
                    try { currentInputConnection?.finishComposingText() } catch (e: Exception) { }
                    scheduleRefresh()
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    voiceState = false
                    if (text.isNotBlank()) typeInsert(text.trim() + " ")
                    scheduleRefresh()
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) {
                        try { currentInputConnection?.setComposingText(text, 1) } catch (e: Exception) { }
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) { }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            voiceState = true
            rec.startListening(intent)
        } catch (e: Exception) {
            voiceState = false
            releaseRecognizer()
        }
    }

    // ---- input actions ----

    private fun commitText(text: String) {
        try { currentInputConnection?.commitText(text, 1) } catch (e: Exception) { }
        scheduleRefresh()
    }

    private fun doBackspace() {
        pendingCorr = null
        if (curWord.isNotEmpty()) curWord = curWord.dropLast(1)
        val ic = currentInputConnection ?: return
        try {
            val req = ExtractedTextRequest().apply {
                token = (SystemClock.uptimeMillis() % 100000).toInt()
            }
            val et = ic.getExtractedText(req, 0)
            if (et != null && et.selectionStart > 0 && et.selectionStart <= et.text.length) {
                val ch = et.text.substring(et.selectionStart - 1, et.selectionStart)
                imeUndoStack.add(ImeUndo(0, ch, 1))
                while (imeUndoStack.size > 20) imeUndoStack.removeAt(0)
            }
        } catch (e: Exception) { }
        try {
            if (!ic.deleteSurroundingText(1, 0)) {
                val now = SystemClock.uptimeMillis()
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0))
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0))
            }
        } catch (e: Exception) { }
        scheduleRefresh()
    }

    private fun doEnter() {
        val ic = currentInputConnection ?: return
        try {
            if (prefs.getBoolean("kb_enter_send", true)) {
                val actionId = currentInputEditorInfo?.actionId ?: 0
                if (actionId != 0 && ic.performEditorAction(actionId)) return
                sendEnterKey(ic)
            } else {
                ic.commitText("\n", 1)
            }
        } catch (e: Exception) { }
        scheduleRefresh()
    }

    private fun sendEnterKey(ic: android.view.inputmethod.InputConnection) {
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0))
    }

    /** Space-bar swipe cursor movement (v1.2.67). */
    private fun moveCursor(delta: Int) {
        val ic = currentInputConnection ?: return
        try {
            val req = ExtractedTextRequest().apply {
                token = (SystemClock.uptimeMillis() % 100000).toInt()
            }
            val et = ic.getExtractedText(req, 0) ?: return
            val target = et.startOffset + et.selectionStart + delta
            if (target < 0) return
            ic.setSelection(target, target)
        } catch (e: Exception) { }
        mainHandler.postDelayed({ refreshPreview(); resetTracker() }, 200)
    }

    private fun pasteNextHistory() {
        val t = KbClip.next(this)
            ?: clipboardText(this)?.also { KbClip.record(this, it) }
        if (t != null) typeInsert(t)
    }

    private fun pasteClipboard() {
        clipboardText(this)?.let {
            KbClip.record(this, it)
            typeInsert(it)
        }
    }

    // ---- Compose pads ----

    @Composable
    private fun ImeFloatingPad() {
        val dm = resources.displayMetrics
        val heightDp = (dm.heightPixels / dm.density * heightFraction()).dp
        KeyboardPad(
            Modifier.fillMaxWidth().height(heightDp),
            fontFamily = FontFamily.Default,
            showNumbers = prefs.getBoolean("kb_numbers", true),
            onInsert = { typeInsert(it) },
            onBackspace = { doBackspace() },
            onEnter = { doEnter() },
            onClose = { hideKeyboard() },
            onPaste = { pasteClipboard() },
            onVoice = { toggleVoice() },
            previewText = if (glidePreviewState.isNotEmpty()) glidePreviewState else previewState,
            showPreview = prefs.getBoolean("kb_preview", true),
            suggestions = (listOfNotNull(pendingCorr) +
                KbSuggest.suggestionsFor(previewState, learnedState, bigramsState, trigramsState))
                .distinct().take(3),
            onSuggestion = { w -> if (w == pendingCorr) acceptCorrection() else replaceSuggestion(w) },
            learnedWords = learnedState,
            onGlideWord = if (prefs.getBoolean("kb_glide", true)) ({ w: String ->
                try {
                    if (curWord.isNotEmpty()) {
                        currentInputConnection?.deleteSurroundingText(curWord.length, 0)
                    }
                } catch (e: Exception) { }
                curWord = ""
                typeInsert(w + " ")
            }) else null,
            onPasteNext = { pasteNextHistory() },
            onCursorLeft = { moveCursor(-1) },
            onCursorRight = { moveCursor(1) },
            onGlidePreview = { glidePreviewState = it ?: "" },
            lightTheme = prefs.getBoolean("kb_theme_light", false),
            fontScale = prefs.getFloat("kb_font_scale", 1f),
            onUndo = { imeUndo() },
            snippets = snippetsState,
            onSnippet = { typeInsert(it) },
            onSnippetRemove = { snip ->
                KbSnippets.remove(this@LightKeyboardService, snip)
                snippetsState = KbSnippets.load(this@LightKeyboardService)
            },
            onPreviewTap = { refreshPreview() },
            voiceActive = voiceState,
            onDragBy = { dx, dy -> moveFloatBy(dx, dy) },
            onDragEnd = { persistFloatOffset() },
            onToggleFloat = { toggleFloatMode() }
        )
    }

    @Composable
    private fun ImeDockedPad() {
        val dm = resources.displayMetrics
        val screenHeightDp = dm.heightPixels / dm.density
        var heightDp by remember { mutableStateOf((screenHeightDp * heightFraction()).dp) }
        val density = LocalDensity.current
        val oneHandMode = prefs.getInt("kb_onehand", 0)
        Box(Modifier.fillMaxWidth().height(heightDp)) {
        KeyboardPad(
            Modifier.fillMaxWidth(if (oneHandMode != 0) 0.72f else 1f).height(heightDp)
                .align(
                    when (oneHandMode) {
                        1 -> Alignment.BottomStart
                        2 -> Alignment.BottomEnd
                        else -> Alignment.BottomCenter
                    }
                ),
            fontFamily = FontFamily.Default,
            showNumbers = prefs.getBoolean("kb_numbers", true),
            onInsert = { typeInsert(it) },
            onBackspace = { doBackspace() },
            onEnter = { doEnter() },
            onClose = { hideKeyboard() },
            onPaste = { pasteClipboard() },
            onVoice = { toggleVoice() },
            previewText = if (glidePreviewState.isNotEmpty()) glidePreviewState else previewState,
            showPreview = prefs.getBoolean("kb_preview", true),
            suggestions = (listOfNotNull(pendingCorr) +
                KbSuggest.suggestionsFor(previewState, learnedState, bigramsState, trigramsState))
                .distinct().take(3),
            onSuggestion = { w -> if (w == pendingCorr) acceptCorrection() else replaceSuggestion(w) },
            learnedWords = learnedState,
            onGlideWord = if (prefs.getBoolean("kb_glide", true)) ({ w: String ->
                try {
                    if (curWord.isNotEmpty()) {
                        currentInputConnection?.deleteSurroundingText(curWord.length, 0)
                    }
                } catch (e: Exception) { }
                curWord = ""
                typeInsert(w + " ")
            }) else null,
            onPasteNext = { pasteNextHistory() },
            onCursorLeft = { moveCursor(-1) },
            onCursorRight = { moveCursor(1) },
            onGlidePreview = { glidePreviewState = it ?: "" },
            lightTheme = prefs.getBoolean("kb_theme_light", false),
            fontScale = prefs.getFloat("kb_font_scale", 1f),
            onUndo = { imeUndo() },
            snippets = snippetsState,
            onSnippet = { typeInsert(it) },
            onSnippetRemove = { snip ->
                KbSnippets.remove(this@LightKeyboardService, snip)
                snippetsState = KbSnippets.load(this@LightKeyboardService)
            },
            onPreviewTap = { refreshPreview() },
            voiceActive = voiceState,
            onDragBy = { _, dy ->
                val next = (heightDp.value - with(density) { dy.toDp() }.value).dp
                heightDp = next.coerceIn(180.dp, (screenHeightDp * 0.62f).dp)
            },
            onDragEnd = {
                prefs.edit().putFloat("kb_height_frac", (heightDp.value / screenHeightDp).coerceIn(0.18f, 0.62f)).apply()
            },
            onToggleFloat = { toggleFloatMode() }
        )
        }
    }
}

/**
 * Lifecycle/saved-state/viewmodel owners for a ComposeView hosted by
 * the IME service (not an Activity). ComposeView is final in current
 * Compose, so the owners live in a plain holder object wired to the
 * view through the ViewTree setters and attach-state callbacks.
 */
/** Undo entry for the IME (v1.2.69): kind 0 = deleted text to re-commit;
 * kind 1 = correction (text = wrong word, len = corrected word + space). */
private data class ImeUndo(val kind: Int, val text: String, val len: Int)

private class ImeOwners : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    val registry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
    // v1.2.75: ComposeView looks up a ViewModelStoreOwner in the
    // ViewTree when the first composition is created and throws
    // IllegalStateException if none is present. The IME host used to
    // provide only lifecycle + saved-state owners, so showing the
    // keyboard crashed the app process on first composition.
    override val viewModelStore: ViewModelStore get() = store

    init {
        controller.performAttach()
        // v1.2.77: performAttach() only observes START/STOP; without an
        // explicit performRestore the registry stays unrestored and
        // consumeRestoredStateForKey() throws during composition.
        controller.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    private var destroyed = false

    fun onAttach() {
        if (destroyed) return
        try {
            if (registry.currentState == Lifecycle.State.CREATED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            }
            if (registry.currentState == Lifecycle.State.STARTED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
        } catch (ignored: Exception) {
        }
    }

    fun onDetach() {
        // v1.2.74: detach must NOT destroy the lifecycle. The IME
        // input view is reused by the system every time the keyboard
        // is shown again; attaching a ComposeView whose lifecycle is
        // already DESTROYED crashes the IME (force close) on show.
        // Only pause/stop here; destroy() is for discarded views.
        if (destroyed) return
        try {
            if (registry.currentState == Lifecycle.State.RESUMED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            }
            if (registry.currentState == Lifecycle.State.STARTED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
        } catch (ignored: Exception) {
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        try {
            if (registry.currentState == Lifecycle.State.RESUMED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            }
            if (registry.currentState == Lifecycle.State.STARTED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            if (registry.currentState == Lifecycle.State.CREATED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
        } catch (ignored: Exception) {
        }
        try { store.clear() } catch (ignored: Exception) { }
    }
}

private fun imeComposeView(ctx: Context, content: @Composable () -> Unit): Pair<ComposeView, ImeOwners> {
    val owners = ImeOwners()
    val view = ComposeView(ctx)
    view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owners))
    view.setViewTreeLifecycleOwner(owners)
    view.setViewTreeSavedStateRegistryOwner(owners)
    view.setViewTreeViewModelStoreOwner(owners)
    view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { owners.onAttach() }
        override fun onViewDetachedFromWindow(v: View) { owners.onDetach() }
    })
    view.setContent(content)
    return view to owners
}

// Referenced to keep the observer import honest for future lifecycle hooks.
@Suppress("unused")
private val imeLifecycleTouch: LifecycleEventObserver = LifecycleEventObserver { _, _ -> }
