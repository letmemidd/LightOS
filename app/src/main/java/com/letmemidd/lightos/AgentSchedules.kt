package com.letmemidd.lightos

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Scheduled agent jobs (v1.2.60), each behind its own on/off switch:
 *  - Morning briefing: a daily inexact/exact alarm (user-chosen time)
 *    enqueues [MorningBriefingWorker], which composes calendar +
 *    notifications (+ optional web news / email subjects / offline
 *    voice) and posts it as a notification. Rescheduled on boot.
 *  - Web watcher: periodic WorkManager job (hourly, online only)
 *    fingerprinting the top result of each watched query and
 *    notifying on change ([WebWatchWorker]).
 * Defaults are OFF: nothing runs until the user enables a job.
 */
object AgentSchedules {

    const val ACTION_BRIEFING_ALARM = "com.letmemidd.lightos.BRIEFING_ALARM"
    const val PREF_BRIEFING_ON = "briefing_on"
    const val PREF_BRIEFING_TIME = "briefing_time"
    const val PREF_BRIEFING_NEWS = "briefing_news"
    const val PREF_BRIEFING_VOICE = "briefing_voice"
    const val PREF_WATCH_ON = "watch_on"

    private const val BRIEFING_CHANNEL = "briefing_pagi"
    private const val WATCH_CHANNEL = "pemantau_web"
    private const val BRIEFING_NOTIF_ID = 7305
    private const val WATCH_NOTIF_ID = 7306
    private const val BRIEFING_PI_CODE = 7311

    fun prefs(ctx: Context) = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)

    fun briefingOn(ctx: Context): Boolean = prefs(ctx).getBoolean(PREF_BRIEFING_ON, false)

    fun briefingTime(ctx: Context): String = prefs(ctx).getString(PREF_BRIEFING_TIME, "06:00") ?: "06:00"

    private fun parseTime(text: String): Pair<Int, Int> {
        val parts = text.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 6
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h.coerceIn(0, 23) to m.coerceIn(0, 59)
    }

    private fun nextOccurrence(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    private fun briefingPendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, BriefingReceiver::class.java).setAction(ACTION_BRIEFING_ALARM)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, BRIEFING_PI_CODE, intent, flags)
    }

    /** (Re)arms the daily briefing alarm from prefs; cancels when off. */
    fun rescheduleBriefing(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = briefingPendingIntent(ctx)
        try { am.cancel(pi) } catch (e: Exception) { }
        if (!briefingOn(ctx)) return
        val (h, m) = parseTime(briefingTime(ctx))
        val trigger = nextOccurrence(h, m)
        try {
            val exactOk = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (exactOk) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        } catch (e: Exception) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } catch (ignored: Exception) { }
        }
    }

    fun cancelBriefing(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        try { am.cancel(briefingPendingIntent(ctx)) } catch (e: Exception) { }
    }

    /** Runs the briefing once now (settings "Jalankan sekarang" too). */
    fun enqueueBriefingNow(ctx: Context, force: Boolean = true) {
        val req = OneTimeWorkRequestBuilder<MorningBriefingWorker>()
            .setInputData(Data.Builder().putBoolean("force", force).build())
            .build()
        WorkManager.getInstance(ctx).enqueue(req)
    }

    fun setWatcherEnabled(ctx: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!enabled) {
            wm.cancelUniqueWork("web_watcher")
            return
        }
        val req = PeriodicWorkRequestBuilder<WebWatchWorker>(1, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .build()
        wm.enqueueUniquePeriodicWork("web_watcher", androidx.work.ExistingPeriodicWorkPolicy.REPLACE, req)
    }

    fun ensureChannels(ctx: Context) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(BRIEFING_CHANNEL, "Briefing Pagi", NotificationManager.IMPORTANCE_DEFAULT)
            )
            nm.createNotificationChannel(
                NotificationChannel(WATCH_CHANNEL, "Pemantau Web", NotificationManager.IMPORTANCE_DEFAULT)
            )
        } catch (e: Exception) { }
    }

    fun postNotification(ctx: Context, channel: String, title: String, text: String, notifId: Int) {
        ensureChannels(ctx)
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AiPanelRequest.EXTRA_OPEN_AI, true)
        }
        val pi = PendingIntent.getActivity(
            ctx, notifId, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_lightos)
            .setContentTitle(title)
            .setContentText(text.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(notifId, notif)
        } catch (e: Exception) { }
    }
}

