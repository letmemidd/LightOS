package com.letmemidd.lightos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.view.inputmethod.EditorInfo
import android.graphics.Typeface
import kotlinx.coroutines.*
import org.json.JSONArray
import com.letmemidd.lightos.launcher.LauncherApp
import com.letmemidd.lightos.launcher.loadLauncherApps
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * One-shot request raised by the floating bubble tap (Fase 5, v1.2.39):
 * MainActivity sets it from its open-ai extra, the UI consumes it and
 * switches to the full AI panel.
 */
object SettingsOpenRequest {
    const val EXTRA_OPEN_SETTINGS = "open_settings"
    val pending = MutableStateFlow(false)
    fun request() {
        pending.value = true
    }
}

object AiPanelRequest {
    const val EXTRA_OPEN_AI = "open_ai"
    val pending = MutableStateFlow(false)
    fun request() {
        pending.value = true
    }
}

/** Start/stop helpers + persisted bubble state (position, enabled). */
object FloatingAi {
    private const val PREFS = "lightos_floating"

    fun canShow(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun start(ctx: Context) {
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FloatingAiService::class.java))
        } catch (e: Exception) {
        }
    }

    const val ACTION_SHOW_PANEL = "com.letmemidd.lightos.SHOW_AI_PANEL"

    /** Starts the bubble service (if needed) and opens its overlay panel.
     *  Entry points: GT Trigger shortcut / QS tile via AiPanelActivity. */
    fun showPanel(ctx: Context): Boolean {
        if (!canShow(ctx)) return false
        val intent = Intent(ctx, FloatingAiService::class.java).setAction(ACTION_SHOW_PANEL)
        try {
            ContextCompat.startForegroundService(ctx, intent)
            return true
        } catch (e: Exception) {
            // Background FGS starts are restricted on newer Android;
            // if the service is already running a plain startService
            // may still deliver the show-panel command.
            return try {
                ctx.startService(intent)
                true
            } catch (ignored: Exception) {
                false
            }
        }
    }

    fun stop(ctx: Context) {
        try {
            ctx.stopService(Intent(ctx, FloatingAiService::class.java))
        } catch (e: Exception) {
        }
    }

    fun setEnabledPref(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", on).apply()
    }

    fun isEnabledPref(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", false)

    fun savePos(ctx: Context, x: Int, y: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("x", x).putInt("y", y).apply()
    }

    fun loadPos(ctx: Context): Pair<Int, Int>? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.contains("x")) return null
        return p.getInt("x", 0) to p.getInt("y", 0)
    }
}

/**
 * Fase 5 (v1.2.39): draggable floating "AI" bubble over other apps.
 * Runs as a foreground service (ongoing notification with a Matikan
 * action) so the bubble survives in the background. Hold-and-drag
 * moves it (position remembered); a tap opens LightOS on the full AI
 * panel via AiPanelRequest. Requires the "display over other apps"
 * permission, granted once from system settings.
 */
class FloatingAiService : Service() {

    private var wm: WindowManager? = null
    private var fab: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    private var fabSizePx: Int = 0

    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var downAt = 0L

