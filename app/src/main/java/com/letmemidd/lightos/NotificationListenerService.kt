package com.letmemidd.lightos

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Holds the most recently posted notification so the homescreen echo area
 * can show it. Access is granted by the user from
 * Pengaturan > Perizinan > Akses Notifikasi.
 */
data class NotifEntry(
    val key: String,
    val pkg: String,
    val title: String,
    val text: String,
    val time: Long,
    val replyIntent: PendingIntent?,
    val replyKey: String?
)

object NotificationStore {
    val latest = MutableStateFlow<String?>(null)

    /** Last 20 posted notifications ("Judul: teks"), newest last. */
    @Volatile
    var history: List<String> = emptyList()

    /** Structured entries for the Fase 3 agent; same order/cap. */
    @Volatile
    var entries: List<NotifEntry> = emptyList()

    @Volatile
    var key: String? = null

    @Volatile
    var contentIntent: PendingIntent? = null

    @Volatile
    var replyIntent: PendingIntent? = null

    @Volatile
    var replyInput: RemoteInput? = null

    @Volatile
    var service: LightOSNotificationListenerService? = null

    fun clear(k: String?) {
        if (k != null) entries = entries.filter { it.key != k }
        if (k == null || k == key) {
            key = null
            contentIntent = null
            replyIntent = null
            replyInput = null
            latest.value = null
        }
    }

    fun cancelCurrent() {
        val k = key
        if (k != null) {
            try { service?.cancelNotification(k) } catch (e: Exception) { }
        }
        clear(k)
    }
}

class LightOSNotificationListenerService : NotificationListenerService() {
    override fun onCreate() {
        super.onCreate()
        NotificationStore.service = this
    }

    override fun onDestroy() {
        if (NotificationStore.service == this) NotificationStore.service = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        try {
        val posted = sbn ?: return
        val extras = posted.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return
        val replyAction = posted.notification.actions?.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
        NotificationStore.replyIntent = replyAction?.actionIntent
        NotificationStore.replyInput = replyAction?.remoteInputs?.firstOrNull()
        NotificationStore.key = posted.key
        NotificationStore.contentIntent = posted.notification.contentIntent
        NotificationStore.latest.value =
            listOf(title, text).filter { it.isNotEmpty() }.joinToString(": ")
        val entry = NotificationStore.latest.value ?: ""
        if (entry.isNotEmpty()) {
            NotificationStore.history = (NotificationStore.history + entry).takeLast(20)
        }
        val entryObj = NotifEntry(
            key = posted.key,
            pkg = posted.packageName ?: "",
            title = title,
            text = text,
            time = System.currentTimeMillis(),
            replyIntent = replyAction?.actionIntent,
            replyKey = replyAction?.remoteInputs?.firstOrNull()?.resultKey
        )
        NotificationStore.entries = (NotificationStore.entries + entryObj).takeLast(20)
        } catch (e: Exception) { }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        NotificationStore.clear(sbn?.key)
    }
}
