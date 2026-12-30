package com.letmemidd.lightos

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Holds the most recently posted notification so the homescreen echo area
 * can show it. Access is granted by the user from
 * Pengaturan > Perizinan > Akses Notifikasi.
 */
object NotificationStore {
    val latest = MutableStateFlow<String?>(null)

    @Volatile
    var key: String? = null

    @Volatile
    var contentIntent: PendingIntent? = null

    fun clear(k: String?) {
        if (k == null || k == key) {
            key = null
            contentIntent = null
            latest.value = null
        }
    }
}

class LightOSNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        if (posted.isGroupSummary) return
        val extras = posted.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return
        NotificationStore.key = posted.key
        NotificationStore.contentIntent = posted.notification.contentIntent
        NotificationStore.latest.value =
            listOf(title, text).filter { it.isNotEmpty() }.joinToString(": ")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        NotificationStore.clear(sbn?.key)
    }
}