    private var panelView: View? = null
    private var panelAnswer: TextView? = null
    private var panelInput: EditText? = null
    private var panelShown = false
    @Volatile private var panelBusy = false
    private var panelSendBtn: TextView? = null
    private var panelMicBtn: TextView? = null
    private var panelJob: Job? = null
    private var panelTtsJob: Job? = null
    private var panelTtsTrack: AudioTrack? = null
    private var panelSysTts: TextToSpeech? = null
    private var panelRecog: SpeechRecognizer? = null
    @Volatile private var panelRecogListening = false
    private var panelRec: AudioRecord? = null
    private var panelRecJob: Job? = null
    @Volatile private var panelListeningOwn = false
    private val panelSamples = java.util.Collections.synchronizedList(mutableListOf<Float>())
    private var lastAnswerText: String = "Tanya apa saja, atau ketik nama aplikasi untuk membukanya."
    private val panelScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { _, e ->
                try { LocalLlm.probe(applicationContext, "panel: uncaught " + (e.message ?: e.javaClass.simpleName)) } catch (ignored: Exception) { }
                panelBusy = false
            }
    )

    override fun onCreate() {
        super.onCreate()
        try {
            panelSysTts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    try { panelSysTts?.language = Locale.forLanguageTag("id-ID") } catch (e: Exception) { }
                }
            }
        } catch (e: Throwable) { }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!FloatingAi.canShow(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat()
        FloatingAi.setEnabledPref(this, true)
        showFab()
        if (intent?.action == FloatingAi.ACTION_SHOW_PANEL) {
            // External summon (GT Trigger shortcut / QS tile): open the
            // overlay panel right away, like a tap on the bubble.
            showPanel()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        hidePanel()
        hideFab()
        try { panelRecog?.destroy() } catch (e: Throwable) { }
        panelRecog = null
        try { panelSysTts?.shutdown() } catch (e: Throwable) { }
        panelSysTts = null
        try { panelScope.cancel() } catch (e: Exception) { }
        FloatingAi.setEnabledPref(this, false)
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID)
        } catch (e: Exception) {
        }
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Bola AI LightOS", NotificationManager.IMPORTANCE_LOW)
            )
        } catch (e: Exception) {
        }
        val stopIntent = PendingIntent.getService(
            this, 7304,
            Intent(this, FloatingAiService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_lightos)
            .setContentTitle("Bola AI aktif")
            .setContentText("Seret untuk memindahkan, ketuk untuk membuka panel AI LightOS.")
            .setOngoing(true)
            .addAction(0, "Matikan", stopIntent)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (e: Exception) {
            try {
                startForeground(NOTIF_ID, notif)
            } catch (e2: Exception) {
            }
        }
    }

    private fun maxX(): Int =
        (resources.displayMetrics.widthPixels - fabSizePx).coerceAtLeast(0)

    private fun maxY(): Int =
        (resources.displayMetrics.heightPixels - fabSizePx).coerceAtLeast(0)

    private fun showFab() {
        if (fab != null) return
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val density = resources.displayMetrics.density
        fabSizePx = (36 * density).toInt().coerceAtLeast(1)
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xE6000000.toInt())
            setStroke((2 * density).toInt().coerceAtLeast(1), Color.argb(150, 255, 255, 255))
        }
        val view = ImageView(this).apply {
            alpha = 0.55f
            setImageResource(R.drawable.ic_robot_head)
            scaleType = ImageView.ScaleType.CENTER
            background = bg
            val pad = (7 * density).toInt()
            setPadding(pad, pad, pad, pad)
            setOnTouchListener { _, ev -> onFabTouch(ev) }
        }
        val dm = resources.displayMetrics
        val saved = FloatingAi.loadPos(this)
        val initX = saved?.first?.coerceIn(0, maxX()) ?: (dm.widthPixels - fabSizePx - (16 * density).toInt())
        val initY = saved?.second?.coerceIn(0, maxY()) ?: (dm.heightPixels / 2)
        val lp = WindowManager.LayoutParams(
            fabSizePx, fabSizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initX
            y = initY
        }
        try {
            windowManager.addView(view, lp)
        } catch (e: Exception) {
            stopSelf()
            return
        }
        wm = windowManager
        fab = view
        params = lp
    }

    private fun hideFab() {
        try {
            fab?.let { wm?.removeView(it) }
        } catch (e: Exception) {
        }
        fab = null
        wm = null
        params = null
    }

    private fun onFabTouch(ev: MotionEvent): Boolean {
        val p = params
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = ev.rawX
                downRawY = ev.rawY
                startX = p?.x ?: 0
                startY = p?.y ?: 0
                dragging = false
                downAt = System.currentTimeMillis()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (p == null || fab == null) return true
                val dx = (ev.rawX - downRawX).toInt()
                val dy = (ev.rawY - downRawY).toInt()
                if (!dragging && (kotlin.math.abs(dx) > 14 || kotlin.math.abs(dy) > 14)) {
                    dragging = true
                }
                if (dragging) {
                    p.x = (startX + dx).coerceIn(0, maxX())
                    p.y = (startY + dy).coerceIn(0, maxY())
                    try {
                        wm?.updateViewLayout(fab, p)
                    } catch (e: Exception) {
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragging && p != null) {
                    FloatingAi.savePos(this, p.x, p.y)
                } else if (System.currentTimeMillis() - downAt < 600) {
                    togglePanel()
                }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
            else -> return true
        }
    }

    // ---- Fase 7 (v1.2.45): floating AI panel overlay ----
    // Tapping the bubble toggles this panel above whatever app is
    // open (answer text + "perintah..." input + Kirim), instead of
    // leaving the app. The pipeline mirrors the in-app one: teach,
    // agent actions (incl. confirmations), bare app search, local
    // model, then cloud fallback/forced cloud.

    private fun togglePanel() {
        if (panelShown) hidePanel() else showPanel()
    }

    private fun showPanel() {
        if (panelView != null) {
            panelShown = true
            return
        }
        val windowManager = wm ?: (getSystemService(Context.WINDOW_SERVICE) as? WindowManager) ?: return
        wm = windowManager
        val density = resources.displayMetrics.density
        fun dp(v: Float): Int = (v * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(20f).toFloat()
                setColor(0xF2000000.toInt())
                setStroke(dp(1f).coerceAtLeast(1), Color.argb(120, 255, 255, 255))
            }
            setPadding(dp(14f), dp(10f), dp(14f), dp(12f))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val title = TextView(this).apply {
            text = "LightOS AI"
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val fullBtn = TextView(this).apply {
            text = "⤢"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            setOnClickListener {
                hidePanel()
                openAiPanel()
            }
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(10f), dp(4f), dp(6f), dp(4f))
            setOnClickListener { hidePanel() }
        }
        header.addView(fullBtn)
        header.addView(closeBtn)
        root.addView(header)

        val answerTv = TextView(this).apply {
            text = lastAnswerText
            setTextColor(Color.WHITE)
            textSize = 13f
        }
        panelAnswer = answerTv
        val scroll = ScrollView(this).apply {
            addView(answerTv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val scrollParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150f))
        scrollParams.topMargin = dp(8f)
        root.addView(scroll, scrollParams)

        val inputRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val input = EditText(this).apply {
            hint = "perintah..."
            setHintTextColor(Color.argb(160, 255, 255, 255))
            setTextColor(Color.WHITE)
            textSize = 14f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.argb(40, 255, 255, 255))
                setStroke(dp(1f).coerceAtLeast(1), Color.argb(120, 255, 255, 255))
            }
            setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submitPanel()
                    true
                } else false
            }
        }
        panelInput = input
        val micBtn = TextView(this).apply {
            text = "🎤"
            setTextColor(Color.WHITE)
            textSize = 15f
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.argb(40, 255, 255, 255))
                setStroke(dp(1f).coerceAtLeast(1), Color.argb(160, 255, 255, 255))
            }
            setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
            setOnClickListener { togglePanelMic() }
        }
        panelMicBtn = micBtn
        val micParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        micParams.rightMargin = dp(8f)
        inputRow.addView(micBtn, micParams)
        inputRow.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sendBtn = TextView(this).apply {
            text = "Kirim"
            setTextColor(Color.BLACK)
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.WHITE)
            }
            setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
            setOnClickListener {
                when {
                    panelListeningOwn -> stopOwnPanelRecording(true)
                    panelBusy -> stopPanelGeneration()
                    else -> submitPanel()
                }
            }
        }
        panelSendBtn = sendBtn
        val sendParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sendParams.leftMargin = dp(8f)
        inputRow.addView(sendBtn, sendParams)
        val rowParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        rowParams.topMargin = dp(10f)
        root.addView(inputRow, rowParams)

        val lp = WindowManager.LayoutParams(
            resources.displayMetrics.widthPixels - dp(24f),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            0,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(16f)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        try {
            windowManager.addView(root, lp)
            panelView = root
            panelShown = true
            updateSendBtn()
            updateMicBtn()
            input.post { input.requestFocus() }
        } catch (e: Exception) {
            // v1.2.73: do not bounce to the full-screen app (a HOME
            // activity, so it looked like returning to the homescreen).
            // Stay in the current app and tell the user what to check.
            panelView = null
            panelShown = false
            try { LocalLlm.probe(applicationContext, "panel overlay gagal: " + (e.message ?: e.javaClass.simpleName)) } catch (ignored: Exception) { }
            try {
                Toast.makeText(
                    applicationContext,
                    "Panel AI tidak bisa tampil sebagai overlay. Periksa izin Bola AI di Pengaturan > Agen.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (ignored: Exception) { }
        }
    }

    private fun hidePanel() {
        stopPanelGeneration()
        stopPanelTts()
        stopPanelListening(false)
        try {
            panelView?.let { wm?.removeView(it) }
        } catch (e: Exception) { }
        panelView = null
        panelInput = null
        panelAnswer = null
        panelSendBtn = null
        panelMicBtn = null
        panelShown = false
    }

    private fun updateSendBtn() {
        val b = panelSendBtn ?: return
        val busyNow = panelBusy
        b.text = if (busyNow) "Berhenti" else "Kirim"
        b.setTextColor(if (busyNow) Color.WHITE else Color.BLACK)
        val r = 24f * resources.displayMetrics.density
        b.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(if (busyNow) Color.argb(215, 205, 40, 40) else Color.WHITE)
        }
    }

    private fun updateMicBtn() {
        val b = panelMicBtn ?: return
        val listening = panelListeningOwn || panelRecogListening
        b.text = if (listening) "■" else "🎤"
        b.setTextColor(if (listening) Color.argb(255, 255, 120, 120) else Color.WHITE)
    }

    private fun stopPanelGeneration() {
        stopPanelTts()
        try { panelJob?.cancel() } catch (e: Exception) { }
    }

    private fun setPanelAnswer(t: String) {
        lastAnswerText = t
        panelAnswer?.text = t
    }

    private fun submitPanel() {
        if (panelListeningOwn) {
            // Kirim while recording: stop, transcribe and send (same as ■).
            stopOwnPanelRecording(true)
            return
        }
        val q = panelInput?.text?.toString()?.trim().orEmpty()
        if (q.isEmpty() || panelBusy) return
        stopPanelListening(false)
        stopPanelTts()
        panelInput?.setText("")
        panelBusy = true
        updateSendBtn()
        setPanelAnswer("…")
        panelJob = panelScope.launch {
            var okAsk = false
            var cancelled = false
            var ans: String? = null
            try {
                ans = askPanel(q)
                okAsk = true
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            } catch (e: Throwable) {
                try { LocalLlm.probe(applicationContext, "panel: ask failed " + (e.message ?: e.javaClass.simpleName)) } catch (ignored: Exception) { }
                ans = "Maaf, terjadi kesalahan: " + (e.message ?: "error")
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    if (cancelled) {
                        val cur = panelAnswer?.text?.toString()?.trim().orEmpty()
                        setPanelAnswer(if (cur.isEmpty() || cur == "…") "…dihentikan." else cur + " …dihentikan.")
                    } else if (ans != null) {
                        setPanelAnswer(ans!!)
                    }
                    panelBusy = false
                    panelJob = null
                    updateSendBtn()
                    // Handled answers are not crashes: drop stage markers so
                    // Pengaturan does not show a stale "probe crash" warning.
                    if (okAsk) LocalLlm.clearProbe(applicationContext)
                    if (okAsk && ans != null) speakPanel(ans!!)
                }
            }
        }
    }

    /** Reads the answer aloud with the same voice settings as the app page. */
    private fun speakPanel(text: String) {
        try {
            if (text.isBlank()) return
            val p = getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            if (!p.getBoolean("ai_voice_on", true)) return
            val rate = p.getFloat("as_rate", 1f)
            if (OwnTts.isReady(this)) {
                stopPanelTts()
                panelTtsJob = panelScope.launch {
                    try {
                        val (samples, r) = OwnTts.synthesize(applicationContext, text, rate)
                        if (samples.isEmpty()) return@launch
                        val track = AudioTrack(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build(),
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                                .setSampleRate(r)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                            samples.size * 4,
                            AudioTrack.MODE_STREAM,
                            AudioManager.AUDIO_SESSION_ID_GENERATE
                        )
                        panelTtsTrack = track
                        track.play()
                        var off = 0
                        while (off < samples.size) {
                            val n = track.write(samples, off, samples.size - off, AudioTrack.WRITE_BLOCKING)
                            if (n <= 0) break
                            off += n
                        }
                        try { track.stop() } catch (e: Exception) { }
                        try { track.release() } catch (e: Exception) { }
                        if (panelTtsTrack === track) panelTtsTrack = null
                    } catch (e: Exception) { }
                }
            } else {
                val tts = panelSysTts ?: return
                try {
                    tts.setSpeechRate(rate)
                    tts.setPitch(p.getFloat("as_pitch", 1f))
                    val voiceName = p.getString("as_voice_name", "") ?: ""
                    if (voiceName.isNotEmpty()) {
                        tts.voices?.firstOrNull { it.name == voiceName }?.let { tts.voice = it }
                    }
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lightos-panel")
                } catch (e: Exception) { }
            }
        } catch (e: Throwable) { }
    }

    private fun stopPanelTts() {
        try { panelTtsJob?.cancel() } catch (e: Exception) { }
        panelTtsJob = null
        try { panelTtsTrack?.stop() } catch (e: Exception) { }
        try { panelTtsTrack?.release() } catch (e: Exception) { }
        panelTtsTrack = null
        try { panelSysTts?.stop() } catch (e: Exception) { }
    }

    // ---- panel microphone: own offline ASR first, system recognizer fallback ----

    private fun togglePanelMic() {
        if (panelListeningOwn) {
            stopOwnPanelRecording(true)
            return
        }
        if (panelRecogListening) {
            try { panelRecog?.stopListening() } catch (e: Exception) { }
            panelRecogListening = false
            updateMicBtn()
            setPanelAnswer("Mendengarkan dibatalkan.")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            setPanelAnswer("Izin mikrofon belum aktif. Buka LightOS sekali, ketuk ikon mikrofon di kolom AI, lalu izinkan akses mikrofon — setelah itu mikrofon panel bisa dipakai.")
            return
        }
        if (OwnAsr.isReady(this)) startOwnPanelRecording() else startSysPanelListening()
    }

    private fun stopPanelListening(transcribeOwn: Boolean) {
        if (panelListeningOwn) stopOwnPanelRecording(transcribeOwn)
        if (panelRecogListening) {
            try { panelRecog?.stopListening() } catch (e: Exception) { }
            panelRecogListening = false
            updateMicBtn()
        }
    }

    private fun startOwnPanelRecording() {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) {
            setPanelAnswer("Mikrofon tidak bisa dibuka di perangkat ini.")
            return
        }
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
        } catch (t: Throwable) {
            setPanelAnswer("Mikrofon gagal dibuka: " + (t.message ?: t.javaClass.simpleName))
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            try { rec.release() } catch (e: Exception) { }
            setPanelAnswer("Mikrofon tidak bisa dibuka di perangkat ini.")
            return
        }
        synchronized(panelSamples) { panelSamples.clear() }
        panelRec = rec
        panelListeningOwn = true
        try {
            rec.startRecording()
        } catch (t: Throwable) {
            panelListeningOwn = false
            panelRec = null
            try { rec.release() } catch (e: Exception) { }
            updateMicBtn()
            setPanelAnswer("Mikrofon gagal dimulai: " + (t.message ?: t.javaClass.simpleName))
            return
        }
        updateMicBtn()
        setPanelAnswer("🎤 Mendengarkan… ketuk ■ untuk berhenti.")
        panelRecJob = panelScope.launch {
            val buf = ShortArray(1600)
            while (panelListeningOwn && panelSamples.size < 480000) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    synchronized(panelSamples) {
                        for (i in 0 until n) panelSamples.add(buf[i] / 32768f)
                    }
                }
            }
        }
    }

    private fun stopOwnPanelRecording(transcribeIt: Boolean) {
        val rec = panelRec
        panelListeningOwn = false
        try { panelRecJob?.cancel() } catch (e: Exception) { }
        panelRecJob = null
        try { rec?.stop() } catch (e: Exception) { }
        try { rec?.release() } catch (e: Exception) { }
        panelRec = null
        updateMicBtn()
        if (!transcribeIt) return
        val samples = synchronized(panelSamples) { FloatArray(panelSamples.size) { panelSamples[it] } }
        synchronized(panelSamples) { panelSamples.clear() }
        if (samples.size < 8000) {
            setPanelAnswer("Terlalu singkat, bicara lebih lama.")
            return
        }
        setPanelAnswer("Mengenali suara offline…")
        panelScope.launch {
            try {
                val text = OwnAsr.transcribe(applicationContext, samples)
                panelInput?.post {
                    if (text.isNotEmpty()) {
                        panelInput?.setText(text)
                        panelInput?.setSelection(text.length)
                        submitPanel()
                    } else {
                        setPanelAnswer("Suara tidak dikenali, coba bicara lebih jelas.")
                    }
                }
            } catch (e: Throwable) {
                panelAnswer?.post { setPanelAnswer("Gagal mengenali: " + (e.message ?: "error")) }
            }
        }
    }

    private fun startSysPanelListening() {
        try {
            if (panelRecog == null) {
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    setPanelAnswer("Layanan suara sistem tidak tersedia. Unduh model suara offline di Pengaturan › Asisten › Suara, atau ketik perintahnya.")
                    return
                }
                panelRecog = SpeechRecognizer.createSpeechRecognizer(this)
                panelRecog?.setRecognitionListener(panelRecogListener)
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            panelRecog?.startListening(intent)
            panelRecogListening = true
            updateMicBtn()
            setPanelAnswer("🎤 Mendengarkan… ketuk ■ untuk berhenti.")
        } catch (t: Throwable) {
            panelRecogListening = false
            updateMicBtn()
            setPanelAnswer("Mikrofon gagal dimulai: " + (t.message ?: t.javaClass.simpleName))
        }
    }

    private val panelRecogListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { }
        override fun onBeginningOfSpeech() { }
        override fun onRmsChanged(rmsdB: Float) { }
        override fun onBufferReceived(buffer: ByteArray?) { }
        override fun onEndOfSpeech() { }
        override fun onEvent(eventType: Int, params: Bundle?) { }
        override fun onError(error: Int) {
            panelRecogListening = false
            updateMicBtn()
            setPanelAnswer("Suara tidak dikenali (kode " + error + "). Coba bicara lebih jelas atau ketik perintahnya.")
        }
        override fun onResults(results: Bundle?) {
            panelRecogListening = false
            updateMicBtn()
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                panelInput?.setText(text)
                panelInput?.setSelection(text.length)
                submitPanel()
            } else {
                setPanelAnswer("Suara tidak dikenali, coba bicara lebih jelas.")
            }
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isNotEmpty()) panelInput?.setText(text)
        }
    }

    private suspend fun askPanel(q: String): String {
        val ctx: Context = this
        try { LocalLlm.probe(ctx, "panel: ask start") } catch (ignored: Exception) { }
        val teachMatch = Regex("pelajari\\s*:\\s*(.+)", RegexOption.IGNORE_CASE).find(q)
        if (teachMatch != null) {
            val fact = teachMatch.groupValues[1].trim()
            if (fact.isNotEmpty()) {
                val list = loadLessonsSvc(ctx)
                if (list.none { it.equals(fact, ignoreCase = true) }) {
                    list.add(fact)
                    saveLessonsSvc(ctx, list)
                }
            }
            return "Siap, saya ingat: “$fact”"
        }
        val action = AgentCore.parse(q)
        if (action is AgentAction.ForceCloud) {
            var cloudStreamed = ""
            val cloudAns = cloudAnswerText(ctx, q) { chunk ->
                cloudStreamed += chunk
                val snap = "(dari cloud) " + cloudStreamed
                panelAnswer?.post { panelAnswer?.text = snap }
            }
            if (!currentCoroutineContext().isActive) throw CancellationException("panel stopped")
            return if (cloudAns == null) "Cloud tidak bisa dihubungi. Periksa internet, kunci API, dan nama model kamu." +
                (CloudLlm.lastError()?.let { " (" + it + ")" } ?: "")
            else "(dari cloud) " + cloudAns
        }
        if (action != null) {
            return try {
                AgentCore.execute(ctx, action) { page -> openUiPage(page) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                "Perintah gagal dijalankan: " + (t.message ?: "error")
            }
        }
        val bare = bareAppMatchSvc(ctx, q)
        if (bare != null) {
            try {
                val intent = packageManager.getLaunchIntentForPackage(bare.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                }
            } catch (e: Exception) { }
            return "Membuka ${bare.label}."
        }
        val cfg = CloudLlm.load(ctx)
        val sourceApi = (ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .getString("as_source", "lokal") ?: "lokal") == "api"
        var answer: String? = null
        var usedCloud = false
        val selected = LocalLlm.selectedModel(ctx)
        // Sumber API Eksternal goes straight to cloud, like the assistant
        // page — never run the local model first in that mode.
        if (!sourceApi && LocalLlm.isModelReady(ctx, selected)) {
            try {
                val sys = buildSysPromptSvc(ctx)
                val sampler = samplerForSvc(ctx)
                var full = ""
                try { LocalLlm.probe(ctx, "panel: before generate") } catch (ignored: Exception) { }
                LocalLlm.generate(ctx, sys, sampler.first, sampler.second, sampler.third, q) { chunk ->
                    full += chunk
                    val snap = stripThinkingSvc(full).trim()
                    if (snap.isNotEmpty()) panelAnswer?.post { panelAnswer?.text = snap }
                }
                try { LocalLlm.probe(ctx, "panel: after generate") } catch (ignored: Exception) { }
                if (!currentCoroutineContext().isActive) throw CancellationException("panel stopped")
                val cleaned = stripThinkingSvc(full).trim()
                if (!looksLikeLocalFailureSvc(cleaned)) answer = cleaned
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                answer = null
            }
        }
        if (answer == null && CloudLlm.usable(cfg) && (sourceApi || cfg.auto)) {
            try { LocalLlm.probe(ctx, "panel: before cloud") } catch (ignored: Exception) { }
            var cloudStreamed = ""
            val cloudAns = cloudAnswerText(ctx, q) { chunk ->
                cloudStreamed += chunk
                val snap = "(dari cloud) " + cloudStreamed
                panelAnswer?.post { panelAnswer?.text = snap }
            }
            if (!currentCoroutineContext().isActive) throw CancellationException("panel stopped")
            if (cloudAns != null) {
                answer = cloudAns
                usedCloud = true
            }
        }
        if (answer == null) {
            val hint = CloudLlm.lastError()?.let { " (" + it + ")" } ?: ""
            return if (sourceApi) "Cloud tidak bisa dihubungi." + hint + " Periksa internet, kunci API, dan nama model di Pengaturan › Asisten."
            else "AI lokal tidak bisa menjawab dan cloud belum siap. Unduh model atau atur Cloud API di Pengaturan › Asisten."
        }
        var out = if (usedCloud) "(dari cloud) " + answer else answer
        val autoLearn = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .getBoolean("as_auto_learn", true)
        if (autoLearn) {
            val fact = AgentCore.extractFact(q)
            if (fact != null) {
                val list = loadLessonsSvc(ctx)
                if (list.none { it.equals(fact, ignoreCase = true) }) {
                    list.add(fact)
                    saveLessonsSvc(ctx, list)
                    out += "\n(Siap, saya ingat.)"
                }
            }
        }
        return out
    }

    private suspend fun cloudAnswerText(
        ctx: Context,
        q: String,
        onChunk: (String) -> Unit = {}
    ): String? {
        val cfg = CloudLlm.load(ctx)
        if (!CloudLlm.usable(cfg)) return null
        val sys = buildSysPromptSvc(ctx)
        return CloudLlm.chat(cfg, sys, "Balas selalu dalam Bahasa Indonesia.\n\n" + q, samplerForSvc(ctx).third, onChunk)
    }

    private fun openUiPage(page: String) {
        when (page) {
            "pengaturan" -> openSettingsUi()
            "asisten" -> openAiPanel()
        }
    }

    private fun openSettingsUi() {
        SettingsOpenRequest.request()
        val i = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(SettingsOpenRequest.EXTRA_OPEN_SETTINGS, true)
        }
        try { startActivity(i) } catch (e: Exception) { }
    }

    private fun buildSysPromptSvc(ctx: Context): String {
        val p = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        val name = (p.getString("as_name", "Asisten") ?: "Asisten").ifBlank { "Asisten" }
        val role = p.getString("as_role", "") ?: ""
        val style = p.getString("as_style", "netral") ?: "netral"
        val humor = p.getBoolean("as_humor", false)
        val emoji = p.getBoolean("as_emoji", false)
        val memory = p.getBoolean("as_memory", true)
        val honest = p.getBoolean("as_honest", true)
        val len = p.getString("as_len", "sedang") ?: "sedang"
        val lessons = loadLessonsSvc(ctx)
        return buildAssistantSystemPrompt(name, role, style, humor, emoji, memory, honest, len, lessons)
    }

    private fun samplerForSvc(ctx: Context): Triple<Int, Double, Double> {
        val t = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .getString("as_temp", "sedang") ?: "sedang"
        return samplerForTemp(t)
    }

    private fun loadLessonsSvc(ctx: Context): MutableList<String> {
        val raw = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .getString("as_lessons", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (e: Exception) { JSONArray() }
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) out.add(arr.optString(i))
        return out.filter { it.isNotBlank() }.toMutableList()
    }

    private fun saveLessonsSvc(ctx: Context, list: List<String>) {
        ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).edit()
            .putString("as_lessons", JSONArray(sanitizeLessons(list)).toString()).apply()
    }

    private fun bareAppMatchSvc(ctx: Context, q: String): LauncherApp? {
        var t = q.trim().trimEnd('.', '!', ',')
        if (t.length < 2 || t.length > 26) return null
        if (t.contains("?") || t.contains("\n")) return null
        val stripped = t.removePrefix("tolong ").trim()
        if (stripped.isNotEmpty() && stripped.length >= 2 && stripped.split(Regex("\\s+")).size <= 3) t = stripped
        val words = t.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 3) return null
        val first = words[0].lowercase()
        val questionWords = setOf(
            "apa", "apakah", "bagaimana", "kenapa", "mengapa", "siapa", "kapan",
            "dimana", "di", "bisakah", "dapatkah", "jelaskan", "ceritakan", "buatkan", "carikan"
        )
        if (first in questionWords) return null
        val apps = loadLauncherApps(ctx)
        apps.firstOrNull { it.label.equals(t, ignoreCase = true) }?.let { return it }
        if (t.length >= 3) {
            apps.firstOrNull { it.label.startsWith(t, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    private fun stripThinkingSvc(text: String): String = stripModelThinking(text)

    private fun looksLikeLocalFailureSvc(ans: String): Boolean {
        val a = ans.trim().lowercase()
        if (a.isEmpty()) return true
        if (a.length > 320) return false
        val markers = listOf(
            "saya tidak bisa", "saya tidak dapat", "tidak dapat membantu", "tidak bisa membantu",
            "saya tidak tahu", "tidak tahu bagaimana", "di luar kemampuan saya", "tidak memiliki akses",
            "tidak memiliki informasi", "tidak dapat memberikan", "tidak bisa memberikan",
            "i cannot", "i can't", "i am unable", "as an ai language", "i don't have access",
            "i do not have access", "i'm sorry, but"
        )
        return markers.any { a.contains(it) }
    }

    private fun openAiPanel() {
        AiPanelRequest.request()
        val i = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AiPanelRequest.EXTRA_OPEN_AI, true)
        }
        try {
            startActivity(i)
        } catch (e: Exception) {
        }
    }

    companion object {
        private const val CHANNEL_ID = "floating_ai"
        private const val NOTIF_ID = 7303
        private const val ACTION_STOP = "com.letmemidd.lightos.STOP_FLOATING"
    }
}
