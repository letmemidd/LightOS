package com.letmemidd.lightos.ui

import android.content.Context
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
import androidx.lifecycle.ViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.lifecycle.viewmodel.MutableViewModelStore
import androidx.lifecycle.viewmodel.ViewModelStore
import androidx.lifecycle.viewmodel.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * System keyboard (v1.2.64): LightOS as a regular Android IME, so it
 * can be enabled in system settings and chosen as the default
 * keyboard for every app. Two modes share the app's keyboard settings:
 *  - Floating (default): the IME's own input view is a 2dp strip and
 *    the real keyboard lives in a TYPE_INPUT_METHOD floating window
 *    anchored at the bottom, draggable via its ✥ handle.
 *  - Docked: the pad is the input view itself, pinned to the bottom;
 *    dragging the handle vertically resizes it.
 */
class LightKeyboardService : InputMethodService() {

    private lateinit var prefs: SharedPreferences
    private var wm: WindowManager? = null
    private var floatView: ComposeView? = null
    private var floatOwners: ImeOwners? = null
    private var floatLp: WindowManager.LayoutParams? = null
    private var floatingFailed = false
    private var createdInputView: View? = null

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        wm = getSystemService(WINDOW_SERVICE) as? WindowManager
    }

    private fun useFloating(): Boolean =
        !floatingFailed && prefs.getBoolean("kb_sys_floating", true)

    private fun heightFraction(): Float =
        prefs.getFloat("kb_height_frac", 0.38f).coerceIn(0.18f, 0.62f)

    private fun density(): Float = resources.displayMetrics.density

    override fun onCreateInputView(): View {
        val view: View = if (useFloating()) {
            val (cv, _) = imeComposeView(this) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Transparent))
            }
            cv
        } else {
            dockedView()
        }
        createdInputView = view
        return view
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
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
        val (view, _) = imeComposeView(this) { ImeDockedPad() }
        return view
    }

    private fun showFloating() {
        if (floatView != null) return
        val manager = wm ?: return
        try {
            val dm = resources.displayMetrics
            val widthPx = (dm.widthPixels - 16 * dm.density).toInt().coerceAtLeast(1)
            val heightPx = (dm.heightPixels * heightFraction()).toInt().coerceAtLeast(1)
            val (view, owners) = imeComposeView(this) { ImeFloatingPad() }
            val lp = WindowManager.LayoutParams(
                widthPx, heightPx,
                WindowManager.LayoutParams.TYPE_INPUT_METHOD,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                x = (prefs.getFloat("kb_ime_off_x", 0f) * dm.density).toInt()
                y = (prefs.getFloat("kb_ime_off_y", 0f) * dm.density).toInt()
                token = createdInputView?.windowToken ?: window?.window?.decorView?.windowToken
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
        val view = floatView ?: return
        floatView = null
        floatOwners = null
        floatLp = null
        try { wm?.removeView(view) } catch (e: Exception) { }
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

    // ---- input actions ----

    private fun commitText(text: String) {
        try { currentInputConnection?.commitText(text, 1) } catch (e: Exception) { }
    }

    private fun doBackspace() {
        val ic = currentInputConnection ?: return
        try {
            if (!ic.deleteSurroundingText(1, 0)) {
                val now = SystemClock.uptimeMillis()
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0))
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0))
            }
        } catch (e: Exception) { }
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
    }

    private fun sendEnterKey(ic: android.view.inputmethod.InputConnection) {
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0))
    }

    private fun pasteClipboard() {
        clipboardText(this)?.let { commitText(it) }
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
            onInsert = { commitText(it) },
            onBackspace = { doBackspace() },
            onEnter = { doEnter() },
            onClose = { hideKeyboard() },
            onPaste = { pasteClipboard() },
            onVoice = null,
            onDragBy = { dx, dy -> moveFloatBy(dx, dy) },
            onDragEnd = { persistFloatOffset() }
        )
    }

    @Composable
    private fun ImeDockedPad() {
        val dm = resources.displayMetrics
        val screenHeightDp = dm.heightPixels / dm.density
        var heightDp by remember { mutableStateOf((screenHeightDp * heightFraction()).dp) }
        val density = LocalDensity.current
        KeyboardPad(
            Modifier.fillMaxWidth().height(heightDp),
            fontFamily = FontFamily.Default,
            showNumbers = prefs.getBoolean("kb_numbers", true),
            onInsert = { commitText(it) },
            onBackspace = { doBackspace() },
            onEnter = { doEnter() },
            onClose = { hideKeyboard() },
            onPaste = { pasteClipboard() },
            onVoice = null,
            onDragBy = { _, dy ->
                val next = (heightDp.value - with(density) { dy.toDp() }.value).dp
                heightDp = next.coerceIn(180.dp, (screenHeightDp * 0.62f).dp)
            },
            onDragEnd = {
                prefs.edit().putFloat("kb_height_frac", (heightDp.value / screenHeightDp).coerceIn(0.18f, 0.62f)).apply()
            }
        )
    }
}

/**
 * Lifecycle/saved-state/viewmodel owners for a ComposeView hosted by
 * the IME service (not an Activity). ComposeView is final in current
 * Compose, so the owners live in a plain holder object wired to the
 * view through the ViewTree setters and attach-state callbacks.
 */
private class ImeOwners : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    val registry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    private val store = MutableViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    init {
        controller.performAttach()
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onAttach() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDetach() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

private fun imeComposeView(ctx: Context, content: @Composable () -> Unit): Pair<ComposeView, ImeOwners> {
    val owners = ImeOwners()
    val view = ComposeView(ctx)
    view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owners))
    ViewTreeLifecycleOwner.set(view, owners)
    view.setViewTreeLifecycleOwner(owners)
    view.setViewTreeViewModelStoreOwner(owners)
    view.setViewTreeSavedStateRegistryOwner(owners)
    view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View?) { owners.onAttach() }
        override fun onViewDetachedFromWindow(v: View?) { owners.onDetach() }
    })
    view.setContent(content)
    return view to owners
}

// Referenced to keep the observer import honest for future lifecycle hooks.
@Suppress("unused")
private val imeLifecycleTouch: LifecycleEventObserver = LifecycleEventObserver { _, _ -> }
