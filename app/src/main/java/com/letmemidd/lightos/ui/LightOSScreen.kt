package com.letmemidd.lightos.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letmemidd.lightos.launcher.LauncherApp
import com.letmemidd.lightos.launcher.launchLauncherApp
import com.letmemidd.lightos.launcher.loadLauncherApps
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// LightOS MVP home screen, rebuilt from the HTML preview (preview/index.html).
// The AI conversation is a stub for now (simulated samples); the real local
// model integration comes after an on-device spike on the GT 30 Pro.
// ---------------------------------------------------------------------------

private data class ToolDef(val id: String, val label: String, val desc: String)

private enum class LpView { Tools, Drawer, Config, AiFull, Detail }

private data class Exchange(val q: String, val a: String)

private val TOOL_ORDER = listOf(
    "telepon", "alarm", "album", "kalender", "kamera", "catatan",
    "pesan", "musik", "rute", "kalkulator", "timer", "cuaca",
    "hotspot", "authenticator", "game", "pengaturan"
)

private val TOOLS: Map<String, ToolDef> = listOf(
    ToolDef("telepon", "Telepon", "Membuka aplikasi Telepon asli di GT 30 Pro untuk panggilan."),
    ToolDef("pesan", "Pesan", "Membuka aplikasi pesan/SMS asli."),
    ToolDef("kamera", "Kamera", "Membuka Kamera asli GT 30 Pro. Hasil foto tetap berwarna seperti aslinya — yang hitam-putih hanya permukaan LightOS."),
    ToolDef("album", "Album", "Membuka galeri foto asli."),
    ToolDef("musik", "Musik", "Membuka aplikasi musik pilihanmu."),
    ToolDef("rute", "Rute", "Membuka Peta dan navigasi."),
    ToolDef("catatan", "Catatan", "Membuka aplikasi catatan."),
    ToolDef("kalkulator", "Kalkulator", "Membuka kalkulator."),
    ToolDef("alarm", "Alarm", "Membuka jam/alarm asli."),
    ToolDef("timer", "Timer", "Membuka timer/stopwatch asli."),
    ToolDef("kalender", "Kalender", "Membuka kalender asli."),
    ToolDef("cuaca", "Cuaca", "Membuka informasi cuaca pilihanmu."),
    ToolDef("hotspot", "Hotspot", "Membuka pengaturan hotspot Android."),
    ToolDef("authenticator", "Authenticator", "Membuka aplikasi kode verifikasi 2FA."),
    ToolDef("game", "Game Space", "Jalan keluar ke mode gaming GT 30 Pro — permainan favoritmu tetap satu ketukan pergi, tanpa memenuhi home."),
    ToolDef("pengaturan", "Pengaturan LightOS", "Mengatur tools yang tampil, urutan daftar, dan tampilan. Membuka layar Pengaturan Tools.")
).associateBy { it.id }

// --- local persistence (tools visibility + voice toggle) ---

private fun loadVisibleTools(ctx: Context): Set<String> {
    val prefs = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    val saved = prefs.getStringSet("visible_tools", null)
    return if (saved == null) TOOL_ORDER.toSet() else saved.toSet()
}

private fun saveVisibleTools(ctx: Context, set: Set<String>) {
    ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        .edit().putStringSet("visible_tools", set).apply()
}

private fun loadVoiceOn(ctx: Context): Boolean =
    ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        .getBoolean("ai_voice_on", true)

private fun saveVoiceOn(ctx: Context, on: Boolean) {
    ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        .edit().putBoolean("ai_voice_on", on).apply()
}

// --- status strip data ---

private fun batteryPct(ctx: Context): Int {
    val bm = ctx.getSystemService(BatteryManager::class.java) ?: return -1
    return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
}

private fun nextAlarmLabel(ctx: Context): String? {
    val am = ctx.getSystemService(AlarmManager::class.java) ?: return null
    val info = am.nextAlarmClock ?: return null
    val fmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))
    return "Alarm " + fmt.format(Date(info.triggerTime))
}

