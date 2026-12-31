package com.letmemidd.lightos

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.core.app.NotificationCompat

/**
 * Fase 4 (v1.2.38): accessibility eyes/hands for the agent.
 *
 * The service only observes and snapshots when enabled; every action
 * (tap/type/back/home) runs on an explicit user command in AgentCore,
 * and taps additionally require a "ya" confirmation. An always-visible
 * indicator (tappable overlay pill + ongoing notification with a
 * Berhenti action) lets the user stop monitoring instantly.
 */
object AccessibilityStore {
    private const val CHANNEL_ID = "a11y_status"
    private const val NOTIF_ID = 7302
    const val STOP_ACTION = "com.letmemidd.lightos.EMERGENCY_STOP"

    @Volatile
    var service: LightAccessibilityService? = null

    @Volatile
    var monitoringEnabled: Boolean = true

    @Volatile
    var snapshotPkg: String = ""

    @Volatile
    var snapshotText: String = ""

    @Volatile
    var snapshotAt: Long = 0L

    fun connected(): Boolean = service != null

    /** Emergency stop: clears confirmations, hides indicators, stops watching. */
    fun emergencyStop(ctx: Context) {
        monitoringEnabled = false
        AgentCore.clearPendings()
        try {
            service?.hideIndicator()
        } catch (e: Exception) {
        }
        cancelStatusNotification(ctx)
    }

    fun showStatusNotification(ctx: Context) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID, "Status LightOS", NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
            val stopIntent = PendingIntent.getBroadcast(
                ctx, 7301,
                Intent(ctx, EmergencyStopReceiver::class.java).setAction(STOP_ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setContentTitle("LightOS memantau layar")
                .setContentText("Aksi hanya berjalan atas perintahmu. Ketuk Berhenti untuk menghentikan.")
                .setOngoing(true)
                .addAction(0, "Berhenti", stopIntent)
            val iconRes = try {
                ctx.applicationInfo.icon
            } catch (e: Exception) {
                0
            }
            if (iconRes != 0) builder.setSmallIcon(iconRes)
            else builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            nm.notify(NOTIF_ID, builder.build())
        } catch (e: Exception) {
        }
    }

    fun cancelStatusNotification(ctx: Context) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID)
        } catch (e: Exception) {
        }
    }
}

/** Receives the "Berhenti" action from the status notification. */
class EmergencyStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        AccessibilityStore.emergencyStop(ctx)
    }
}

class LightAccessibilityService : AccessibilityService() {

    private var overlayView: TextView? = null
    private var windowManager: WindowManager? = null

