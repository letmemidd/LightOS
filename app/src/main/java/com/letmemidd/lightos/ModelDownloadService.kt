package com.letmemidd.lightos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Shared state for the in-flight model download, observed by the UI.
 * The service owns the actual download so it keeps running when the user
 * leaves the app or turns the screen off.
 */
object ModelDownloadState {
    val downloading = MutableStateFlow(false)
    val progress = MutableStateFlow(0)
    val modelId = MutableStateFlow("")

    /** Bumped (wall-clock ms) every time a download finishes, success or not. */
    val finished = MutableStateFlow(0L)
    val lastResult = MutableStateFlow<Boolean?>(null)
    val error = MutableStateFlow<String?>(null)
}

/**
 * Foreground service that downloads a LiteRT-LM model file into
 * filesDir/models with a progress notification. Started from
 * Pengaturan > Asisten and continues in the background until done.
 */
class ModelDownloadService : Service() {
    // limitedParallelism(1): a restart cancels the previous job but the new
    // download only touches the .part file after the old one has unwound.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val modelId = intent?.getStringExtra(EXTRA_MODEL_ID)
        if (modelId.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ctx = applicationContext
        val svc = this
        ModelDownloadState.modelId.value = modelId
        ModelDownloadState.downloading.value = true
        ModelDownloadState.progress.value = 0
        ModelDownloadState.lastResult.value = null
        ModelDownloadState.error.value = null
        if (!startForegroundCompat(buildNotification(ctx, modelId, 0))) {
            // Could not go foreground (permission/type issue on this
            // Android version): fail cleanly instead of crashing.
            ModelDownloadState.downloading.value = false
            ModelDownloadState.lastResult.value = false
            ModelDownloadState.error.value = "Tidak bisa memulai unduhan di perangkat ini."
            ModelDownloadState.finished.value = System.currentTimeMillis()
            stopSelf()
            return START_NOT_STICKY
        }
        job?.cancel()
        job = scope.launch {
            val model = LocalLlm.modelById(modelId)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val ok = try {
                LocalLlm.downloadModel(ctx, model, { pct ->
                    ModelDownloadState.progress.value = pct
                    nm?.notify(NOTIF_ID, buildNotification(ctx, modelId, pct))
                }) { reason ->
                    ModelDownloadState.error.value = reason
                }
            } catch (e: Throwable) {
                ModelDownloadState.error.value = "Unduhan gagal: " + (e.message ?: "error")
                false
            }
            ModelDownloadState.downloading.value = false
            ModelDownloadState.lastResult.value = ok
            ModelDownloadState.finished.value = System.currentTimeMillis()
            svc.stopForeground(STOP_FOREGROUND_REMOVE)
            svc.stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification): Boolean {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_ID, notification)
            }
            return true
        } catch (e: Exception) {
            try {
                startForeground(NOTIF_ID, notification)
                return true
            } catch (e2: Exception) {
                return false
            }
        }
    }

    private fun buildNotification(ctx: Context, modelId: String, pct: Int): Notification {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Unduhan model AI", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val name = LocalLlm.modelById(modelId).name
        return NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_lightos)
            .setContentTitle("Mengunduh model AI")
            .setContentText(name + " · " + pct + "%")
            .setProgress(100, pct, pct == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val NOTIF_ID = 4711
        private const val CHANNEL_ID = "model_download"
        private const val EXTRA_MODEL_ID = "model_id"

        fun start(ctx: Context, modelId: String) {
            try {
                val intent = Intent(ctx, ModelDownloadService::class.java).putExtra(EXTRA_MODEL_ID, modelId)
                ContextCompat.startForegroundService(ctx, intent)
            } catch (e: Exception) {
                ModelDownloadState.downloading.value = false
                ModelDownloadState.lastResult.value = false
                ModelDownloadState.error.value = "Tidak bisa memulai unduhan di perangkat ini."
                ModelDownloadState.finished.value = System.currentTimeMillis()
                try {
                    Toast.makeText(ctx, "Tidak bisa memulai unduhan di perangkat ini: " + (e.message ?: "error"), Toast.LENGTH_LONG).show()
                } catch (ignored: Exception) {
                }
            }
        }

        fun cancel(ctx: Context) {
            ctx.stopService(Intent(ctx, ModelDownloadService::class.java))
            ModelDownloadState.downloading.value = false
        }
    }
}