// --- opening the real system apps behind each tool ---

private fun tryStart(ctx: Context, intent: Intent): Boolean = try {
    ctx.startActivity(intent)
    true
} catch (e: Exception) {
    false
}

private fun launchPackage(ctx: Context, vararg pkgs: String): Boolean {
    for (pkg in pkgs) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null && tryStart(ctx, intent)) return true
    }
    return false
}

private fun launchToolIntent(ctx: Context, id: String): Boolean = when (id) {
    "telepon" -> tryStart(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
    "pesan" -> tryStart(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("sms:"))) ||
        tryStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("sms:")))
    "kamera" -> tryStart(ctx, Intent(MediaStore.ACTION_IMAGE_CAPTURE))
    "album" -> tryStart(ctx, Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI))
    "kalender" -> tryStart(ctx, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI)) ||
        launchPackage(ctx, "com.google.android.calendar", "com.android.calendar")
    "alarm" -> tryStart(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS)) ||
        tryStart(ctx, Intent(AlarmClock.ACTION_SET_ALARM))
    "musik" -> tryStart(ctx, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)) ||
        launchPackage(ctx, "com.google.android.apps.youtube.music", "com.spotify.music", "com.android.music") ||
        tryStart(ctx, Intent(Intent.ACTION_VIEW, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI))
    "rute" -> tryStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=Kudus"))) ||
        launchPackage(ctx, "com.google.android.apps.maps")
    "kalkulator" -> launchPackage(
        ctx,
        "com.google.android.calculator", "com.android.calculator2", "com.miui.calculator",
        "com.coloros.calculator", "com.infinix.calculator", "com.oneplus.calculator"
    )
    "timer" -> tryStart(
        ctx,
        Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, 300)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Timer")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    ) || tryStart(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS))
    "catatan" -> launchPackage(
        ctx,
        "com.google.android.keep", "com.infinix.note", "com.miui.notes",
        "com.coloros.note", "com.samsung.android.app.notes"
    )
    "hotspot" -> tryStart(ctx, Intent(Settings.ACTION_WIRELESS_SETTINGS)) ||
        tryStart(ctx, Intent(Settings.ACTION_SETTINGS))
    "game" -> launchPackage(ctx, "com.infinix.gamespace", "com.infinix.gamezone", "com.transsion.gamezone")
    else -> false
}

// --- AI stub (preview simulation; real local model later) ---

private val AI_SAMPLES = listOf(
    Pair("Apa cuaca di Kudus hari ini?", "Di Kudus hari ini cerah, sekitar 29 derajat. Cocok untuk jalan sore."),
    Pair("Ringkaskan catatan belanjaku", "Belanja: beras, telur, kopi, dan sabun — masih di bawah seratus ribu."),
    Pair("Jam berapa alarm berikutnya?", "Alarm berikutnya pukul 06:00.")
)

private fun aiMockAnswer(q: String): String {
    val t = q.lowercase(Locale.forLanguageTag("id-ID"))
    return when {
        t.contains("alarm") -> "Alarm berikutnya pukul 06:00."
        t.contains("cuaca") -> "Di Kudus hari ini cerah, sekitar 29 derajat."
        t.contains("belajar") || t.contains("ingat") -> "Siap — pengingatnya saya catat."
        else -> "Baik, saya mengerti. Saya bantu selesaikan itu."
    }
}

private val GrayText = Color(0xFFA1A1AA)
private val GrayDim = Color(0xFF71717A)
private val GrayQ = Color(0xFF8B8B93)

