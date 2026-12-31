package com.letmemidd.lightos

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * One-shot request raised by the floating bubble tap (Fase 5, v1.2.39):
 * MainActivity sets it from its open-ai extra, the UI consumes it and
 * switches to the full AI panel.
 */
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
    private var fab: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var fabSizePx: Int = 0

    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var downAt = 0L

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
        return START_STICKY
    }

    override fun onDestroy() {
        hideFab()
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
        fabSizePx = (56 * density).toInt().coerceAtLeast(1)
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xE6000000.toInt())
            setStroke((2 * density).toInt().coerceAtLeast(1), Color.argb(150, 255, 255, 255))
        }
        val view = TextView(this).apply {
            text = "AI"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = bg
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
                    openAiPanel()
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