    @Volatile
    private var lastSnapAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityStore.service = this
        AccessibilityStore.monitoringEnabled = true
        showIndicator()
        updateSnapshot(force = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!AccessibilityStore.monitoringEnabled) return
        val t = event?.eventType ?: return
        if (t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            t == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            updateSnapshot(force = t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (AccessibilityStore.service === this) AccessibilityStore.service = null
        hideIndicator()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (AccessibilityStore.service === this) AccessibilityStore.service = null
        hideIndicator()
        super.onDestroy()
    }

    // ---- indicator (overlay pill + status notification) ----

    fun showIndicator() {
        AccessibilityStore.showStatusNotification(this)
        try {
            if (overlayView != null) return
            val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
            val pill = TextView(this).apply {
                text = "LightOS aktif ● Berhenti"
                textSize = 12f
                setTextColor(Color.WHITE)
                setBackgroundColor(0xB3000000.toInt())
                setPadding(28, 14, 28, 14)
                setOnClickListener {
                    AccessibilityStore.emergencyStop(this@LightAccessibilityService)
                }
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 80
            }
            wm.addView(pill, lp)
            overlayView = pill
            windowManager = wm
        } catch (e: Exception) {
            // Overlay is best-effort (some OEMs restrict it); the status
            // notification above remains as the indicator.
        }
    }

    fun hideIndicator() {
        try {
            overlayView?.let { windowManager?.removeView(it) }
        } catch (e: Exception) {
        }
        overlayView = null
        windowManager = null
        AccessibilityStore.cancelStatusNotification(this)
    }

    // ---- screen snapshot ----

    private fun updateSnapshot(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSnapAt < 500) return
        lastSnapAt = now
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        } ?: return
        val pkg = root.packageName?.toString() ?: ""
        AccessibilityStore.snapshotPkg = pkg
        AccessibilityStore.snapshotText = collectLines(root).joinToString("\n")
        AccessibilityStore.snapshotAt = now
    }

    private fun collectLines(root: AccessibilityNodeInfo?): List<String> {
        val out = mutableListOf<String>()
        val budget = intArrayOf(700)
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || budget[0]-- <= 0) return
            val t = node.text?.toString()?.trim().orEmpty()
            val d = node.contentDescription?.toString()?.trim().orEmpty()
            val v = if (t.isNotEmpty()) t else d
            if (v.isNotEmpty() && (out.isEmpty() || out.last() != v)) out.add(v)
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return out
    }

    /** Live read of the active window; falls back to the last snapshot. */
    fun readScreenLive(): Pair<String, String> {
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        }
        if (root == null) {
            return AccessibilityStore.snapshotPkg to AccessibilityStore.snapshotText
        }
        val pkg = root.packageName?.toString() ?: AccessibilityStore.snapshotPkg
        val text = collectLines(root).joinToString("\n")
        AccessibilityStore.snapshotPkg = pkg
        AccessibilityStore.snapshotText = text
        AccessibilityStore.snapshotAt = System.currentTimeMillis()
        return pkg to text
    }

    // ---- find & tap ----

    private fun findBestMatch(root: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (root == null) return null
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        var partial: AccessibilityNodeInfo? = null
        val budget = intArrayOf(900)
        fun matchKind(node: AccessibilityNodeInfo): Int {
            val t = node.text?.toString()?.trim().orEmpty().lowercase()
            val d = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
            return when {
                t == q || d == q -> 2
                t.contains(q) || d.contains(q) -> 1
                else -> 0
            }
        }
        fun walk(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null || budget[0]-- <= 0) return null
            if (node.isVisibleToUser) {
                val m = matchKind(node)
                if (m == 2) return node
                if (m == 1 && partial == null) partial = node
            }
            for (i in 0 until node.childCount) {
                val r = walk(node.getChild(i))
                if (r != null) return r
            }
            return null
        }
        return walk(root) ?: partial
    }

    fun hasTarget(query: String): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        } ?: return false
        return findBestMatch(root, query) != null
    }

    fun tapByText(query: String): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        } ?: return false
        var node = findBestMatch(root, query) ?: return false
        var hops = 0
        while (!node.isClickable && hops < 12) {
            node = node.parent ?: return false
            hops++
        }
        return try {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (e: Exception) {
            false
        }
    }

    // ---- typing ----

    private fun findEditable(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val budget = intArrayOf(900)
        fun walk(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null || budget[0]-- <= 0) return null
            val cn = node.className?.toString() ?: ""
            val editable = try {
                node.isEditable
            } catch (e: Exception) {
                false
            }
            if (editable || cn.contains("EditText")) return node
            for (i in 0 until node.childCount) {
                val r = walk(node.getChild(i))
                if (r != null) return r
            }
            return null
        }
        return walk(root)
    }

    private fun trySetText(node: AccessibilityNodeInfo?, text: String): Boolean {
        if (node == null) return false
        val args = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text
            )
        }
        return try {
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (e: Exception) {
            false
        }
    }

    fun typeText(text: String): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        } ?: return false
        var focused: AccessibilityNodeInfo? = null
        try {
            focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        } catch (e: Exception) {
        }
        if (trySetText(focused, text)) return true
        val alt = findEditable(root)
        return alt !== focused && trySetText(alt, text)
    }

    // ---- global navigation ----

    fun goBack(): Boolean = try {
        performGlobalAction(GLOBAL_ACTION_BACK)
    } catch (e: Exception) {
        false
    }

    fun goHome(): Boolean = try {
        performGlobalAction(GLOBAL_ACTION_HOME)
    } catch (e: Exception) {
        false
    }
}