/** Daily briefing alarm + boot reschedule. Boot only re-arms; the
 *  alarm action runs the briefing for today. */
class BriefingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            AgentSchedules.rescheduleBriefing(context)
            return
        }
        if (action == AgentSchedules.ACTION_BRIEFING_ALARM) {
            AgentSchedules.enqueueBriefingNow(context, force = false)
            AgentSchedules.rescheduleBriefing(context)
        }
    }
}

class MorningBriefingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val force = inputData.getBoolean("force", false)
        if (!AgentSchedules.briefingOn(ctx) && !force) return Result.success()
        val text = try {
            buildBriefing(ctx)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Briefing gagal disusun: " + (e.message ?: "error")
        }
        AgentSchedules.postNotification(ctx, "briefing_pagi", "Briefing pagi LightOS", text, 7305)
        if (AgentSchedules.prefs(ctx).getBoolean(AgentSchedules.PREF_BRIEFING_VOICE, false)) {
            speakOffline(ctx, text)
        }
        return Result.success()
    }

    private suspend fun buildBriefing(ctx: Context): String {
        val idLocale = Locale.forLanguageTag("id-ID")
        val dateFmt = SimpleDateFormat("EEEE, d MMMM yyyy", idLocale)
        val sb = StringBuilder()
        sb.append("Briefing ").append(dateFmt.format(java.util.Date())).append(":")

        val agenda = try {
            AgentCore.execute(ctx, AgentAction.CalendarAgenda(0, 1), navigate = {})
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Kalender tidak bisa dibaca."
        }
        sb.append("\n\nJadwal hari ini:\n").append(agenda)

        val notifs = try {
            AgentCore.execute(ctx, AgentAction.NotifList, navigate = {})
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Notifikasi tidak bisa dibaca."
        }
        sb.append("\n\nNotifikasi:\n").append(notifs.take(900))

        if (AgentSchedules.prefs(ctx).getBoolean(AgentSchedules.PREF_BRIEFING_NEWS, true)) {
            try {
                val results = WebSearch.search("Berita Indonesia hari ini", 3)
                if (results.isNotEmpty()) {
                    sb.append("\n\nBerita terkini:")
                    for (r in results) {
                        sb.append("\n• ").append(r.title)
                        if (r.snippet.isNotBlank()) sb.append(" — ").append(r.snippet.take(160))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // News is optional in the briefing.
            }
        }

        if (AgentProfiles.guruOn(ctx)) {
            try {
                val journalLines = JournalStore.todayLines(ctx)
                if (journalLines.isNotEmpty()) {
                    sb.append("\n\nJurnal mengajar hari ini:")
                    for (line in journalLines) sb.append("\n• ").append(line)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Journal is optional in the briefing.
            }
        }

        if (EmailTools.isOn(ctx) && EmailTools.loadAccount(ctx).configured) {
            try {
                val mails = EmailTools.fetchRecent(ctx, 5)
                if (mails.isNotEmpty()) {
                    sb.append("\n\nEmail terbaru:")
                    for (m in mails) {
                        sb.append("\n• ").append(m.from.ifBlank { "(pengirim ?)" })
                            .append(" — ").append(m.subject.ifBlank { "(tanpa subjek)" })
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sb.append("\n\nEmail: gagal dibaca (").append(e.message?.take(100) ?: "error").append(")")
            }
        }
        return sb.toString()
    }

    private fun speakOffline(ctx: Context, text: String) {
        try {
            if (!OwnTts.isReady(ctx)) return
            val spoken = text.replace(Regex("https?://\\S+"), "").take(2500)
            if (spoken.isBlank()) return
            val (samples, rate) = OwnTts.synthesize(ctx, spoken, 1f)
            if (samples.isEmpty()) return
            val track = android.media.AudioTrack(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
                android.media.AudioFormat.Builder()
                    .setEncoding(android.media.AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(rate)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
                samples.size * 4,
                android.media.AudioTrack.MODE_STREAM,
                android.media.AudioManager.AUDIO_SESSION_ID_GENERATE
            )
            track.play()
            var off = 0
            while (off < samples.size) {
                val n = track.write(samples, off, samples.size - off, android.media.AudioTrack.WRITE_BLOCKING)
                if (n <= 0) break
                off += n
            }
            try { track.stop() } catch (e: Exception) { }
            try { track.release() } catch (e: Exception) { }
        } catch (e: Exception) {
            // Voice briefings are best-effort; the notification stands.
        }
    }
}

/** Watched web queries + their last-seen fingerprints. */
object WebWatchStore {

    private const val KEY = "watch_queries_v1"

    fun load(ctx: Context): List<String> {
        val raw = AgentSchedules.prefs(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotEmpty() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(ctx: Context, items: List<String>) {
        val arr = JSONArray()
        for (i in items) arr.put(i)
        AgentSchedules.prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    fun add(ctx: Context, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return load(ctx)
        val items = load(ctx).toMutableList()
        if (items.none { it.equals(q, ignoreCase = true) }) items.add(q)
        val capped = items.take(10)
        save(ctx, capped)
        AgentSchedules.prefs(ctx).edit().remove(fpKey(q)).apply()
        return capped
    }

    fun remove(ctx: Context, query: String): List<String> {
        val kept = load(ctx).filter { !it.equals(query, ignoreCase = true) }
        save(ctx, kept)
        AgentSchedules.prefs(ctx).edit().remove(fpKey(query)).apply()
        return kept
    }

    fun fpKey(query: String): String = "watch_fp_" + query.lowercase().hashCode().toString(36)
}

class WebWatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!AgentSchedules.prefs(ctx).getBoolean(AgentSchedules.PREF_WATCH_ON, false)) {
            return Result.success()
        }
        val items = WebWatchStore.load(ctx)
        for (q in items) {
            try {
                val results = WebSearch.search(q, 3)
                val top = results.firstOrNull() ?: continue
                val fp = (top.url + "|" + top.title + "|" + top.snippet).hashCode().toString()
                val prefs = AgentSchedules.prefs(ctx)
                val key = WebWatchStore.fpKey(q)
                val prev = prefs.getString(key, null)
                if (prev == null) {
                    prefs.edit().putString(key, fp).apply()
                    continue
                }
                if (prev != fp) {
                    prefs.edit().putString(key, fp).apply()
                    AgentSchedules.postNotification(
                        ctx, "pemantau_web", "Perubahan web: $q",
                        top.title + "\n" + top.url, 7306
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One failed query must not block the others.
            }
        }
        return Result.success()
    }
}

/** Small helpers shared with the settings UI. */
object ScheduleUiHints {
    fun nextBriefingLabel(ctx: Context): String {
        val (h, m) = AgentSchedules.briefingTime(ctx).split(":").let {
            (it.getOrNull(0)?.toIntOrNull() ?: 6) to (it.getOrNull(1)?.toIntOrNull() ?: 0)
        }
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, h)
        cal.set(Calendar.MINUTE, m)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        val fmt = SimpleDateFormat("EEEE HH:mm", Locale.forLanguageTag("id-ID"))
        return fmt.format(cal.time)
    }

    fun openExactAlarmSettings(ctx: Context) {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (e: Exception) { }
    }
}
