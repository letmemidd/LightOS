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
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager

/**
 * System keyboard (v1.2.64): LightOS as a regular Android IME, so it
 * can be enabled in system settings and chosen as the default
 * keyboard for every app. Two modes share the app's keyboard settings:
 *  - Floating (default): the IME's own input view is a 2dp dummy
 *    strip and the real keyboard lives in a TYPE_APPLICATION_OVERLAY
 *    popup anchored at the bottom, draggable via its
 *    ✥ handle. The target screen never shifts or pans.
 *  - Docked (optional toggle): the pad is the input view itself,
 *    pinned to the bottom (like a standard Android keyboard);
 *    dragging the handle detaches it back into floating.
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
    private var floatView: ImeKeyboardView? = null
    private var floatLp: WindowManager.LayoutParams? = null
    private var floatAttempts = 0
    // v1.3.9: detach timestamps for the storm guard below.
    private val detachStamps = ArrayDeque<Long>()
    private var wantFloating = false
    private var pendingInitialPage = 0
    private var overlayAsked = false
    private var serviceDestroyed = false
    private var imeRequested = false
    private var finishRestarting = false
    private var hideReshowAttempts = 0
    private var lastHealAtMs = 0L
    private var healChainCount = 0
    private var healLatchLogged = false
    private var connNullCount = 0
    private var hintState = ""
    private var overlaySessionBlocked = false
    private var floatMissingSinceMs = 0L
    private var floatTargetX = 0
    private var floatTargetY = 0
    private var floatTargetReady = false
    private var floatMoveQueued = false
    private var miniView: View? = null
    private var miniLp: WindowManager.LayoutParams? = null
    // v1.11.1: idle-shrunk state of the mini button + timer.
    private var miniIdleShrunk = false
    private val miniIdleRunnable = Runnable {
        if (minimized && miniView != null) applyMiniSize(false)
    }
    private var minimized = false
    private var minimizedAtMs = 0L
    // v1.3.7: signature of the field the keyboard was last
    // shown for (package|fieldId|fieldName|inputType). While
    // minimized, arriving input for a DIFFERENT field means
    // the user went to type somewhere else -> auto-restore.
    // A same-field restart (the MIUI churn seen in logs)
    // keeps the same signature and stays minimized.
    private var lastEditorKey = ""
    private var miniDetaches = 0
    private var miniTargetX = 0
    private var miniTargetY = 0
    private var miniTargetReady = false
    private var miniMoveQueued = false
    private var cursorState = -1
    private val delayedHide: Runnable = Runnable {
        if (!imeRequested) {
            // v1.2.98 (from the user's lifecycle log): after a
            // restart-style finish (fin=false) the launcher/IMMS
            // sometimes never delivers the restarting startInput
            // again — the IME window stays hidden and the popup
            // used to die here ("appeared briefly, then gone").
            // Nudge IMMS to show us again (this also rebinds the
            // editor connection) a few times before truly hiding.
            val nowMs = SystemClock.elapsedRealtime()
            // v1.3.2: escalating cooldown (4s/8s/16s/30s) + chain
            // cap 4. User's log: heals cycled every ~700ms forever
            // because each heal's fresh startInput (re=false)
            // reset the chain (fixed in onStartInputView below) —
            // IME window show/hide churn shifted pages up/down.
            val cooldownMs = when (healChainCount) {
                0 -> 4000L
                1 -> 8000L
                2 -> 16000L
                else -> 30000L
            }
            val cooldownOk = nowMs - lastHealAtMs >= cooldownMs
            if (finishRestarting && hideReshowAttempts < 3 && healChainCount < 4 && cooldownOk) {
                hideReshowAttempts++
                healChainCount++
                lastHealAtMs = nowMs
                imeLog("delayedHide -> requestShowSelf attempt " + hideReshowAttempts + " chain=" + healChainCount)
                try {
                    requestShowSelf(android.view.inputmethod.InputMethod.SHOW_FORCED)
                } catch (ignored: Exception) { }
                mainHandler.postDelayed(delayedHide, 1200)
            } else if (finishRestarting) {
                // v1.4.0: latch expiry — after 60s of silence the
                // chain re-arms so a stuck popup gets one gentle
                // retry per minute instead of staying latched for
                // the rest of the field's session.
                if (healChainCount >= 4 && nowMs - lastHealAtMs >= 60_000L) {
                    healChainCount = 0
                    hideReshowAttempts = 0
                    healLatchLogged = false
                    imeLog("heal re-armed (60s latch expiry)")
                }
                // v1.3.0: heal cooldown / attempts spent — keep the
                // popup up silently. Churning window show/hide
                // every ~0.5s (each requestShowSelf triggers
                // another launcher restart) strobed the whole
                // screen black on the user's device (their
                // screen recording). Silent waits re-check after
                // the cooldown; a real dismiss (fin=true) still
                // reaches the FIRE branch below.
                if (healChainCount >= 4 && !healLatchLogged) {
                    healLatchLogged = true
                    imeLog("heal latched (chain=4) - silent until next fresh input")
                }
                mainHandler.postDelayed(delayedHide, 1000)
            } else {
                imeLog("delayedHide FIRE")
                wantFloating = false
                hideReshowAttempts = 0
                clearOverlayBlock()
                hideFloating()
            }
        }
    }
    private val floatWatchdog = object : Runnable {
        override fun run() {
            if (!wantFloating || serviceDestroyed) return
            val nowMs = SystemClock.elapsedRealtime()
            val fv = floatView
            if (fv != null && fv.isAttachedToWindow) {
                floatMissingSinceMs = 0L
            } else if (fv != null && !fv.isAttachedToWindow && !finishRestarting) {
                imeLog("watchdog readd (detached)")
                // Stale window (system/OEM removed it without a
                // detach callback reaching us): clear and re-add.
                floatView = null
                floatPad = null
                floatLp = null
                floatTargetReady = false
                showFloating()
            } else if (fv != null && !fv.isAttachedToWindow) {
                // v1.3.1: same suppression as the detach listener —
                // clear the stale ref and wait for windowShown
                // instead of re-adding into a hidden IME window
                // (the remove/re-add strobe).
                imeLog("watchdog suppressed (restarting)")
                floatView = null
                floatPad = null
                floatLp = null
                floatTargetReady = false
            }
            // v1.3.3: if the IME window is shown but the popup
            // stays absent (the OEM/background-popup keeps
            // removing it in third-party apps), stop waiting
            // invisibly: after ~3s fall back to the docked input
            // view for this session so typing works everywhere.
            // Restart churn is excluded because imeRequested is
            // false while the IME window is hidden.
            if (wantFloating && floatView == null && imeRequested && !overlaySessionBlocked) {
                if (floatMissingSinceMs == 0L) floatMissingSinceMs = nowMs
                if (nowMs - floatMissingSinceMs >= 3000L) {
                    blockOverlayForSession("popup missing >3s while IME shown")
                } else if (!finishRestarting) {
                    showFloating()
                }
            }
            mainHandler.removeCallbacks(this)
            mainHandler.postDelayed(this, 800)
        }
    }
    // v1.4.0: mini-button drag coalesced to animation frames
    // like the pad (was updateViewLayout per raw MOVE event).
    private val miniMoveStep = object : Runnable {
        override fun run() {
            miniMoveQueued = false
            val lp = miniLp ?: return
            val v = miniView ?: return
            if (!miniTargetReady) return
            val maxStep = (1200 * density()).toInt().coerceAtLeast(10)
            fun stepped(cur: Int, target: Int): Int {
                val d = target - cur
                return when {
                    d > maxStep -> cur + maxStep
                    d < -maxStep -> cur - maxStep
                    else -> target
                }
            }
            val nx = stepped(lp.x, miniTargetX)
            val ny = stepped(lp.y, miniTargetY)
            if (nx != lp.x || ny != lp.y) {
                lp.x = nx
                lp.y = ny
                try { wm?.updateViewLayout(v, lp) } catch (e: Exception) { }
                if (nx != miniTargetX || ny != miniTargetY) {
                    miniMoveQueued = true
                    v.postOnAnimation(this)
                }
            }
        }
    }
    // v1.3.3: drag updates are coalesced to animation frames and
    // stepped toward the target (max ~48dp/frame). Calling
    // updateViewLayout on every raw MOVE event made dragging the
    // floating pad stutter on the user's device.
    private val floatMoveStep = object : Runnable {
        override fun run() {
            floatMoveQueued = false
            val lp = floatLp ?: return
            val view = floatView ?: return
            if (!floatTargetReady) return
            val maxStep = (1200 * density()).toInt().coerceAtLeast(10)
            fun stepped(cur: Int, target: Int): Int {
                val d = target - cur
                return when {
                    d > maxStep -> cur + maxStep
                    d < -maxStep -> cur - maxStep
                    else -> target
                }
            }
            val nx = stepped(lp.x, floatTargetX)
            val ny = stepped(lp.y, floatTargetY)
            if (nx != lp.x || ny != lp.y) {
                lp.x = nx
                lp.y = ny
                try { wm?.updateViewLayout(view, lp) } catch (e: Exception) { }
                if (nx != floatTargetX || ny != floatTargetY) {
                    floatMoveQueued = true
                    view.postOnAnimation(this)
                }
            }
        }
    }
    private val floatRetry = Runnable {
        if (wantFloating && floatView == null && useFloating()) showFloating()
    }
    private var dockPad: ImeKeyboardView? = null
    private var floatPad: ImeKeyboardView? = null
    private var rootIsDummy = false
    private var dockDragAccum = 0f
    private var createdInputView: View? = null
    private var glideOn = true
    // v1.2.81: plain vars (the IME pad is now plain Views; state is
    // pushed into it via pushPadState instead of Compose state).
    private var previewState = ""
    // v1.10.0: true when previewState came from the host's
    // extracted text on the last refresh (false = stale/local).
    private var previewFromHost = false
    private var voiceState = false
    // v1.8.0: continuous dictation — the user asked for the
    // mic; keep re-listening after each segment until they
    // tap it off (or input finishes / recognizer dies).
    private var voiceContinuousWanted = false
    private var voiceRetryCount = 0
    private var snippetsState: List<String> = emptyList()
    private val imeUndoStack = mutableListOf<ImeUndo>()
    private var learnedState: List<String> = emptyList()
    private var bigramsState: Map<String, List<String>> = emptyMap()
    private var trigramsState: Map<String, List<String>> = emptyMap()
    private var phrasesState: Map<String, Int> = emptyMap()
    private val recentLearnedWords = mutableListOf<String>()
    private var pendingCorr: String? = null
    private var pendingCorrLen = 0
    private var curWord = ""
    private var prevWord = ""
    private var prevPrevWord = ""
    private var lastChar = ' '
    private var sentenceStart = true
    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // v1.2.86: apply keyboard settings immediately when they
    // change (same process), even while the pad is visible.
    // v1.4.0: debounced floating-height sync (see listener).
    private val floatHeightSync = Runnable {
        try {
            val lpNow = floatLp
            val fvNow = floatView
            if (lpNow != null && fvNow != null) {
                // v1.10.0: sync width with height (Lebar
                // Keyboard slider applies live like height).
                val newH = floatHeightPx()
                val newW = floatWidthPx()
                val tol = (2 * resources.displayMetrics.density).toInt()
                if (kotlin.math.abs(lpNow.height - newH) > tol ||
                    kotlin.math.abs(lpNow.width - newW) > tol) {
                    lpNow.height = newH
                    lpNow.width = newW
                    wm?.updateViewLayout(fvNow, lpNow)
                }
            }
        } catch (ignored: Exception) { }
    }

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || !key.startsWith("kb_")) return@OnSharedPreferenceChangeListener
        if (key == "kb_emoji_recent") return@OnSharedPreferenceChangeListener
        if (key == "kb_ime_log") return@OnSharedPreferenceChangeListener
        // v1.3.9: internal data writes are NOT style changes.
        // Learned-word writes fire on EVERY completed word; they
        // used to trigger refreshStyleLive (full key rebuild on
        // both pads) at each word boundary — a visible blink
        // while typing. Dragged window offsets are position,
        // not style, and fire on every drag end.
        if (key == "kb_words_v1" || key == "kb_pairs_v1" || key == "kb_triples_v1" ||
            key == "kb_clip_v1" || key == "kb_snippets_v1") return@OnSharedPreferenceChangeListener
        if (key == "kb_ime_off_x" || key == "kb_ime_off_y") return@OnSharedPreferenceChangeListener
        try { dockPad?.refreshStyleLive() } catch (ignored: Exception) { }
        try { floatPad?.refreshStyleLive() } catch (ignored: Exception) { }
        try { dockPad?.let { applyDockedHeight(it) } } catch (ignored: Exception) { }
        // v1.4.0: height writes from the settings slider are
        // debounced 150ms — applying every intermediate write
        // resized the window continuously while sliding (visible
        // shimmer). Style refresh above stays immediate.
        mainHandler.removeCallbacks(floatHeightSync)
        mainHandler.postDelayed(floatHeightSync, if (key == "kb_height_frac" || key == "kb_width_frac") 150L else 0L)
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as? WindowManager
        learnedState = KbLearn.loadWords(this)
        bigramsState = KbLearn.loadBigrams(this)
        trigramsState = KbLearn.loadTrigrams(this)
        phrasesState = KbLearn.loadPhrases(this)
        snippetsState = KbSnippets.load(this)
        glideOn = prefs.getBoolean("kb_glide", true)
        // v1.2.90: overlay-first migration. Floating (dummy 2dp input
        // view + separate window) never shifts/pans the target screen;
        // older stored docked choices are migrated once.
        try {
            if (!prefs.contains("kb_float_v90")) {
                prefs.edit().putBoolean("kb_sys_floating", true).putBoolean("kb_float_v90", true).commit()
            }
        } catch (ignored: Exception) { }
        // v1.2.93: popup-overlay migration. The token-window approach
        // never appeared on the user's device and a stored docked
        // choice kept shifting the screen; force floating once more
        // (the pad is now a TYPE_APPLICATION_OVERLAY popup).
        try {
            if (!prefs.contains("kb_float_v93")) {
                prefs.edit().putBoolean("kb_sys_floating", true).putBoolean("kb_float_v93", true).commit()
            }
        } catch (ignored: Exception) { }
        // v1.2.95: a stored docked choice from old handle taps must
        // not resurrect the screen-shifting docked pad; force the
        // popup choice again (useFloating also ORs the permission).
        try {
            if (!prefs.contains("kb_float_v95")) {
                prefs.edit().putBoolean("kb_sys_floating", true).putBoolean("kb_float_v95", true).commit()
            }
        } catch (ignored: Exception) { }
        // v1.3.4: vibration + correction chips default ON for
        // users who never toggled them (explicit choices are
        // already stored and win). User: vibration/autocorrect
        // "not felt / many typos" — both were simply off unless
        // the user found the pills in settings.
        try {
            if (!prefs.contains("kb_vibrate")) prefs.edit().putBoolean("kb_vibrate", true).commit()
            if (!prefs.contains("kb_vibrate_v136")) prefs.edit().putBoolean("kb_vibrate", true).putBoolean("kb_vibrate_v136", true).commit()
            // v1.7.0: silent autocorrect defaults ON (one-time;
            // the user's own toggle in settings wins afterwards).
            if (!prefs.contains("kb_autocorrect_auto_v170")) prefs.edit().putBoolean("kb_autocorrect_auto", true).putBoolean("kb_autocorrect_auto_v170", true).commit()
            // v1.10.0: one-time reset of the legacy bottom
            // margin — a stored value left a panel-coloured
            // empty strip directly under the bottom key row
            // (user report, recurring since v1.3.8). The
            // Margin Bawah slider still works afterwards.
            if (!prefs.contains("kb_margin_bottom_v110")) prefs.edit().putInt("kb_margin_bottom", 0).putBoolean("kb_margin_bottom_v110", true).commit()
            if (!prefs.contains("kb_autocorrect")) prefs.edit().putBoolean("kb_autocorrect", true).commit()
        } catch (ignored: Exception) { }
        try { prefs.registerOnSharedPreferenceChangeListener(prefsListener) } catch (ignored: Exception) { }
    }

    // v1.2.86: floating (overlay) is the default again at the
    // user's explicit request ("keyboard menutupi layar, bukan
    // menggeser layar"). Touches were fixed by the hierarchy
    // hit-test (v1.2.85) which uses standard child dispatch, so
    // the floating window should receive them too; the incoming-
    // touch counter stays in the pad to verify on device.
    // Docked remains one handle-tap / settings toggle away.
    private fun useFloating(): Boolean =
        // v1.2.95: with overlay permission granted the popup is
        // always used, whatever docked choice is stored — a stale
        // docked pref (old handle tap) must not resurrect the
        // screen-shifting docked pad.
        // v1.3.3: overlaySessionBlocked latches the docked
        // fallback for one session when the OEM keeps removing
        // the popup in third-party apps (typing must work).
        !overlaySessionBlocked &&
        (prefs.getBoolean("kb_sys_floating", true) || Settings.canDrawOverlays(this))

    private fun heightFraction(): Float = kbHeightFraction(this)

    // v1.10.0: overall keyboard width fraction (60-100%).
    private fun widthFraction(): Float =
        prefs.getFloat("kb_width_frac", 1f).coerceIn(0.6f, 1f)

    private fun floatWidthPx(): Int {
        val dm = resources.displayMetrics
        val fullW = (dm.widthPixels - 16 * dm.density).toInt().coerceAtLeast(1)
        val oneHandMode = prefs.getInt("kb_onehand", 0)
        val base = if (oneHandMode != 0) fullW * 0.72f else fullW.toFloat()
        return (base * widthFraction()).toInt().coerceAtLeast(1)
    }

    private fun density(): Float = resources.displayMetrics.density

    // v1.7.0: one-time migration for offsets stored before
    // the nav-bar baseline existed (v1.3.8). Pre-baseline
    // values positioned the taller old window; adding the
    // baseline on top of them left upgraded installs sitting
    // one nav-strip too high — a transparent empty gap under
    // the pad. Subtract the nav height once (clamped >= 0).
    private fun storedYOffsetPx(): Int {
        val d = resources.displayMetrics.density
        var drift = prefs.getFloat("kb_ime_off_y", 0f) * d
        if (!prefs.getBoolean("kb_offbase_v170", false)) {
            drift = (drift - navigationBarHeightPx()).coerceAtLeast(0f)
            prefs.edit().putBoolean("kb_offbase_v170", true).apply()
        }
        return drift.toInt()
    }

    private fun navigationBarHeightPx(): Int {
        return try {
            val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (id > 0) resources.getDimensionPixelSize(id).coerceAtLeast(0) else 0
        } catch (e: Exception) { 0 }
    }

    // v1.3.8: the pad no longer extends over the navigation
    // bar. The window is exactly the height fraction, and its
    // bottom edge is anchored one nav-bar height above the
    // screen bottom (the y baseline when the window layout is
    // created), so the empty strip that used to sit below the
    // keys — panel background reserved over the nav bar — is
    // gone and the keyboard is more compact.
    private fun floatHeightPx(): Int =
        (resources.displayMetrics.heightPixels * heightFraction()).toInt().coerceAtLeast(1)

    private fun clearOverlayBlock() {
        overlaySessionBlocked = false
        floatMissingSinceMs = 0L
        miniDetaches = 0
    }

    private fun blockOverlayForSession(reason: String) {
        if (overlaySessionBlocked) return
        overlaySessionBlocked = true
        floatMissingSinceMs = 0L
        imeLog("overlay blocked -> docked fallback (" + reason + ")")
        wantFloating = false
        hideFloating()
        dockedSessionFallback()
    }

    // v1.2.96: lifecycle ring log (newest first, kept in prefs)
    // so the user can copy it from Pengaturan Keyboard when the
    // popup vanishes — the exact callback sequence on their
    // device is the only reliable diagnosis left.
    private fun imeLog(event: String) {
        try {
            val prev = prefs.getString("kb_ime_log", "") ?: ""
            val line = SystemClock.elapsedRealtime().toString() + " " + event
            val merged = (line + "\n" + prev).lines().take(60).joinToString("\n")
            prefs.edit().putString("kb_ime_log", merged).apply()
        } catch (ignored: Exception) { }
    }

    override fun onCreateInputView(): View {
        // v1.2.94: use the dummy root only when the overlay popup
        // can actually be shown. Otherwise start with the docked
        // root directly — swapping dummy<->docked on every
        // activation (old ensureInputRoot + fallback combo) made
        // the keyboard flash, vanish and shift the screen behind.
        val view: View = if (useFloating() && Settings.canDrawOverlays(this)) {
            rootIsDummy = true
            dummyView()
        } else {
            makeDockedRoot()
        }
        createdInputView = view
        imeLog("createInput " + if (rootIsDummy) "dummy" else "docked")
        return view
    }

    private fun dummyView(): View {
        val v = View(this)
        v.layoutParams = android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            (2 * density()).toInt().coerceAtLeast(1)
        )
        return v
    }

    private fun makeDockedRoot(): ImeKeyboardView {
        val p = makePad()
        dockPad = p
        applyDockedHeight(p)
        createdInputView = p
        rootIsDummy = false
        return p
    }

    private fun ensureInputRoot() {
        val floating = useFloating()
        if (floating && !rootIsDummy) {
            // v1.2.94: swap to the dummy root only once the overlay
            // popup is permitted. While permission is missing, keep
            // the docked root stable instead of toggling roots on
            // every activation (the flash/vanish/shift cycle).
            if (Settings.canDrawOverlays(this)) {
                try {
                    val d = dummyView()
                    createdInputView = d
                    setInputView(d)
                    rootIsDummy = true
                } catch (ignored: Exception) { }
            }
        } else if (!floating && rootIsDummy) {
            try { setInputView(makeDockedRoot()) } catch (ignored: Exception) { }
        }
    }

    private fun dockHeightPx(): Int =
        (resources.displayMetrics.heightPixels * heightFraction()).toInt().coerceAtLeast(1)

    // v1.2.84: MUST be FrameLayout.LayoutParams (a MarginLayoutParams).
    // Plain ViewGroup.LayoutParams assigned after the pad is already
    // in the IME window crashes FrameLayout.measureChildWithMargins
    // with ClassCastException (device crash log, 2027-01-02).
    private fun applyDockedHeight(pad: ImeKeyboardView) {
        // v1.3.9: reassigning layoutParams forces a relayout even
        // at the same height (this runs on every show and every
        // prefs change) — only touch it on a real change.
        // v1.10.0: width follows kb_width_frac too (centered).
        val newH = dockHeightPx()
        val newW = (resources.displayMetrics.widthPixels * widthFraction()).toInt().coerceAtLeast(1)
        val cur = pad.layoutParams
        if (cur?.height != newH || cur?.width != newW) {
            pad.layoutParams = android.widget.FrameLayout.LayoutParams(newW, newH).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            }
        }
    }

    private fun persistDockedHeight() {
        val pad = dockPad ?: return
        val h = pad.layoutParams?.height ?: return
        val dm = resources.displayMetrics
        prefs.edit()
            .putFloat("kb_height_frac", (h.toFloat() / dm.heightPixels).coerceIn(0.18f, 0.62f))
            .apply()
    }

    private fun resizeDockedBy(dyPx: Float) {
        val pad = dockPad ?: return
        val dm = resources.displayMetrics
        val minH = (180 * dm.density).toInt()
        val maxH = (dm.heightPixels * 0.62f).toInt()
        val lp = pad.layoutParams ?: android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, dockHeightPx()
        )
        lp.height = (lp.height + dyPx).toInt().coerceIn(minH, maxH)
        pad.layoutParams = lp
        try { pad.requestLayout() } catch (ignored: Exception) { }
    }

    override fun onDestroy() {
        serviceDestroyed = true
        imeLog("destroy")
        hideFloating()
        super.onDestroy()
    }

    override fun onStartInput(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        // v1.3.3: remember the target field's placeholder so the
        // pad preview can mirror it while the field is empty
        // (same text the host app shows in its input box).
        hintState = info?.hintText?.toString().orEmpty()
    }

    private fun editorKeyOf(info: android.view.inputmethod.EditorInfo?): String {
        if (info == null) return ""
        // v1.4.0: hintText included — WebView/Flutter fields
        // often share fieldId/fieldName, differing mainly by
        // their placeholder text.
        return info.packageName.orEmpty() + "|" + info.fieldId + "|" +
            info.fieldName.orEmpty() + "|" + info.inputType + "|" +
            info.hintText?.toString().orEmpty()
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        imeRequested = true
        mainHandler.removeCallbacks(delayedHide)
        // v1.3.7: while minimized, input arriving for a NEW
        // field (the user tapped another text box / switched
        // app to type) brings the keyboard back on its own —
        // no need to hunt for the mini button. Same-field
        // restarts compare equal and stay minimized.
        val editorKeyNow = editorKeyOf(info)
        // v1.4.0: a same-field re-tap also restores — but only
        // well after minimizing, so the restart churn right
        // after the minimize (same field, ~100ms) cannot pop
        // the pad back. Tapping the field seconds later means
        // the user wants to type there again.
        val sameFieldRetap = minimized && restarting && editorKeyNow == lastEditorKey &&
            SystemClock.elapsedRealtime() - minimizedAtMs > 2000L
        if (minimized && editorKeyNow.isNotEmpty() && (editorKeyNow != lastEditorKey || sameFieldRetap)) {
            imeLog("auto-restore mini (new field)")
            restoreFromMini()
        }
        if (editorKeyNow.isNotEmpty()) lastEditorKey = editorKeyNow
        // v1.3.2: a heal-caused fresh start (re=false right after
        // our requestShowSelf, attempts>0) must NOT reset the heal
        // chain — that reset defeated the cooldown (user log:
        // "attempt 1 chain=1" every ~700ms forever) and cycled
        // the IME window show/hide indefinitely.
        val wasHealing = finishRestarting && hideReshowAttempts > 0
        finishRestarting = false
        hideReshowAttempts = 0
        if (!restarting && !wasHealing) {
            healChainCount = 0
            // v1.3.9: lastHealAtMs intentionally NOT reset — a
            // fresh field must not make the next heal instant
            // again; the cooldown floor (4s+) spaces heals even
            // across app-driven restart cycles between taps.
            healLatchLogged = false
            detachStamps.clear()
            clearOverlayBlock()
        }
        // v1.3.3: never carry the previous field's text/hint over.
        previewState = ""
        cursorState = -1
        hintState = info?.hintText?.toString().orEmpty()
        imeLog("startInput re=" + restarting + " cls=" + ((info?.inputType ?: 0) and android.view.inputmethod.EditorInfo.TYPE_MASK_CLASS))
        glideOn = prefs.getBoolean("kb_glide", true)
        // v1.4.0: re-read learned data from prefs at every fresh
        // field — the app process may have learned/imported words
        // since this long-lived service cached its maps (and a
        // stale recordWord persist would drop the imported ones).
        KbLearn.invalidateCache()
        learnedState = KbLearn.loadWords(this)
        bigramsState = KbLearn.loadBigrams(this)
        trigramsState = KbLearn.loadTrigrams(this)
        phrasesState = KbLearn.loadPhrases(this)
        snippetsState = KbSnippets.load(this)
        pendingCorr = null
        // v1.10.0: clear the local tracker for the new field
        // (resetTracker below preserves it when the host
        // provides no extracted text).
        curWord = ""; prevWord = ""; prevPrevWord = ""
        recentLearnedWords.clear()
        sentenceStart = true; lastChar = ' '
        refreshPreview()
        resetTracker()
        ensureInputRoot()
        // Numeric/phone/date fields start on the symbols page.
        val initialPage = when (info?.inputType?.and(android.view.inputmethod.EditorInfo.TYPE_MASK_CLASS)) {
            android.view.inputmethod.EditorInfo.TYPE_CLASS_NUMBER,
            android.view.inputmethod.EditorInfo.TYPE_CLASS_PHONE,
            android.view.inputmethod.EditorInfo.TYPE_CLASS_DATETIME -> 1
            else -> 0
        }
        pendingInitialPage = initialPage
        try { dockPad?.resetForInput(initialPage) } catch (ignored: Exception) { }
        try { floatPad?.resetForInput(initialPage) } catch (ignored: Exception) { }
        // v1.2.83: re-apply the height from prefs on every show.
        // The pad used to read it only when created, and this
        // service process lives across shows, so "Ukuran Keyboard"
        // in settings appeared to change nothing.
        try { dockPad?.let { applyDockedHeight(it) } } catch (ignored: Exception) { }
        try {
            val lpNow = floatLp
            val fvNow = floatView
            if (lpNow != null && fvNow != null) {
                val newH = floatHeightPx()
                if (kotlin.math.abs(lpNow.height - newH) > (2 * resources.displayMetrics.density).toInt()) {
                    lpNow.height = newH
                    wm?.updateViewLayout(fvNow, lpNow)
                }
            }
        } catch (ignored: Exception) { }
        wantFloating = useFloating()
        floatAttempts = 0
        if (wantFloating) showFloating()
        if (prefs.getBoolean("kb_hide_physical", false) && hasPhysicalKeyboard()) {
            try { requestHideSelf(0) } catch (ignored: Exception) { }
        }
        pushPadState()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        // finishingInput=false means input is restarting for a new
        // editor: keep the floating pad up (v1.2.92). Hiding it here
        // made the keyboard flash and vanish when apps restart input
        // right after the first show; onWindowShown re-shows it if
        // the system hid the IME window in between.
        finishRestarting = !finishingInput
        if (finishingInput) {
            // v1.2.95: bridge restart churn — many launchers fire
            // finish(true) right around a restart; hiding instantly
            // made the popup flash and vanish ("appeared, then
            // gone"). Hide only if no new input/window-show
            // arrives within 1200ms.
            imeRequested = false
            mainHandler.removeCallbacks(delayedHide)
            mainHandler.postDelayed(delayedHide, 1200)
        } else {
            // v1.2.98: a restart is expected within milliseconds;
            // if it does not arrive (user's log: it never arrived),
            // the bridge nudges IMMS via requestShowSelf instead
            // of hiding the popup. Short first delay = fast heal.
            imeRequested = false
            mainHandler.removeCallbacks(delayedHide)
            mainHandler.postDelayed(delayedHide, 350)
        }
        imeLog("finishInput fin=" + finishingInput)
        super.onFinishInputView(finishingInput)
    }

    // v1.10.0: selection changes (cursor moves, external
    // edits, our own commits in many apps) refresh the mirror
    // and re-aim the tracker/suggestions at the cursor word.
    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (newSelStart >= 0 && newSelStart <= previewState.length) cursorState = newSelStart
        refreshPreview()
        if (!previewFromHost && newSelStart in 0..previewState.length) {
            previewFromHost = true
            cursorState = newSelStart
        }
        resetTracker()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        imeRequested = true
        mainHandler.removeCallbacks(delayedHide)
        finishRestarting = false
        hideReshowAttempts = 0
        floatMissingSinceMs = 0L
        imeLog("windowShown")
        wantFloating = useFloating()
        ensureInputRoot()
        if (wantFloating) showFloating()
        pushPadState()
    }

    override fun onWindowHidden() {
        // v1.2.95: same bridge as onFinishInputView — a hide/show
        // cycle during input restart re-shows via onWindowShown
        // and cancels this; a real dismiss hides after 1200ms.
        imeRequested = false
        imeLog("windowHidden")
        mainHandler.removeCallbacks(delayedHide)
        mainHandler.postDelayed(delayedHide, if (finishRestarting) 350L else 1200L)
        super.onWindowHidden()
    }

    override fun onComputeInsets(outInsets: InputMethodService.Insets) {
        // v1.3.3: with the 2dp dummy root the IME window must
        // report ZERO visible height, otherwise adjustResize /
        // adjustPan host apps still resize/pan by the dummy and
        // by every show/hide cycle — the stuttering shift.
        // The real pad is the separate overlay window.
        if (rootIsDummy) {
            val h = resources.displayMetrics.heightPixels
            outInsets.contentTopInsets = h
            outInsets.visibleTopInsets = h
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_CONTENT
        } else {
            super.onComputeInsets(outInsets)
        }
    }

    /** v1.2.81: tap on the move handle toggles docked <-> floating. */
    private fun toggleFloatMode() {
        val target = !prefs.getBoolean("kb_sys_floating", true)
        // v1.2.95: while overlay permission is granted the popup
        // stays up; a handle tap cannot dock it back (that only
        // brought back the screen-shifting docked pad).
        if (!target && Settings.canDrawOverlays(this)) {
            prefs.edit().putBoolean("kb_sys_floating", true).commit()
            clearOverlayBlock()
            if (floatView == null) showFloating()
            pushPadState()
            return
        }
        prefs.edit().putBoolean("kb_sys_floating", target).commit()
        if (target) {
            if (!rootIsDummy) {
                try {
                    val d = dummyView()
                    createdInputView = d
                    setInputView(d)
                    rootIsDummy = true
                } catch (ignored: Exception) { }
            }
            clearOverlayBlock()
            wantFloating = true
            if (floatView == null) showFloating()
        } else {
            wantFloating = false
            hideFloating()
            try { setInputView(makeDockedRoot()) } catch (ignored: Exception) { }
        }
        pushPadState()
    }

    private fun showFloating() {
        if (floatView != null) return
        if (overlaySessionBlocked) return
        if (minimized) { showMiniOverlay(); return }
        val manager = wm ?: return
        // v1.2.93: the pad is a true overlay popup
        // (TYPE_APPLICATION_OVERLAY), the same window type the
        // floating AI bubble already uses successfully. The token-
        // based TYPE_INPUT_METHOD window (v1.2.91-92) never appeared
        // on the user's device; the 2dp dummy input view stays in
        // the IME window so the target screen never shifts.
        if (!Settings.canDrawOverlays(this)) {
            if (!overlayAsked) {
                overlayAsked = true
                try {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (ignored: Exception) { }
                scheduleFloatRetry()
            } else {
                // Asked before and still denied: keep typing usable
                // via the docked input view, kept stable while
                // permission is missing (v1.2.94 — no dummy/docked
                // root swapping per activation). Once permission is
                // granted, ensureInputRoot swaps to the dummy root
                // and the overlay popup takes over.
                dockedSessionFallback()
            }
            return
        }
        overlayAsked = false
        try {
            val dm = resources.displayMetrics
            val fullW = (dm.widthPixels - 16 * dm.density).toInt().coerceAtLeast(1)
            val oneHandMode = prefs.getInt("kb_onehand", 0)
            val widthPx = floatWidthPx()
            val heightPx = floatHeightPx()
            val view = makePad()
            val lp = WindowManager.LayoutParams(
                widthPx, heightPx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or when (oneHandMode) {
                    1 -> Gravity.START
                    2 -> Gravity.END
                    else -> Gravity.CENTER_HORIZONTAL
                }
                x = (prefs.getFloat("kb_ime_off_x", 0f) * dm.density).toInt()
                // v1.3.8: nav-bar baseline so the window bottom
                // rests above the navigation bar; stored offsets
                // stay drag-relative (persist subtracts it back).
                y = storedYOffsetPx() + navigationBarHeightPx()
            }
            manager.addView(view, lp)
            floatView = view
            floatPad = view
            floatLp = lp
            floatTargetX = lp.x
            floatTargetY = lp.y
            floatTargetReady = true
            // v1.2.94: if the system/OEM removes the overlay window
            // underneath us, notice and re-add it instead of leaving
            // a stale floatView that blocks every future show
            // ("appeared, then gone for good"). Intentional hides
            // null floatView before removeView (and clear
            // wantFloating / set serviceDestroyed), so they never
            // trigger a resurrect.
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { }
                override fun onViewDetachedFromWindow(v: View) {
                    if (!serviceDestroyed && wantFloating && floatView === v) {
                        floatView = null
                        floatPad = null
                        floatLp = null
                        if (finishRestarting) {
                            // v1.3.1: the IME window is hidden by a
                            // restart cycle and the system/OEM
                            // removed our overlay surface. Do NOT
                            // re-add now — fighting the removal
                            // every ~100ms strobed the whole screen
                            // black in every app (user recordings).
                            // The popup returns via showFloating on
                            // the next windowShown/startInput.
                            imeLog("detachListener suppressed (restarting)")
                        } else {
                            // v1.3.9: detach-storm guard. An OEM
                            // that keeps removing the surface turns
                            // 100ms remove/re-add retries into a
                            // strobe. After 4 detaches within 10s,
                            // space re-adds 1.5s apart instead.
                            val nowD = SystemClock.elapsedRealtime()
                            while (detachStamps.isNotEmpty() && nowD - detachStamps.first() > 10_000L) detachStamps.removeFirst()
                            detachStamps.addLast(nowD)
                            if (detachStamps.size >= 4) {
                                imeLog("detach storm muted x" + detachStamps.size)
                                mainHandler.removeCallbacks(floatRetry)
                                mainHandler.postDelayed(floatRetry, 1500)
                            } else {
                                imeLog("detachListener readd")
                                scheduleFloatRetry()
                            }
                        }
                    }
                }
            })
            view.setFloatingChrome(true)
            mainHandler.removeCallbacks(floatWatchdog)
            mainHandler.postDelayed(floatWatchdog, 800)
            try { view.resetForInput(pendingInitialPage) } catch (ignored: Exception) { }
            floatAttempts = 0
            floatMissingSinceMs = 0L
            imeLog("showFloating OK")
            pushPadState()
        } catch (e: Exception) {
            imeLog("showFloating EX " + e.javaClass.simpleName)
            scheduleFloatRetry()
        }
    }

    private fun scheduleFloatRetry() {
        if (!wantFloating || floatView != null) return
        if (floatAttempts >= 30) {
            // Last resort for this session: a usable docked pad
            // instead of an invisible keyboard (30 x 100ms tries
            // is enough; longer only delays typing in apps where
            // the OEM blocks the popup).
            blockOverlayForSession("addView retry exhausted")
            return
        }
        floatAttempts++
        mainHandler.removeCallbacks(floatRetry)
        mainHandler.postDelayed(floatRetry, 100)
    }

    private fun dockedSessionFallback() {
        imeLog("dockedFallback")
        wantFloating = false
        if (floatView != null) return
        if (!rootIsDummy) {
            // Docked root already showing for this session.
            pushPadState()
            return
        }
        try { setInputView(makeDockedRoot()) } catch (ignored: Exception) { }
        pushPadState()
    }

    // v1.3.4: minimized state — the pad collapses to a small
    // floating keyboard-glyph button (tap restores, drag moves
    // it). The 2dp dummy IME window stays shown throughout, so
    // the input connection survives minimizing.
    // v1.11.1: mini button sizes — normal 28dp (smaller than
    // the old 36dp), idle 20dp after 4s without touching it.
    // Touching it (down) restores the normal size at once.
    private fun applyMiniSize(normal: Boolean) {
        val v = miniView as? android.widget.TextView ?: return
        val lp = miniLp ?: return
        if (normal && !miniIdleShrunk) return
        if (!normal && miniIdleShrunk) return
        val sz = ((if (normal) 28 else 20) * density()).toInt().coerceAtLeast(1)
        lp.width = sz
        lp.height = sz
        v.textSize = if (normal) 14f else 10f
        v.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = sz / 2f
            setColor(android.graphics.Color.argb(if (normal) 225 else 165, 0, 0, 0))
            setStroke(
                ((if (normal) 1.5f else 1f) * density()).toInt().coerceAtLeast(1),
                android.graphics.Color.argb(160, 255, 255, 255)
            )
        }
        miniIdleShrunk = !normal
        try { wm?.updateViewLayout(v, lp) } catch (e: Exception) { }
    }

    private fun scheduleMiniIdle() {
        mainHandler.removeCallbacks(miniIdleRunnable)
        mainHandler.postDelayed(miniIdleRunnable, 4000L)
    }

    private fun cancelMiniIdle() {
        mainHandler.removeCallbacks(miniIdleRunnable)
    }

    private fun showMiniOverlay() {
        if (miniView != null || !minimized) return
        val manager = wm ?: return
        if (!Settings.canDrawOverlays(this)) return
        try {
            val dm = resources.displayMetrics
            // v1.3.7: 36dp (agent-bubble size). v1.11.1:
            // smaller — 28dp normal, shrinking to 20dp idle.
            val sizePx = (28 * dm.density).toInt().coerceAtLeast(1)
            val tv = android.widget.TextView(this).apply {
                text = "⌨"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(android.graphics.Color.WHITE)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = sizePx / 2f
                    setColor(android.graphics.Color.argb(225, 0, 0, 0))
                    setStroke((1.5f * dm.density).toInt().coerceAtLeast(1), android.graphics.Color.argb(160, 255, 255, 255))
                }
            }
            val lp = WindowManager.LayoutParams(
                sizePx, sizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                // v1.7.0: the mini button's default spot is the
                // right side of the screen (a stored 0 offset
                // means it was never dragged from center).
                x = if (prefs.getFloat("kb_ime_off_x", 0f) == 0f) {
                    (dm.widthPixels * 0.40f).toInt()
                } else {
                    (prefs.getFloat("kb_ime_off_x", 0f) * dm.density).toInt()
                }
                // v1.3.8: nav-bar baseline so the window bottom
                // rests above the navigation bar; stored offsets
                // stay drag-relative (persist subtracts it back).
                y = storedYOffsetPx() + navigationBarHeightPx()
            }
            tv.setOnTouchListener(object : View.OnTouchListener {
                private var downRawX = 0f
                private var downRawY = 0f
                private var lastRawX = 0f
                private var lastRawY = 0f
                private var draggingMini = false
                override fun onTouch(v: View, ev: android.view.MotionEvent): Boolean {
                    val slop = android.view.ViewConfiguration.get(this@LightKeyboardService).scaledTouchSlop.toFloat()
                    return when (ev.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            downRawX = ev.rawX; downRawY = ev.rawY
                            lastRawX = ev.rawX; lastRawY = ev.rawY
                            draggingMini = false
                            // v1.11.1: touching an idle-shrunk
                            // mini button expands it immediately.
                            cancelMiniIdle()
                            if (miniIdleShrunk) applyMiniSize(true)
                            true
                        }
                        android.view.MotionEvent.ACTION_MOVE -> {
                            if (!draggingMini && kotlin.math.hypot((ev.rawX - downRawX).toDouble(), (ev.rawY - downRawY).toDouble()) > slop) draggingMini = true
                            if (draggingMini) moveMiniBy(ev.rawX - lastRawX, ev.rawY - lastRawY)
                            lastRawX = ev.rawX; lastRawY = ev.rawY
                            true
                        }
                        android.view.MotionEvent.ACTION_UP -> {
                            if (draggingMini) {
                                persistMiniOffset()
                                // v1.11.1: idle clock restarts
                                // after a drag ends.
                                scheduleMiniIdle()
                            } else restoreFromMini()
                            true
                        }
                        else -> true
                    }
                }
            })
            tv.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { }
                override fun onViewDetachedFromWindow(v: View) {
                    if (!serviceDestroyed && minimized && miniView === v) {
                        miniView = null
                        miniLp = null
                        cancelMiniIdle()
                        miniIdleShrunk = false
                        miniDetaches++
                        imeLog("mini detached x" + miniDetaches)
                        if (miniDetaches <= 3 && imeRequested && !finishRestarting) {
                            // v1.4.0: escalating re-add delays
                            // instead of a fixed 300ms (OEM that
                            // keeps removing the mini surface).
                            val miniDelay = when (miniDetaches) {
                                1 -> 300L
                                2 -> 800L
                                else -> 1500L
                            }
                            mainHandler.postDelayed({ if (minimized && miniView == null) showMiniOverlay() }, miniDelay)
                        }
                    }
                }
            })
            manager.addView(tv, lp)
            miniView = tv
            miniLp = lp
            miniIdleShrunk = false
            scheduleMiniIdle()
            imeLog("mini shown")
        } catch (e: Exception) {
            imeLog("mini EX " + e.javaClass.simpleName)
            minimized = false
        }
    }

    private fun hideMiniOverlay() {
        val v = miniView ?: return
        miniView = null
        miniLp = null
        cancelMiniIdle()
        miniIdleShrunk = false
        miniTargetReady = false
        try { wm?.removeView(v) } catch (e: Exception) { }
    }

    private fun moveMiniBy(dxPx: Float, dyPx: Float) {
        val lp = miniLp ?: return
        val v = miniView ?: return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels * 0.40f).toInt()
        val maxY = (dm.heightPixels * 0.80f).toInt()
        if (!miniTargetReady) {
            miniTargetX = lp.x
            miniTargetY = lp.y
            miniTargetReady = true
        }
        miniTargetX = (miniTargetX + dxPx.toInt()).coerceIn(-maxX, maxX)
        miniTargetY = (miniTargetY - dyPx.toInt()).coerceIn(navigationBarHeightPx(), maxY)
        if (!miniMoveQueued) {
            miniMoveQueued = true
            v.postOnAnimation(miniMoveStep)
        }
    }

    private fun persistMiniOffset() {
        val lp = miniLp ?: return
        // Snap to the drag target (see persistFloatOffset).
        if (miniTargetReady) {
            lp.x = miniTargetX
            lp.y = miniTargetY
            val v = miniView
            if (v != null) try { wm?.updateViewLayout(v, lp) } catch (e: Exception) { }
        }
        val d = density()
        prefs.edit()
            .putFloat("kb_ime_off_x", lp.x / d)
            .putFloat("kb_ime_off_y", (lp.y - navigationBarHeightPx()) / d)
            .apply()
    }

    private fun minimizeFloating() {
        if (floatView == null) return
        persistFloatOffset()
        hideFloating()
        minimized = true
        minimizedAtMs = SystemClock.elapsedRealtime()
        imeLog("minimized -> mini button")
        showMiniOverlay()
    }

    private fun restoreFromMini() {
        minimized = false
        hideMiniOverlay()
        miniDetaches = 0
        wantFloating = useFloating()
        if (floatView == null) showFloating()
        pushPadState()
    }

    private fun hideFloating() {
        floatAttempts = 0
        floatMissingSinceMs = 0L
        floatTargetReady = false
        floatMoveQueued = false
        minimized = false
        hideMiniOverlay()
        mainHandler.removeCallbacks(floatRetry)
        mainHandler.removeCallbacks(floatWatchdog)
        releaseRecognizer()
        val view = floatView ?: return
        floatView = null
        floatPad = null
        floatLp = null
        try { wm?.removeView(view) } catch (e: Exception) { }
    }

    private fun moveFloatBy(dxPx: Float, dyPx: Float) {
        val lp = floatLp ?: return
        val view = floatView ?: return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels * 0.10f).toInt()
        val maxY = (dm.heightPixels * 0.55f).toInt()
        if (!floatTargetReady) {
            floatTargetX = lp.x
            floatTargetY = lp.y
            floatTargetReady = true
        }
        floatTargetX = (floatTargetX + dxPx.toInt()).coerceIn(-maxX, maxX)
        floatTargetY = (floatTargetY - dyPx.toInt()).coerceIn(navigationBarHeightPx(), maxY)
        if (!floatMoveQueued) {
            floatMoveQueued = true
            view.postOnAnimation(floatMoveStep)
        }
    }

    private fun persistFloatOffset() {
        val lp = floatLp ?: return
        // Snap to the drag target so the final position lands
        // exactly where the finger ended (the frame-stepped
        // animation may still be catching up on drag end).
        if (floatTargetReady) {
            lp.x = floatTargetX
            lp.y = floatTargetY
            val fv = floatView
            if (fv != null) try { wm?.updateViewLayout(fv, lp) } catch (e: Exception) { }
        }
        val d = density()
        prefs.edit()
            .putFloat("kb_ime_off_x", lp.x / d)
            .putFloat("kb_ime_off_y", (lp.y - navigationBarHeightPx()) / d)
            .apply()
    }

    // ---- preview / suggestions / voice ----

    private fun refreshPreview() {
        try {
            val ic = currentInputConnection
            if (ic != null) {
                val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
                val et = ic.getExtractedText(req, 0)
                // v1.3.3: trust the extracted text even when
                // empty (field cleared) — stale text from the
                // previous field used to linger in the preview.
                if (et != null) {
                    previewState = et.text?.toString() ?: ""
                    cursorState = et.selectionStart
                    previewFromHost = true
                } else {
                    // v1.10.0: mark the mirrored text stale —
                    // suggestion/tracker logic then falls back
                    // to the local tracker instead of computing
                    // suggestions from a frozen old text (the
                    // "only next-word suggestions" bug).
                    previewFromHost = false
                }
            }
        } catch (e: Exception) { }
        pushPadState()
    }

    private fun scheduleRefresh() {
        mainHandler.postDelayed({ refreshPreview() }, 150)
    }

    private fun replaceSuggestion(word: String) {
        val ic = currentInputConnection ?: return
        // v1.10.0: replace the word at the cursor (both sides
        // of it when the cursor sits inside a word).
        val hostPartial = if (previewFromHost) KbSuggest.currentPartialAtCursor(previewState, cursorState) else ""
        val partial = if (curWord.isNotEmpty()) curWord else hostPartial
        val afterLen = if (previewFromHost && cursorState in 0..previewState.length) {
            previewState.substring(cursorState).takeWhile { it.isLetter() }.length
        } else 0
        // v1.3.6: a next-word suggestion inserted at a sentence
        // start is capitalized like typed text would be.
        val outWord = if (partial.isEmpty() && sentenceStartAtCursor(ic)) {
            word.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercaseChar() else c }
        } else word
        try {
            if (partial.isNotEmpty() || afterLen > 0) ic.deleteSurroundingText(partial.length, afterLen)
            val addSpace = prefs.getBoolean("kb_sugg_space", true)
            ic.commitText(if (addSpace) outWord + " " else outWord, 1)
            if (addSpace) {
                curWord = ""
            } else {
                curWord = word.lowercase()
            }
            // v1.3.4: a tapped suggestion is always learned,
            // even when "space after suggestion" is off.
            learnWord(outWord)
        } catch (e: Exception) { }
        scheduleRefresh()
    }

    // ---- word learning / tracking (v1.2.66) ----

    // v1.3.6: is the cursor at a sentence start in the HOST
    // field right now (ignoring stripChars chars before it)?
    // Asks the extracted text directly — the local tracker
    // drifted in apps whose extracted text lags, which made
    // auto-capitalization feel random. Falls back to the
    // tracker when the host provides no extracted text.
    private fun sentenceStartAtCursor(ic: android.view.inputmethod.InputConnection?, stripChars: Int = 0): Boolean {
        if (ic != null) {
            try {
                val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
                val et = ic.getExtractedText(req, 0)
                if (et != null && et.text != null) {
                    var i = (et.selectionStart - stripChars).coerceIn(0, et.text.length)
                    var guard = 0
                    while (i > 0 && et.text[i - 1] == ' ' && guard < 64) { i--; guard++ }
                    if (i == 0) return true
                    val c = et.text[i - 1]
                    return c == '.' || c == '!' || c == '?' || c == '\n'
                }
            } catch (e: Exception) { }
        }
        return sentenceStart
    }

    private fun resetTracker() {
        // v1.10.0: without fresh host text the local tracker
        // (maintained by typeInsert/backspace) is authoritative
        // — rebuilding it from stale mirrored text overwrote
        // the word being typed.
        if (!previewFromHost) return
        // v1.10.0: track the word AT the cursor, not the last
        // word of the whole field.
        val beforeCursor = KbSuggest.textBeforeCursor(previewState, cursorState)
        curWord = KbSuggest.currentPartial(beforeCursor)
        val toks = beforeCursor.trim().split(Regex("\\s+"))
            .filter { it.any { c -> c.isLetter() } }
            .map { it.filter { c -> c.isLetter() }.lowercase() }
        val completed = if (curWord.isEmpty()) toks else toks.dropLast(1)
        prevWord = completed.lastOrNull() ?: ""
        prevPrevWord = completed.getOrNull(completed.size - 2) ?: ""
        val before = beforeCursor.dropLast(curWord.length)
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
        // v1.11.0: learn frequent phrases from the word stream.
        val normWord = word.filter { it.isLetter() }
        if (normWord.length >= 2) {
            recentLearnedWords.add(normWord)
            KbLearn.recordPhrasesEndingAt(this, recentLearnedWords.toList())
            while (recentLearnedWords.size > 6) recentLearnedWords.removeAt(0)
        }
        prevPrevWord = prevWord
        prevWord = word
        learnedState = KbLearn.loadWords(this)
        bigramsState = KbLearn.loadBigrams(this)
        trigramsState = KbLearn.loadTrigrams(this)
        phrasesState = KbLearn.loadPhrases(this)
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
        // v1.3.6: autocorrect respects capitalization — a
        // correction at a sentence start is capitalized too.
        val outCorr = if (sentenceStartAtCursor(ic, pendingCorrLen + 1)) {
            corr.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercaseChar() else c }
        } else corr
        try {
            ic.deleteSurroundingText(pendingCorrLen + 1, 0)
            ic.commitText(outCorr + " ", 1)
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
                // v1.2.81: optional "space accepts the correction"
                // (Unexpected Keyboard's autocomplete-with-space).
                if (prefs.getBoolean("kb_autocomplete_space", false) && pendingCorr != null) {
                    acceptCorrection()
                    return
                }
                // Safe autocorrect (v1.2.68): never rewrite silently —
                // offer the correction as a suggestion chip instead.
                pendingCorr = null
                val word = curWord
                if (word.isNotEmpty()) {
                    var autoCorr: String? = null
                    if (prefs.getBoolean("kb_autocorrect", true) && word.length >= 4) {
                        val corr = KbSuggest.autocorrect(word, learnedState)
                        if (corr != null) {
                            pendingCorr = corr
                            pendingCorrLen = word.length
                        }
                        // v1.5.0: optional silent auto-correct —
                        // confident corrections (unique candidate,
                        // same first letter) are applied right away
                        // instead of waiting for a chip tap. The
                        // typed word goes on the undo stack (↩ key
                        // restores it); the correction is learned.
                        if (prefs.getBoolean("kb_autocorrect_auto", true)) {
                            autoCorr = KbSuggest.autocorrectAuto(word, learnedState)
                        }
                    }
                    if (autoCorr != null) {
                        val icAuto = currentInputConnection
                        var applied = false
                        if (icAuto != null) {
                            try {
                                var outCorr = autoCorr
                                if (sentenceStartAtCursor(icAuto, word.length)) {
                                    outCorr = outCorr.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercaseChar() else c }
                                }
                                if (icAuto.deleteSurroundingText(word.length, 0)) {
                                    imeUndoStack.add(ImeUndo(1, word, outCorr.length + 1))
                                    while (imeUndoStack.size > 20) imeUndoStack.removeAt(0)
                                    icAuto.commitText(outCorr + " ", 1)
                                    applied = true
                                }
                            } catch (e: Exception) { }
                        }
                        if (applied) {
                            learnWord(autoCorr)
                            pendingCorr = null
                            pendingCorrLen = 0
                            sentenceStart = false
                            lastChar = ' '
                            curWord = ""
                            return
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
                if (prefs.getBoolean("kb_autocap", true) && sentenceStartAtCursor(currentInputConnection)) {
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
                    text[0].isLetter() && text[0].isLowerCase() && sentenceStartAtCursor(currentInputConnection)
                ) {
                    ins = text.uppercase()
                }
                // v1.11.0: silent autocorrect also fires when
                // punctuation ends the word (previously the
                // typo was learned as-is and nothing corrected).
                if (text.length == 1 && text[0] in ".!?,;:" && curWord.length >= 4 &&
                    prefs.getBoolean("kb_autocorrect", true) &&
                    prefs.getBoolean("kb_autocorrect_auto", true)) {
                    val punctAuto = KbSuggest.autocorrectAuto(curWord, learnedState)
                    if (punctAuto != null) {
                        val icP = currentInputConnection
                        var appliedP = false
                        if (icP != null) {
                            try {
                                var outP = punctAuto
                                if (sentenceStartAtCursor(icP, curWord.length)) {
                                    outP = outP.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercaseChar() else c }
                                }
                                if (icP.deleteSurroundingText(curWord.length, 0)) {
                                    imeUndoStack.add(ImeUndo(1, curWord, outP.length + 1))
                                    while (imeUndoStack.size > 20) imeUndoStack.removeAt(0)
                                    icP.commitText(outP + text, 1)
                                    appliedP = true
                                }
                            } catch (e: Exception) { }
                        }
                        if (appliedP) {
                            learnWord(punctAuto)
                            curWord = ""
                            lastChar = text[0]
                            sentenceStart = text[0] in ".!?"
                            scheduleRefresh()
                            return
                        }
                    }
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
        voiceContinuousWanted = false
        try { recognizer?.stopListening() } catch (e: Exception) { }
        try { recognizer?.destroy() } catch (e: Exception) { }
        recognizer = null
    }

    private fun toggleVoice() {
        if (voiceState || voiceContinuousWanted) {
            // v1.8.0: tapping the mic while continuous mode is
            // between segments also stops it.
            voiceContinuousWanted = false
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
        voiceContinuousWanted = prefs.getBoolean("kb_voice_continuous", true)
        voiceRetryCount = 0
        startListeningOnce()
    }

    private fun startListeningOnce() {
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
                    // v1.8.0: continuous dictation retries
                    // transient errors (pause timeouts etc.) a
                    // few times instead of stopping outright.
                    val retryable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_AUDIO ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    if (voiceContinuousWanted &&
                        prefs.getBoolean("kb_voice_continuous", true) &&
                        retryable && voiceRetryCount < 5 && !serviceDestroyed) {
                        voiceRetryCount++
                        mainHandler.postDelayed({
                            if (voiceContinuousWanted && !voiceState) startListeningOnce()
                        }, 600)
                    } else {
                        voiceContinuousWanted = false
                    }
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    voiceState = false
                    if (text.isNotBlank()) {
                        // v1.8.0: whole-segment spoken commands
                        // ("hapus kata terakhir", "kirim", ...)
                        // act instead of being inserted as text.
                        if (!execVoiceCommand(text)) {
                            typeInsert(KbSuggest.applySpokenPunctuation(text) + " ")
                        }
                    }
                    scheduleRefresh()
                    maybeRestartContinuous()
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

    // v1.8.0: after each dictated segment, listen again when
    // continuous dictation is on — the user keeps speaking
    // after a pause without tapping the mic again.
    private fun maybeRestartContinuous() {
        if (!voiceContinuousWanted || serviceDestroyed) return
        if (!prefs.getBoolean("kb_voice_continuous", true)) return
        if (currentInputConnection == null) return
        voiceRetryCount = 0
        mainHandler.postDelayed({
            if (voiceContinuousWanted && !voiceState && !serviceDestroyed) {
                startListeningOnce()
            }
        }, 300)
    }

    // v1.8.0: whole-segment voice commands. Returns true when
    // the segment was a command (executed, not inserted).
    private fun execVoiceCommand(raw: String): Boolean {
        val cmd = raw.trim().lowercase().trimEnd('.', '!', '?', ',').trim()
        val ic = currentInputConnection ?: return false
        return when (cmd) {
            "hapus kata terakhir", "hapus kata sebelumnya", "hapus kata",
            "delete last word", "delete previous word" -> {
                deleteBeforeCursorVoice(ic, mode = 0)
            }
            "hapus baris", "delete line" -> {
                deleteBeforeCursorVoice(ic, mode = 1)
            }
            // v1.8.1: sentence / whole-field deletion.
            "hapus kalimat", "delete sentence" -> {
                deleteBeforeCursorVoice(ic, mode = 2)
            }
            "hapus semua", "hapus teks", "clear all", "delete all" -> {
                clearFieldVoice(ic)
            }
            // v1.8.1: copy selection (or word before cursor).
            "salin", "salin kata", "copy", "copy word" -> {
                copySelectionOrWordVoice(ic)
                true
            }
            // v1.8.1: select everything in the field.
            "pilih semua", "select all" -> {
                try { ic.performContextMenuAction(android.R.id.selectAll) } catch (e: Exception) { }
                true
            }
            // v1.8.1: paste / undo by voice.
            "tempel", "paste" -> {
                pasteClipboard()
                true
            }
            "urungkan", "undo" -> {
                imeUndo()
                true
            }
            "kirim", "kirim pesan", "send", "send message" -> {
                sendEnterExplicit()
                true
            }
            else -> false
        }
    }

    // v1.8.1: "salin" — copies the host selection if there is
    // one, else the word right before the cursor, into the
    // clipboard and the clipboard history.
    private fun copySelectionOrWordVoice(ic: android.view.inputmethod.InputConnection) {
        try {
            val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
            val et = ic.getExtractedText(req, 0) ?: return
            val text = et.text ?: return
            val s = et.selectionStart.coerceIn(0, text.length)
            val e = et.selectionEnd.coerceIn(s, text.length)
            var toCopy = if (e > s) text.substring(s, e) else ""
            if (toCopy.isEmpty()) {
                var i = s
                while (i > 0 && text[i - 1] == ' ') i--
                val we = i
                while (i > 0 && text[i - 1].isLetterOrDigit()) i--
                if (i < we) toCopy = text.substring(i, we)
            }
            if (toCopy.isEmpty()) return
            val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("LightOS", toCopy))
            KbClip.record(this, toCopy)
        } catch (e: Exception) { }
    }

    // v1.8.1: "hapus semua" — clears the whole field text;
    // the full text goes on the undo stack first.
    private fun clearFieldVoice(ic: android.view.inputmethod.InputConnection): Boolean {
        var whole = ""
        try {
            val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
            val et = ic.getExtractedText(req, 0) ?: return false
            val text = et.text ?: return false
            val len = text.length
            val selStart = et.selectionStart.coerceIn(0, len)
            val selEnd = et.selectionEnd.coerceIn(selStart, len)
            if (len == 0) return true
            whole = text.toString()
            if (selEnd > selStart) {
                try { ic.setSelection(selStart, selStart) } catch (e: Exception) { }
            }
            if (!ic.deleteSurroundingText(selStart, len - selStart)) return false
        } catch (e: Exception) { return false }
        if (whole.isNotEmpty()) {
            imeUndoStack.add(ImeUndo(0, whole, 0))
            while (imeUndoStack.size > 20) imeUndoStack.removeAt(0)
        }
        refreshPreview()
        mainHandler.postDelayed({ resetTracker() }, 80)
        scheduleRefresh()
        return true
    }

    // Deletes the word (or current-line start) before the host
    // cursor, from the extracted text; the deleted text goes
    // on the undo stack so the undo key can restore it.
    private fun deleteBeforeCursorVoice(
        ic: android.view.inputmethod.InputConnection,
        mode: Int
    ): Boolean {
        var deleted = ""
        try {
            val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
            val et = ic.getExtractedText(req, 0) ?: return false
            val text = et.text ?: return false
            val end = et.selectionStart.coerceIn(0, text.length)
            var i = end
            when (mode) {
                1 -> while (i > 0 && text[i - 1] != '\n') i--
                2 -> while (i > 0 && text[i - 1] !in ".!?\n") i--
                else -> {
                    while (i > 0 && text[i - 1] == ' ') i--
                    while (i > 0 && text[i - 1].isLetterOrDigit()) i--
                }
            }
            if (i >= end) return true
            deleted = text.substring(i, end)
            if (!ic.deleteSurroundingText(end - i, 0)) return false
        } catch (e: Exception) { return false }
        if (deleted.isNotEmpty()) {
            imeUndoStack.add(ImeUndo(0, deleted, 0))
            while (imeUndoStack.size > 20) imeUndoStack.removeAt(0)
        }
        refreshPreview()
        mainHandler.postDelayed({ resetTracker() }, 80)
        scheduleRefresh()
        return true
    }

    // ---- input actions ----

    private fun commitText(text: String) {
        val ic = currentInputConnection
        if (ic == null) {
            // v1.3.2 diagnostic: typing while no connection is
            // bound (restart-cycle hidden periods), throttled.
            connNullCount++
            if (connNullCount % 20 == 1) imeLog("commitNull x" + connNullCount + " finRestart=" + finishRestarting)
        } else {
            try { ic.commitText(text, 1) } catch (e: Exception) { }
        }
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
        // v1.3.6: Enter finishes the current word (learned even
        // when it submits), inserts a LINE BREAK in multi-line
        // fields (chat boxes), and only performs the editor
        // action (send/search) in single-line fields.
        if (curWord.length >= 2) learnWord(curWord)
        curWord = ""
        pendingCorr = null
        pendingCorrLen = 0
        try {
            val info = currentInputEditorInfo
            val multiline = info != null &&
                (info.inputType and android.view.inputmethod.EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0
            if (!multiline && prefs.getBoolean("kb_enter_send", true)) {
                val actionId = info?.actionId ?: 0
                if (!(actionId != 0 && ic.performEditorAction(actionId))) {
                    sendEnterKey(ic)
                }
            } else if (!ic.commitText("\n", 1)) {
                val actionId = info?.actionId ?: 0
                if (!(actionId != 0 && ic.performEditorAction(actionId))) {
                    sendEnterKey(ic)
                }
            }
            sentenceStart = true
            lastChar = '\n'
        } catch (e: Exception) { }
        // v1.3.9: Enter restarts the preview cursor at the new
        // line immediately (solid blink phase via the state
        // push), instead of leaving the pre-Enter text/cursor
        // on screen until the delayed refresh lands. The
        // delayed refresh still runs to catch async host
        // updates (field cleared by a send action, etc.).
        refreshPreview()
        mainHandler.postDelayed({ resetTracker() }, 80)
        scheduleRefresh()
    }

    // v1.7.0: swipe-right on the Enter key = send/submit,
    // explicitly, even in multi-line fields where plain Enter
    // inserts a line break. Chat apps usually bind an editor
    // action (ACTION_SEND) or treat KEYCODE_ENTER as send.
    private fun sendEnterExplicit() {
        if (curWord.length >= 2) learnWord(curWord)
        curWord = ""
        pendingCorr = null
        pendingCorrLen = 0
        val ic = currentInputConnection ?: return
        try {
            val actionId = currentInputEditorInfo?.actionId ?: 0
            if (!(actionId != 0 && ic.performEditorAction(actionId))) {
                sendEnterKey(ic)
            }
        } catch (e: Exception) { }
        refreshPreview()
        mainHandler.postDelayed({ resetTracker() }, 80)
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

    /** Cursor up/down a line (v1.2.87, arrows-cluster key). */
    private fun moveCursorLine(dir: Int) {
        val ic = currentInputConnection ?: return
        try {
            val req = ExtractedTextRequest().apply {
                token = (SystemClock.uptimeMillis() % 100000).toInt()
            }
            val et = ic.getExtractedText(req, 0) ?: return
            val text = et.text.toString()
            val cur = et.selectionStart.coerceIn(0, text.length)
            val lineStart = if (cur <= 0) 0 else {
                val i = text.lastIndexOf('\n', cur - 1)
                if (i < 0) 0 else i + 1
            }
            val col = cur - lineStart
            val target = if (dir < 0) {
                if (lineStart == 0) 0 else {
                    val prevEnd = lineStart - 1
                    val prevStart = if (prevEnd <= 0) 0 else {
                        val i = text.lastIndexOf('\n', prevEnd - 1)
                        if (i < 0) 0 else i + 1
                    }
                    (prevStart + col).coerceAtMost(prevEnd)
                }
            } else {
                val lineEndIdx = text.indexOf('\n', cur)
                val lineEnd = if (lineEndIdx < 0) text.length else lineEndIdx
                if (lineEnd >= text.length) text.length else {
                    val nextStart = lineEnd + 1
                    val nextEndIdx = text.indexOf('\n', nextStart)
                    val nextEnd = if (nextEndIdx < 0) text.length else nextEndIdx
                    (nextStart + col).coerceAtMost(nextEnd)
                }
            }
            ic.setSelection(et.startOffset + target, et.startOffset + target)
        } catch (e: Exception) { }
        mainHandler.postDelayed({ refreshPreview(); resetTracker() }, 200)
    }

    private fun sendKeyCode(code: Int, meta: Int = 0) {
        val ic = currentInputConnection ?: return
        try {
            val now = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
        } catch (e: Exception) { }
    }

    private fun contextMenuAction(id: Int, fallback: () -> Unit) {
        val ic = currentInputConnection ?: return
        try {
            if (!ic.performContextMenuAction(id)) fallback()
        } catch (e: Exception) {
            fallback()
        }
    }

    private fun afterEditDelayed() {
        mainHandler.postDelayed({ refreshPreview(); resetTracker() }, 200)
    }

    private fun extractedSelection(): Pair<String, Int>? {
        val ic = currentInputConnection ?: return null
        return try {
            val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
            val et = ic.getExtractedText(req, 0) ?: return null
            et.text.toString() to et.selectionStart.coerceIn(0, et.text.length)
        } catch (e: Exception) { null }
    }

    private fun deleteForwardChars(n: Int) {
        try { currentInputConnection?.deleteSurroundingText(0, n) } catch (e: Exception) { }
        afterEditDelayed()
    }

    private fun deleteWordBack() {
        val (text, cur) = extractedSelection() ?: return
        var i = cur
        while (i > 0 && !(text[i - 1].isLetterOrDigit() || text[i - 1] == '_')) i--
        while (i > 0 && (text[i - 1].isLetterOrDigit() || text[i - 1] == '_')) i--
        if (cur - i > 0) {
            try { currentInputConnection?.deleteSurroundingText(cur - i, 0) } catch (e: Exception) { }
            afterEditDelayed()
        }
    }

    private fun deleteWordForward() {
        val (text, cur) = extractedSelection() ?: return
        var i = cur
        while (i < text.length && !(text[i].isLetterOrDigit() || text[i] == '_')) i++
        while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_')) i++
        if (i - cur > 0) {
            try { currentInputConnection?.deleteSurroundingText(0, i - cur) } catch (e: Exception) { }
            afterEditDelayed()
        }
    }

    private fun cycleLayout(dir: Int) {
        try {
            val styles = intArrayOf(KbLayout.LAYOUT_CUSTOM, KbLayout.LAYOUT_US, KbLayout.LAYOUT_GB)
            val cur = prefs.getInt("kb_layout", KbLayout.LAYOUT_CUSTOM)
            var idx = styles.indexOf(cur); if (idx < 0) idx = 0
            val next = styles[((idx + dir) % styles.size + styles.size) % styles.size]
            prefs.edit().putInt("kb_layout", next).commit()
        } catch (e: Exception) { }
    }

    private fun openLightOS() {
        try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent != null) startActivity(intent)
        } catch (e: Exception) { }
    }

    private fun selectAllText() {
        val ic = currentInputConnection ?: return
        try {
            if (!ic.performContextMenuAction(android.R.id.selectAll)) {
                val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
                val et = ic.getExtractedText(req, 0)
                if (et != null && et.text != null) {
                    ic.setSelection(et.startOffset, et.startOffset + et.text.length)
                }
            }
        } catch (e: Exception) { }
    }

    private fun detachDockedToFloat(accDy: Float) {
        try {
            // v1.2.94: without overlay permission the popup cannot
            // detach; stay docked instead of swapping roots mid-drag.
            if (!Settings.canDrawOverlays(this)) return
            prefs.edit().putBoolean("kb_sys_floating", true).commit()
            if (!rootIsDummy) {
                try {
                    val d = dummyView()
                    createdInputView = d
                    setInputView(d)
                    rootIsDummy = true
                } catch (ignored: Exception) { }
            }
            clearOverlayBlock()
            wantFloating = true
            if (floatView == null) showFloating()
            if (floatLp != null && floatView != null) moveFloatBy(0f, accDy)
        } catch (ignored: Exception) { }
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

    // ---- IME pad (plain Views, v1.2.81) ----

    private fun makePad(): ImeKeyboardView {
        val pad = ImeKeyboardView(this)
        pad.host = object : ImePadHost {
            override fun onInsert(text: String) = typeInsert(text)
            override fun onBackspace() = doBackspace()
            override fun onEnter() = doEnter()
            override fun onSendEnter() = sendEnterExplicit()
            override fun onPaste() = pasteClipboard()
            override fun onVoiceToggle() = toggleVoice()
            override fun onUndo() = imeUndo()
            override fun onSuggestion(word: String) {
                if (word == pendingCorr) acceptCorrection() else replaceSuggestion(word)
            }
            override fun onSnippet(text: String) =
                typeInsert(if (text.endsWith(" ")) text else text + " ")
            override fun onSnippetRemove(text: String) {
                KbSnippets.remove(this@LightKeyboardService, text)
                snippetsState = KbSnippets.load(this@LightKeyboardService)
                pushPadState()
            }
            override fun onGlideWord(word: String) {
                try {
                    if (curWord.isNotEmpty()) {
                        currentInputConnection?.deleteSurroundingText(curWord.length, 0)
                    }
                } catch (e: Exception) { }
                curWord = ""
                typeInsert(word + " ")
            }
            override fun onToggleGlide(on: Boolean) {
                prefs.edit().putBoolean("kb_glide", on).commit()
                glideOn = on
                pushPadState()
            }
            override fun onToggleFloatMode() = toggleFloatMode()
            override fun onMinimizeKeyboard() = minimizeFloating()
            override fun onHideKeyboard() {
                imeLog("handleDoubleTap -> hide")
                imeRequested = false
                wantFloating = false
                finishRestarting = false
                mainHandler.removeCallbacks(delayedHide)
                hideFloating()
                try { requestHideSelf(0) } catch (ignored: Exception) { }
            }
            override fun onDragFloat(dxPx: Float, dyPx: Float) {
                if (floatView != null) {
                    moveFloatBy(dxPx, dyPx)
                } else {
                    // v1.2.90: the arrow handle moves the keyboard;
                    // dragging while docked detaches into floating.
                    dockDragAccum += dyPx
                    val thr = 24 * density()
                    if (kotlin.math.abs(dockDragAccum) > thr) {
                        val acc = dockDragAccum
                        dockDragAccum = 0f
                        detachDockedToFloat(acc)
                    }
                }
            }
            override fun onDragFloatEnd() {
                if (floatView != null) persistFloatOffset() else dockDragAccum = 0f
            }
            override fun onCursorSteps(n: Int) = moveCursor(n)
            override fun onCursorLine(dir: Int) = moveCursorLine(dir)
            override fun onEscape() = sendKeyCode(KeyEvent.KEYCODE_ESCAPE)
            override fun onRedo() = sendKeyCode(KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON)
            override fun onCut() = contextMenuAction(android.R.id.cut) { sendKeyCode(KeyEvent.KEYCODE_X, KeyEvent.META_CTRL_ON) }
            override fun onCopy() = contextMenuAction(android.R.id.copy) { sendKeyCode(KeyEvent.KEYCODE_C, KeyEvent.META_CTRL_ON) }
            override fun onDeleteForward() = deleteForwardChars(1)
            override fun onDeleteWordBack() = deleteWordBack()
            override fun onDeleteWordForward() = deleteWordForward()
            override fun onSwitchLayout(dir: Int) = cycleLayout(dir)
            override fun onOpenSettings() = openLightOS()
            override fun onTab() = sendKeyCode(KeyEvent.KEYCODE_TAB)
            override fun onSelectAll() = selectAllText()
            override fun onShowInputMethodPicker() {
                try {
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                    imm?.showInputMethodPicker()
                } catch (ignored: Exception) { }
            }
            override fun onPreviewTap(fraction: Float) {
                // v1.3.4: tapped/dragged inside the preview box —
                // move the host field's cursor to that fraction
                // of its text, so edits land where the user taps.
                val ic = currentInputConnection
                if (ic != null) {
                    try {
                        val req = ExtractedTextRequest().apply { token = (SystemClock.uptimeMillis() % 100000).toInt() }
                        val et = ic.getExtractedText(req, 0)
                        if (et != null && et.text != null && et.text.length > 0) {
                            val idx = (fraction * et.text.length + 0.5f).toInt().coerceIn(0, et.text.length)
                            ic.setSelection(et.startOffset + idx, et.startOffset + idx)
                        }
                    } catch (e: Exception) { }
                }
                refreshPreview()
                resetTracker()
            }
        }
        return pad
    }

    // v1.10.0: text the suggestion engine should see. Host
    // text up to the cursor when it agrees with the local
    // tracker; otherwise a synthetic "prevPrev prev curWord"
    // so completions for the word being typed appear even
    // when the host's extracted text lags or is unavailable.
    private fun suggestionTextNow(): String {
        val hostBefore = KbSuggest.textBeforeCursor(previewState, cursorState)
        if (curWord.isNotEmpty()) {
            if (previewFromHost && hostBefore.lowercase().endsWith(curWord.lowercase())) return hostBefore
            return listOf(prevPrevWord, prevWord, curWord)
                .filter { it.isNotBlank() }.joinToString(" ")
        }
        if (hostBefore.endsWith(" ") || hostBefore.endsWith("\n")) return hostBefore
        val synth = listOf(prevPrevWord, prevWord).filter { it.isNotBlank() }.joinToString(" ")
        return if (synth.isNotBlank()) synth + " " else hostBefore
    }

    private fun pushPadState() {
        val st = ImePadState(
            previewText = previewState,
            hintText = hintState,
            cursorOffset = cursorState,
            suggestions = if (prefs.getBoolean("kb_suggest", true)) {
                (listOfNotNull(pendingCorr) + KbSuggest.suggestionsFor(suggestionTextNow(), learnedState, bigramsState, trigramsState, phrases = phrasesState)).distinct().take(5)
            } else emptyList(),
            snippets = snippetsState,
            voiceActive = voiceState,
            glideOn = glideOn,
            learnedWords = learnedState
        )
        try { dockPad?.refresh(st) } catch (ignored: Exception) { }
        try { floatPad?.refresh(st) } catch (ignored: Exception) { }
    }

    private fun hasPhysicalKeyboard(): Boolean {
        return try {
            val im = getSystemService(Context.INPUT_SERVICE) as? android.hardware.input.InputManager ?: return false
            im.inputDeviceIds.any { id ->
                val dev = im.getInputDevice(id)
                dev != null && !dev.isVirtual && (dev.sources and android.view.InputDevice.SOURCE_KEYBOARD) != 0
            }
        } catch (e: Exception) {
            false
        }
    }
}

/** Undo entry for the IME (v1.2.69): kind 0 = deleted text to re-commit;
 * kind 1 = correction (text = wrong word, len = corrected word + space). */
private data class ImeUndo(val kind: Int, val text: String, val len: Int)