@Composable
fun LightOSScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var view by remember { mutableStateOf(LpView.Tools) }
    var detailTool by remember { mutableStateOf<ToolDef?>(null) }
    var visibleIds by remember { mutableStateOf(loadVisibleTools(ctx)) }

    val orderedTools = remember { TOOL_ORDER.mapNotNull { TOOLS[it] } }
    val visibleTools = orderedTools.filter { it.id in visibleIds }

    var selectedId by remember(visibleIds) {
        mutableStateOf(visibleTools.firstOrNull()?.id ?: "telepon")
    }
    LaunchedEffect(visibleTools) {
        if (visibleTools.isNotEmpty() && visibleTools.none { it.id == selectedId }) {
            selectedId = visibleTools.first().id
        }
    }

    val listState = rememberLazyListState()

    // live clock + strip data
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000)
        }
    }
    val idLocale = remember { Locale.forLanguageTag("id-ID") }
    val timeText = remember(now) { SimpleDateFormat("HH:mm", idLocale).format(now) }
    val dateText = remember(now) {
        DateFormat.getDateInstance(DateFormat.FULL, idLocale).format(now)
    }
    val minuteKey = remember(now) { now.time / 60000L }
    val battery = remember(minuteKey) { batteryPct(ctx) }
    val alarmLabel = remember(minuteKey) { nextAlarmLabel(ctx) }

    // drawer apps
    var drawerApps by remember { mutableStateOf<List<LauncherApp>>(emptyList()) }
    LaunchedEffect(Unit) {
        drawerApps = withContext(Dispatchers.IO) { loadLauncherApps(ctx) }
    }
    var drawerQuery by remember { mutableStateOf("") }
    val filteredApps = remember(drawerApps, drawerQuery) {
        if (drawerQuery.isBlank()) drawerApps
        else drawerApps.filter { it.label.contains(drawerQuery, ignoreCase = true) }
    }

    // --- AI stub state ---
    var exchanges by remember {
        mutableStateOf(
            listOf(
                Exchange(
                    "Buatkan pengingat belajar jam 7 malam",
                    "Siap — pengingat belajar pukul 19:00 dibuat."
                )
            )
        )
    }
    var aiBusy by remember { mutableStateOf(false) }
    var aiListening by remember { mutableStateOf(false) }
    var aiStreamingText by remember { mutableStateOf("") }
    var aiCurrentQ by remember { mutableStateOf("") }
    var aiInput by remember { mutableStateOf("") }
    var voiceOn by remember { mutableStateOf(loadVoiceOn(ctx)) }
    var aiJob by remember { mutableStateOf<Job?>(null) }
    var sampleIdx by remember { mutableStateOf(0) }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val engine = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                try { tts?.setLanguage(idLocale) } catch (e: Exception) { }
            }
        }
        tts = engine
        onDispose {
            try { engine.stop(); engine.shutdown() } catch (e: Exception) { }
        }
    }

    val speak: (String) -> Unit = { text ->
        if (voiceOn) {
            try { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lightos-ai") } catch (e: Exception) { }
        }
    }

    val startAnswer: (String, String) -> Unit = { q, answer ->
        aiBusy = true
        aiCurrentQ = q
        aiStreamingText = ""
        speak(answer)
        aiJob?.cancel()
        aiJob = scope.launch {
            val words = answer.split(" ")
            var completed = false
            try {
                for (i in words.indices) {
                    aiStreamingText = words.take(i + 1).joinToString(" ")
                    delay(85)
                }
                completed = true
            } finally {
                if (completed) {
                    exchanges = exchanges + Exchange(q, answer)
                    aiBusy = false
                    aiJob = null
                }
            }
        }
    }

    val stopAi: () -> Unit = {
        val partial = aiStreamingText
        val q = aiCurrentQ
        aiJob?.cancel()
        aiJob = null
        if (q.isNotEmpty()) {
            val shown = if (partial.isBlank()) "…dihentikan." else partial + " …dihentikan."
            exchanges = exchanges + Exchange(q, shown)
        }
        aiBusy = false
        aiListening = false
        aiStreamingText = ""
        aiCurrentQ = ""
        try { tts?.stop() } catch (e: Exception) { }
    }

    val onMic: () -> Unit = {
        if (!aiBusy) {
            aiBusy = true
            aiListening = true
            aiJob = scope.launch {
                try {
                    delay(1000)
                    aiListening = false
                    val smp = AI_SAMPLES[sampleIdx % AI_SAMPLES.size]
                    sampleIdx++
                    startAnswer(smp.first, smp.second)
                } catch (e: CancellationException) {
                    aiListening = false
                    throw e
                }
            }
        }
    }

    val onSendText: () -> Unit = {
        val q = aiInput.trim()
        if (q.isNotEmpty() && !aiBusy) {
            aiInput = ""
            startAnswer(q, aiMockAnswer(q))
        }
    }

    fun openTool(tool: ToolDef) {
        selectedId = tool.id
        when (tool.id) {
            "pengaturan" -> view = LpView.Config
            "cuaca", "authenticator" -> {
                detailTool = tool
                view = LpView.Detail
            }
            else -> if (!launchToolIntent(ctx, tool.id)) {
                detailTool = tool
                view = LpView.Detail
            }
        }
    }

    val onWheel: () -> Unit = {
        if (visibleTools.isNotEmpty()) {
            val idx = visibleTools.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
            val nextIdx = (idx + 1) % visibleTools.size
            selectedId = visibleTools[nextIdx].id
            scope.launch { listState.animateScrollToItem(nextIdx) }
        }
    }

    val onShutter: () -> Unit = {
        TOOLS["kamera"]?.let { openTool(it) }
    }

    BackHandler(enabled = view != LpView.Tools) {
        view = LpView.Tools
    }

    val latest = exchanges.lastOrNull()
    val stripText = when {
        aiListening -> "Mendengarkan…"
        aiBusy -> "Menjawab…"
        else -> listOfNotNull(alarmLabel, if (battery >= 0) "Baterai $battery%" else null)
            .joinToString(" • ")
            .ifEmpty { "LightOS" }
    }
    val echoText = when {
        aiBusy && aiCurrentQ.isNotEmpty() -> aiCurrentQ
        aiBusy -> ""
        else -> latest?.q ?: ""
    }
    val aDisplay = if (aiBusy) aiStreamingText + " ▌" else (latest?.a ?: "")

    val dotsProgress by remember(listState, visibleTools.size) {
        derivedStateOf {
            val total = visibleTools.size
            if (total <= 4) {
                0.5f
            } else {
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                val start = listState.firstVisibleItemIndex +
                    if (first != null && first.size > 0) {
                        listState.firstVisibleItemScrollOffset.toFloat() / first.size.toFloat()
                    } else 0f
                (start / (total - 4).toFloat()).coerceIn(0f, 1f)
            }
        }
    }
    val activeDot = when {
        dotsProgress < 0.34f -> 0
        dotsProgress > 0.66f -> 2
        else -> 1
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val pageW = maxWidth
                val pageH = maxHeight
                val zonePad = pageW * 0.073f
                val aiTopH = (pageH * 0.11f).coerceAtLeast(58.dp)

                Column(Modifier.fillMaxSize()) {
                    // ---- top AI panel: status strip + latest answer (tap to open full chat) ----
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(aiTopH)
                            .padding(horizontal = zonePad)
                            .clipToBounds()
                            .clickable(enabled = exchanges.isNotEmpty() || aiBusy) { view = LpView.AiFull }
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            Text(
                                stripText,
                                color = if (aiBusy) Color.White else GrayText,
                                fontSize = 10.sp,
                                letterSpacing = 1.4.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(4.dp))
                            if (aDisplay.isNotEmpty()) {
                                Text(
                                    aDisplay,
                                    color = Color(0xFFFAFAFA),
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // ---- earpiece line ----
                    Box(
                        Modifier.fillMaxWidth().height(22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .width(pageW * 0.28f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF0A0A0A))
                                .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                        )
                    }

                    // ---- main screen area ----
                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = zonePad)
                    ) {
                        val screenH = maxHeight
                        when (view) {
                            LpView.Tools -> {
                                Column(Modifier.fillMaxSize()) {
                                    Text(
                                        timeText,
                                        color = Color.White,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Light,
                                        lineHeight = 38.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        dateText,
                                        color = GrayText,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    BoxWithConstraints(Modifier.fillMaxSize()) {
                                        val rowH = maxHeight / 4.04f
                                        if (visibleTools.isEmpty()) {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text(
                                                    "Tidak ada tools.\nAktifkan di Pengaturan Tools.",
                                                    color = GrayText,
                                                    fontSize = 14.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        } else {
                                            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                                                itemsIndexed(visibleTools, key = { _, t -> t.id }) { _, tool ->
                                                    Box(
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .height(rowH)
                                                            .clickable { openTool(tool) },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            tool.label,
                                                            color = Color.White,
                                                            fontSize = 23.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            textAlign = TextAlign.Center,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.Drawer -> {
                                Column(Modifier.fillMaxSize()) {
                                    Text(
                                        "Semua Aplikasi",
                                        color = Color.White,
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Light,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    BasicTextField(
                                        value = drawerQuery,
                                        onValueChange = { drawerQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(50))
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        decorationBox = { inner ->
                                            if (drawerQuery.isEmpty()) {
                                                Text("Cari aplikasi…", color = GrayDim, fontSize = 14.sp)
                                            }
                                            inner()
                                        }
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    LazyColumn(Modifier.fillMaxSize()) {
                                        itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { _, app ->
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clickable { launchLauncherApp(ctx, app) }
                                                    .padding(vertical = 11.dp, horizontal = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(app.label, color = Color.White, fontSize = 16.sp, maxLines = 1)
                                                Text("Android", color = GrayDim, fontSize = 12.sp)
                                            }
                                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                        }
                                    }
                                }
                            }

                            LpView.Config -> {
                                Column(Modifier.fillMaxSize()) {
                                    Text(
                                        "Atur Tools",
                                        color = Color.White,
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Light,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    LazyColumn(Modifier.fillMaxSize()) {
                                        itemsIndexed(orderedTools, key = { _, t -> t.id }) { _, tool ->
                                            val on = tool.id in visibleIds
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 10.5.dp, horizontal = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(tool.label, color = Color.White, fontSize = 16.sp, maxLines = 1)
                                                Box(
                                                    Modifier
                                                        .clip(RoundedCornerShape(50))
                                                        .background(if (on) Color.White else Color.Transparent)
                                                        .border(
                                                            1.dp,
                                                            if (on) Color.White else Color.White.copy(alpha = 0.4f),
                                                            RoundedCornerShape(50)
                                                        )
                                                        .clickable {
                                                            val newSet = visibleIds.toMutableSet()
                                                            if (tool.id in visibleIds) newSet.remove(tool.id) else newSet.add(tool.id)
                                                            visibleIds = newSet
                                                            saveVisibleTools(ctx, newSet)
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        if (on) "Tampil" else "Sembunyi",
                                                        color = if (on) Color.Black else Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier.width(64.dp)
                                                    )
                                                }
                                            }
                                            HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
                                        }
                                    }
                                }
                            }

                            LpView.AiFull -> {
                                Column(Modifier.fillMaxSize()) {
                                    Text(
                                        "Asisten",
                                        color = Color.White,
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Light,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                                        itemsIndexed(exchanges, key = { idx, _ -> idx }) { _, ex ->
                                            AiLineRow(who = "Kamu", text = ex.q, isUser = true)
                                            AiLineRow(who = "Asisten", text = ex.a, isUser = false)
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    BackPill { view = LpView.Tools }
                                    Spacer(Modifier.height(10.dp))
                                }
                            }

                            LpView.Detail -> {
                                val tool = detailTool
                                Column(Modifier.fillMaxSize().padding(top = 18.dp)) {
                                    if (tool != null) {
                                        Text(tool.label, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Normal)
                                        Spacer(Modifier.height(10.dp))
                                        Text(tool.desc, color = GrayText, fontSize = 14.sp, lineHeight = 22.sp)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    BackPill { view = LpView.Tools }
                                    Spacer(Modifier.height(12.dp))
                                }
                            }
                        }

                        // overlays only on the tools home (preview parity)
                        if (view == LpView.Tools) {
                            // scroll dots: centre at 56% of the screen area
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-9).dp, y = screenH * 0.56f - 17.dp)
                            ) {
                                ScrollDots(activeDot)
                            }
                            // wheel (knob): its centre aligns with the middle dot
                            Box(
                                Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = (-9).dp, y = screenH * 0.56f - 31.dp)
                            ) {
                                WheelKnob(onWheel)
                            }
                            // shutter (right side)
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 7.dp, y = screenH * 0.17f)
                            ) {
                                SideButton(width = 11.dp, height = 46.dp, onClick = onShutter)
                            }
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 6.dp, y = screenH * 0.31f)
                            ) {
                                SideButton(width = 9.dp, height = 34.dp, onClick = {})
                            }
                        }
                    }

                    // ---- bottom AI controls: question echo + icon-only row (wide text field) ----
                    Column(Modifier.fillMaxWidth().padding(horizontal = zonePad)) {
                        Box(
                            Modifier.fillMaxWidth().height(18.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (echoText.isNotEmpty()) {
                                Text(
                                    echoText,
                                    color = GrayQ,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                        CircleIconButton(
                            icon = Icons.Default.Mic,
                            desc = "Bicara",
                            onClick = onMic,
                            active = aiListening
                        )
                        BasicTextField(
                            value = aiInput,
                            onValueChange = { aiInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { onSendText() }),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 14.dp),
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                    if (aiInput.isEmpty()) {
                                        Text("Pesan…", color = GrayDim, fontSize = 13.sp)
                                    }
                                    inner()
                                }
                            }
                        )
                        CircleIconButton(
                            icon = if (aiBusy) Icons.Default.Stop else Icons.Default.Send,
                            desc = if (aiBusy) "Stop" else "Kirim",
                            onClick = { if (aiBusy) stopAi() else onSendText() }
                        )
                        CircleIconButton(
                            icon = if (voiceOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            desc = "Suara jawaban",
                            onClick = {
                                voiceOn = !voiceOn
                                saveVoiceOn(ctx, voiceOn)
                                if (!voiceOn) {
                                    try { tts?.stop() } catch (e: Exception) { }
                                }
                            },
                            dimmed = !voiceOn
                        )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiLineRow(who: String, text: String, isUser: Boolean) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(
            who.uppercase(Locale.forLanguageTag("id-ID")),
            color = GrayDim,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = 7.dp)
        )
        Text(
            text,
            color = if (isUser) Color(0xFFFAFAFA) else Color(0xFFE4E4E7),
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun BackPill(onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text("‹ Kembali", color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun CircleIconButton(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
    active: Boolean = false,
    dimmed: Boolean = false
) {
    Box(
        Modifier
            .size(48.dp)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.Transparent)
                .border(1.dp, if (active) Color.White else Color.White.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = desc,
                tint = when {
                    active -> Color.Black
                    dimmed -> Color.White.copy(alpha = 0.45f)
                    else -> Color.White
                },
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ScrollDots(active: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(3) { i ->
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (i == active) Color.White else Color.Transparent)
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
            )
        }
    }
}

@Composable
private fun WheelKnob(onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 32.dp, height = 62.dp)
            .clickable { onClick() }
    ) {
        val shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 3.dp, bottomEnd = 3.dp)
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .size(width = 15.dp, height = 62.dp)
                .clip(shape)
                .background(Color(0xFF050505))
                .border(1.dp, Color.Black, shape)
        ) {
            Column(Modifier.fillMaxSize()) {
                repeat(16) { idx ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(if (idx % 2 == 0) Color(0xFF3A3A3E) else Color(0xFF050505))
                    )
                }
            }
        }
    }
}

@Composable
private fun SideButton(width: Dp, height: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 28.dp, height = height)
            .clickable { onClick() }
    ) {
        val shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp, topStart = 3.dp, bottomStart = 3.dp)
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .size(width = width, height = height)
                .clip(shape)
                .background(Color(0xFF17171A))
                .border(1.dp, Color.Black, shape)
        )
    }
}
