package com.letmemidd.lightos.ui

import com.letmemidd.lightos.NotificationStore

import androidx.compose.ui.graphics.drawscope.DrawScope

import androidx.compose.animation.core.AnimationVector1D

import android.content.IntentFilter
import android.media.AudioFormat
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioTrack
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.SharedPreferences
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.letmemidd.lightos.launcher.LauncherApp
import com.letmemidd.lightos.launcher.launchLauncherApp
import com.letmemidd.lightos.launcher.loadLauncherApps
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.letmemidd.lightos.AgentAction
import com.letmemidd.lightos.CloudLlm
import com.letmemidd.lightos.LocalLlm
import com.letmemidd.lightos.ModelDownloadService
import com.letmemidd.lightos.ModelDownloadState
import com.letmemidd.lightos.OwnAsr
import com.letmemidd.lightos.AgentCore
import com.letmemidd.lightos.OwnTts
import com.letmemidd.lightos.AgentProfiles
import com.letmemidd.lightos.AgentSchedules
import com.letmemidd.lightos.EmailTools
import com.letmemidd.lightos.ScheduleUiHints
import com.letmemidd.lightos.TaskHistory
import com.letmemidd.lightos.WebWatchStore
import com.letmemidd.lightos.AgentTasks
import com.letmemidd.lightos.AttachedDocument
import com.letmemidd.lightos.DocumentReader
import com.letmemidd.lightos.buildAssistantSystemPrompt
import com.letmemidd.lightos.samplerForTemp
import com.letmemidd.lightos.sanitizeLessons
import com.letmemidd.lightos.stripModelThinking
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// LightOS MVP home screen, rebuilt from the HTML preview (preview/index.html).
// The AI conversation is a stub for now (simulated samples); the real local
// model integration comes after an on-device spike on the GT 30 Pro.
// ---------------------------------------------------------------------------

private data class ToolDef(val id: String, val label: String, val desc: String)

private enum class LpView { Tools, Folder, FolderNew, FolderEdit, Drawer, Config, ConfigDisplay, ConfigTools, ConfigPermission, ConfigGesture, ConfigAssistant, ConfigKeyboard, ConfigAgent, AiFull, Detail, Agent }

private enum class KnobMode { Nav, Volume, Bright }
private enum class VolSub { Normal, Vibrate, Silent }

private data class Exchange(val q: String, val a: String)

private val TOOL_ORDER = listOf(
    "telepon", "alarm", "album", "kalender", "kamera", "catatan",
    "pesan", "musik", "rute", "kalkulator", "timer", "cuaca",
    "hotspot", "authenticator", "game", "absensi", "nilai",
    "jurnal-ajar", "materi", "soal", "agen", "pengaturan"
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
    ToolDef("absensi", "Absensi", "Membuka daftar absensi siswa."),
    ToolDef("nilai", "Nilai", "Membuka daftar nilai siswa."),
    ToolDef("jurnal-ajar", "Jurnal Ajar", "Membuka jurnal mengajar harian."),
    ToolDef("materi", "Materi", "Membuka bahan dan dokumen materi ajar."),
    ToolDef("soal", "Soal", "Membuka kumpulan soal dan latihan."),
    ToolDef("agen", "Agen", "Satu aplikasi agen AI bawaan LightOS: pilih OpenClaw (operator), Hermes Agent (perencana), atau OpenBot (pengendali perangkat)."),
    ToolDef("pengaturan", "Pengaturan LightOS", "Mengatur tools yang tampil, urutan daftar, dan tampilan. Membuka layar Pengaturan Tools.")
).associateBy { it.id }

// --- built-in agent apps (v1.2.55): LightOS-native agents living in the Alat
// folder, running on the same AI core (AgentCore commands, bare-app search,
// local model, cloud) with their own name, role and quick-command chips.
private data class AgentDef(val id: String, val name: String, val tagline: String, val role: String, val chips: List<String>)

private val AGENTS: Map<String, AgentDef> = listOf(
    AgentDef(
        "openclaw", "OpenClaw",
        "Operator perangkat terbuka — menjalankan perintah dan membuka aplikasi.",
        "operator perangkat yang langsung menjalankan perintah pengguna",
        listOf("Baca layar", "Jam berapa sekarang", "Buka pengaturan")
    ),
    AgentDef(
        "hermes", "Hermes Agent",
        "Perencana dan penalar — menyusun langkah, menghitung, merangkum.",
        "perencana yang memecah tugas menjadi langkah-langkah jelas",
        listOf("Hitung 1250 * 48", "Buatkan rencana belajar 3 hari", "Apa bahasa Inggrisnya terima kasih")
    ),
    AgentDef(
        "openbot", "OpenBot",
        "Pengendali perangkat — senter, timer, notifikasi, dan kontrol cepat.",
        "pengendali perangkat yang menjawab singkat dan langsung bertindak",
        listOf("Nyalakan senter", "Baca notifikasi", "Buat timer 5 menit")
    )
).associateBy { it.id }

// --- folders (homescreen groups, persisted as JSON in prefs) ---

private data class FolderDef(val id: String, val label: String, val tools: List<String>, val pkgTools: Map<String, String> = emptyMap())

private fun defaultFolders(): List<FolderDef> = listOf(
    FolderDef("komunikasi", "Komunikasi", listOf("telepon", "pesan")),
    FolderDef("kerja", "Kerja", listOf("absensi", "nilai", "jurnal-ajar", "materi", "soal")),
    FolderDef("media", "Media", listOf("kamera", "album", "musik", "game")),
    FolderDef("waktu", "Waktu", listOf("alarm", "timer", "kalender", "cuaca")),
    FolderDef("alat", "Alat", listOf("catatan", "kalkulator", "rute", "hotspot", "authenticator", "agen", "pengaturan"))
)

private fun loadFolders(ctx: Context): List<FolderDef> {
    val prefs = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("folders_v1", null) ?: return defaultFolders()
    return try {
        val arr = JSONArray(raw)
        val out = mutableListOf<FolderDef>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optString("id", "")
            val label = obj.optString("label", "")
            if (id.isBlank() || label.isBlank()) continue
            val toolsArr = obj.optJSONArray("tools") ?: JSONArray()
            val tools = mutableListOf<String>()
            for (j in 0 until toolsArr.length()) {
                val tid = toolsArr.optString(j, "")
                if ((TOOLS.containsKey(tid) || tid.startsWith("pkg:")) && tid !in tools) tools.add(tid)
            }
            val pkgObj = obj.optJSONObject("pkgTools")
            val pkgTools = mutableMapOf<String, String>()
            if (pkgObj != null) {
                pkgObj.keys().forEach { k ->
                    val lbl = pkgObj.optString(k)
                    if (lbl.isNotBlank()) pkgTools[k] = lbl
                }
            }
            out.add(FolderDef(id, label, tools, pkgTools))
        }
        // v1.2.56 migration (one-time): the three separate agent entries
        // merge into a single "Agen" app in the Alat folder. The flag
        // makes this run once, so removing it from the folder sticks.
        var changed = false
        if (!prefs.getBoolean("mig_agen_folder", false)) {
            val alatIdx = out.indexOfFirst { it.id == "alat" }
            if (alatIdx >= 0) {
                val f = out[alatIdx]
                val tools = f.tools.filter { it != "openclaw" && it != "hermes" && it != "openbot" }.toMutableList()
                if ("agen" !in tools) {
                    val pos = tools.indexOf("pengaturan").let { if (it >= 0) it else tools.size }
                    tools.add(pos, "agen")
                }
                if (tools != f.tools) {
                    out[alatIdx] = f.copy(tools = tools)
                    changed = true
                }
            }
            prefs.edit().putBoolean("mig_agen_folder", true).apply()
        }
        val merged = if (out.isEmpty()) defaultFolders() else out
        if (changed) saveFolders(ctx, merged)
        merged
    } catch (e: Exception) {
        defaultFolders()
    }
}

private fun saveFolders(ctx: Context, folders: List<FolderDef>) {
    val arr = JSONArray()
    for (f in folders) {
        val obj = JSONObject()
        obj.put("id", f.id)
        obj.put("label", f.label)
        val tools = JSONArray()
        for (t in f.tools) tools.put(t)
        obj.put("tools", tools)
        if (f.pkgTools.isNotEmpty()) {
            val pkgObj = JSONObject()
            f.pkgTools.forEach { (k, v) -> pkgObj.put(k, v) }
            obj.put("pkgTools", pkgObj)
        }
        arr.put(obj)
    }
    ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        .edit().putString("folders_v1", arr.toString()).apply()
}

private fun loadLabelOverrides(ctx: Context): Map<String, String> {
    val raw = lightosPrefs(ctx).getString("app_label_overrides_v1", null) ?: return emptyMap()
    return try {
        val obj = JSONObject(raw)
        val out = mutableMapOf<String, String>()
        obj.keys().forEach { k ->
            obj.optString(k).takeIf { it.isNotBlank() }?.let { out[k] = it }
        }
        out
    } catch (e: Exception) { emptyMap() }
}

private fun saveLabelOverrides(ctx: Context, map: Map<String, String>) {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, v) }
    lightosPrefs(ctx).edit().putString("app_label_overrides_v1", obj.toString()).apply()
}

private fun loadHiddenApps(ctx: Context): Set<String> =
    lightosPrefs(ctx).getStringSet("hidden_apps_v1", emptySet())?.toSet() ?: emptySet()

private fun saveHiddenApps(ctx: Context, set: Set<String>) {
    lightosPrefs(ctx).edit().putStringSet("hidden_apps_v1", set).apply()
}

private fun folderVisibleTools(folder: FolderDef, visibleIds: Set<String>): List<ToolDef> =
    folder.tools.mapNotNull { tid ->
        TOOLS[tid] ?: if (tid.startsWith("pkg:")) {
            val pkg = tid.removePrefix("pkg:")
            folder.pkgTools[pkg]?.let { ToolDef(tid, it, pkg) }
        } else null
    }.filter { it.id in visibleIds || it.id.startsWith("pkg:") }

// --- local persistence (tools visibility + voice toggle) ---

private fun loadVisibleTools(ctx: Context): Set<String> {
    val prefs = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
    val saved = prefs.getStringSet("visible_tools", null)
    if (saved == null) return TOOL_ORDER.toSet()
    // v1.2.56 migration (one-time): the single "Agen" tool starts visible;
    // the flag keeps this from re-adding it after the user hides it.
    if (!prefs.getBoolean("mig_agen_visible", false)) {
        val merged = saved.toSet() + "agen"
        prefs.edit().putStringSet("visible_tools", merged).putBoolean("mig_agen_visible", true).apply()
        return merged
    }
    return saved.toSet()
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

private fun lightosPrefs(ctx: Context): SharedPreferences =
    ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)

private fun loadTextSizeId(ctx: Context): String =
    when (lightosPrefs(ctx).getString("text_size_id", "standard")) {
        "small", "large" -> lightosPrefs(ctx).getString("text_size_id", "standard")!!
        else -> "standard"
    }

private fun saveTextSizeId(ctx: Context, id: String) {
    lightosPrefs(ctx).edit().putString("text_size_id", id).apply()
}

private fun loadFontId(ctx: Context): String {
    val id = lightosPrefs(ctx).getString("font_id", "roboto") ?: "roboto"
    return if (id in FONT_CYCLE) id else "roboto"
}

private fun saveFontId(ctx: Context, id: String) {
    lightosPrefs(ctx).edit().putString("font_id", id).apply()
}

private fun loadAsString(ctx: Context, key: String, def: String): String =
    lightosPrefs(ctx).getString(key, def) ?: def
private fun saveAsString(ctx: Context, key: String, v: String) =
    lightosPrefs(ctx).edit().putString(key, v).apply()
private fun loadAsBool(ctx: Context, key: String, def: Boolean): Boolean =
    lightosPrefs(ctx).getBoolean(key, def)
private fun saveAsBool(ctx: Context, key: String, v: Boolean) =
    lightosPrefs(ctx).edit().putBoolean(key, v).apply()
private fun loadAsFloat(ctx: Context, key: String, def: Float): Float =
    lightosPrefs(ctx).getFloat(key, def)
private fun saveAsFloat(ctx: Context, key: String, v: Float) =
    lightosPrefs(ctx).edit().putFloat(key, v).apply()
private fun loadAsInt(ctx: Context, key: String, def: Int): Int =
    lightosPrefs(ctx).getInt(key, def)
private fun saveAsInt(ctx: Context, key: String, v: Int) =
    lightosPrefs(ctx).edit().putInt(key, v).apply()
private fun bareAppMatch(ctx: Context, q: String): LauncherApp? {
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

private fun friendlyVoiceName(raw: String, idx: Int): String {
    val last = raw.substringAfterLast('.').trim()
    val tokens = last.split('-', '_', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return "Suara ${idx + 1}"
    val langName = when (tokens[0].lowercase()) {
        "id" -> "Indonesia"; "en" -> "Inggris"; "jv" -> "Jawa"; "su" -> "Sunda"
        "ms" -> "Melayu"; "ar" -> "Arab"; "zh" -> "Mandarin"; "ja" -> "Jepang"; "ko" -> "Korea"
        "es" -> "Spanyol"; "fr" -> "Prancis"; "de" -> "Jerman"; "hi" -> "Hindi"; "pt" -> "Portugis"
        else -> tokens[0].replaceFirstChar { it.uppercase() }
    }
    val rest = tokens.drop(1).filter { it.lowercase() != "language" && it.lowercase() != "default" }
    val suffix = if (rest.isEmpty()) "" else " • " + rest.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
    return langName + suffix
}

private fun looksLikeLocalFailure(ans: String): Boolean {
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

private fun imeServiceId(): String = "com.letmemidd.lightos.ui.LightKeyboardService"

private fun imeEnabled(ctx: Context): Boolean = try {
    Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
        ?.contains(imeServiceId()) == true
} catch (e: Exception) {
    false
}

private fun imeIsDefault(ctx: Context): Boolean = try {
    Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        ?.contains(imeServiceId()) == true
} catch (e: Exception) {
    false
}

private fun imeRegistered(ctx: Context): Boolean = try {
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
    imm?.inputMethodList?.any { it.serviceInfo.name == imeServiceId() } == true
} catch (e: Exception) {
    false
}

private fun openInputMethodSettings(ctx: Context): Boolean = try {
    ctx.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
    true
} catch (e: Exception) {
    false
}

private fun showInputMethodPicker(ctx: Context): Boolean = try {
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
    imm?.showInputMethodPicker()
    imm != null
} catch (e: Exception) {
    false
}

private fun loadLastCrashLog(ctx: Context): String = try {
    val f = java.io.File(ctx.filesDir, "lightboard_last_crash.txt")
    if (f.exists()) f.readText().take(1600) else ""
} catch (e: Exception) {
    ""
}

private fun loadLastCrashLogFull(ctx: Context): String = try {
    val f = java.io.File(ctx.filesDir, "lightboard_last_crash.txt")
    if (f.exists()) f.readText().take(12000) else ""
} catch (e: Exception) {
    ""
}

private fun loadAsLessons(ctx: Context): List<String> {
    val raw = lightosPrefs(ctx).getString("as_lessons", "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
    } catch (e: Exception) { emptyList() }
}
private fun saveAsLessons(ctx: Context, lessons: List<String>) =
    lightosPrefs(ctx).edit().putString("as_lessons", JSONArray(sanitizeLessons(lessons)).toString()).apply()

private val GESTURE_OPTIONS = listOf(
    "none" to "Tidak ada", "back" to "Kembali", "drawer" to "Semua Aplikasi",
    "settings" to "Pengaturan", "ai" to "Asisten", "notif" to "Notifikasi",
    "tools" to "Tools", "off" to "Matikan Layar"
)
private val GESTURE_AREAS = listOf(
    "atas" to "Dari Atas", "bawah" to "Dari Bawah", "kiri" to "Dari Kiri", "kanan" to "Dari Kanan",
    "atas2" to "Swipe 2× Atas", "bawah2" to "Swipe 2× Bawah",
    "kiri2" to "Swipe 2× Kiri", "kanan2" to "Swipe 2× Kanan", "ketuk2" to "Ketuk 2×"
)
private val GESTURE_DEFAULTS = mapOf(
    "atas" to "notif", "bawah" to "drawer", "kiri" to "back", "kanan" to "none",
    "atas2" to "none", "bawah2" to "settings", "kiri2" to "none", "kanan2" to "none", "ketuk2" to "off"
)

private fun gestureLabel(value: String): String =
    GESTURE_OPTIONS.firstOrNull { it.first == value }?.second ?: "Tidak ada"

private fun loadGestureAssign(ctx: Context): Map<String, String> {
    val prefs = lightosPrefs(ctx)
    val valid = GESTURE_OPTIONS.map { it.first }.toSet()
    return GESTURE_DEFAULTS.mapValues { (area, def) ->
        prefs.getString("gesture_" + area, def)?.takeIf { it in valid } ?: def
    }
}

private fun saveGesture(ctx: Context, area: String, value: String) {
    lightosPrefs(ctx).edit().putString("gesture_" + area, value).apply()
}

private fun loadHeaderOn(ctx: Context): Boolean =
    lightosPrefs(ctx).getBoolean("header_on", true)

private fun saveHeaderOn(ctx: Context, on: Boolean) {
    lightosPrefs(ctx).edit().putBoolean("header_on", on).apply()
}

private fun loadStatusOn(ctx: Context): Boolean =
    lightosPrefs(ctx).getBoolean("statusbar_on", false)

private fun saveStatusOn(ctx: Context, on: Boolean) {
    lightosPrefs(ctx).edit().putBoolean("statusbar_on", on).apply()
}

private fun loadMiniOn(ctx: Context): Boolean =
    lightosPrefs(ctx).getBoolean("mini_on", true)

private fun saveMiniOn(ctx: Context, on: Boolean) {
    lightosPrefs(ctx).edit().putBoolean("mini_on", on).apply()
}

private fun reducedMotion(ctx: Context): Boolean = try {
    Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (e: Exception) {
    false
}

// --- permission status helpers (Pengaturan > Perizinan) ---

private fun hasRuntimePermission(ctx: Context, perm: String): Boolean =
    ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

private fun dndPolicyGranted(ctx: Context): Boolean {
    val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
    return nm.isNotificationPolicyAccessGranted
}

private fun dndFilter(ctx: Context): Int {
    val nm = ctx.getSystemService(NotificationManager::class.java)
        ?: return NotificationManager.INTERRUPTION_FILTER_ALL
    return nm.currentInterruptionFilter
}

private fun setDndFilter(ctx: Context, on: Boolean) {
    val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
    nm.setInterruptionFilter(
        if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
        else NotificationManager.INTERRUPTION_FILTER_ALL
    )
}

private fun notificationListenerGranted(ctx: Context): Boolean {
    val enabled = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
    return enabled.split(':').any { it.contains(ctx.packageName) }
}

private fun exactAlarmGranted(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 31) return true
    val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
    return am.canScheduleExactAlarms()
}

private fun requestRuntimePermission(ctx: Context, perm: String) {
    val activity = ctx as? Activity ?: return
    ActivityCompat.requestPermissions(activity, arrayOf(perm), 4101)
}

// Preview geometry: label sizes and paddings as fractions of screen height.
private fun labelFontFraction(textSizeId: String): Float = when (textSizeId) {
    "small" -> 0.062f
    "large" -> 0.082f
    else -> 0.072f
}

private fun homeRowPaddingFraction(textSizeId: String): Float = when (textSizeId) {
    "small" -> 0.037f
    "large" -> 0.051f
    else -> 0.0435f
}

private fun folderRowPaddingFraction(textSizeId: String): Float = when (textSizeId) {
    "small" -> 0.029f
    "large" -> 0.040f
    else -> 0.034f
}

private fun rowHeightFraction(textSizeId: String, folderInner: Boolean): Float {
    val pad = if (folderInner) folderRowPaddingFraction(textSizeId) else homeRowPaddingFraction(textSizeId)
    return labelFontFraction(textSizeId) * 1.22f + pad * 2f
}

private fun settingsTextSp(textSizeId: String): Int = when (textSizeId) {
    "small" -> 10
    "large" -> 14
    else -> 12
}

private fun settingsPaddingDp(textSizeId: String): Dp = when (textSizeId) {
    "small" -> 9.dp
    "large" -> 12.dp
    else -> 10.5.dp
}

// --- status strip data ---

private fun batteryPct(ctx: Context): Int {
    val bm = ctx.getSystemService(BatteryManager::class.java) ?: return -1
    return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
}

private fun batteryCharging(ctx: Context): Boolean {
    val sticky = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
    val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    return status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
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

private fun launchToolIntent(ctx: Context, id: String): Boolean {
    if (id.startsWith("pkg:")) return launchPackage(ctx, id.removePrefix("pkg:"))
    return when (id) {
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
}

// --- AI stub (preview simulation; real local model later) ---

private val AI_SAMPLES = listOf(
    Pair("Apa cuaca di Kudus hari ini?", "Di Kudus hari ini cerah, sekitar 29 derajat. Cocok untuk jalan sore."),
    Pair("Ringkaskan catatan belanjaku", "Belanja: beras, telur, kopi, dan sabun — masih di bawah seratus ribu."),
    Pair("Jam berapa alarm berikutnya?", "Alarm berikutnya pukul 06:00.")
)

private fun asTone(kind: String, style: String): String = when (kind) {
    "teach" -> when (style) {
        "formal" -> "Baik, saya pelajari: "
        "santai" -> "Oke, sudah saya hafal: "
        else -> "Siap, saya pelajari: "
    }
    "recall" -> when (style) {
        "formal" -> "Berdasarkan yang tersimpan: "
        "santai" -> "Saya ingat kok: "
        else -> "Menurut yang saya pelajari: "
    }
    "unknown" -> when (style) {
        "formal" -> "Mohon maaf, saya belum mengetahuinya."
        "santai" -> "Wah, itu saya belum tahu."
        else -> "Maaf, saya belum tahu itu."
    }
    else -> ""
}

private fun asRecall(lessons: List<String>, q: String): String? {
    val t = " " + q.lowercase(Locale.forLanguageTag("id-ID")) + " "
    var best: String? = null
    var bestScore = 0f
    for (l in lessons) {
        val ws = l.lowercase(Locale.forLanguageTag("id-ID"))
            .replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length > 3 }
        if (ws.isEmpty()) continue
        val hits = ws.count { t.contains(it) }
        val score = hits.toFloat() / ws.size
        if (score > bestScore) { bestScore = score; best = l }
    }
    return if (best != null && bestScore >= 0.34f) best else null
}

private fun aiMockAnswer(
    q: String,
    lessons: List<String>,
    style: String,
    humor: Boolean,
    emoji: Boolean,
    memory: Boolean,
    offer: Boolean,
    honest: Boolean
): String {
    val t = q.lowercase(Locale.forLanguageTag("id-ID"))
    fun decorate(v: String): String = if (emoji) v + " 🙂" else v
    if (memory) {
        asRecall(lessons, q)?.let { return decorate(asTone("recall", style) + it) }
    }
    return when {
        t.contains("alarm") -> decorate("Alarm berikutnya pukul 06:00.")
        t.contains("cuaca") -> decorate("Di Kudus hari ini cerah, sekitar 29 derajat. Cocok untuk jalan sore.")
        t.contains("belajar") || t.contains("ingat") -> decorate("Siap — pengingatnya saya catat.")
        honest -> {
            var a = asTone("unknown", style)
            if (humor) a += " Masih harus banyak belajar nih."
            if (offer) a += " Kalau kamu tahu, ajari saya dengan mengetik “pelajari: …”."
            decorate(a)
        }
        else -> decorate("Baik, saya mengerti. Saya bantu selesaikan itu.")
    }
}

private fun asSystemPrompt(
    name: String, role: String, style: String, humor: Boolean, emoji: Boolean,
    memory: Boolean, honest: Boolean, lessons: List<String>, len: String = "sedang"
): String = buildAssistantSystemPrompt(name, role, style, humor, emoji, memory, honest, len, lessons)

private fun asSamplerFor(temp: String): Triple<Int, Double, Double> = samplerForTemp(temp)

private fun stripAsThinking(text: String): String = stripModelThinking(text)

/** Bridges voice-result callbacks (defined before onSendText) to the send action. */
private object MicAutoSend {
    var handler: (() -> Unit)? = null
}

private val GrayText = Color(0xFFA1A1AA)
private val GrayDim = Color(0xFF71717A)
private val GrayQ = Color(0xFF8B8B93)

@Composable
fun LightOSScreen() {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var view by remember { mutableStateOf(LpView.Tools) }
    var detailTool by remember { mutableStateOf<ToolDef?>(null) }
    var visibleIds by remember { mutableStateOf(loadVisibleTools(ctx)) }
    var folders by remember { mutableStateOf(loadFolders(ctx)) }
    var currentFolderId by remember { mutableStateOf(folders.first().id) }
    var selectedFolderId by remember { mutableStateOf(folders.first().id) }

    val orderedTools = remember { TOOL_ORDER.mapNotNull { TOOLS[it] } }
    val visibleTools = orderedTools.filter { it.id in visibleIds }

    var textSizeId by remember { mutableStateOf(loadTextSizeId(ctx)) }
    var fontId by remember { mutableStateOf(loadFontId(ctx)) }
    var headerOn by remember { mutableStateOf(loadHeaderOn(ctx)) }
    var statusOn by remember { mutableStateOf(loadStatusOn(ctx)) }
    var miniOn by remember { mutableStateOf(loadMiniOn(ctx)) }
    val appFont = fontFamilyFor(ctx, fontId)
    val fontScaleFix = 1f / LocalDensity.current.fontScale
    val reduced = remember(ctx) { reducedMotion(ctx) }
    val settingsSp = settingsTextSp(textSizeId)
    val settingsPad = settingsPaddingDp(textSizeId)

    LaunchedEffect(statusOn) {
        val activity = ctx as? Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (statusOn) controller.show(WindowInsetsCompat.Type.statusBars())
        else controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    val currentFolder = folders.firstOrNull { it.id == currentFolderId } ?: folders.first()
    val currentFolderTools = folderVisibleTools(currentFolder, visibleIds)

    var selectedId by remember { mutableStateOf("telepon") }
    LaunchedEffect(folders, visibleIds, currentFolderId) {
        if (selectedFolderId != "__new__" && folders.none { it.id == selectedFolderId }) {
            selectedFolderId = folders.first().id
        }
        val cur = folders.firstOrNull { it.id == currentFolderId } ?: folders.first()
        val list = folderVisibleTools(cur, visibleIds)
        if (list.isEmpty()) {
            selectedId = "__addtool__"
        } else if (selectedId != "__addtool__" && list.none { it.id == selectedId }) {
            selectedId = list.first().id
        }
    }

    val homeListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val aiLogState = rememberLazyListState()
    val knobVibrator = remember { ctx.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator }
    val folderListState = rememberLazyListState()
    val drawerListState = rememberLazyListState()
    val newFolderListState = rememberLazyListState()
    val editFolderListState = rememberLazyListState()

    fun persistFolders(newFolders: List<FolderDef>) {
        folders = newFolders
        saveFolders(ctx, newFolders)
    }

    var newFolderName by remember { mutableStateOf("") }
    var newFolderToolSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editToolSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editPkgLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var aiReturnView by remember { mutableStateOf(LpView.Tools) }
    val openAiReq by com.letmemidd.lightos.AiPanelRequest.pending.collectAsState()
    LaunchedEffect(openAiReq) {
        if (openAiReq) {
            if (view != LpView.AiFull) {
                aiReturnView = view
                view = LpView.AiFull
            }
            com.letmemidd.lightos.AiPanelRequest.pending.value = false
        }
    }
    val openSettingsReq by com.letmemidd.lightos.SettingsOpenRequest.pending.collectAsState()
    LaunchedEffect(openSettingsReq) {
        if (openSettingsReq) {
            view = LpView.Config
            com.letmemidd.lightos.SettingsOpenRequest.pending.value = false
        }
    }
    var detailReturnView by remember { mutableStateOf(LpView.Tools) }
    var agentReturnView by remember { mutableStateOf(LpView.Tools) }
    var permRefresh by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permRefresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var dndActive by remember(permRefresh) {
        mutableStateOf(
            dndPolicyGranted(ctx) &&
                dndFilter(ctx) != NotificationManager.INTERRUPTION_FILTER_ALL
        )
    }
    val notifText by NotificationStore.latest.collectAsState()
    var notifOn by remember { mutableStateOf(true) }
    var screenOff by remember { mutableStateOf(false) }
    var gestureAssign by remember { mutableStateOf(loadGestureAssign(ctx)) }
    val gestPendingArea = remember { mutableStateOf<String?>(null) }
    val gestLastArea = remember { mutableStateOf<String?>(null) }
    val gestLastAt = remember { mutableStateOf(0L) }
    val gestPendingJob = remember { mutableStateOf<Job?>(null) }
    var battPctOn by remember { mutableStateOf(true) }
    var miniDataOn by remember { mutableStateOf(true) }
    var miniWifiOn by remember { mutableStateOf(true) }
    var miniBtOn by remember { mutableStateOf(true) }
    var knobMode by remember { mutableStateOf(KnobMode.Nav) }
    var stripMsg by remember { mutableStateOf<String?>(null) }
    var stripKey by remember { mutableStateOf(0) }
    val setStrip: (String) -> Unit = { msg ->
        stripMsg = msg
        stripKey++
    }
    LaunchedEffect(stripKey) {
        if (stripMsg != null) {
            delay(1500)
            stripMsg = null
        }
    }
    var navAnimKey by remember { mutableStateOf(0) }
    var volAnimKey by remember { mutableStateOf(0) }
    var brightAnimKey by remember { mutableStateOf(0) }
    var gearAnimKey by remember { mutableStateOf(0) }
    var dndAnimKey by remember { mutableStateOf(0) }
    var sendAnimKey by remember { mutableStateOf(0) }
    var micAnimKey by remember { mutableStateOf(0) }
    var voiceAnimKey by remember { mutableStateOf(0) }
    var notifSampleIdx by remember { mutableStateOf(0) }
    val audioManager = remember { ctx.getSystemService(AudioManager::class.java) }
    var volLevel by remember {
        mutableStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8)
    }
    var brightLevel by remember {
        mutableStateOf(
            (((ctx as? Activity)?.window?.attributes?.screenBrightness ?: -1f) * 100)
                .toInt()
                .takeIf { it >= 0 } ?: 60
        )
    }
    var volSub by remember { mutableStateOf(VolSub.Normal) }
    var brightAuto by remember { mutableStateOf(false) }
    val battLevelNow = remember(permRefresh) { batteryPct(ctx).coerceAtLeast(0) }
    val battChargingNow = remember(permRefresh) { batteryCharging(ctx) }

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
    LaunchedEffect(view) {
        if (view == LpView.Drawer) drawerApps = withContext(Dispatchers.IO) { loadLauncherApps(ctx) }
    }
    var drawerQuery by remember { mutableStateOf("") }
    var labelOverrides by remember { mutableStateOf(loadLabelOverrides(ctx)) }
    var hiddenApps by remember { mutableStateOf(loadHiddenApps(ctx)) }
    var showHiddenApps by remember { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<LauncherApp?>(null) }
    var menuMode by remember { mutableStateOf(0) }
    var renameText by remember { mutableStateOf("") }
    val filteredApps = remember(drawerApps, drawerQuery, labelOverrides, hiddenApps, showHiddenApps) {
        drawerApps.filter { app ->
            (showHiddenApps || app.packageName !in hiddenApps) &&
                (drawerQuery.isBlank() ||
                    (labelOverrides[app.packageName] ?: app.label).contains(drawerQuery, ignoreCase = true) ||
                    app.label.contains(drawerQuery, ignoreCase = true))
        }
    }

    // --- AI stub state ---
    var exchanges by remember { mutableStateOf<List<Exchange>>(emptyList()) }
    var aiBusy by remember { mutableStateOf(false) }
    var selectedAgentId by remember { mutableStateOf("openclaw") }
    var agentGoalText by remember(selectedAgentId) { mutableStateOf(loadAsString(ctx, "agent_goal_" + selectedAgentId, "")) }

    var attachedDoc by remember { mutableStateOf<AttachedDocument?>(null) }
    var docBusy by remember { mutableStateOf(false) }
    var docMsg by remember { mutableStateOf("") }
    var customAgentTasks by remember(selectedAgentId) { mutableStateOf(AgentProfiles.loadCustom(ctx, selectedAgentId)) }
    var showTaskForm by remember(selectedAgentId) { mutableStateOf(false) }
    var newTaskName by remember(selectedAgentId) { mutableStateOf("") }
    var newTaskSteps by remember(selectedAgentId) { mutableStateOf("") }
    var taskMsg by remember(selectedAgentId) { mutableStateOf("") }
    var taskHistory by remember { mutableStateOf(TaskHistory.load(ctx)) }
    var lockLayar by remember(selectedAgentId) { mutableStateOf(!AgentProfiles.isLocked(ctx, selectedAgentId, "layar")) }
    var lockWeb by remember(selectedAgentId) { mutableStateOf(!AgentProfiles.isLocked(ctx, selectedAgentId, "web")) }
    var lockKirim by remember(selectedAgentId) { mutableStateOf(!AgentProfiles.isLocked(ctx, selectedAgentId, "kirim")) }
    var aiListening by remember { mutableStateOf(false) }
    var aiStreamingText by remember { mutableStateOf("") }
    var aiCurrentQ by remember { mutableStateOf("") }
    var aiInput by remember { mutableStateOf(TextFieldValue("")) }
    var voiceOn by remember { mutableStateOf(loadVoiceOn(ctx)) }
    var asName by remember { mutableStateOf(loadAsString(ctx, "as_name", "Asisten").ifBlank { "Asisten" }) }
    var asRole by remember { mutableStateOf(loadAsString(ctx, "as_role", "")) }
    var asStyle by remember { mutableStateOf(loadAsString(ctx, "as_style", "netral")) }
    var asHumor by remember { mutableStateOf(loadAsBool(ctx, "as_humor", false)) }
    var asEmoji by remember { mutableStateOf(loadAsBool(ctx, "as_emoji", false)) }
    var asSource by remember { mutableStateOf(loadAsString(ctx, "as_source", "lokal")) }
    var asModelReady by remember { mutableStateOf(LocalLlm.isModelReady(ctx, LocalLlm.selectedModel(ctx))) }
    var asModelId by remember { mutableStateOf(LocalLlm.selectedModel(ctx).id) }
    var asApiKey by remember { mutableStateOf(CloudLlm.readApiKey(ctx)) }
    var asTemp by remember { mutableStateOf(loadAsString(ctx, "as_temp", "sedang")) }
    var asLen by remember { mutableStateOf(loadAsString(ctx, "as_len", "sedang")) }
    var asVoiceName by remember { mutableStateOf(loadAsString(ctx, "as_voice_name", "")) }
    var asRate by remember { mutableStateOf(loadAsFloat(ctx, "as_rate", 1f)) }
    var asPitch by remember { mutableStateOf(loadAsFloat(ctx, "as_pitch", 1f)) }
    var asMemory by remember { mutableStateOf(loadAsBool(ctx, "as_memory", true)) }
    var asAutoLearn by remember { mutableStateOf(loadAsBool(ctx, "as_auto_learn", true)) }
    var cloudAuto by remember { mutableStateOf(loadAsBool(ctx, "cloud_auto", true)) }
    var cloudPreset by remember { mutableStateOf(loadAsString(ctx, "cloud_preset", "openrouter")) }
    var cloudModel by remember { mutableStateOf(loadAsString(ctx, "cloud_model", "")) }
    var cloudBaseCustom by remember { mutableStateOf(loadAsString(ctx, "cloud_base_custom", "")) }
    var floatBubble by remember { mutableStateOf(loadAsBool(ctx, "as_float_bubble", false)) }
    var asOffer by remember { mutableStateOf(loadAsBool(ctx, "as_offer", true)) }
    var asHonest by remember { mutableStateOf(loadAsBool(ctx, "as_honest", true)) }
    var asLocalOnly by remember { mutableStateOf(loadAsBool(ctx, "as_local_only", true)) }
    var lessons by remember { mutableStateOf(loadAsLessons(ctx)) }
    var aiJob by remember { mutableStateOf<Job?>(null) }
    var sampleIdx by remember { mutableStateOf(0) }
    var briefingOn by remember { mutableStateOf(loadAsBool(ctx, "briefing_on", false)) }
    var briefingTime by remember { mutableStateOf(loadAsString(ctx, "briefing_time", "06:00")) }
    var briefingNews by remember { mutableStateOf(loadAsBool(ctx, "briefing_news", true)) }
    var briefingVoice by remember { mutableStateOf(loadAsBool(ctx, "briefing_voice", false)) }
    var watchOn by remember { mutableStateOf(loadAsBool(ctx, "watch_on", false)) }
    var watchItems by remember { mutableStateOf(WebWatchStore.load(ctx)) }
    var watchQuery by remember { mutableStateOf("") }
    var emailOn by remember { mutableStateOf(loadAsBool(ctx, "email_on", false)) }
    var emailAddr by remember { mutableStateOf(loadAsString(ctx, "email_addr", "")) }
    var emailHost by remember { mutableStateOf(loadAsString(ctx, "email_host", "imap.gmail.com")) }
    var emailPw by remember { mutableStateOf("") }
    var historyOn by remember { mutableStateOf(loadAsBool(ctx, "task_history_on", true)) }
    var guruOn by remember { mutableStateOf(loadAsBool(ctx, "guru_on", false)) }
    var autoAgentOn by remember { mutableStateOf(loadAsBool(ctx, "auto_agent_on", true)) }
    var kbOn by remember { mutableStateOf(loadAsBool(ctx, "kb_on", true)) }
    var kbHeightFrac by remember { mutableStateOf(kbHeightFraction(ctx)) }
    var kbNumbers by remember { mutableStateOf(loadAsBool(ctx, "kb_numbers", true)) }
    var kbLayoutStyle by remember { mutableStateOf(loadAsInt(ctx, "kb_layout", KbLayout.LAYOUT_CUSTOM)) }
    var kbSpaceLayout by remember { mutableStateOf(loadAsBool(ctx, "kb_space_layout", true)) }
    var kbNumpad by remember { mutableStateOf(loadAsBool(ctx, "kb_numpad", false)) }
    var kbEnterSend by remember { mutableStateOf(loadAsBool(ctx, "kb_enter_send", true)) }
    var kbOffX by remember { mutableStateOf(loadAsFloat(ctx, "kb_off_x", 0f)) }
    var kbOffY by remember { mutableStateOf(loadAsFloat(ctx, "kb_off_y", 0f)) }
    var kbVisible by remember { mutableStateOf(false) }
    var aiInputFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var kbSysFloating by remember { mutableStateOf(loadAsBool(ctx, "kb_sys_floating", true)) }
    var kbPreview by remember { mutableStateOf(loadAsBool(ctx, "kb_preview", true)) }
    var kbAutocorrect by remember { mutableStateOf(loadAsBool(ctx, "kb_autocorrect", true)) }
    var kbAutocorrectAuto by remember { mutableStateOf(loadAsBool(ctx, "kb_autocorrect_auto", true)) }
    var kbVoiceContinuous by remember { mutableStateOf(loadAsBool(ctx, "kb_voice_continuous", true)) }
    var kbGlide by remember { mutableStateOf(loadAsBool(ctx, "kb_glide", true)) }
    var kbSwipeDist by remember { mutableStateOf(loadAsInt(ctx, "kb_swipe_dist", 26)) }
    var kbSpaceSens by remember { mutableStateOf(loadAsInt(ctx, "kb_space_sens", 32)) }
    var kbLongpress by remember { mutableStateOf(loadAsInt(ctx, "kb_longpress_ms", 500)) }
    var kbKeyRepeat by remember { mutableStateOf(loadAsBool(ctx, "kb_keyrepeat", true)) }
    var kbRepeatMs by remember { mutableStateOf(loadAsInt(ctx, "kb_repeat_ms", 50)) }
    var kbShiftCaps by remember { mutableStateOf(loadAsBool(ctx, "kb_shift_caps", true)) }
    var kbSuggest by remember { mutableStateOf(loadAsBool(ctx, "kb_suggest", true)) }
    var kbSuggSpace by remember { mutableStateOf(loadAsBool(ctx, "kb_sugg_space", true)) }
    var kbAutocompleteSpace by remember { mutableStateOf(loadAsBool(ctx, "kb_autocomplete_space", false)) }
    var kbVibMs by remember { mutableStateOf(loadAsInt(ctx, "kb_vib_ms", 25)) }
    var kbVibPattern by remember { mutableStateOf(loadAsInt(ctx, "kb_vib_pattern", 0)) }
    var kbSpacePicker by remember { mutableStateOf(loadAsBool(ctx, "kb_space_picker", true)) }
    var kbHidePhysical by remember { mutableStateOf(loadAsBool(ctx, "kb_hide_physical", false)) }
    var kbLabelAlpha by remember { mutableStateOf(loadAsFloat(ctx, "kb_label_alpha", 1f)) }
    var kbPanelAlpha by remember { mutableStateOf(loadAsFloat(ctx, "kb_panel_alpha", 1f)) }
    var kbKeyAlpha by remember { mutableStateOf(loadAsFloat(ctx, "kb_key_alpha", 1f)) }
    var kbPressedAlpha by remember { mutableStateOf(loadAsFloat(ctx, "kb_pressed_alpha", 1f)) }
    var kbMarginBottom by remember {
        // v1.10.0: one-time reset of the legacy bottom margin
        // (empty strip under the bottom row); slider still works.
        val p = lightosPrefs(ctx)
        if (!p.contains("kb_margin_bottom_v110")) p.edit().putInt("kb_margin_bottom", 0).putBoolean("kb_margin_bottom_v110", true).apply()
        mutableStateOf(loadAsInt(ctx, "kb_margin_bottom", 0))
    }
    var kbHMargin by remember { mutableStateOf(loadAsInt(ctx, "kb_hmargin", 0)) }
    var kbVSpace by remember { mutableStateOf(loadAsInt(ctx, "kb_vspace", 2)) }
    var kbHSpace by remember { mutableStateOf(loadAsInt(ctx, "kb_hspace", 4)) }
    var kbKeyW by remember { mutableStateOf(loadAsFloat(ctx, "kb_key_w", 1f)) }
    var kbWidthFrac by remember { mutableStateOf(loadAsFloat(ctx, "kb_width_frac", 1f)) }
    var kbKeyLen by remember { mutableStateOf(loadAsFloat(ctx, "kb_key_len", 1f)) }
    var kbRadius by remember { mutableStateOf(loadAsInt(ctx, "kb_radius", 8)) }
    var kbBorder by remember { mutableStateOf(loadAsFloat(ctx, "kb_border", 0.5f)) }
    var kbClipTtl by remember { mutableStateOf(loadAsInt(ctx, "kb_clip_ttl", 0)) }
    var kbLearnedWords by remember { mutableStateOf(KbLearn.loadWords(ctx)) }
    // v1.5.0: learned-dictionary manager dialog state.
    var kbDictOpen by remember { mutableStateOf(false) }
    var kbDictQuery by remember { mutableStateOf("") }
    var kbDictSortFreq by remember { mutableStateOf(true) }
    var kbDictNewWord by remember { mutableStateOf("") }
    var kbDictWords by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var kbDictClearArmed by remember { mutableStateOf(false) }
    var kbBigrams by remember { mutableStateOf(KbLearn.loadBigrams(ctx)) }
    var kbCurWord by remember { mutableStateOf("") }
    var kbPrevWord by remember { mutableStateOf("") }
    var kbGlidePreview by remember { mutableStateOf("") }
    var kbClearArmed by remember { mutableStateOf(false) }
    var kbAutocap by remember { mutableStateOf(loadAsBool(ctx, "kb_autocap", true)) }
    var kbOneHand by remember { mutableStateOf(loadAsInt(ctx, "kb_onehand", 0)) }
    var kbTrigrams by remember { mutableStateOf(KbLearn.loadTrigrams(ctx)) }
    var kbPhrases by remember { mutableStateOf(KbLearn.loadPhrases(ctx)) }
    var kbRecentWords by remember { mutableStateOf<List<String>>(emptyList()) }
    var kbPendingCorr by remember { mutableStateOf<String?>(null) }
    var kbPendingCorrLen by remember { mutableStateOf(0) }
    var kbPrevPrevWord by remember { mutableStateOf("") }
    var kbLastChar by remember { mutableStateOf(' ') }
    var kbSentenceStart by remember { mutableStateOf(true) }
    var kbThemeLight by remember { mutableStateOf(loadAsBool(ctx, "kb_theme_light", false)) }
    var kbThemeDynamic by remember { mutableStateOf(loadAsBool(ctx, "kb_theme_dynamic", false)) }
    var kbFontScale by remember { mutableStateOf(loadAsFloat(ctx, "kb_font_scale", 1f)) }
    var kbSound by remember { mutableStateOf(loadAsBool(ctx, "kb_sound", false)) }
    var kbVibrate by remember {
        // v1.3.6: one-time force-on so taps are felt again even
        // if an old explicit-off is stored; afterwards the
        // user's own toggle wins.
        val p = lightosPrefs(ctx)
        if (!p.contains("kb_vibrate_v136")) p.edit().putBoolean("kb_vibrate", true).putBoolean("kb_vibrate_v136", true).apply()
        mutableStateOf(loadAsBool(ctx, "kb_vibrate", true))
    }
    var kbSnippets by remember { mutableStateOf(KbSnippets.load(ctx)) }
    var kbSnippetDialog by remember { mutableStateOf(false) }
    var kbSnippetDraft by remember { mutableStateOf("") }
    var kbUndoStack by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var kbRedoStack by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var kbCrashLog by remember { mutableStateOf(loadLastCrashLog(ctx)) }
    var crashDialogDismissed by remember { mutableStateOf(false) }

    fun copyAndClearCrashLog() {
        val full = loadLastCrashLogFull(ctx)
        var copied = false
        try {
            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Log crash LightOS", full))
            copied = clipboard != null && full.isNotBlank()
        } catch (e: Exception) {
        }
        if (copied) {
            setStrip("Log crash disalin — tempel di chat untuk mengirim")
            try { java.io.File(ctx.filesDir, "lightboard_last_crash.txt").delete() } catch (ignored: Exception) { }
            kbCrashLog = ""
        } else {
            setStrip("Tidak bisa menyalin log crash")
        }
        crashDialogDismissed = true
    }

    fun copyAndClearImeLog() {
        val full = lightosPrefs(ctx).getString("kb_ime_log", "") ?: ""
        var copied = false
        try {
            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Log lifecycle IME LightBoard", full))
            copied = clipboard != null && full.isNotBlank()
        } catch (e: Exception) { }
        if (copied) {
            setStrip("Log IME disalin — tempel di chat untuk mengirim")
            try { lightosPrefs(ctx).edit().remove("kb_ime_log").apply() } catch (ignored: Exception) { }
        } else {
            setStrip("Tidak ada log IME — tampilkan keyboard dulu lalu kembali")
        }
    }
    LaunchedEffect(aiInputFocused, kbOn, view) {
        kbVisible = aiInputFocused && kbOn && (view == LpView.AiFull || view == LpView.Agent)
    }

    // Word learning + cursor-aware insertion for the in-app keyboard
    // (v1.2.66; cursor-based since v1.2.68): aiInput is a
    // TextFieldValue so the floating keyboard can move the cursor,
    // insert mid-text, and offer safe-autocorrect chips.
    fun kbSetText(newText: String, newCursor: Int) {
        val c = newCursor.coerceIn(0, newText.length)
        aiInput = TextFieldValue(newText, TextRange(c))
    }


    fun kbResetTracker(prefix: String) {
        kbCurWord = KbSuggest.currentPartial(prefix)
        val toks = prefix.trim().split(Regex("\\s+"))
            .filter { it.any { c -> c.isLetter() } }
            .map { it.filter { c -> c.isLetter() }.lowercase() }
        val completed = if (kbCurWord.isEmpty()) toks else toks.dropLast(1)
        kbPrevWord = completed.lastOrNull() ?: ""
        kbPrevPrevWord = completed.getOrNull(completed.size - 2) ?: ""
        val before = prefix.dropLast(kbCurWord.length)
        kbSentenceStart = KbSuggest.isSentenceStart(before)
        kbLastChar = before.lastOrNull() ?: ' '
    }

    fun kbPushUndo() {
        val snap = aiInput.text to aiInput.selection.min
        kbUndoStack = (kbUndoStack + snap).takeLast(20)
        kbRedoStack = emptyList()
    }

    fun kbDoUndo() {
        if (kbUndoStack.isEmpty()) return
        val curSnap = aiInput.text to aiInput.selection.min
        val (text, cursor) = kbUndoStack.last()
        kbUndoStack = kbUndoStack.dropLast(1)
        kbRedoStack = (kbRedoStack + curSnap).takeLast(20)
        kbPendingCorr = null
        kbSetText(text, cursor)
        kbResetTracker(text.substring(0, cursor.coerceIn(0, text.length)))
    }

    fun kbDoRedo() {
        if (kbRedoStack.isEmpty()) return
        val curSnap = aiInput.text to aiInput.selection.min
        val (text, cursor) = kbRedoStack.last()
        kbRedoStack = kbRedoStack.dropLast(1)
        kbUndoStack = (kbUndoStack + curSnap).takeLast(20)
        kbPendingCorr = null
        kbSetText(text, cursor)
        kbResetTracker(text.substring(0, cursor.coerceIn(0, text.length)))
    }

    fun kbSetClipboardText(t: String) {
        try {
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("LightBoard", t))
        } catch (e: Exception) { }
    }

    fun kbSelectAll() {
        aiInput = aiInput.copy(selection = TextRange(0, aiInput.text.length))
    }

    fun kbCopySelection() {
        val s0 = aiInput.selection.min; val s1 = aiInput.selection.max
        if (s1 <= s0) return
        kbSetClipboardText(aiInput.text.substring(s0, s1))
    }

    fun kbCutSelection() {
        val s0 = aiInput.selection.min; val s1 = aiInput.selection.max
        if (s1 <= s0) return
        kbSetClipboardText(aiInput.text.substring(s0, s1))
        kbPushUndo()
        kbSetText(aiInput.text.removeRange(s0, s1), s0)
        kbResetTracker(aiInput.text.substring(0, aiInput.selection.min))
    }

    fun kbDeleteForwardChar() {
        val full = aiInput.text
        val s0 = aiInput.selection.min; val s1 = aiInput.selection.max
        when {
            s1 > s0 -> { kbPushUndo(); kbSetText(full.removeRange(s0, s1), s0) }
            s0 < full.length -> { kbPushUndo(); kbSetText(full.removeRange(s0, s0 + 1), s0) }
            else -> return
        }
        kbResetTracker(aiInput.text.substring(0, aiInput.selection.min))
    }

    fun kbWordBoundaryBack(from: Int): Int {
        val t = aiInput.text
        var i = from.coerceIn(0, t.length)
        while (i > 0 && !(t[i - 1].isLetterOrDigit() || t[i - 1] == '_')) i--
        while (i > 0 && (t[i - 1].isLetterOrDigit() || t[i - 1] == '_')) i--
        return i
    }

    fun kbWordBoundaryForward(from: Int): Int {
        val t = aiInput.text
        var i = from.coerceIn(0, t.length)
        while (i < t.length && !(t[i].isLetterOrDigit() || t[i] == '_')) i++
        while (i < t.length && (t[i].isLetterOrDigit() || t[i] == '_')) i++
        return i
    }

    fun kbDeleteWordBack() {
        val s0 = aiInput.selection.min
        val start = kbWordBoundaryBack(s0)
        if (start >= s0) return
        kbPushUndo()
        kbSetText(aiInput.text.removeRange(start, s0), start)
        kbResetTracker(aiInput.text.substring(0, aiInput.selection.min))
    }

    fun kbDeleteWordForward() {
        val s1 = aiInput.selection.max
        val end = kbWordBoundaryForward(s1)
        if (end <= s1) return
        kbPushUndo()
        kbSetText(aiInput.text.removeRange(s1, end), s1)
        kbResetTracker(aiInput.text.substring(0, aiInput.selection.min))
    }

    fun kbSwitchLayout(dir: Int) {
        val styles = listOf(KbLayout.LAYOUT_CUSTOM, KbLayout.LAYOUT_US, KbLayout.LAYOUT_GB)
        val idx = styles.indexOf(kbLayoutStyle).let { if (it < 0) 0 else it }
        val next = styles[((idx + dir) % styles.size + styles.size) % styles.size]
        kbLayoutStyle = next
        saveAsInt(ctx, "kb_layout", next)
    }


    fun kbLearnWord(wRaw: String) {
        val w = wRaw.lowercase()
        if (w.length < 2) return
        KbLearn.recordWord(ctx, w)
        if (kbPrevWord.isNotBlank() && kbPrevWord != w) KbLearn.recordPair(ctx, kbPrevWord, w)
        if (kbPrevWord.isNotBlank() && kbPrevPrevWord.isNotBlank()) {
            KbLearn.recordTriple(ctx, kbPrevPrevWord, kbPrevWord, w)
        }
        val normW = w.filter { it.isLetter() }
        if (normW.length >= 2) {
            val rec = (kbRecentWords + normW).takeLast(6)
            kbRecentWords = rec
            KbLearn.recordPhrasesEndingAt(ctx, rec)
        }
        kbPrevPrevWord = kbPrevWord
        kbPrevWord = w
        kbLearnedWords = KbLearn.loadWords(ctx)
        kbBigrams = KbLearn.loadBigrams(ctx)
        kbTrigrams = KbLearn.loadTrigrams(ctx)
        kbPhrases = KbLearn.loadPhrases(ctx)
    }

    fun kbTypeInsert(t: String) {
        val full = aiInput.text
        val before0 = full.substring(0, aiInput.selection.min)
        if (kbCurWord != KbSuggest.currentPartial(before0)) kbResetTracker(before0)
        val selStart = aiInput.selection.min
        val selEnd = aiInput.selection.max
        val before = full.substring(0, selStart)
        val after = full.substring(selEnd)
        when {
            t == " " -> {
                // Safe autocorrect: offer as a chip, never rewrite silently.
                kbPendingCorr = null
                val word = kbCurWord
                // v1.11.0: silent autocorrect parity with the
                // IME pad (the Koreksi Senyap toggle previously
                // did nothing in the in-app pad).
                var silentCorr: String? = null
                if (word.isNotEmpty() && kbAutocorrectAuto && word.length >= 4) {
                    silentCorr = KbSuggest.autocorrectAuto(word, kbLearnedWords)
                }
                if (silentCorr != null) {
                    kbPushUndo()
                    var outCorr = silentCorr
                    if (KbSuggest.isSentenceStart(before.dropLast(word.length))) {
                        outCorr = outCorr.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercaseChar() else c }
                    }
                    val nb = before.dropLast(word.length) + outCorr + " "
                    kbSetText(nb + after, nb.length)
                    kbLearnWord(outCorr)
                    kbSentenceStart = false
                    kbLastChar = ' '
                    kbCurWord = ""
                } else {
                    if (word.isNotEmpty()) {
                        if (kbAutocorrect && word.length >= 4) {
                            val corr = KbSuggest.autocorrect(word, kbLearnedWords)
                            if (corr != null) {
                                kbPendingCorr = corr
                                kbPendingCorrLen = word.length
                            }
                        }
                        kbLearnWord(word)
                    }
                    kbSentenceStart = kbLastChar in ".!?"
                    val nb = before + " "
                    kbSetText(nb + after, nb.length)
                    kbLastChar = ' '
                    kbCurWord = ""
                }
            }
            t.contains(" ") -> {
                kbPendingCorr = null
                var b = before
                if (kbCurWord.isNotEmpty()) b = KbSuggest.replaceLastWord(b, "")
                var ins = t
                if (kbAutocap && kbSentenceStart) {
                    ins = ins.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercaseChar() else c }
                }
                val nb = b + ins
                kbSetText(nb + after, nb.length)
                val ws = ins.split(Regex("\\s+"))
                    .map { it.filter { c -> c.isLetter() }.lowercase() }
                    .filter { it.length >= 2 }
                for (x in ws) kbLearnWord(x)
                kbCurWord = KbSuggest.currentPartial(ins)
                kbLastChar = ins.lastOrNull() ?: kbLastChar
                kbSentenceStart = ins.endsWith(" ") &&
                    (ins.trimEnd().lastOrNull()?.let { it in ".!?" } == true)
            }
            else -> {
                kbPendingCorr = null
                var ins = t
                if (kbAutocap && t.length == 1 && t[0].isLetter() && t[0].isLowerCase() && kbSentenceStart) {
                    ins = t.uppercase()
                }
                if (!ins.all { it.isLetter() } && kbCurWord.isNotEmpty()) kbLearnWord(kbCurWord)
                val nb = before + ins
                kbSetText(nb + after, nb.length)
                kbCurWord = if (ins.all { it.isLetter() }) KbSuggest.currentPartial(nb) else ""
                kbLastChar = ins.firstOrNull() ?: kbLastChar
                if (ins.all { it.isLetter() }) kbSentenceStart = false
            }
        }
    }

    fun kbGlideCommit(w: String) {
        if (kbCurWord.isNotEmpty()) {
            val full = aiInput.text
            val before = full.substring(0, aiInput.selection.min)
            val after = full.substring(aiInput.selection.max)
            val b = KbSuggest.replaceLastWord(before, "")
            kbPushUndo()
            kbSetText(b + after, b.length)
        }
        kbCurWord = ""
        kbTypeInsert(w + " ")
    }

    fun kbAcceptCorrection() {
        val corr = kbPendingCorr ?: return
        kbPushUndo()
        val full = aiInput.text
        val before = full.substring(0, aiInput.selection.min)
        val after = full.substring(aiInput.selection.max)
        var b = before
        if (b.endsWith(" ")) b = b.dropLast(1)
        b = KbSuggest.replaceLastWord(b, corr) + " "
        kbSetText(b + after, b.length)
        KbLearn.recordWord(ctx, corr.lowercase())
        kbLearnedWords = KbLearn.loadWords(ctx)
        kbPendingCorr = null
        kbPendingCorrLen = 0
        kbPrevWord = corr.lowercase()
        kbCurWord = ""
        kbLastChar = ' '
        kbSentenceStart = false
    }

    fun kbMoveCursor(delta: Int) {
        val cur = aiInput.selection.min
        val nc = (cur + delta).coerceIn(0, aiInput.text.length)
        aiInput = aiInput.copy(selection = TextRange(nc))
        kbResetTracker(aiInput.text.substring(0, nc))
    }

    fun kbMoveCursorLine(dir: Int) {
        val text = aiInput.text
        val cur = aiInput.selection.min.coerceIn(0, text.length)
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
        aiInput = aiInput.copy(selection = TextRange(target))
        kbResetTracker(text.substring(0, target))
    }

    LaunchedEffect(kbVisible) {
        if (kbVisible) {
            kbResetTracker(aiInput.text.substring(0, aiInput.selection.min))
            val activity = ctx as? Activity ?: return@LaunchedEffect
            try {
                WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    .hide(WindowInsetsCompat.Type.ime())
            } catch (e: Exception) { }
        }
    }

    val kbImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText() ?: ""
                val n = KbLearn.importWords(ctx, text)
                kbLearnedWords = KbLearn.loadWords(ctx)
                kbBigrams = KbLearn.loadBigrams(ctx)
                kbTrigrams = KbLearn.loadTrigrams(ctx)
                setStrip("Impor selesai: $n kata terpelajar ditambahkan/diperbarui")
            } catch (e: Exception) {
                setStrip("Gagal mengimpor kata terpelajar")
            }
        }
    }

    val kbExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val all = lightosPrefs(ctx).all
                val root = org.json.JSONObject()
                root.put("app", "LightBoard")
                root.put("version", 1)
                val data = org.json.JSONObject()
                for ((k, v) in all) {
                    val e = org.json.JSONObject()
                    when (v) {
                        is Boolean -> { e.put("t", "b"); e.put("v", v) }
                        is Int -> { e.put("t", "i"); e.put("v", v) }
                        is Long -> { e.put("t", "l"); e.put("v", v) }
                        is Float -> { e.put("t", "f"); e.put("v", v.toDouble()) }
                        is String -> { e.put("t", "s"); e.put("v", v) }
                        is Set<*> -> { e.put("t", "ss"); e.put("v", org.json.JSONArray(v.filterIsInstance<String>())) }
                        else -> { }
                    }
                    if (e.length() > 0) data.put(k, e)
                }
                root.put("data", data)
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(root.toString(2).toByteArray(Charsets.UTF_8))
                }
                setStrip("Pengaturan dicadangkan (${data.length()} kunci)")
            } catch (e: Exception) {
                setStrip("Gagal mencadangkan pengaturan")
            }
        }
    }

    val kbRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText() ?: ""
                val root = org.json.JSONObject(text)
                val data = root.optJSONObject("data") ?: root
                val ed = lightosPrefs(ctx).edit()
                var n = 0
                val keys = data.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val e = data.optJSONObject(k) ?: continue
                    when (e.optString("t")) {
                        "b" -> ed.putBoolean(k, e.optBoolean("v"))
                        "i" -> ed.putInt(k, e.optInt("v"))
                        "l" -> ed.putLong(k, e.optLong("v"))
                        "f" -> ed.putFloat(k, e.optDouble("v").toFloat())
                        "s" -> ed.putString(k, e.optString("v"))
                        "ss" -> {
                            val arr = e.optJSONArray("v")
                            val set = HashSet<String>()
                            if (arr != null) for (i in 0 until arr.length()) set.add(arr.optString(i))
                            ed.putStringSet(k, set)
                        }
                        else -> continue
                    }
                    n++
                }
                ed.commit()
                kbHeightFrac = kbHeightFraction(ctx)
                kbLayoutStyle = loadAsInt(ctx, "kb_layout", KbLayout.LAYOUT_CUSTOM)
                kbNumpad = loadAsBool(ctx, "kb_numpad", false)
                kbVibPattern = loadAsInt(ctx, "kb_vib_pattern", 0)
                setStrip("Pengaturan dipulihkan ($n kunci) — mulai ulang aplikasi untuk menerapkan semuanya")
            } catch (e: Exception) {
                setStrip("Gagal memulihkan: bukan file cadangan yang valid")
            }
        }
    }

    if (kbSnippetDialog) {
        AlertDialog(
            onDismissRequest = { kbSnippetDialog = false },
            title = { Text("Frasa Cepat Baru") },
            text = {
                OutlinedTextField(
                    value = kbSnippetDraft,
                    onValueChange = { kbSnippetDraft = it },
                    singleLine = true,
                    label = { Text("mis. Terima kasih, Pak/Bu") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (KbSnippets.add(ctx, kbSnippetDraft)) {
                        kbSnippets = KbSnippets.load(ctx)
                        kbSnippetDialog = false
                        kbSnippetDraft = ""
                        setStrip("Frasa cepat ditambahkan")
                    } else {
                        setStrip("Frasa tidak ditambahkan: kosong, duplikat, atau terlalu panjang")
                    }
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { kbSnippetDialog = false }) { Text("Batal") }
            }
        )
    }

    if (kbCrashLog.isNotBlank() && !crashDialogDismissed) {
        AlertDialog(
            onDismissRequest = { crashDialogDismissed = true },
            title = { Text("Crash terakhir tercatat") },
            text = {
                SelectionContainer {
                    Text(kbCrashLog, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { copyAndClearCrashLog() }) { Text("Salin log") }
            },
            dismissButton = {
                TextButton(onClick = { crashDialogDismissed = true }) { Text("Tutup") }
            }
        )
    }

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

    // Own offline TTS (v1.2.34): sherpa-onnx Piper Indonesian with our
    // own phonemizer when the model is downloaded; speak() below falls
    // back to the system engine while the model is absent.
    var ttsDlPct by remember { mutableStateOf(-1) }
    var ttsTick by remember { mutableStateOf(0) }
    var ownTtsTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var ownTtsJob by remember { mutableStateOf<Job?>(null) }

    fun stopOwnTts() {
        ownTtsJob?.cancel()
        ownTtsJob = null
        try { ownTtsTrack?.stop() } catch (e: Exception) { }
        try { ownTtsTrack?.release() } catch (e: Exception) { }
        ownTtsTrack = null
    }

    fun speakOwnTts(text: String) {
        stopOwnTts()
        ownTtsJob = scope.launch(Dispatchers.IO) {
            try {
                val (samples, rate) = OwnTts.synthesize(ctx, text, asRate)
                if (samples.isEmpty()) return@launch
                val track = AudioTrack(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    samples.size * 4,
                    AudioTrack.MODE_STREAM,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                ownTtsTrack = track
                track.play()
                var off = 0
                while (off < samples.size) {
                    val n = track.write(samples, off, samples.size - off, AudioTrack.WRITE_BLOCKING)
                    if (n <= 0) break
                    off += n
                }
                try { track.stop() } catch (e: Exception) { }
                try { track.release() } catch (e: Exception) { }
                if (ownTtsTrack === track) ownTtsTrack = null
            } catch (e: Exception) {
                // Next speak() retries; the system fallback applies
                // only while the offline TTS model is not downloaded.
            }
        }
    }

    val speak: (String) -> Unit = { text ->
        if (voiceOn) {
            if (OwnTts.isReady(ctx)) {
                speakOwnTts(text)
            } else {
                try {
                    val engine = tts
                    if (engine != null) {
                        engine.setSpeechRate(asRate)
                        engine.setPitch(asPitch)
                        if (asVoiceName.isNotEmpty()) {
                            engine.voices?.firstOrNull { it.name == asVoiceName }?.let { engine.voice = it }
                        }
                        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lightos-ai")
                    }
                } catch (e: Exception) { }
            }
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
        stopOwnTts()
        try { tts?.stop() } catch (e: Exception) { }
    }

    val startRealAnswer: (String, String?) -> Unit = { q, sysOverride ->
        aiBusy = true
        aiCurrentQ = q
        aiStreamingText = if (LocalLlm.isLoaded()) "" else "Memuat model…"
        aiJob?.cancel()
        aiJob = scope.launch {
            var full = ""
            var completed = false
            var failed: String? = null
            var failedIsError = false
            try {
                val sampler = asSamplerFor(asTemp)
                val sysPrompt = sysOverride ?: (asSystemPrompt(asName, asRole, asStyle, asHumor, asEmoji, asMemory, asHonest, lessons, asLen) + if (guruOn) AgentProfiles.GURU_SUFFIX else "")
                LocalLlm.generate(
                    ctx, sysPrompt,
                    sampler.first, sampler.second, sampler.third, q
                ) { chunk ->
                    full += chunk
                    aiStreamingText = stripAsThinking(full)
                }
                full = stripAsThinking(full).trim()
                completed = true
                if (full.isEmpty()) {
                    failed = "Model tidak menghasilkan jawaban. Coba tanya dengan cara lain."
                    failedIsError = true
                }
                if (failed == null && asAutoLearn) {
                    val fact = AgentCore.extractFact(q)
                    if (fact != null && lessons.none { it.equals(fact, ignoreCase = true) }) {
                        lessons = lessons + fact
                        saveAsLessons(ctx, lessons)
                        full += "\n(Siap, saya ingat.)"
                    }
                }
                // Fase 6 (v1.2.40): automatic cloud fallback when the
                // local model failed, produced nothing, or refused.
                val cloudCfgNow = CloudLlm.load(ctx)
                if (CloudLlm.usable(cloudCfgNow) && cloudCfgNow.auto && (failed != null || looksLikeLocalFailure(full))) {
                    aiStreamingText = "Lokal tidak bisa — bertanya ke cloud…"
                    var cloudPartial = ""
                    val cloudAns = CloudLlm.chat(cloudCfgNow, sysPrompt, "Balas selalu dalam Bahasa Indonesia.\n\n" + q, sampler.third) { chunk ->
                        cloudPartial += chunk
                        aiStreamingText = cloudPartial
                    }
                    if (cloudAns != null) {
                        full = "(dari cloud) " + cloudAns
                        failed = null
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Keep any partial streamed answer instead of discarding it.
                val partial = stripAsThinking(full).trim()
                if (partial.isNotEmpty()) {
                    failed = partial
                } else {
                    failed = "Mesin AI gagal berjalan (" + (e.message ?: e.javaClass.simpleName) + "). Coba lagi, atau hapus lalu unduh ulang modelnya di Pengaturan › Asisten."
                    failedIsError = true
                }
                completed = true
            } finally {
                if (completed) {
                    val shown = failed ?: full
                    exchanges = exchanges + Exchange(q, shown)
                    // Error messages stay silent; real answers are read aloud.
                    if (!failedIsError) speak(shown.removePrefix("(dari cloud) "))
                }
            }
            if (completed) {
                aiBusy = false
                aiJob = null
            }
        }
    }

    val startCloudAnswer: (String, String?) -> Unit = { q, sysOverride ->
        val cfgNow = CloudLlm.load(ctx)
        if (!CloudLlm.usable(cfgNow)) {
            exchanges = exchanges + Exchange(q, "AI Cloud belum siap. Isi kunci API di Pengaturan › Asisten (Sumber: API Eksternal).")
        } else {
            aiBusy = true
            aiCurrentQ = q
            aiStreamingText = "Bertanya ke cloud…"
            aiJob?.cancel()
            aiJob = scope.launch {
                var completed = false
                var answer: String? = null
                try {
                    val sysPrompt = sysOverride ?: (asSystemPrompt(asName, asRole, asStyle, asHumor, asEmoji, asMemory, asHonest, lessons, asLen) + if (guruOn) AgentProfiles.GURU_SUFFIX else "")
                    var cloudPartial = ""
                    answer = CloudLlm.chat(cfgNow, sysPrompt, "Balas selalu dalam Bahasa Indonesia.\n\n" + q, asSamplerFor(asTemp).third) { chunk ->
                        cloudPartial += chunk
                        aiStreamingText = cloudPartial
                    }
                    completed = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    answer = null
                }
                if (completed) {
                    val shown = if (answer == null) "Cloud tidak bisa dihubungi. Periksa internet, kunci API, dan nama model kamu." + (CloudLlm.lastError()?.let { " (" + it + ")" } ?: "")
                    else "(dari cloud) " + answer
                    if (answer != null && asAutoLearn) {
                        val fact = AgentCore.extractFact(q)
                        if (fact != null && lessons.none { it.equals(fact, ignoreCase = true) }) {
                            lessons = lessons + fact
                            saveAsLessons(ctx, lessons)
                        }
                    }
                    exchanges = exchanges + Exchange(q, shown)
                    if (answer != null) speak(shown.removePrefix("(dari cloud) "))
                    aiBusy = false
                    aiJob = null
                }
            }
        }
    }

    // Per-agent system prompt (persona + user goal), used by the shared
    // send pipeline and by agent task buttons (v1.2.59).
    val agentSysFor: (String) -> String? = { agentId ->
        AGENTS[agentId]?.let {
            val goal = loadAsString(ctx, "agent_goal_" + it.id, "").trim()
            val baseRole = if (goal.isNotBlank()) it.role + ". Tujuan khusus dari pengguna: " + goal + ". Utamakan tujuan ini." else it.role
            val roleFull = baseRole + if (guruOn) AgentProfiles.GURU_SUFFIX else ""
            buildAssistantSystemPrompt(it.name, roleFull, asStyle, asHumor, asEmoji, asMemory, asHonest, asLen, lessons)
        }
    }

    // Tool-task answers (v1.2.58): web search, multi-step task chains
    // and document questions run through AgentCore with an AI callback
    // (local model first per settings, cloud fallback), live progress
    // streamed into the same conversation, and the final answer spoken
    // like normal replies.
    val startToolAnswer: (String, AgentAction, String?, String?) -> Unit = { q, action, sysOverride, agentIdHint ->
        val sampler = asSamplerFor(asTemp)
        val srcNow = asSource
        val modelIdNow = asModelId
        val sysPrompt = sysOverride ?: (asSystemPrompt(asName, asRole, asStyle, asHumor, asEmoji, asMemory, asHonest, lessons, asLen) + if (guruOn) AgentProfiles.GURU_SUFFIX else "")
        val docTextNow = attachedDoc?.text
        val askAi: suspend (String) -> String? = { prompt ->
            var answer: String? = null
            val localReady = srcNow != "api" && LocalLlm.isModelReady(ctx, LocalLlm.modelById(modelIdNow))
            if (localReady) {
                try {
                    val sb = StringBuilder()
                    LocalLlm.generate(ctx, sysPrompt, sampler.first, sampler.second, sampler.third, prompt) { chunk -> sb.append(chunk) }
                    val cleaned = stripAsThinking(sb.toString()).trim()
                    if (cleaned.isNotEmpty() && !looksLikeLocalFailure(cleaned)) answer = cleaned
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    answer = null
                }
            }
            if (answer == null) {
                val cfg = CloudLlm.load(ctx)
                if (CloudLlm.usable(cfg) && (srcNow == "api" || cfg.auto)) {
                    try {
                        answer = CloudLlm.chat(cfg, sysPrompt, "Balas selalu dalam Bahasa Indonesia.\n\n" + prompt, sampler.third) { }?.trim()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        answer = null
                    }
                }
            }
            answer
        }
        aiBusy = true
        aiCurrentQ = q
        aiStreamingText = when (action) {
            is AgentAction.AgentChain -> "Hermes menyusun rencana…"
            is AgentAction.TaskChain -> "Mengerjakan tugas bertahap…"
            is AgentAction.WebSearch -> "Mencari di web…"
            else -> "Mengerjakan…"
        }
        aiJob?.cancel()
        aiJob = scope.launch {
            var completed = false
            var reply = ""
            try {
                reply = withContext(Dispatchers.IO) {
                    AgentCore.execute(
                        ctx, action,
                        aiAnswer = askAi,
                        documentText = docTextNow,
                        onProgress = { text -> aiStreamingText = text },
                        plannerHint = AgentProfiles.plannerHint(agentIdHint),
                        agentId = agentIdHint,
                        openBareApp = { step ->
                            val app = bareAppMatch(ctx, step)
                            if (app != null) {
                                launchLauncherApp(ctx, app)
                                "Membuka ${app.label}."
                            } else null
                        },
                        navigate = { page ->
                            scope.launch {
                                when (page) {
                                    "pengaturan" -> { selectedId = "pengaturan"; view = LpView.Config }
                                    "asisten" -> { aiReturnView = view; view = LpView.AiFull }
                                }
                            }
                        }
                    )
                }
                completed = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                reply = "Tugas gagal dijalankan: " + (e.message ?: e.javaClass.simpleName)
                completed = true
            }
            if (completed) {
                exchanges = exchanges + Exchange(q, reply)
                if (loadAsBool(ctx, "task_history_on", true)) {
                    val kindLabel = when (action) {
                        is AgentAction.TaskChain -> "Tugas bertahap"
                        is AgentAction.AgentChain -> "Tugas berantai"
                        is AgentAction.WebSearch -> "Pencarian web"
                        is AgentAction.DocumentSummary, is AgentAction.DocumentAsk -> "Dokumen"
                        is AgentAction.EmailList, is AgentAction.EmailSearch -> "Email"
                        is AgentAction.JournalSave -> "Jurnal mengajar"
                        is AgentAction.JournalList -> "Jurnal mengajar"
                        is AgentAction.BankSave, is AgentAction.BankList, is AgentAction.BankSearch -> "Bank soal"
                        is AgentAction.GradeRecap -> "Rekap nilai/absen"
                        else -> "Perintah agen"
                    }
                    TaskHistory.add(ctx, q, kindLabel)
                    taskHistory = TaskHistory.load(ctx)
                }
                val speakText = reply.lines()
                    .filter { !it.startsWith("http") && !it.startsWith("• http") }
                    .joinToString("\n").take(1800)
                if (speakText.isNotBlank()) speak(speakText)
                aiBusy = false
                aiJob = null
                aiStreamingText = ""
                aiCurrentQ = ""
            }
        }
    }

    val recognizer = remember(permRefresh) {
        if (SpeechRecognizer.isRecognitionAvailable(ctx)) {
            SpeechRecognizer.createSpeechRecognizer(ctx)
        } else {
            null
        }
    }
    DisposableEffect(recognizer) {
        onDispose { try { recognizer?.destroy() } catch (e: Exception) { } }
    }
    // On-device recognizer (v1.2.31): inline listening inside the
    // app with no Google voice-activity overlay, when the platform
    // provides an on-device speech pack for this device. When it
    // does not, onMic falls back to the system speech activity.
    val onDeviceRecog = remember(permRefresh) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
        } else {
            null
        }
    }
    DisposableEffect(onDeviceRecog) {
        onDispose { try { onDeviceRecog?.destroy() } catch (e: Exception) { } }
    }

    // Voice input via the system speech activity (v1.2.29): the bound
    // SpeechRecognizer service on this OEM ended sessions with no
    // result and no error, so transcripts never arrived. The intent
    // activity is handled by the system/Google voice UI instead.
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        aiListening = false
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.let {
                    val cleanVoice = KbSuggest.applySpokenPunctuation(it)
                    aiInput = TextFieldValue(cleanVoice, TextRange(cleanVoice.length))
                    MicAutoSend.handler?.invoke()
                }
        }
    }

    // Attached document (v1.2.58): system picker, no storage permission.
    val documentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) { }
            docBusy = true
            docMsg = "Membaca dokumen…"
            scope.launch {
                try {
                    val doc = DocumentReader.read(ctx, uri)
                    attachedDoc = doc
                    docMsg = if (doc.truncated) "\u201c" + doc.name + "\u201d siap (isi panjang, dipangkas seperlunya)."
                    else "\u201c" + doc.name + "\u201d siap (" + doc.text.length + " karakter)."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    attachedDoc = null
                    docMsg = "Dokumen gagal dibaca: " + (e.message ?: "error")
                }
                docBusy = false
            }
        }
    }

    val recogListener = remember {
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { }
            override fun onBeginningOfSpeech() { }
            override fun onRmsChanged(rmsdB: Float) { }
            override fun onBufferReceived(buffer: ByteArray?) { }
            override fun onEndOfSpeech() { }
            override fun onError(error: Int) {
                aiListening = false
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Mic error: audio bermasalah"
                    SpeechRecognizer.ERROR_CLIENT -> "Mic error: layanan suara menolak"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic error: izin mikrofon kurang"
                    SpeechRecognizer.ERROR_NETWORK -> "Mic error: jaringan (layanan suara butuh internet)"
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Mic error: jaringan timeout"
                    SpeechRecognizer.ERROR_NO_MATCH -> "Mic error: ucapan tidak dikenali"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic error: recognizer sibuk"
                    SpeechRecognizer.ERROR_SERVER -> "Mic error: server suara bermasalah"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Mic error: tidak ada suara terdeteksi"
                    12 -> "Mic error: paket suara on-device untuk bahasa ini tidak tersedia"
                    13 -> "Mic error: pengenalan suara on-device tidak bisa dimulai"
                    else -> "Mic error: " + error
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                if (error == 12 || error == 13) {
                    // The on-device pack cannot run this session (no
                    // Indonesian model on this device): fall back to
                    // the system speech activity automatically.
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    }
                    try {
                        aiListening = true
                        speechLauncher.launch(intent)
                    } catch (e: Exception) {
                        aiListening = false
                    }
                }
            }
            override fun onResults(results: Bundle?) {
                aiListening = false
                results?.getStringArrayList(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()?.let {
                        val cleanVoice = KbSuggest.applySpokenPunctuation(it)
                        aiInput = TextFieldValue(cleanVoice, TextRange(cleanVoice.length))
                        MicAutoSend.handler?.invoke()
                    }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()?.let { val cleanVoice = KbSuggest.applySpokenPunctuation(it); aiInput = TextFieldValue(cleanVoice, TextRange(cleanVoice.length)) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) { }
        }
    }

    // Own offline recording (v1.2.33): push-to-talk capture at 16 kHz,
    // transcribed on-device by OwnAsr (sherpa-onnx Whisper) when its
    // model is downloaded. Tap mic to start, tap again to stop and
    // transcribe into the command box.
    var asrRecording by remember { mutableStateOf(false) }
    var asrRec by remember { mutableStateOf<AudioRecord?>(null) }
    var asrJob by remember { mutableStateOf<Job?>(null) }
    var asrDlPct by remember { mutableStateOf(-1) }
    var asrTick by remember { mutableStateOf(0) }
    val asrSamples = remember { java.util.Collections.synchronizedList(mutableListOf<Float>()) }

    fun startOwnRecording() {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) {
            Toast.makeText(ctx, "Mikrofon tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            return
        }
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            try { rec.release() } catch (e: Exception) { }
            Toast.makeText(ctx, "Mikrofon tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            return
        }
        asrSamples.clear()
        asrRec = rec
        asrRecording = true
        aiListening = true
        rec.startRecording()
        asrJob = scope.launch(Dispatchers.IO) {
            val buf = ShortArray(1600)
            while (asrRecording && asrSamples.size < 480000) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    synchronized(asrSamples) {
                        for (i in 0 until n) asrSamples.add(buf[i] / 32768f)
                    }
                }
            }
        }
    }

    fun stopOwnRecording() {
        val rec = asrRec
        asrJob?.cancel()
        asrJob = null
        try { rec?.stop() } catch (e: Exception) { }
        try { rec?.release() } catch (e: Exception) { }
        asrRec = null
        asrRecording = false
        aiListening = false
        val samples = synchronized(asrSamples) { FloatArray(asrSamples.size) { asrSamples[it] } }
        asrSamples.clear()
        if (samples.size < 8000) {
            Toast.makeText(ctx, "Terlalu singkat, bicara lebih lama", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(ctx, "Mengenali suara offline\u2026", Toast.LENGTH_SHORT).show()
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) { OwnAsr.transcribe(ctx, samples) }
                if (text.isNotEmpty()) {
                    val cleanVoice = KbSuggest.applySpokenPunctuation(text)
                    aiInput = TextFieldValue(cleanVoice, TextRange(cleanVoice.length))
                    // Same as the floating panel: send right after speaking.
                    MicAutoSend.handler?.invoke()
                } else {
                    Toast.makeText(ctx, "Suara tidak dikenali, coba bicara lebih jelas", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(ctx, "Gagal mengenali: " + (e.message ?: "error"), Toast.LENGTH_LONG).show()
            }
        }
    }

    val onMic: () -> Unit = {
        if (asrRecording) {
            stopOwnRecording()
        } else if (aiListening) {
            try { onDeviceRecog?.stopListening() } catch (e: Exception) { }
            aiListening = false
        } else if (!hasRuntimePermission(ctx, Manifest.permission.RECORD_AUDIO)) {
            requestRuntimePermission(ctx, Manifest.permission.RECORD_AUDIO)
        } else {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            try {
                if (OwnAsr.isReady(ctx)) {
                    startOwnRecording()
                } else if (onDeviceRecog != null) {
                    onDeviceRecog.setRecognitionListener(recogListener)
                    onDeviceRecog.startListening(intent)
                    aiListening = true
                } else {
                    aiListening = true
                    speechLauncher.launch(intent)
                }
            } catch (e: Exception) {
                aiListening = false
                Toast.makeText(ctx, "Mic gagal dimulai: " + (e.message ?: "error"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val onSendText: () -> Unit = {
        val q = aiInput.text.trim()
        if (q.isNotEmpty() && !aiBusy) {
            aiInput = TextFieldValue("")
            // Agen app integration (v1.2.57): sends from the Agen page run
            // through this same pipeline with the selected agent's persona
            // (plus its user-set goal) as the system prompt override.
            val routedId = if (autoAgentOn) AgentProfiles.routeAgent(q) else null
            val turnAgentId = if (view == LpView.Agent) (routedId ?: selectedAgentId) else routedId
            val turnSysOverride = turnAgentId?.let { agentSysFor(it) }
            if (routedId != null && autoAgentOn) {
                setStrip("Agen otomatis: " + (AGENTS[routedId]?.name ?: routedId))
            }
            val teachMatch = Regex("pelajari\\s*:\\s*(.+)", RegexOption.IGNORE_CASE).find(q)
            // Agent rung (Fase 1, v1.2.35): deterministic command
            // routing before the LLM. Matched commands execute tools
            // directly and answer through the normal reply path;
            // everything else falls through to chat below unchanged.
            val agentAction = if (teachMatch == null) AgentCore.parse(q) else null
            val bareApp = if (teachMatch == null && agentAction == null) bareAppMatch(ctx, q) else null
            if (agentAction is AgentAction.ForceCloud) {
                startCloudAnswer(agentAction.question, turnSysOverride)
            } else if (bareApp != null) {
                launchLauncherApp(ctx, bareApp)
                startAnswer(q, "Membuka ${bareApp.label}.")
            } else if (agentAction is AgentAction.TaskChain || agentAction is AgentAction.WebSearch || agentAction is AgentAction.AgentChain) {
                startToolAnswer(q, agentAction, turnSysOverride, turnAgentId)
            } else if (agentAction is AgentAction.GradeRecap) {
                // Deterministic recap executed directly (document-aware).
                scope.launch {
                    val reply = withContext(Dispatchers.IO) {
                        AgentCore.execute(ctx, agentAction, agentId = turnAgentId, documentText = attachedDoc?.text, navigate = {})
                    }
                    startAnswer(q, reply)
                }
            } else if (agentAction is AgentAction.DocumentSummary) {
                if (attachedDoc == null) {
                    startAnswer(q, "Belum ada dokumen yang dilampirkan. Ketuk tombol \u201c+\u201d di samping kotak Tujuan di halaman Agen, pilih berkasnya, lalu minta ringkasannya.")
                } else {
                    startToolAnswer(q, agentAction, turnSysOverride, turnAgentId)
                }
            } else if (agentAction != null) {
                scope.launch {
                    val reply = withContext(Dispatchers.IO) {
                        AgentCore.execute(ctx, agentAction, agentId = turnAgentId) { page ->
                            scope.launch {
                                when (page) {
                                    "pengaturan" -> { selectedId = "pengaturan"; view = LpView.Config }
                                    "asisten" -> { aiReturnView = view; view = LpView.AiFull }
                                }
                            }
                        }
                    }
                    startAnswer(q, reply)
                }
            } else if (teachMatch == null && attachedDoc != null) {
                // A document is attached: answer chat questions from it.
                startToolAnswer(q, AgentAction.DocumentAsk(q), turnSysOverride, turnAgentId)
            } else {
                val useReal = teachMatch == null && asSource != "api" && LocalLlm.isModelReady(ctx, LocalLlm.modelById(asModelId))
                val cloudCfg = CloudLlm.load(ctx)
                val useCloudDirect = teachMatch == null && CloudLlm.usable(cloudCfg) && (asSource == "api" || cloudCfg.auto)
                if (useReal) {
                    startRealAnswer(q, turnSysOverride)
                } else if (useCloudDirect) {
                    startCloudAnswer(q, turnSysOverride)
                } else {
                    var justLearned = false
                    if (teachMatch == null && asAutoLearn) {
                        val fact = AgentCore.extractFact(q)
                        if (fact != null && lessons.none { it.equals(fact, ignoreCase = true) }) {
                            lessons = lessons + fact
                            saveAsLessons(ctx, lessons)
                            justLearned = true
                        }
                    }
                    val answer = if (teachMatch != null && asMemory) {
                        val fact = teachMatch.groupValues[1].trim()
                        if (lessons.none { it.equals(fact, ignoreCase = true) }) {
                            lessons = lessons + fact
                            saveAsLessons(ctx, lessons)
                        }
                        asTone("teach", asStyle) + "“" + fact + "”." + if (asEmoji) " 🙂" else ""
                    } else {
                        aiMockAnswer(q, lessons, asStyle, asHumor, asEmoji, asMemory, asOffer, asHonest)
                    }
                    startAnswer(q, answer + if (justLearned) " (Siap, saya ingat.)" else "")
                }
            }
        }
    }

    // Voice results (own ASR / system recognizer / speech activity) send
    // immediately once transcribed — same behavior as the floating panel.
    MicAutoSend.handler = { onSendText() }
    DisposableEffect(Unit) {
        onDispose { MicAutoSend.handler = null }
    }

    fun openTool(tool: ToolDef) {
        selectedId = tool.id
        when (tool.id) {
            "pengaturan" -> view = LpView.Config
            "agen" -> {
                agentReturnView = view
                view = LpView.Agent
            }
            "cuaca", "authenticator" -> {
                detailTool = tool
                detailReturnView = view
                view = LpView.Detail
            }
            else -> if (!launchToolIntent(ctx, tool.id)) {
                detailTool = tool
                detailReturnView = view
                view = LpView.Detail
            }
        }
    }

    fun openFolder(folder: FolderDef) {
        selectedFolderId = folder.id
        currentFolderId = folder.id
        val list = folderVisibleTools(folder, visibleIds)
        if (list.isNotEmpty()) selectedId = list.first().id
        view = LpView.Folder
        scope.launch { folderListState.scrollToItem(0) }
    }

    fun openNewFolderForm() {
        newFolderToolSet = emptySet()
        newFolderName = ""
        view = LpView.FolderNew
    }

    fun openEditFolderForm() {
        editToolSet = currentFolder.tools.toSet()
        editPkgLabels = currentFolder.pkgTools
        view = LpView.FolderEdit
        scope.launch { drawerApps = withContext(Dispatchers.IO) { loadLauncherApps(ctx) } }
    }

    fun saveNewFolder() {
        var name = newFolderName.trim()
        if (name.isEmpty()) {
            var k = 1
            while (folders.any { it.label == "Folder " + k }) k++
            name = "Folder " + k
        }
        val id = "custom-" + System.currentTimeMillis().toString(36)
        val tools = orderedTools.filter { it.id in newFolderToolSet }.map { it.id }
        val newFolders = folders + FolderDef(id, name, tools)
        persistFolders(newFolders)
        selectedFolderId = id
        currentFolderId = id
        newFolderName = ""
        newFolderToolSet = emptySet()
        view = LpView.Tools
        val idx = newFolders.indexOfFirst { it.id == id }
        if (idx >= 0) scope.launch { homeListState.animateScrollToItem(idx) }
    }

    fun saveEditFolder() {
        val cur = folders.firstOrNull { it.id == currentFolderId }
        val keptPkg = cur?.tools?.filter { it.startsWith("pkg:") && it in editToolSet }.orEmpty()
        val newPkg = editToolSet.filter { it.startsWith("pkg:") && it !in keptPkg }.sorted()
        val allPkg = keptPkg + newPkg
        val tools = orderedTools.filter { it.id in editToolSet }.map { it.id } + allPkg
        val finalPkgTools = editPkgLabels.filterKeys { p -> ("pkg:" + p) in allPkg }
        persistFolders(folders.map { if (it.id == currentFolderId) it.copy(tools = tools, pkgTools = finalPkgTools) else it })
        view = LpView.Folder
    }

    fun moveFolder(from: Int, to: Int) {
        if (from == to || from !in folders.indices) return
        val target = to.coerceIn(0, folders.lastIndex)
        if (from == target) return
        val m = folders.toMutableList()
        val item = m.removeAt(from)
        m.add(target, item)
        persistFolders(m)
        selectedFolderId = item.id
        currentFolderId = item.id
    }

    fun moveToolInFolder(folderId: String, from: Int, to: Int) {
        val folder = folders.firstOrNull { it.id == folderId } ?: return
        val visible = folderVisibleTools(folder, visibleIds).toMutableList()
        if (from !in visible.indices) return
        val target = to.coerceIn(0, visible.lastIndex)
        if (from == target) return
        val item = visible.removeAt(from)
        visible.add(target, item)
        val visibleIdSet = visible.map { it.id }.toSet()
        val hidden = folder.tools.filter { it !in visibleIds && it !in visibleIdSet }
        val newTools = visible.map { it.id } + hidden
        persistFolders(folders.map { if (it.id == folderId) it.copy(tools = newTools) else it })
    }

    fun knobStep(delta: Int) {
        when (knobMode) {
            KnobMode.Nav -> {
                when (view) {
                    LpView.Tools -> {
                        val ids = folders.map { it.id } + "__new__"
                        if (ids.isNotEmpty()) {
                            val idx = ids.indexOf(selectedFolderId).coerceAtLeast(0)
                            val nextIdx = ((idx + delta) % ids.size + ids.size) % ids.size
                            val next = ids[nextIdx]
                            selectedFolderId = next
                            try { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(20, 255)) } catch (e: Exception) { }
                            if (next != "__new__") currentFolderId = next
                            scope.launch { homeListState.animateScrollToItem(nextIdx) }
                        }
                    }
                    LpView.Folder -> {
                        val ids = currentFolderTools.map { it.id } + "__addtool__"
                        if (ids.isNotEmpty()) {
                            val idx = ids.indexOf(selectedId).coerceAtLeast(0)
                            val nextIdx = ((idx + delta) % ids.size + ids.size) % ids.size
                            val next = ids[nextIdx]
                            selectedId = next
                            try { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(20, 255)) } catch (e: Exception) { }
                            if (next != "__addtool__") {
                                scope.launch { folderListState.animateScrollToItem(nextIdx) }
                            }
                        }
                    }
                    LpView.Config, LpView.ConfigDisplay, LpView.ConfigTools, LpView.ConfigPermission, LpView.ConfigGesture, LpView.ConfigAssistant, LpView.ConfigKeyboard, LpView.ConfigAgent -> {
                        val st = settingsListState
                        val dest = (st.firstVisibleItemIndex + delta).coerceAtLeast(0)
                        if (dest != st.firstVisibleItemIndex) {
                            try { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(20, 255)) } catch (e: Exception) { }
                        }
                        scope.launch { try { st.animateScrollToItem(dest) } catch (e: Exception) { } }
                    }
                    LpView.AiFull, LpView.Agent -> {
                        val st = aiLogState
                        val dest = (st.firstVisibleItemIndex + delta).coerceAtLeast(0)
                        if (dest != st.firstVisibleItemIndex) {
                            try { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(20, 255)) } catch (e: Exception) { }
                        }
                        scope.launch { try { st.animateScrollToItem(dest) } catch (e: Exception) { } }
                    }
                    else -> { }
                }
            }
            KnobMode.Volume -> {
                when (volSub) {
                    VolSub.Vibrate -> setStrip("Getar")
                    VolSub.Silent -> setStrip("Hening")
                    VolSub.Normal -> {
                        val am = audioManager
                        if (am != null) {
                            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            val next = (volLevel + delta).coerceIn(0, max)
                            volLevel = next
                            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0) } catch (e: Exception) { }
                            setStrip("Volume $next")
                        }
                    }
                }
            }
            KnobMode.Bright -> {
                if (brightAuto) {
                    setStrip("Cahaya otomatis")
                } else {
                    val next = (brightLevel + delta * 3).coerceIn(5, 100)
                    brightLevel = next
                    val activity = ctx as? Activity
                    activity?.window?.let { w ->
                        val attrs = w.attributes
                        attrs.screenBrightness = next / 100f
                        w.attributes = attrs
                    }
                    setStrip("Cahaya $next persen")
                }
            }
        }
    }

    val toggleDnd: () -> Unit = {
        if (!dndPolicyGranted(ctx)) {
            tryStart(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        } else {
            val target = !dndActive
            try {
                setDndFilter(ctx, target)
                dndActive = target
                dndAnimKey++
                setStrip(if (target) "Jangan ganggu aktif" else "Jangan ganggu nonaktif")
            } catch (e: SecurityException) {
                tryStart(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        }
    }

    fun applyRingerMode(next: VolSub): Boolean {
        val am = audioManager ?: return false
        val target = when (next) {
            VolSub.Normal -> AudioManager.RINGER_MODE_NORMAL
            VolSub.Vibrate -> AudioManager.RINGER_MODE_VIBRATE
            VolSub.Silent -> AudioManager.RINGER_MODE_SILENT
        }
        return try {
            am.setRingerMode(target)
            true
        } catch (e: SecurityException) {
            tryStart(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            false
        }
    }

    fun selectMode(mode: KnobMode) {
        when (mode) {
            KnobMode.Nav -> navAnimKey++
            KnobMode.Volume -> {
                if (knobMode == KnobMode.Volume) {
                    val next = when (volSub) {
                        VolSub.Normal -> VolSub.Vibrate
                        VolSub.Vibrate -> VolSub.Silent
                        VolSub.Silent -> VolSub.Normal
                    }
                    if (applyRingerMode(next)) {
                        volSub = next
                        setStrip(when (next) {
                            VolSub.Normal -> "Volume $volLevel"
                            VolSub.Vibrate -> "Getar"
                            VolSub.Silent -> "Hening"
                        })
                    } else {
                        setStrip("Izin notifikasi diperlukan")
                    }
                } else {
                    volSub = when (audioManager?.ringerMode) {
                        AudioManager.RINGER_MODE_VIBRATE -> VolSub.Vibrate
                        AudioManager.RINGER_MODE_SILENT -> VolSub.Silent
                        else -> VolSub.Normal
                    }
                    setStrip(when (volSub) {
                        VolSub.Normal -> "Volume $volLevel"
                        VolSub.Vibrate -> "Getar"
                        VolSub.Silent -> "Hening"
                    })
                }
                volAnimKey++
            }
            KnobMode.Bright -> {
                if (knobMode == KnobMode.Bright) {
                    brightAuto = !brightAuto
                    val activity = ctx as? Activity
                    activity?.window?.let { w ->
                        val attrs = w.attributes
                        attrs.screenBrightness = if (brightAuto) -1f else brightLevel / 100f
                        w.attributes = attrs
                    }
                    setStrip(if (brightAuto) "Cahaya otomatis" else "Cahaya $brightLevel persen")
                } else {
                    brightAuto = false
                    setStrip("Cahaya $brightLevel persen")
                }
                brightAnimKey++
            }
        }
        knobMode = mode
    }

    val onShutter: () -> Unit = {
        TOOLS["kamera"]?.let { openTool(it) }
    }

    BackHandler(enabled = view != LpView.Tools) {
        view = when (view) {
            LpView.FolderEdit -> LpView.Folder
            LpView.ConfigDisplay, LpView.ConfigTools, LpView.ConfigPermission, LpView.ConfigGesture, LpView.ConfigAssistant, LpView.ConfigKeyboard, LpView.ConfigAgent -> LpView.Config
            LpView.AiFull -> aiReturnView
            LpView.Detail -> detailReturnView
            LpView.Agent -> agentReturnView
            else -> LpView.Tools
        }
    }
    BackHandler(enabled = screenOff) { screenOff = false }

    fun runGestureAction(action: String) {
        when (action) {
            "back" -> view = when (view) {
                LpView.FolderEdit -> LpView.Folder
                LpView.ConfigDisplay, LpView.ConfigTools, LpView.ConfigPermission, LpView.ConfigGesture, LpView.ConfigAssistant, LpView.ConfigKeyboard, LpView.ConfigAgent -> LpView.Config
                LpView.AiFull -> aiReturnView
                LpView.Detail -> detailReturnView
                LpView.Agent -> agentReturnView
                else -> LpView.Tools
            }
            "drawer" -> view = LpView.Drawer
            "settings" -> view = LpView.Config
            "ai" -> { aiReturnView = view; view = LpView.AiFull }
            "notif" -> {
                view = LpView.Tools
                if (NotificationStore.latest.value == null) {
                    val samples = listOf(
                        "WhatsApp: Ibu: jangan lupa bawa charger ya",
                        "Telepon: Panggilan tidak terjawab",
                        "Pesan: Kode verifikasi masuk"
                    )
                    val sample = samples[notifSampleIdx % samples.size]
                    notifSampleIdx++
                    NotificationStore.key = "gesture-" + notifSampleIdx
                    NotificationStore.contentIntent = null
                    NotificationStore.replyIntent = null
                    NotificationStore.replyInput = null
                    NotificationStore.latest.value = sample
                }
            }
            "tools" -> view = LpView.Tools
            "off" -> screenOff = true
        }
    }

    fun fireGestureArea(area: String) {
        val now = System.currentTimeMillis()
        if (gestLastArea.value == area && now - gestLastAt.value <= 1100L) {
            gestPendingJob.value?.cancel()
            gestPendingArea.value = null
            val dbl = gestureAssign[area + "2"] ?: "none"
            runGestureAction(if (dbl != "none") dbl else gestureAssign[area] ?: "none")
        } else {
            val pending = gestPendingArea.value
            if (pending != null && pending != area) {
                gestPendingJob.value?.cancel()
                runGestureAction(gestureAssign[pending] ?: "none")
                gestPendingArea.value = null
            }
            gestPendingArea.value = area
            gestPendingJob.value?.cancel()
            gestPendingJob.value = scope.launch {
                delay(550)
                if (gestPendingArea.value == area) {
                    gestPendingArea.value = null
                    runGestureAction(gestureAssign[area] ?: "none")
                }
            }
        }
        gestLastArea.value = area
        gestLastAt.value = now
    }

    val gestureZoneModifier = Modifier
        .pointerInput(Unit) {
            var accX = 0f
            var accY = 0f
            var fired = false
            detectDragGestures(
                onDragStart = { accX = 0f; accY = 0f; fired = false },
                onDrag = { change, dragAmount ->
                    change.consume()
                    accX += dragAmount.x
                    accY += dragAmount.y
                    if (!fired) {
                        val t = 48.dp.toPx()
                        val area = when {
                            kotlin.math.abs(accY) >= kotlin.math.abs(accX) && kotlin.math.abs(accY) > t -> if (accY > 0) "atas" else "bawah"
                            kotlin.math.abs(accX) > t -> if (accX > 0) "kiri" else "kanan"
                            else -> null
                        }
                        if (area != null) {
                            fired = true
                            fireGestureArea(area)
                        }
                    }
                },
                onDragEnd = { fired = false },
                onDragCancel = { fired = false }
            )
        }
        .pointerInput(Unit) {
            detectTapGestures(onDoubleTap = { runGestureAction(gestureAssign["ketuk2"] ?: "none") })
        }

    LaunchedEffect(exchanges.size, view) {
        if (exchanges.isNotEmpty() && view == LpView.AiFull) {
            try { aiLogState.animateScrollToItem(exchanges.lastIndex) } catch (e: Exception) { }
        }
    }
    LaunchedEffect(view) {
        if (view.name.startsWith("Config")) {
            try { settingsListState.scrollToItem(0) } catch (e: Exception) { }
        }
    }
    val latest = exchanges.lastOrNull()
    val stripText = when {
        aiListening -> "Mendengarkan…"
        aiBusy -> "Menjawab…"
        else -> alarmLabel ?: "LightOS"
    }
    val echoText = when {
        aiBusy && aiCurrentQ.isNotEmpty() -> aiCurrentQ
        aiBusy -> ""
        else -> latest?.q ?: ""
    }
    val aDisplay = if (aiBusy) aiStreamingText + " ▌" else (latest?.a ?: "")
    val probeStage = remember { LocalLlm.lastProbeStage(ctx) }
    LaunchedEffect(probeStage) {
        if (probeStage != null) setStrip("Crash AI terakhir: " + probeStage)
    }
    var answerFaded by remember { mutableStateOf(false) }
    LaunchedEffect(latest?.a, aiBusy) {
        if (!aiBusy && latest != null) {
            answerFaded = false
            delay(8000)
            answerFaded = true
        }
    }
    val answerAlpha by animateFloatAsState(if (answerFaded) 0f else 1f, tween(600))
    var replyMode by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    LaunchedEffect(notifText) {
        replyMode = false
        replyText = ""
    }
    val readNotif: () -> Unit = {
        try { NotificationStore.contentIntent?.send() } catch (e: Exception) { }
        NotificationStore.clear(NotificationStore.key)
    }
    val sendReply: () -> Unit = {
        val input = NotificationStore.replyInput
        val pending = NotificationStore.replyIntent
        if (input != null && pending != null && replyText.isNotBlank()) {
            try {
                val intent = Intent()
                val results = Bundle()
                results.putCharSequence(input.resultKey, replyText.trim())
                RemoteInput.addResultsToIntent(arrayOf(input), intent, results)
                pending.send(ctx, 0, intent)
            } catch (e: Exception) { }
        }
        replyMode = false
        replyText = ""
        NotificationStore.clear(NotificationStore.key)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            Modifier
                .fillMaxSize()
                .then(if (statusOn) Modifier.statusBarsPadding() else Modifier)
                .navigationBarsPadding()
                .imePadding()
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val pageW = maxWidth
                var frozenPageH by remember(maxWidth, statusOn) { mutableStateOf(maxHeight) }
                LaunchedEffect(maxHeight) { if (maxHeight > frozenPageH) frozenPageH = maxHeight }
                val pageH = frozenPageH
                val zonePad = pageW * 0.073f
                val aiTopH = (pageH * 0.145f).coerceAtLeast(92.dp)
                val echoH = maxOf(pageH * 0.1049f, 50.dp)
                val bottomPad = pageH * 0.052f
                val controlsH = pageH * 0.036f
                val echoGap = pageH * 0.0086f
                val echoTopY = pageH - (echoH + echoGap + controlsH + bottomPad)
                val borderTopY = maxOf(aiTopH + 51.dp, pageH * 0.2043f)
                val screenTopY = aiTopH + 22.dp
                val showNotifTop = notifOn && notifText != null && !dndActive && !aiBusy

                Column(Modifier.fillMaxSize()) {
                    // ---- top AI panel: status strip + latest answer / notification (preview parity) ----
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(aiTopH)
                            .padding(top = pageH * 0.076f)
                            .padding(horizontal = zonePad)
                            .clipToBounds()
                            .clickable(enabled = !showNotifTop && (exchanges.isNotEmpty() || aiBusy)) { aiReturnView = view; view = LpView.AiFull }
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            if (stripMsg == null && !aiBusy && !aiListening && alarmLabel != null) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ThinIconCanvas(size = 16.dp) {
                                        val c = GrayText
                                        drawLine(c, Offset(7.3f, 3.8f), Offset(5.2f, 5.9f), 1.6f, StrokeCap.Round)
                                        drawLine(c, Offset(16.7f, 3.8f), Offset(18.8f, 5.9f), 1.6f, StrokeCap.Round)
                                        drawCircle(c, radius = 7.2f, center = Offset(12f, 13.2f), style = stroke24())
                                        drawPath(path24 { moveTo(12f, 9.8f); lineTo(12f, 13.2f); lineTo(14.4f, 14.9f) }, c, style = stroke24())
                                        drawLine(c, Offset(5.2f, 19.8f), Offset(3.7f, 21.7f), 1.6f, StrokeCap.Round)
                                        drawLine(c, Offset(18.8f, 19.8f), Offset(20.3f, 21.7f), 1.6f, StrokeCap.Round)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        alarmLabel.removePrefix("Alarm "),
                                        color = GrayText,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.5.sp,
                                        fontFamily = appFont,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Text(
                                    stripMsg?.uppercase() ?: stripText,
                                    color = if (stripMsg != null || aiBusy) Color.White else GrayText,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.5.sp,
                                    fontFamily = appFont,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            if (showNotifTop) {
                                if (replyMode && NotificationStore.replyInput != null) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        BasicTextField(
                                            value = replyText,
                                            onValueChange = { replyText = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = Color.White, fontSize = 11.sp, fontFamily = appFont),
                            // v1.13.0: visible blinking cursor (white,
                            // font-sized, native field behaviour) —
                            // the default black cursor was invisible
                            // on the black homescreen background.
                            cursorBrush = SolidColor(Color.White),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                            keyboardActions = KeyboardActions(onSend = { sendReply() }),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(controlsH)
                                                .clip(RoundedCornerShape(50))
                                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .padding(horizontal = 15.dp),
                                            decorationBox = { inner ->
                                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                    if (replyText.isEmpty()) {
                                                        Text("Balas…", color = GrayDim, fontSize = 11.sp, fontFamily = appFont)
                                                    }
                                                    inner()
                                                }
                                            }
                                        )
                                        Box(
                                            Modifier.size(30.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape).clickable { sendReply() },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ThinIconCanvas(size = 16.dp) {
                                                val c = Color(0xFFE4E4E7)
                                                drawPath(path24 { moveTo(21f, 3f); lineTo(10.5f, 13.5f) }, c, style = stroke24())
                                                drawPath(path24 { moveTo(21f, 3f); lineTo(14.5f, 21f); lineTo(10.5f, 13.5f); lineTo(3f, 9.5f); close() }, c, style = stroke24())
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            Modifier.size(27.dp).clip(RoundedCornerShape(7.dp)).border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(7.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            BellMiniIcon(true, pageW * 0.067f)
                                        }
                                        Text(
                                            notifText ?: "",
                                            modifier = Modifier.weight(1f).clickable { readNotif() },
                                            color = Color(0xFFFAFAFA),
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            fontFamily = appFont,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Box(
                                                Modifier.size(30.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape).clickable { if (NotificationStore.replyInput != null) replyMode = true else readNotif() },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                ThinIconCanvas(size = 16.dp) {
                                                    drawPath(path24 {
                                                        moveTo(9f, 17f); lineTo(4f, 12f); lineTo(9f, 7f)
                                                        moveTo(4f, 12f); lineTo(13f, 12f)
                                                        quadraticBezierTo(20f, 12f, 20f, 19f); lineTo(20f, 20f)
                                                    }, Color.White, style = stroke24())
                                                }
                                            }
                                            Box(
                                                Modifier.size(30.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape).clickable { readNotif() },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                ThinIconCanvas(size = 16.dp) {
                                                    drawPath(path24 {
                                                        moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
                                                    }, Color.White, style = stroke24())
                                                }
                                            }
                                            Box(
                                                Modifier.size(30.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape).clickable { NotificationStore.cancelCurrent() },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                ThinIconCanvas(size = 16.dp) {
                                                    val c = Color.White
                                                    drawLine(c, Offset(4f, 7f), Offset(20f, 7f), 1.6f, StrokeCap.Round)
                                                    drawPath(path24 {
                                                        moveTo(9f, 7f); lineTo(9f, 5.2f)
                                                        quadraticBezierTo(9f, 3.5f, 10.7f, 3.5f)
                                                        quadraticBezierTo(12.4f, 3.5f, 12.4f, 5.2f)
                                                        lineTo(12.4f, 7f)
                                                        moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); close()
                                                    }, c, style = stroke24())
                                                    drawLine(c, Offset(10f, 11f), Offset(10f, 17f), 1.6f, StrokeCap.Round)
                                                    drawLine(c, Offset(14f, 11f), Offset(14f, 17f), 1.6f, StrokeCap.Round)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (aDisplay.isNotEmpty() && (aiBusy || !answerFaded || answerAlpha > 0.05f)) {
                                Text(
                                    aDisplay,
                                    modifier = Modifier.graphicsLayer { alpha = if (aiBusy) 1f else answerAlpha },
                                    color = Color(0xFFFAFAFA),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontFamily = appFont,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // earpiece line dihilangkan di Android: di preview ia berada di bezel/topbar virtual,
                    // di layar fisik hanya terlihat melayang. Tinggi layout dipertahankan 22dp.
                    Spacer(Modifier.height(22.dp))

                    // ---- main screen area ----
                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(start = zonePad, end = zonePad, bottom = pageH * 0.0054f)
                    ) {
                        val screenH = maxHeight
                        val previewH = pageH * 0.5888f
                        when (view) {
                            LpView.Tools -> {
                                val labelSize = (previewH.value * labelFontFraction(textSizeId) * fontScaleFix).sp
                                val rowH = previewH * rowHeightFraction(textSizeId, folderInner = false)
                                val rowPx = with(LocalDensity.current) { rowH.toPx() }
                                var dragIndex by remember { mutableStateOf<Int?>(null) }
                                var dragOffsetY by remember { mutableStateOf(0f) }
                                var suppressUntil by remember { mutableStateOf(0L) }
                                val textWidths = remember { mutableMapOf<String, Int>() }
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    if (headerOn) {
                                      Column(Modifier.then(gestureZoneModifier).fillMaxWidth()) {
                                        Text(
                                            timeText,
                                            color = Color.White,
                                            fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                            fontWeight = FontWeight.ExtraLight,
                                            fontFamily = appFont,
                                            lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(previewH * 0.013f))
                                        Text(
                                            dateText,
                                            color = GrayText,
                                            fontSize = (previewH.value * 0.034f * fontScaleFix).sp,
                                            fontWeight = FontWeight.ExtraLight,
                                            fontFamily = appFont,
                                            lineHeight = (previewH.value * 0.0425f * fontScaleFix).sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(previewH * 0.058f))
                                      }
                                    }
                                    Box(
                                        Modifier.fillMaxSize()
                                            .pointerInput(Unit) {
                                                detectTapGestures(onLongPress = { off ->
                                                    val contentY = off.y + homeListState.firstVisibleItemScrollOffset +
                                                        homeListState.firstVisibleItemIndex * rowPx
                                                    if (contentY >= (folders.size + 1) * rowPx) openNewFolderForm()
                                                })
                                            }
                                    ) {
                                        LazyColumn(state = homeListState, modifier = Modifier.fillMaxSize()) {
                                            itemsIndexed(folders, key = { _, f -> f.id }) { index, folder ->
                                                val dragging = dragIndex == index
                                                val target = dragIndex?.let { di ->
                                                    (di + (dragOffsetY / rowPx).roundToInt()).coerceIn(0, folders.lastIndex)
                                                }
                                                val shiftY = when {
                                                    dragIndex == null || target == null -> 0f
                                                    index == dragIndex -> dragOffsetY
                                                    dragIndex!! < index && index <= target -> -rowPx
                                                    dragIndex!! > index && index >= target -> rowPx
                                                    else -> 0f
                                                }
                                                Box(
                                                    Modifier.fillMaxWidth().height(rowH)
                                                        .graphicsLayer { translationY = shiftY }
                                                        .background(if (dragging) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                                                        .then(if (dragging) Modifier.border(1.dp, Color.White.copy(alpha = 0.45f)) else Modifier)
                                                        .pointerInput(folder.id + "-empty") {
                                                            detectTapGestures(onLongPress = { off ->
                                                                val half = (textWidths[folder.id] ?: 0).toFloat() / 2f + 8.dp.toPx()
                                                                val centerX = size.width / 2f
                                                                if (off.x < centerX - half || off.x > centerX + half) openNewFolderForm()
                                                            })
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    PopLabel(
                                                        text = folder.label,
                                                        fontSize = labelSize,
                                                        fontFamily = appFont,
                                                        reduced = reduced,
                                                        onTextWidth = { w -> textWidths[folder.id] = w },
                                                        onClick = {
                                                            if (System.currentTimeMillis() >= suppressUntil) openFolder(folder)
                                                        },
                                                        dragModifier = Modifier.pointerInput(folder.id, index) {
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = {
                                                                    dragIndex = index
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDrag = { change, amount ->
                                                                    change.consume()
                                                                    dragOffsetY += amount.y
                                                                },
                                                                onDragEnd = {
                                                                    val to = (index + (dragOffsetY / rowPx).roundToInt()).coerceIn(0, folders.lastIndex)
                                                                    moveFolder(index, to)
                                                                    suppressUntil = System.currentTimeMillis() + 300
                                                                    dragIndex = null
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDragCancel = {
                                                                    dragIndex = null
                                                                    dragOffsetY = 0f
                                                                }
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                            item(key = "__new__") {
                                                val selected = selectedFolderId == "__new__"
                                                Box(
                                                    Modifier.fillMaxWidth().height(rowH)
                                                        .pointerInput("__new__-empty") {
                                                            detectTapGestures(onLongPress = { off ->
                                                                val half = 17.dp.toPx() + 8.dp.toPx()
                                                                val centerX = size.width / 2f
                                                                if (off.x < centerX - half || off.x > centerX + half) openNewFolderForm()
                                                            })
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        Modifier.size(48.dp)
                                                            .clickable {
                                                                if (System.currentTimeMillis() >= suppressUntil) openNewFolderForm()
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Box(
                                                            Modifier.size(34.dp).clip(CircleShape)
                                                                .background(if (selected) Color.White else Color.Transparent)
                                                                .border(3.dp, Color.White, CircleShape),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            PlusGlyph(16.dp, if (selected) Color.Black else Color.White, 4.5f / 24f)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.Folder -> {
                                val labelSize = (previewH.value * labelFontFraction(textSizeId) * fontScaleFix).sp
                                val rowH = previewH * rowHeightFraction(textSizeId, folderInner = true)
                                val rowPx = with(LocalDensity.current) { rowH.toPx() }
                                var dragIndex by remember { mutableStateOf<Int?>(null) }
                                var dragOffsetY by remember { mutableStateOf(0f) }
                                var suppressUntil by remember { mutableStateOf(0L) }
                                val addSpin = remember { Animatable(0f) }
                                val addScale = remember { Animatable(1f) }
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        currentFolder.label,
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.075f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.085f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Tools }
                                    )
                                    Spacer(Modifier.height(previewH * 0.058f))
                                    Box(
                                        Modifier.fillMaxSize()
                                            .pointerInput(Unit) {
                                                detectTapGestures(onLongPress = { off ->
                                                    val contentY = off.y + folderListState.firstVisibleItemScrollOffset +
                                                        folderListState.firstVisibleItemIndex * rowPx
                                                    val onAdd = off.x >= size.width - 48.dp.toPx() &&
                                                        off.y >= size.height - 48.dp.toPx()
                                                    val onRow = if (currentFolderTools.isEmpty()) {
                                                        contentY < rowPx
                                                    } else {
                                                        contentY < currentFolderTools.size * rowPx
                                                    }
                                                    if (!onAdd && !onRow) openEditFolderForm()
                                                })
                                            }
                                    ) {
                                        if (currentFolderTools.isEmpty()) {
                                            Box(
                                                Modifier.fillMaxWidth().height(rowH),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    "Kosong",
                                                    color = Color.White,
                                                    fontSize = labelSize,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = appFont,
                                                    maxLines = 1
                                                )
                                            }
                                        } else {
                                            LazyColumn(state = folderListState, modifier = Modifier.fillMaxSize()) {
                                                itemsIndexed(currentFolderTools, key = { _, t -> t.id }) { index, tool ->
                                                    val dragging = dragIndex == index
                                                    val target = dragIndex?.let { di ->
                                                        (di + (dragOffsetY / rowPx).roundToInt()).coerceIn(0, currentFolderTools.lastIndex)
                                                    }
                                                    val shiftY = when {
                                                        dragIndex == null || target == null -> 0f
                                                        index == dragIndex -> dragOffsetY
                                                        dragIndex!! < index && index <= target -> -rowPx
                                                        dragIndex!! > index && index >= target -> rowPx
                                                        else -> 0f
                                                    }
                                                    Box(
                                                        Modifier.fillMaxWidth().height(rowH)
                                                            .graphicsLayer { translationY = shiftY }
                                                            .background(if (dragging) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                                                            .then(if (dragging) Modifier.border(1.dp, Color.White.copy(alpha = 0.45f)) else Modifier)
                                                            .clickable {
                                                                if (System.currentTimeMillis() >= suppressUntil) openTool(tool)
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Box(
                                                            Modifier.pointerInput(tool.id, index) {
                                                                detectDragGesturesAfterLongPress(
                                                                    onDragStart = {
                                                                        dragIndex = index
                                                                        dragOffsetY = 0f
                                                                    },
                                                                    onDrag = { change, amount ->
                                                                        change.consume()
                                                                        dragOffsetY += amount.y
                                                                    },
                                                                    onDragEnd = {
                                                                        val to = (index + (dragOffsetY / rowPx).roundToInt()).coerceIn(0, currentFolderTools.lastIndex)
                                                                        moveToolInFolder(currentFolder.id, index, to)
                                                                        suppressUntil = System.currentTimeMillis() + 300
                                                                        dragIndex = null
                                                                        dragOffsetY = 0f
                                                                    },
                                                                    onDragCancel = {
                                                                        dragIndex = null
                                                                        dragOffsetY = 0f
                                                                    }
                                                                )
                                                            }.padding(horizontal = 8.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                tool.label,
                                                                color = Color.White,
                                                                fontSize = labelSize,
                                                                fontWeight = FontWeight.Bold,
                                                                fontFamily = appFont,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Box(
                                            Modifier.align(Alignment.BottomEnd).size(48.dp)
                                                .clickable {
                                                    if (reduced) {
                                                        openEditFolderForm()
                                                    } else {
                                                        scope.launch {
                                                            addSpin.snapTo(0f)
                                                            addScale.snapTo(1f)
                                                            launch {
                                                                val easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                                                                addSpin.animateTo(38f, animationSpec = tween(durationMillis = 350, easing = easing))
                                                                addSpin.animateTo(68f, animationSpec = tween(durationMillis = 300, easing = easing))
                                                                addSpin.animateTo(90f, animationSpec = tween(durationMillis = 350, easing = easing))
                                                            }
                                                            launch {
                                                                val easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                                                                addScale.animateTo(0.84f, animationSpec = tween(durationMillis = 350, easing = easing))
                                                                addScale.animateTo(0.93f, animationSpec = tween(durationMillis = 300, easing = easing))
                                                                addScale.animateTo(1f, animationSpec = tween(durationMillis = 350, easing = easing))
                                                            }
                                                            delay(1000)
                                                            openEditFolderForm()
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.BottomEnd
                                        ) {
                                            Box(
                                                Modifier.padding(end = 8.dp, bottom = 8.dp).size(24.dp).clip(CircleShape)
                                                    .background(if (selectedId == "__addtool__") Color.White else Color(0xFF0A0A0A).copy(alpha = 0.85f))
                                                    .border(3.dp, Color.White, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    Modifier.graphicsLayer {
                                                        rotationZ = addSpin.value
                                                        scaleX = addScale.value
                                                        scaleY = addScale.value
                                                    }
                                                ) {
                                                    PlusGlyph(12.dp, if (selectedId == "__addtool__") Color.Black else Color.White, 4f / 24f)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.FolderNew -> {
                                val formFont = (previewH.value * 0.072f * fontScaleFix).sp
                                val formRowH = previewH * 0.17484f
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Folder Baru",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    BasicTextField(
                                        value = newFolderName,
                                        onValueChange = { newFolderName = it.take(24) },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color(0xFFFAFAFA), fontSize = 14.sp, textAlign = TextAlign.Center, fontFamily = appFont),
                                        modifier = Modifier.fillMaxWidth()
                                            .padding(start = 6.dp, end = 6.dp, bottom = 10.dp)
                                            .clip(RoundedCornerShape(50))
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        decorationBox = { inner ->
                                            Box(contentAlignment = Alignment.Center) {
                                                if (newFolderName.isEmpty()) {
                                                    Text("Nama folder (opsional)", color = GrayDim, fontSize = 14.sp, fontFamily = appFont)
                                                }
                                                inner()
                                            }
                                        }
                                    )
                                    LazyColumn(state = newFolderListState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        item {
                                            FormRow("Simpan Folder", formRowH, formFont, appFont, selected = false) { saveNewFolder() }
                                        }
                                        item {
                                            FormRow("Batal", formRowH, formFont, appFont, selected = false) {
                                                newFolderName = ""
                                                view = LpView.Tools
                                            }
                                        }
                                        itemsIndexed(orderedTools, key = { _, t -> t.id }) { _, tool ->
                                            val sel = tool.id in newFolderToolSet
                                            FormRow(tool.label, formRowH, formFont, appFont, selected = sel) {
                                                newFolderToolSet = if (sel) newFolderToolSet - tool.id else newFolderToolSet + tool.id
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.FolderEdit -> {
                                val formFont = (previewH.value * 0.072f * fontScaleFix).sp
                                val formRowH = previewH * 0.17484f
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        currentFolder.label,
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.075f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.085f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Folder }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = editFolderListState, modifier = Modifier.fillMaxSize()) {
                                        item {
                                            FormRow("Simpan Perubahan", formRowH, formFont, appFont, selected = false) { saveEditFolder() }
                                        }
                                        item {
                                            FormRow("Batal", formRowH, formFont, appFont, selected = false) { view = LpView.Folder }
                                        }
                                        itemsIndexed(orderedTools, key = { _, t -> t.id }) { _, tool ->
                                            val sel = tool.id in editToolSet
                                            FormRow(tool.label, formRowH, formFont, appFont, selected = sel) {
                                                editToolSet = if (sel) editToolSet - tool.id else editToolSet + tool.id
                                            }
                                        }
                                        item {
                                            Text(
                                                "Aplikasi perangkat",
                                                color = GrayDim,
                                                fontSize = (formFont.value * 0.62f).sp,
                                                fontFamily = appFont,
                                                modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 16.dp, bottom = 4.dp)
                                            )
                                        }
                                        itemsIndexed(drawerApps, key = { _, a -> "app:" + a.packageName }) { _, app ->
                                            val pkgId = "pkg:" + app.packageName
                                            val sel = pkgId in editToolSet
                                            val label = labelOverrides[app.packageName] ?: app.label
                                            FormRow(label, formRowH, formFont, appFont, selected = sel) {
                                                if (sel) {
                                                    editToolSet = editToolSet - pkgId
                                                } else {
                                                    editToolSet = editToolSet + pkgId
                                                    editPkgLabels = editPkgLabels + (app.packageName to label)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.Drawer -> {
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(top = previewH * 0.04f + pageH * 0.028f, start = 18.dp, end = 18.dp)
                                ) {
                                    Text(
                                        "Aplikasi",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                                            detectTapGestures(
                                                onTap = { view = LpView.Tools },
                                                onLongPress = {
                                                    showHiddenApps = !showHiddenApps
                                                    setStrip(if (showHiddenApps) "Aplikasi tersembunyi ditampilkan" else "Aplikasi tersembunyi disembunyikan")
                                                }
                                            )
                                        }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    Spacer(Modifier.height(10.dp))
                                    BasicTextField(
                                        value = drawerQuery,
                                        onValueChange = { drawerQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontFamily = appFont),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(50))
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        decorationBox = { inner ->
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(Modifier.weight(1f)) {
                                                    if (drawerQuery.isEmpty()) {
                                                        Text("Cari aplikasi…", color = GrayDim, fontSize = 14.sp, fontFamily = appFont)
                                                    }
                                                    inner()
                                                }
                                                if (drawerQuery.isNotEmpty()) {
                                                    Text(
                                                        "✕",
                                                        color = Color.White.copy(alpha = 0.85f),
                                                        fontSize = 16.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = appFont,
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable { drawerQuery = "" }
                                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Box(Modifier.fillMaxSize()) {
                                        LazyColumn(state = drawerListState, modifier = Modifier.fillMaxSize()) {
                                        itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { _, app ->
                                            val displayLabel = labelOverrides[app.packageName] ?: app.label
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .pointerInput(app.packageName) {
                                                        detectTapGestures(
                                                            onTap = { launchLauncherApp(ctx, app) },
                                                            onLongPress = {
                                                                menuApp = app
                                                                menuMode = 0
                                                                renameText = displayLabel
                                                            }
                                                        )
                                                    }
                                                    .padding(vertical = 11.dp, horizontal = 8.dp)
                                            ) {
                                                Text(displayLabel, color = Color.White, fontSize = 16.sp, fontFamily = appFont, maxLines = 1)
                                            }
                                        }
                                        }
                                        // dots centred in the list area: between search box bottom and border bottom
                                        val (drawerPages, drawerActive) = pageInfoFor(drawerListState, filteredApps.size)
                                        if (drawerPages > 1) {
                                            Box(
                                                Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .offset(x = -(pageW * 0.0217f))
                                            ) {
                                                ScrollDots(drawerPages, drawerActive, pageW)
                                            }
                                        }
                                    }
                                }
                                if (menuApp != null) {
                                    val app = menuApp!!
                                    val displayLabel = labelOverrides[app.packageName] ?: app.label
                                    val isHidden = app.packageName in hiddenApps
                                    Dialog(onDismissRequest = { menuApp = null }) {
                                        Column(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Color(0xFF101012))
                                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                                                .padding(18.dp)
                                        ) {
                                            Text(displayLabel, color = Color.White, fontSize = (settingsSp + 3).sp, fontFamily = appFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Spacer(Modifier.height(10.dp))
                                            if (menuMode == 1) {
                                                Text("Masukkan ke folder", color = GrayText, fontSize = settingsSp.sp, fontFamily = appFont)
                                                Spacer(Modifier.height(6.dp))
                                                folders.forEach { folder ->
                                                    Box(
                                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                                            val pkgId = "pkg:" + app.packageName
                                                            if (pkgId in folder.tools) {
                                                                setStrip("Sudah ada di " + folder.label)
                                                            } else {
                                                                persistFolders(folders.map {
                                                                    if (it.id == folder.id) it.copy(
                                                                        tools = it.tools + pkgId,
                                                                        pkgTools = it.pkgTools + (app.packageName to displayLabel)
                                                                    ) else it
                                                                })
                                                                setStrip(displayLabel + " ditambahkan ke " + folder.label)
                                                            }
                                                            menuApp = null
                                                        }.padding(vertical = 11.dp, horizontal = 4.dp)
                                                    ) {
                                                        Text(folder.label, color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, maxLines = 1)
                                                    }
                                                }
                                                Box(
                                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { menuMode = 0 }.padding(vertical = 11.dp, horizontal = 4.dp)
                                                ) {
                                                    Text("Kembali", color = GrayDim, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                            } else if (menuMode == 2) {
                                                BasicTextField(
                                                    value = renameText,
                                                    onValueChange = { renameText = it },
                                                    singleLine = true,
                                                    textStyle = TextStyle(color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(50))
                                                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                        .background(Color.White.copy(alpha = 0.06f))
                                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                                )
                                                Spacer(Modifier.height(12.dp))
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                    Text("Batal", color = GrayDim, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { menuMode = 0 }.padding(horizontal = 12.dp, vertical = 8.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Simpan", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                                        val nm = renameText.trim()
                                                        labelOverrides = if (nm.isEmpty() || nm == app.label) labelOverrides - app.packageName else labelOverrides + (app.packageName to nm)
                                                        saveLabelOverrides(ctx, labelOverrides)
                                                        setStrip("Nama diperbarui")
                                                        menuApp = null
                                                    }.padding(horizontal = 12.dp, vertical = 8.dp))
                                                }
                                            } else {
                                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { menuMode = 2 }.padding(vertical = 11.dp, horizontal = 4.dp)) {
                                                    Text("Ganti Nama", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { menuMode = 1 }.padding(vertical = 11.dp, horizontal = 4.dp)) {
                                                    Text("Masukkan ke Folder\u2026", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                                    hiddenApps = if (isHidden) hiddenApps - app.packageName else hiddenApps + app.packageName
                                                    saveHiddenApps(ctx, hiddenApps)
                                                    setStrip(if (isHidden) "Ditampilkan lagi di daftar" else "Disembunyikan dari daftar")
                                                    menuApp = null
                                                }.padding(vertical = 11.dp, horizontal = 4.dp)) {
                                                    Text(if (isHidden) "Tampilkan lagi" else "Sembunyikan", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                                    menuApp = null
                                                    tryStart(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.packageName)))
                                                    setStrip("Copot pemasangan: " + displayLabel)
                                                }.padding(vertical = 11.dp, horizontal = 4.dp)) {
                                                    Text("Copot Pemasangan", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { menuApp = null }.padding(vertical = 11.dp, horizontal = 4.dp)) {
                                                    Text("Batal", color = GrayDim, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            LpView.Config -> {
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Pengaturan",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Tools }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    val defaultMenuOrder = listOf("Asisten", "Agen", "Gestur", "Keyboard", "Perizinan", "Tampilan", "Tools")
                                    var menuOrder by remember { mutableStateOf(run {
                                        val savedIds = loadAsString(ctx, "config_menu_order_v2", "").split(",").filter { it in defaultMenuOrder }
                                        if (savedIds.size == defaultMenuOrder.size) savedIds else defaultMenuOrder
                                    }) }
                                    var menuDragIndex by remember { mutableStateOf<Int?>(null) }
                                    var menuDragOffsetY by remember { mutableStateOf(0f) }
                                    var menuSuppressUntil by remember { mutableStateOf(0L) }
                                    var menuRowPx by remember { mutableStateOf(0f) }
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        items(menuOrder, key = { it }) { label ->
                                            val index = menuOrder.indexOf(label)
                                            val dragging = menuDragIndex == index
                                            val rowPx = menuRowPx
                                            val target = menuDragIndex?.let { di ->
                                                if (rowPx > 0f) (di + (menuDragOffsetY / rowPx).roundToInt()).coerceIn(0, menuOrder.lastIndex) else di
                                            }
                                            val shiftY = when {
                                                menuDragIndex == null || target == null -> 0f
                                                index == menuDragIndex -> menuDragOffsetY
                                                menuDragIndex!! < index && index <= target -> -rowPx
                                                menuDragIndex!! > index && index >= target -> rowPx
                                                else -> 0f
                                            }
                                            Box(
                                                Modifier.fillMaxWidth()
                                                    .onGloballyPositioned { menuRowPx = it.size.height.toFloat() }
                                                    .graphicsLayer { translationY = shiftY }
                                                    .background(if (dragging) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                                                    .then(if (dragging) Modifier.border(1.dp, Color.White.copy(alpha = 0.45f)) else Modifier)
                                                    .pointerInput(label, index) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = {
                                                                menuDragIndex = index
                                                                menuDragOffsetY = 0f
                                                            },
                                                            onDrag = { change, amount ->
                                                                change.consume()
                                                                menuDragOffsetY += amount.y
                                                            },
                                                            onDragEnd = {
                                                                val to = if (menuRowPx > 0f) (index + (menuDragOffsetY / menuRowPx).roundToInt()).coerceIn(0, menuOrder.lastIndex) else index
                                                                if (to != index) {
                                                                    val m = menuOrder.toMutableList()
                                                                    val moved = m.removeAt(index)
                                                                    m.add(to, moved)
                                                                    menuOrder = m
                                                                    saveAsString(ctx, "config_menu_order_v2", menuOrder.joinToString(","))
                                                                }
                                                                menuSuppressUntil = System.currentTimeMillis() + 300
                                                                menuDragIndex = null
                                                                menuDragOffsetY = 0f
                                                            },
                                                            onDragCancel = {
                                                                menuDragIndex = null
                                                                menuDragOffsetY = 0f
                                                            }
                                                        )
                                                    }
                                            ) {
                                                SettingsMenuRow(label, settingsSp, settingsPad, appFont, pageW) {
                                                    if (System.currentTimeMillis() >= menuSuppressUntil) {
                                                        view = when (label) {
                                                            "Tampilan" -> LpView.ConfigDisplay
                                                            "Perizinan" -> LpView.ConfigPermission
                                                            "Gestur" -> LpView.ConfigGesture
                                                            "Tools" -> LpView.ConfigTools
                                                            "Keyboard" -> LpView.ConfigKeyboard
                                                            "Agen" -> LpView.ConfigAgent
                                                            else -> LpView.ConfigAssistant
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.ConfigDisplay -> {
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Tampilan",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Config }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        item {
                                            SettingsToggleRow(
                                                label = "Status Bar",
                                                pillText = if (statusOn) "Tampil" else "Sembunyi",
                                                on = statusOn,
                                                textSp = settingsSp,
                                                pad = settingsPad,
                                                fontFamily = appFont,
                                                pageW = pageW,
                                                pillMinWidth = pageW * 0.2263f
                                            ) {
                                                statusOn = !statusOn
                                                saveStatusOn(ctx, statusOn)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow(
                                                label = "Indikator",
                                                pillText = if (miniOn) "Tampil" else "Sembunyi",
                                                on = miniOn,
                                                textSp = settingsSp,
                                                pad = settingsPad,
                                                fontFamily = appFont,
                                                pageW = pageW,
                                                pillMinWidth = pageW * 0.2263f
                                            ) {
                                                miniOn = !miniOn
                                                saveMiniOn(ctx, miniOn)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow(
                                                label = "Jam & Tanggal",
                                                pillText = if (headerOn) "Tampil" else "Sembunyi",
                                                on = headerOn,
                                                textSp = settingsSp,
                                                pad = settingsPad,
                                                fontFamily = appFont,
                                                pageW = pageW,
                                                pillMinWidth = pageW * 0.2263f
                                            ) {
                                                headerOn = !headerOn
                                                saveHeaderOn(ctx, headerOn)
                                            }
                                        }
                                        item {
                                            Column(Modifier.fillMaxWidth()) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = settingsPad, bottom = settingsPad),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "Ukuran Teks",
                                                    color = Color.White,
                                                    fontSize = settingsSp.sp,
                                                    fontFamily = appFont,
                                                    maxLines = 1
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(pageW * 0.0211f)) {
                                                    listOf("small" to 12, "standard" to 17, "large" to 23).forEach { (id, glyph) ->
                                                        val sel = textSizeId == id
                                                        Box(
                                                            Modifier.size(pageW * 0.0789f).clip(CircleShape)
                                                                .background(if (sel) Color.White else Color.Transparent)
                                                                .border(1.dp, if (sel) Color.White else Color.White.copy(alpha = 0.35f), CircleShape)
                                                                .clickable {
                                                                    textSizeId = id
                                                                    saveTextSizeId(ctx, id)
                                                                },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                "A",
                                                                color = if (sel) Color.Black else Color.White,
                                                                fontSize = glyph.sp,
                                                                fontFamily = appFont
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
                                            }
                                        }
                                        item {
                                            SettingsToggleRow(
                                                label = "Font",
                                                pillText = fontDisplayName(fontId),
                                                on = true,
                                                textSp = settingsSp,
                                                pad = settingsPad,
                                                fontFamily = appFont,
                                                pageW = pageW,
                                                pillMinWidth = pageW * 0.2263f
                                            ) {
                                                val next = FONT_CYCLE[(FONT_CYCLE.indexOf(fontId) + 1) % FONT_CYCLE.size]
                                                fontId = next
                                                saveFontId(ctx, next)
                                            }
                                        }
                                        item {
                                            Column(Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 2.dp, bottom = 10.dp)) {
                                                listOf("ExtraLight 200" to FontWeight.ExtraLight, "Light 300" to FontWeight.Light, "Normal 400" to FontWeight.Normal, "SemiBold 600" to FontWeight.SemiBold, "Bold 700" to FontWeight.Bold).forEach { (label, weight) ->
                                                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Text(label, color = GrayDim, fontSize = (settingsSp * 0.72f).sp, fontFamily = appFont, modifier = Modifier.width(pageW * 0.20f))
                                                        Text("Aa Gg 0123", color = Color.White, fontSize = (settingsSp * 1.4f).sp, fontWeight = weight, fontFamily = appFont)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.ConfigPermission -> {
                                val permTick = permRefresh
                                val dndOn = remember(permTick) { dndPolicyGranted(ctx) }
                                val listenerOn = remember(permTick) { notificationListenerGranted(ctx) }
                                val listenerVisible = remember(permTick) {
                                    try {
                                        ctx.packageManager.queryIntentServices(
                                            Intent("android.service.notification.NotificationListenerService"),
                                            PackageManager.MATCH_ALL
                                        ).any { it.serviceInfo.packageName == ctx.packageName }
                                    } catch (e: Exception) { false }
                                }
                                val postOn = remember(permTick) {
                                    Build.VERSION.SDK_INT < 33 || hasRuntimePermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                                }
                                val micOn = remember(permTick) { hasRuntimePermission(ctx, Manifest.permission.RECORD_AUDIO) }
                                val calReadOn = remember(permTick) { hasRuntimePermission(ctx, Manifest.permission.READ_CALENDAR) }
                                val calWriteOn = remember(permTick) { hasRuntimePermission(ctx, Manifest.permission.WRITE_CALENDAR) }
                                val exactOn = remember(permTick) { exactAlarmGranted(ctx) }
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Perizinan",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Config }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        item {
                                            SettingsToggleRow("Jangan Ganggu Sistem", if (dndOn) "Aktif" else "Belum", dndOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                tryStart(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Akses Notifikasi", if (listenerOn) "Aktif" else "Belum", listenerOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                tryStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                            }
                                        }
                                        item {
                                            Text(
                                                if (listenerVisible) "Sistem mendeteksi LightOS (listener terdaftar)." else "Sistem TIDAK mendeteksi LightOS — belum terdaftar di akses notifikasi.",
                                                color = GrayDim,
                                                fontSize = (settingsSp * 0.72f).sp,
                                                fontFamily = appFont,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                        item {
                                            SettingsToggleRow("Notifikasi Aplikasi", if (postOn) "Aktif" else "Belum", postOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                if (Build.VERSION.SDK_INT >= 33) {
                                                    requestRuntimePermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Mikrofon", if (micOn) "Aktif" else "Belum", micOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                requestRuntimePermission(ctx, Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Kalender", if (calReadOn && calWriteOn) "Aktif" else "Belum", calReadOn && calWriteOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                if (!calReadOn) {
                                                    requestRuntimePermission(ctx, Manifest.permission.READ_CALENDAR)
                                                } else if (!calWriteOn) {
                                                    requestRuntimePermission(ctx, Manifest.permission.WRITE_CALENDAR)
                                                }
                                            }
                                        }
                                        item {
                                            Text(
                                                "Dipakai agen untuk membaca jadwalmu dan membuat acara dari perintah (mis. \u201cbuatkan acara besok jam 9 pagi Rapat guru\u201d).",
                                                color = GrayDim,
                                                fontSize = (settingsSp * 0.72f).sp,
                                                fontFamily = appFont,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                        item {
                                            SettingsToggleRow("Alarm Tepat Waktu", if (exactOn) "Aktif" else "Belum", exactOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                if (Build.VERSION.SDK_INT >= 31) {
                                                    tryStart(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)))
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Getar", "Aktif", true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) { }
                                        }
                                    }
                                }
                            }

                            LpView.ConfigGesture -> {
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Gestur",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Config }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        items(GESTURE_AREAS) { (area, label) ->
                                            val current = gestureAssign[area] ?: "none"
                                            SettingsToggleRow(label, gestureLabel(current), current != "none", settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                val options = GESTURE_OPTIONS.map { it.first }
                                                val idx = options.indexOf(current)
                                                val next = options[(idx + 1) % options.size]
                                                gestureAssign = gestureAssign + (area to next)
                                                saveGesture(ctx, area, next)
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.ConfigTools -> {
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Tools",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Config }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        itemsIndexed(orderedTools, key = { _, t -> t.id }) { _, tool ->
                                            val on = tool.id in visibleIds
                                            SettingsToggleRow(
                                                label = tool.label,
                                                pillText = if (on) "Tampil" else "Sembunyi",
                                                on = on,
                                                textSp = settingsSp,
                                                pad = settingsPad,
                                                fontFamily = appFont,
                                                pageW = pageW,
                                                pillMinWidth = pageW * 0.2263f
                                            ) {
                                                val newSet = visibleIds.toMutableSet()
                                                if (tool.id in visibleIds) newSet.remove(tool.id) else newSet.add(tool.id)
                                                visibleIds = newSet
                                                saveVisibleTools(ctx, newSet)
                                            }
                                            HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
                                        }
                                    }
                                }
                            }

                            LpView.ConfigAssistant -> {
                                var asDownloading by remember { mutableStateOf(false) }
                                var asDownloadPct by remember { mutableStateOf(0) }
                                var asModelManage by remember { mutableStateOf(false) }
                                val svcDownloading by ModelDownloadState.downloading.collectAsState()
                                val svcProgress by ModelDownloadState.progress.collectAsState()
                                val svcFinished by ModelDownloadState.finished.collectAsState()
                                LaunchedEffect(svcDownloading, svcProgress) {
                                    asDownloading = svcDownloading
                                    if (svcDownloading) asDownloadPct = svcProgress
                                }
                                LaunchedEffect(svcFinished) {
                                    if (svcFinished > 0L) {
                                        asModelReady = LocalLlm.isModelReady(ctx, LocalLlm.modelById(asModelId))
                                        if (asModelReady) saveAsBool(ctx, "as_model_ready", true)
                                        asDownloading = false
                                        asDownloadPct = 0
                                        val dlErr = ModelDownloadState.error.value
                                        if (!dlErr.isNullOrBlank()) setStrip(dlErr)
                                    }
                                }
                                val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                                    if (uri != null) {
                                        try {
                                            ctx.contentResolver.openOutputStream(uri)?.use { out ->
                                                val json = JSONObject().apply {
                                                    put("nama", asName)
                                                    put("peran", asRole)
                                                    put("gaya", asStyle)
                                                    put("pelajaran", JSONArray(lessons))
                                                }.toString(2)
                                                out.write(json.toByteArray(Charsets.UTF_8))
                                            }
                                            setStrip("Memori diekspor")
                                        } catch (e: Exception) { }
                                    }
                                }
                                val voiceNames = remember(tts) { tts?.voices?.map { it.name } ?: emptyList() }
                                var teachText by remember { mutableStateOf("") }
                                val saveTeach: () -> Unit = {
                                    val clean = teachText.trim()
                                    if (clean.isNotEmpty()) {
                                        if (lessons.none { it.equals(clean, ignoreCase = true) }) {
                                            lessons = lessons + clean
                                            saveAsLessons(ctx, lessons)
                                        }
                                        teachText = ""
                                        setStrip("Pelajaran disimpan")
                                    }
                                }
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Asisten",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Config }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        item { SettingsSectionLabel("Persona", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsTextRow("Nama", asName, settingsSp, settingsPad, appFont, pageW) { v ->
                                                asName = v.trim().ifEmpty { "Asisten" }
                                                saveAsString(ctx, "as_name", asName)
                                            }
                                        }
                                        item {
                                            SettingsTextRow("Peran", asRole, settingsSp, settingsPad, appFont, pageW) { v ->
                                                asRole = v
                                                saveAsString(ctx, "as_role", v)
                                            }
                                        }
                                        item {
                                            SettingsSegRow("Gaya Bahasa", listOf("Formal", "Netral", "Santai"), when (asStyle) { "formal" -> "Formal"; "santai" -> "Santai"; else -> "Netral" }, settingsSp, settingsPad, appFont, pageW) { opt ->
                                                asStyle = opt.lowercase()
                                                saveAsString(ctx, "as_style", asStyle)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Humor", if (asHumor) "Aktif" else "Mati", asHumor, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asHumor = !asHumor; saveAsBool(ctx, "as_humor", asHumor)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Emoji", if (asEmoji) "Aktif" else "Mati", asEmoji, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asEmoji = !asEmoji; saveAsBool(ctx, "as_emoji", asEmoji)
                                            }
                                        }
                                        item { SettingsSectionLabel("Model", settingsSp, appFont, pageW) }
                                        if (asSource != "api") {
                                        item {
                                            SettingsToggleRow(
                                                "Pilihan Model",
                                                LocalLlm.modelById(asModelId).name + " · " + LocalLlm.modelById(asModelId).sizeLabel,
                                                true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                            ) {
                                                val idx = LocalLlm.MODELS.indexOfFirst { it.id == asModelId }
                                                val next = LocalLlm.MODELS[(idx + 1) % LocalLlm.MODELS.size]
                                                asModelId = next.id
                                                LocalLlm.selectModel(ctx, next.id)
                                                asModelReady = LocalLlm.isModelReady(ctx, next)
                                                asModelManage = false
                                                aiJob?.cancel()
                                                aiJob = null
                                                aiBusy = false
                                                aiStreamingText = ""
                                                aiCurrentQ = ""
                                                ModelDownloadService.cancel(ctx)
                                                scope.launch(Dispatchers.IO) { LocalLlm.closeEngine() }
                                            }
                                        }
                                        }
                                        item {
                                            SettingsToggleRow("Sumber", if (asSource == "api") "API Eksternal" else "Model Lokal", true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asSource = if (asSource == "api") "lokal" else "api"
                                                saveAsString(ctx, "as_source", asSource)
                                                asModelManage = false
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Otomatis ke Cloud", if (cloudAuto) "Aktif" else "Mati", cloudAuto, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                cloudAuto = !cloudAuto
                                                saveAsBool(ctx, "cloud_auto", cloudAuto)
                                                setStrip(if (cloudAuto) "Fallback cloud aktif" else "Fallback cloud mati")
                                            }
                                        }
                                        if (asSource != "api") {
                                            item {
                                                SettingsToggleRow(
                                                    "Model Lokal",
                                                    when { asModelReady -> "Siap · " + LocalLlm.modelById(asModelId).sizeLabel; asDownloading -> "Mengunduh… $asDownloadPct%"; else -> "Unduh" },
                                                    asModelReady, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                                ) {
                                                    when {
                                                        asDownloading -> Unit
                                                        asModelReady -> asModelManage = !asModelManage
                                                        else -> ModelDownloadService.start(ctx, asModelId)
                                                    }
                                                }
                                            }
                                            if (asModelReady && asModelManage) {
                                                item {
                                                    SettingsSegRow("Kelola Model", listOf("Unduh Ulang", "Hapus"), "", settingsSp, settingsPad, appFont, pageW) { opt ->
                                                        ModelDownloadService.cancel(ctx)
                                                        LocalLlm.deleteModelFile(ctx, LocalLlm.modelById(asModelId))
                                                        scope.launch(Dispatchers.IO) { LocalLlm.closeEngine() }
                                                        asModelReady = false; saveAsBool(ctx, "as_model_ready", false)
                                                        asModelManage = false
                                                        if (opt == "Unduh Ulang") ModelDownloadService.start(ctx, asModelId)
                                                    }
                                                }
                                            }
                                        } else {
                                            item {
                                                val presetNow = CloudLlm.preset(cloudPreset)
                                                SettingsDropdownRow("Penyedia", presetNow.label, CloudLlm.PRESETS.map { it.id to it.label }, cloudPreset, settingsSp, settingsPad, appFont, pageW) { v ->
                                                    cloudPreset = v
                                                    saveAsString(ctx, "cloud_preset", v)
                                                    val pSel = CloudLlm.preset(v)
                                                    if (cloudModel.isBlank() || CloudLlm.PRESETS.any { it.defaultModel == cloudModel || cloudModel in it.models }) {
                                                        cloudModel = pSel.defaultModel
                                                        saveAsString(ctx, "cloud_model", cloudModel)
                                                    }
                                                }
                                            }
                                            item {
                                                SettingsTextRow("Kunci API", asApiKey, settingsSp, settingsPad, appFont, pageW, password = true) { v ->
                                                    asApiKey = v
                                                    CloudLlm.writeApiKey(ctx, v)
                                                }
                                            }
                                            item {
                                                val presetNowM = CloudLlm.preset(cloudPreset)
                                                if (presetNowM.models.isNotEmpty()) {
                                                    val optsM = presetNowM.models.map { it to it } + if (cloudModel.isNotBlank() && cloudModel !in presetNowM.models) listOf(cloudModel to cloudModel) else emptyList()
                                                    SettingsDropdownRow("Model", cloudModel.ifBlank { presetNowM.defaultModel }, optsM, cloudModel.ifBlank { presetNowM.defaultModel }, settingsSp, settingsPad, appFont, pageW) { v ->
                                                        cloudModel = v
                                                        saveAsString(ctx, "cloud_model", v)
                                                    }
                                                }
                                            }
                                            item {
                                                SettingsTextRow("Model bebas", cloudModel, settingsSp, settingsPad, appFont, pageW) { v ->
                                                    cloudModel = v
                                                    saveAsString(ctx, "cloud_model", v)
                                                }
                                            }
                                            if (cloudPreset == "custom") {
                                                item {
                                                    SettingsTextRow("Dasar URL", cloudBaseCustom, settingsSp, settingsPad, appFont, pageW) { v ->
                                                        cloudBaseCustom = v
                                                        saveAsString(ctx, "cloud_base_custom", v)
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            SettingsSegRow("Kreativitas", listOf("Rendah", "Sedang", "Tinggi"), when (asTemp) { "rendah" -> "Rendah"; "tinggi" -> "Tinggi"; else -> "Sedang" }, settingsSp, settingsPad, appFont, pageW) { opt ->
                                                asTemp = opt.lowercase(); saveAsString(ctx, "as_temp", asTemp)
                                            }
                                        }
                                        item {
                                            SettingsSegRow("Panjang Jawaban", listOf("Singkat", "Sedang", "Panjang"), when (asLen) { "singkat" -> "Singkat"; "panjang" -> "Panjang"; else -> "Sedang" }, settingsSp, settingsPad, appFont, pageW) { opt ->
                                                asLen = opt.lowercase(); saveAsString(ctx, "as_len", asLen)
                                            }
                                        }
                                        item {
                                            SettingsNoteRow(
                                                if (asSource == "api") "Isi kunci API provider pilihanmu (format OpenAI-compatible). “Otomatis ke Cloud” membuat LightOS bertanya ke cloud hanya bila AI lokal gagal menjawab. Butuh internet."
                                                else if (asModelReady) LocalLlm.modelById(asModelId).name + " siap — jawaban kini dihasilkan model lokal di perangkat. Ketuk “Siap · " + LocalLlm.modelById(asModelId).sizeLabel + "” untuk mengunduh ulang atau menghapusnya."
                                                else "Belum ada model lokal — asisten masih memakai jawaban contoh terbatas. Ketuk “Unduh” untuk memasang " + LocalLlm.modelById(asModelId).name + " (±" + LocalLlm.modelById(asModelId).sizeLabel + "); setelah siap, AI berjalan sepenuhnya di perangkat.",
                                                settingsSp, appFont, pageW
                                            )
                                        }
                                        item {
                                            val ps = LocalLlm.lastProbeStage(ctx)
                                            if (ps != null) {
                                                SettingsNoteRow(
                                                    "Probe crash AI: aplikasi terakhir berhenti pada \"" + ps + "\". Laporkan tahap ini ke pengembang.",
                                                    settingsSp, appFont, pageW
                                                )
                                            }
                                        }
                                        item { SettingsSectionLabel("Suara", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Output Suara", if (voiceOn) "Aktif" else "Mati", voiceOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                voiceOn = !voiceOn; saveVoiceOn(ctx, voiceOn)
                                            }
                                        }
                                        item {
                                            val asrReadyNow = remember(asrTick) { OwnAsr.isReady(ctx) }
                                            SettingsToggleRow(
                                                "Suara Offline (ASR)",
                                                if (asrDlPct >= 0) "Mengunduh $asrDlPct%" else if (asrReadyNow) "Siap" else "Unduh \u00b1160 MB",
                                                asrReadyNow, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                            ) {
                                                if (asrDlPct < 0) {
                                                    if (asrReadyNow) {
                                                        scope.launch {
                                                            withContext(Dispatchers.IO) { OwnAsr.delete(ctx) }
                                                            asrTick++
                                                        }
                                                        Toast.makeText(ctx, "Model suara offline dihapus. Mic memakai suara sistem.", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        asrDlPct = 0
                                                        scope.launch {
                                                            try {
                                                                OwnAsr.download(ctx) { p -> asrDlPct = p }
                                                                asrTick++
                                                                Toast.makeText(ctx, "Model suara offline siap. Mic kini memakai ASR sendiri.", Toast.LENGTH_LONG).show()
                                                            } catch (e: Exception) {
                                                                Toast.makeText(ctx, "Gagal mengunduh model suara: " + (e.message ?: "error"), Toast.LENGTH_LONG).show()
                                                            } finally {
                                                                asrDlPct = -1
                                                                asrTick++
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            val ttsReadyNow = remember(ttsTick) { OwnTts.isReady(ctx) }
                                            SettingsToggleRow(
                                                "Suara Offline (TTS)",
                                                if (ttsDlPct >= 0) "Mengunduh $ttsDlPct%" else if (ttsReadyNow) "Siap" else "Unduh \u00b163 MB",
                                                ttsReadyNow, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                            ) {
                                                if (ttsDlPct < 0) {
                                                    if (ttsReadyNow) {
                                                        scope.launch {
                                                            withContext(Dispatchers.IO) { OwnTts.delete(ctx) }
                                                            ttsTick++
                                                        }
                                                        Toast.makeText(ctx, "Model TTS offline dihapus. Suara memakai TTS sistem.", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        ttsDlPct = 0
                                                        scope.launch {
                                                            try {
                                                                OwnTts.download(ctx) { p -> ttsDlPct = p }
                                                                ttsTick++
                                                                Toast.makeText(ctx, "Model TTS offline siap. Jawaban kini bersuara sendiri.", Toast.LENGTH_LONG).show()
                                                            } catch (e: Exception) {
                                                                Toast.makeText(ctx, "Gagal mengunduh model TTS: " + (e.message ?: "error"), Toast.LENGTH_LONG).show()
                                                            } finally {
                                                                ttsDlPct = -1
                                                                ttsTick++
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            val voiceOptions = remember(voiceNames) {
                                                val opts = mutableListOf<Pair<String, String>>()
                                                opts.add("" to "Sistem (bawaan)")
                                                val seen = mutableMapOf<String, Int>()
                                                voiceNames.forEachIndexed { idx, n ->
                                                    var lab = friendlyVoiceName(n, idx)
                                                    val c = (seen[lab] ?: 0) + 1
                                                    seen[lab] = c
                                                    if (c > 1) lab = "$lab ($c)"
                                                    opts.add(n to lab)
                                                }
                                                opts
                                            }
                                            val selVoiceLabel = voiceOptions.firstOrNull { it.first == asVoiceName }?.second ?: "Sistem (bawaan)"
                                            SettingsDropdownRow("Suara Sistem", selVoiceLabel, voiceOptions, asVoiceName, settingsSp, settingsPad, appFont, pageW) { v ->
                                                asVoiceName = v
                                                saveAsString(ctx, "as_voice_name", v)
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Pilihan ini untuk suara TTS sistem. Bila “Suara Offline (TTS)” aktif di atas, suara Piper yang dipakai.", settingsSp, appFont, pageW)
                                        }
                                        item {
                                            SettingsSegRow("Kecepatan", listOf("Pelan", "Normal", "Cepat"), when (asRate) { 0.8f -> "Pelan"; 1.25f -> "Cepat"; else -> "Normal" }, settingsSp, settingsPad, appFont, pageW) { opt ->
                                                asRate = when (opt) { "Pelan" -> 0.8f; "Cepat" -> 1.25f; else -> 1f }
                                                saveAsFloat(ctx, "as_rate", asRate)
                                            }
                                        }
                                        item {
                                            SettingsSegRow("Nada", listOf("Rendah", "Normal", "Tinggi"), when (asPitch) { 0.8f -> "Rendah"; 1.2f -> "Tinggi"; else -> "Normal" }, settingsSp, settingsPad, appFont, pageW) { opt ->
                                                asPitch = when (opt) { "Rendah" -> 0.8f; "Tinggi" -> 1.2f; else -> 1f }
                                                saveAsFloat(ctx, "as_pitch", asPitch)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Contoh Suara", "Tes", true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                try {
                                                    val engine = tts
                                                    if (engine != null) {
                                                        engine.setSpeechRate(asRate)
                                                        engine.setPitch(asPitch)
                                                        if (asVoiceName.isNotEmpty()) engine.voices?.firstOrNull { it.name == asVoiceName }?.let { engine.voice = it }
                                                        engine.speak("Halo, saya $asName. Ini contoh suara saya.", TextToSpeech.QUEUE_FLUSH, null, "lightos-test")
                                                    }
                                                } catch (e: Exception) { }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Agen", "Buka ›", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                view = LpView.ConfigAgent
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Keyboard", "Buka ›", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                view = LpView.ConfigKeyboard
                                            }
                                        }
                                        item { SettingsSectionLabel("Memori & Pelajaran", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Ingatan Aktif", if (asMemory) "Aktif" else "Mati", asMemory, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asMemory = !asMemory; saveAsBool(ctx, "as_memory", asMemory)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Belajar Otomatis", if (asAutoLearn) "Aktif" else "Mati", asAutoLearn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asAutoLearn = !asAutoLearn; saveAsBool(ctx, "as_auto_learn", asAutoLearn)
                                                setStrip(if (asAutoLearn) "Belajar otomatis aktif" else "Belajar otomatis mati")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Tawarkan Belajar", if (asOffer) "Aktif" else "Mati", asOffer, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asOffer = !asOffer; saveAsBool(ctx, "as_offer", asOffer)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Jujur Tidak Tahu", if (asHonest) "Aktif" else "Mati", asHonest, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asHonest = !asHonest; saveAsBool(ctx, "as_honest", asHonest)
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Cara mengajari asisten: ketik “pelajari: …” di percakapan — misalnya “pelajari: ibu kota Indonesia adalah Jakarta” — atau isi “Ajari Baru” di bawah ini. Kalau ditanya hal yang belum tahu, asisten akan menjawab jujur, lalu penjelasanmu bisa disimpan sebagai pelajaran.", settingsSp, appFont, pageW)
                                        }
                                        if (lessons.isEmpty()) {
                                            item {
                                                Text(
                                                    "Belum ada pelajaran.",
                                                    color = GrayDim,
                                                    fontSize = settingsSp.sp,
                                                    fontFamily = appFont,
                                                    modifier = Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 10.dp, bottom = 10.dp)
                                                )
                                            }
                                        } else {
                                            itemsIndexed(lessons, key = { _, l -> l }) { _, lesson ->
                                                Column(Modifier.fillMaxWidth()) {
                                                    Row(
                                                        Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = settingsPad, bottom = settingsPad),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(lesson, color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                        Box(
                                                            Modifier.clip(RoundedCornerShape(50))
                                                                .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(50))
                                                                .clickable {
                                                                    lessons = lessons - lesson
                                                                    saveAsLessons(ctx, lessons)
                                                                }
                                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text("Hapus", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, maxLines = 1)
                                                        }
                                                    }
                                                    Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
                                                }
                                            }
                                        }
                                        item {
                                            Column(Modifier.fillMaxWidth()) {
                                                Row(
                                                    Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = settingsPad, bottom = settingsPad),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Ajari Baru", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, maxLines = 1)
                                                    BasicTextField(
                                                        value = teachText,
                                                        onValueChange = { teachText = it },
                                                        singleLine = true,
                                                        textStyle = TextStyle(color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont),
                                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                                        keyboardActions = KeyboardActions(onSend = { saveTeach() }),
                                                        modifier = Modifier.weight(1f)
                                                            .padding(start = pageW * 0.0316f, end = 8.dp)
                                                            .clip(RoundedCornerShape(50))
                                                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                            .background(Color.White.copy(alpha = 0.06f))
                                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                                    )
                                                    Box(
                                                        Modifier.clip(RoundedCornerShape(50))
                                                            .background(Color.White)
                                                            .clickable { saveTeach() }
                                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text("Kirim", color = Color.Black, fontSize = settingsSp.sp, fontWeight = FontWeight.Bold, fontFamily = appFont, maxLines = 1)
                                                    }
                                                }
                                                Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Simpan Pelajaran", "Simpan", true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                saveTeach()
                                            }
                                        }
                                        item { SettingsSectionLabel("Katalog Pelajaran", settingsSp, appFont, pageW) }
                                        if (lessons.isEmpty()) {
                                            item {
                                                SettingsNoteRow("Belum ada pelajaran tersimpan. Tambahkan lewat “Ajari Baru” di atas atau ketik “pelajari: …” di percakapan.", settingsSp, appFont, pageW)
                                            }
                                        } else {
                                            items(lessons.size) { idx ->
                                                val lesson = lessons[idx]
                                                Row(
                                                    Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = settingsPad, bottom = settingsPad),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(lesson, color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                    Text(
                                                        "✕",
                                                        color = Color.White,
                                                        fontSize = settingsSp.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = appFont,
                                                        modifier = Modifier.clickable {
                                                            lessons = lessons.filterIndexed { i, _ -> i != idx }
                                                            saveAsLessons(ctx, lessons)
                                                            setStrip("Pelajaran dihapus")
                                                        }.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
                                            }
                                            item {
                                                SettingsNoteRow("Total " + lessons.size + " pelajaran tersimpan di perangkat ini. Ketuk ✕ untuk menghapus satu pelajaran; daftar dibatasi 100 entri terbaru.", settingsSp, appFont, pageW)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Ekspor Memori", "Unduh", true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                exportLauncher.launch("lightos-asisten.json")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Hapus Semua Memori", "Hapus", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                lessons = emptyList()
                                                saveAsLessons(ctx, lessons)
                                                setStrip("Memori dihapus")
                                            }
                                        }
                                        item { SettingsSectionLabel("Privasi", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Memori Hanya di Perangkat", if (asLocalOnly) "Aktif" else "Mati", asLocalOnly, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                asLocalOnly = !asLocalOnly; saveAsBool(ctx, "as_local_only", asLocalOnly)
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Pelajaran dan pengaturan disimpan lokal di perangkat ini. Tidak ada yang dikirim ke server kecuali kamu memakai API eksternal.", settingsSp, appFont, pageW)
                                        }
                                    }
                                }
                            }

                            LpView.ConfigKeyboard -> {
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Keyboard",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Config }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        item { SettingsSectionLabel("Keyboard", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Keyboard Melayang", if (kbOn) "Aktif" else "Mati", kbOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbOn = !kbOn
                                                saveAsBool(ctx, "kb_on", kbOn)
                                                if (kbOn) {
                                                    setStrip("Keyboard LightOS aktif — tampil otomatis saat kolom perintah disentuh")
                                                } else {
                                                    kbVisible = false
                                                    setStrip("Keyboard LightOS mati — kolom perintah memakai keyboard Android")
                                                }
                                            }
                                        }
                                        item {
                                            Column(Modifier.fillMaxWidth().padding(horizontal = settingsPad)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("Tinggi Keyboard", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                    Text("${(kbHeightFrac * 100).toInt()}% layar", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                                Slider(
                                                    value = kbHeightFrac,
                                                    onValueChange = { v ->
                                                        kbHeightFrac = v.coerceIn(0.18f, 0.62f)
                                                        saveAsFloat(ctx, "kb_height_frac", kbHeightFrac)
                                                    },
                                                    onValueChangeFinished = {
                                                        setStrip("Tinggi keyboard: ${(kbHeightFrac * 100).toInt()}% dari layar")
                                                    },
                                                    valueRange = 0.18f..0.62f
                                                )
                                            }
                                        }
                                        item {
                                            Column(Modifier.fillMaxWidth().padding(horizontal = settingsPad)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("Ukuran Huruf Tombol (slider)", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                    Text("${(kbFontScale * 100).toInt()}%", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                }
                                                Slider(
                                                    value = kbFontScale,
                                                    onValueChange = { v ->
                                                        kbFontScale = v.coerceIn(0.7f, 1.6f)
                                                        saveAsFloat(ctx, "kb_font_scale", kbFontScale)
                                                    },
                                                    onValueChangeFinished = {
                                                        setStrip("Ukuran huruf tombol: ${(kbFontScale * 100).toInt()}%")
                                                    },
                                                    valueRange = 0.7f..1.6f
                                                )
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Baris Angka", if (kbNumbers) "Aktif" else "Mati", kbNumbers, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbNumbers = !kbNumbers
                                                saveAsBool(ctx, "kb_numbers", kbNumbers)
                                            }
                                        }
                                        item {
                                            val kbLayoutNames = listOf(KbLayout.LAYOUT_CUSTOM to "Kustom (tangkapan Anda)", KbLayout.LAYOUT_US to "QWERTY AS", KbLayout.LAYOUT_GB to "QWERTY Inggris")
                                            val kbLayoutCur = kbLayoutNames.firstOrNull { it.first == kbLayoutStyle } ?: kbLayoutNames[0]
                                            SettingsToggleRow("Layout Keyboard", kbLayoutCur.second, true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                val nxt = kbLayoutNames[(kbLayoutNames.indexOf(kbLayoutCur) + 1) % kbLayoutNames.size].first
                                                kbLayoutStyle = nxt
                                                saveAsInt(ctx, "kb_layout", nxt)
                                                setStrip("Layout keyboard: " + kbLayoutNames.first { it.first == nxt }.second)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Geser Spasi Ganti Layout", if (kbSpaceLayout) "Aktif" else "Mati", kbSpaceLayout, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbSpaceLayout = !kbSpaceLayout
                                                saveAsBool(ctx, "kb_space_layout", kbSpaceLayout)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("NumPad", if (kbNumpad) "Aktif" else "Mati", kbNumpad, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbNumpad = !kbNumpad
                                                saveAsBool(ctx, "kb_numpad", kbNumpad)
                                                setStrip(if (kbNumpad) "Halaman NumPad aktif: ketuk Fn berurutan membuka emoji lalu numpad" else "Halaman NumPad mati")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Cadangkan Pengaturan", "Ekspor JSON", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbExportLauncher.launch("lightboard-settings.json")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Pulihkan Pengaturan", "Impor JSON", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Enter Mengirim", if (kbEnterSend) "Aktif" else "Mati", kbEnterSend, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbEnterSend = !kbEnterSend
                                                saveAsBool(ctx, "kb_enter_send", kbEnterSend)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Kotak Pratinjau", if (kbPreview) "Aktif" else "Mati", kbPreview, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbPreview = !kbPreview
                                                saveAsBool(ctx, "kb_preview", kbPreview)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Glide Typing", if (kbGlide) "Aktif" else "Mati", kbGlide, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbGlide = !kbGlide
                                                saveAsBool(ctx, "kb_glide", kbGlide)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Koreksi Otomatis", if (kbAutocorrect) "Aktif" else "Mati", kbAutocorrect, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbAutocorrect = !kbAutocorrect
                                                saveAsBool(ctx, "kb_autocorrect", kbAutocorrect)
                                                setStrip(if (kbAutocorrect) "Koreksi aktif: tawaran koreksi muncul sebagai chip saran, tidak pernah mengganti diam-diam" else "Koreksi otomatis mati")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Koreksi Senyap", if (kbAutocorrectAuto) "Aktif" else "Mati", kbAutocorrectAuto, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbAutocorrectAuto = !kbAutocorrectAuto
                                                saveAsBool(ctx, "kb_autocorrect_auto", kbAutocorrectAuto)
                                                setStrip(if (kbAutocorrectAuto) "Kata salah yang yakin langsung dibetulkan saat spasi (urungkan dengan tombol undo ↩)" else "Koreksi senyap mati — koreksi hanya lewat chip")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Diktasi Berkelanjutan", if (kbVoiceContinuous) "Aktif" else "Mati", kbVoiceContinuous, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbVoiceContinuous = !kbVoiceContinuous
                                                saveAsBool(ctx, "kb_voice_continuous", kbVoiceContinuous)
                                                setStrip(if (kbVoiceContinuous) "Mic keyboard menyala lagi otomatis setelah tiap kalimat — bicara terus tanpa tap mic (tap mic untuk berhenti)" else "Diktasi sekali ucap seperti sebelumnya")
                                            }
                                        }
                                        item { KeyPreviewToggleRow(ctx, settingsSp, settingsPad, appFont, pageW) { setStrip(it) } }
                                        item {
                                            SettingsToggleRow("Huruf Besar Otomatis", if (kbAutocap) "Aktif" else "Mati", kbAutocap, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbAutocap = !kbAutocap
                                                saveAsBool(ctx, "kb_autocap", kbAutocap)
                                                setStrip(if (kbAutocap) "Huruf pertama kalimat otomatis besar" else "Huruf besar otomatis mati")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow(
                                                "Mode Satu Tangan",
                                                when (kbOneHand) { 1 -> "Kiri"; 2 -> "Kanan"; else -> "Mati" },
                                                kbOneHand != 0, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                            ) {
                                                kbOneHand = (kbOneHand + 1) % 3
                                                saveAsInt(ctx, "kb_onehand", kbOneHand)
                                                setStrip(when (kbOneHand) { 1 -> "Keyboard satu tangan: kiri"; 2 -> "Keyboard satu tangan: kanan"; else -> "Mode satu tangan mati" })
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Tema Keyboard", if (kbThemeDynamic) "Material You" else if (kbThemeLight) "Terang" else "Gelap", kbThemeLight, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbThemeLight = !kbThemeLight
                                                saveAsBool(ctx, "kb_theme_light", kbThemeLight)
                                                setStrip(if (kbThemeDynamic) "Tema Gelap/Terang disimpan; Material You masih aktif dan mengikuti wallpaper + mode sistem" else if (kbThemeLight) "Tema keyboard terang" else "Tema keyboard gelap")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Material You", if (kbThemeDynamic) "Aktif" else "Mati", kbThemeDynamic, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbThemeDynamic = !kbThemeDynamic
                                                saveAsBool(ctx, "kb_theme_dynamic", kbThemeDynamic)
                                                setStrip(if (kbThemeDynamic) "Warna keyboard mengikuti wallpaper dan mode terang/gelap sistem (Android 12+; versi lama tetap Gelap/Terang)" else "Material You mati — tema Gelap/Terang dipakai")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow(
                                                "Ukuran Huruf Tombol",
                                                when { kbFontScale < 0.95f -> "Kecil"; kbFontScale > 1.1f -> "Besar"; else -> "Normal" },
                                                kbFontScale != 1f, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                            ) {
                                                kbFontScale = when { kbFontScale < 0.95f -> 1f; kbFontScale < 1.1f -> 1.25f; else -> 0.85f }
                                                saveAsFloat(ctx, "kb_font_scale", kbFontScale)
                                                setStrip("Ukuran huruf tombol diubah")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Suara Klik", if (kbSound) "Aktif" else "Mati", kbSound, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbSound = !kbSound
                                                saveAsBool(ctx, "kb_sound", kbSound)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Getaran Tombol", if (kbVibrate) "Aktif" else "Mati", kbVibrate, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbVibrate = !kbVibrate
                                                saveAsBool(ctx, "kb_vibrate", kbVibrate)
                                                if (kbVibrate) { try { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(45, 255)) } catch (e: Exception) { } }
                                            }
                                        }
                                        item { SettingsSectionLabel("Mengetik & Glide", settingsSp, appFont, pageW) }
                                        item {
                                                val opts = listOf(16 to "Pendek", 26 to "Sedang", 40 to "Panjang")
                                                val idx = opts.indexOfFirst { it.first == kbSwipeDist }.let { if (it < 0) 1 else it }
                                                SettingsToggleRow("Jarak Swipe Sudut", opts[idx].second, kbSwipeDist != 26, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbSwipeDist = next.first
                                                        saveAsInt(ctx, "kb_swipe_dist", next.first)
                                                        setStrip("Jarak swipe sudut: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(48 to "Pelan", 32 to "Sedang", 20 to "Cepat")
                                                val idx = opts.indexOfFirst { it.first == kbSpaceSens }.let { if (it < 0) 1 else it }
                                                SettingsToggleRow("Spasi Geser Kursor", opts[idx].second, kbSpaceSens != 32, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbSpaceSens = next.first
                                                        saveAsInt(ctx, "kb_space_sens", next.first)
                                                        setStrip("Geser kursor di spasi: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(300 to "300 mdet", 500 to "500 mdet", 700 to "700 mdet", 900 to "900 mdet")
                                                val idx = opts.indexOfFirst { it.first == kbLongpress }.let { if (it < 0) 1 else it }
                                                SettingsToggleRow("Tekan Lama", opts[idx].second, kbLongpress != 500, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbLongpress = next.first
                                                        saveAsInt(ctx, "kb_longpress_ms", next.first)
                                                        setStrip("Tekan lama: " + next.second)
                                                }
                                        }
                                        item {
                                                SettingsToggleRow("Ulang Saat Ditahan", if (kbKeyRepeat) "Aktif" else "Mati", kbKeyRepeat, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        kbKeyRepeat = !kbKeyRepeat
                                                        saveAsBool(ctx, "kb_keyrepeat", kbKeyRepeat)
                                                        setStrip(if (kbKeyRepeat) "Tombol mengulang saat ditekan lama" else "Ulang tombol mati")
                                                }
                                        }
                                        item {
                                                val opts = listOf(25 to "25 mdet", 50 to "50 mdet", 100 to "100 mdet")
                                                val idx = opts.indexOfFirst { it.first == kbRepeatMs }.let { if (it < 0) 1 else it }
                                                SettingsToggleRow("Interval Ulang", opts[idx].second, kbRepeatMs != 50, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbRepeatMs = next.first
                                                        saveAsInt(ctx, "kb_repeat_ms", next.first)
                                                        setStrip("Interval ulang: " + next.second)
                                                }
                                        }
                                        item {
                                                SettingsToggleRow("Shift 2× = Caps Lock", if (kbShiftCaps) "Aktif" else "Mati", kbShiftCaps, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        kbShiftCaps = !kbShiftCaps
                                                        saveAsBool(ctx, "kb_shift_caps", kbShiftCaps)
                                                        setStrip(if (kbShiftCaps) "Ketuk dua kali Shift untuk caps lock" else "Caps lock via ketuk dua kali mati")
                                                }
                                        }
                                        item {
                                                SettingsToggleRow("Saran Kata", if (kbSuggest) "Aktif" else "Mati", kbSuggest, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        kbSuggest = !kbSuggest
                                                        saveAsBool(ctx, "kb_suggest", kbSuggest)
                                                        setStrip(if (kbSuggest) "Saran kata di keyboard aktif" else "Saran kata mati")
                                                }
                                        }
                                        item {
                                                SettingsToggleRow("Spasi Setelah Saran", if (kbSuggSpace) "Aktif" else "Mati", kbSuggSpace, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        kbSuggSpace = !kbSuggSpace
                                                        saveAsBool(ctx, "kb_sugg_space", kbSuggSpace)
                                                        setStrip(if (kbSuggSpace) "Saran diikuti spasi otomatis" else "Saran tanpa spasi otomatis")
                                                }
                                        }
                                        item {
                                                SettingsToggleRow("Spasi Menerima Koreksi", if (kbAutocompleteSpace) "Aktif" else "Mati", kbAutocompleteSpace, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        kbAutocompleteSpace = !kbAutocompleteSpace
                                                        saveAsBool(ctx, "kb_autocomplete_space", kbAutocompleteSpace)
                                                        setStrip(if (kbAutocompleteSpace) "Spasi akan menerima koreksi yang ditawarkan" else "Spasi tidak lagi menerima koreksi")
                                                }
                                        }
                                        item {
                                                val opts = listOf(10 to "Lembut", 25 to "Sedang", 60 to "Kuat", 120 to "Sangat kuat")
                                                val idx = opts.indexOfFirst { it.first == kbVibMs }.let { if (it < 0) 1 else it }
                                                SettingsToggleRow("Intensitas Getar", opts[idx].second, kbVibMs != 25, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbVibMs = next.first
                                                        saveAsInt(ctx, "kb_vib_ms", next.first)
                                                        if (kbVibrate) { try { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(next.first.toLong().coerceIn(10, 300), 255)) } catch (e: Exception) { } }
                                                        setStrip("Intensitas getar: " + next.second)
                                                }
                                        }
                                        item {
                                                Column(Modifier.fillMaxWidth().padding(horizontal = settingsPad)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("Durasi Getar (slider)", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                        Text("$kbVibMs ms", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                    }
                                                    Slider(
                                                        value = kbVibMs.toFloat(),
                                                        onValueChange = { v ->
                                                            kbVibMs = v.toInt().coerceIn(10, 200)
                                                            saveAsInt(ctx, "kb_vib_ms", kbVibMs)
                                                        },
                                                        onValueChangeFinished = {
                                                            setStrip("Durasi getar: $kbVibMs ms")
                                                            if (kbVibrate) { try { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(kbVibMs.toLong().coerceIn(10, 300), 255)) } catch (e: Exception) { } }
                                                        },
                                                        valueRange = 10f..200f
                                                    )
                                                }
                                        }
                                        item {
                                            val patIdx = kbVibPattern.coerceIn(0, KB_VIB_PATTERNS.lastIndex)
                                            SettingsToggleRow("Pola Getar", KB_VIB_PATTERNS[patIdx].first, patIdx > 0, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                val next = (patIdx + 1) % KB_VIB_PATTERNS.size
                                                kbVibPattern = next
                                                saveAsInt(ctx, "kb_vib_pattern", next)
                                                        if (kbVibrate) { try { val dxBase = KB_VIB_PATTERNS[next].second; val dxTimings = LongArray(dxBase.size + 1) { if (it == 0) 0L else dxBase[it - 1] }; val dxAmps = IntArray(dxTimings.size) { if (it == 0) 0 else 255 }; if (next == 0) { knobVibrator?.vibrate(android.os.VibrationEffect.createOneShot(45, 255)) } else { knobVibrator?.vibrate(android.os.VibrationEffect.createWaveform(dxTimings, dxAmps, -1)) } } catch (e: Exception) { } }
                                                setStrip("Pola getar: " + KB_VIB_PATTERNS[next].first)
                                            }
                                        }
                                        item {
                                                SettingsToggleRow("Spasi Lama = Ganti Keyboard", if (kbSpacePicker) "Aktif" else "Mati", kbSpacePicker, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        kbSpacePicker = !kbSpacePicker
                                                        saveAsBool(ctx, "kb_space_picker", kbSpacePicker)
                                                        setStrip(if (kbSpacePicker) "Tekan lama spasi membuka pemilih keyboard" else "Pemilih keyboard via spasi mati")
                                                }
                                        }
                                        item {
                                                SettingsToggleRow("Sembunyikan utk Keyboard Fisik", if (kbHidePhysical) "Aktif" else "Mati", kbHidePhysical, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        kbHidePhysical = !kbHidePhysical
                                                        saveAsBool(ctx, "kb_hide_physical", kbHidePhysical)
                                                        setStrip(if (kbHidePhysical) "Keyboard layar disembunyikan bila keyboard fisik terhubung" else "Keyboard fisik tidak lagi menyembunyikan keyboard layar")
                                                }
                                        }
                                        item { SettingsSectionLabel("Tampilan", settingsSp, appFont, pageW) }
                                        item {
                                                val opts = listOf(0.6f to "Redup", 0.8f to "Sedang", 1.0f to "Normal")
                                                val idx = opts.indexOfFirst { kotlin.math.abs(it.first - kbLabelAlpha) < 0.01f }.let { if (it < 0) 2 else it }
                                                SettingsToggleRow("Kecerahan Label Kecil", opts[idx].second, kotlin.math.abs(kbLabelAlpha - 1.0f) >= 0.01f, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbLabelAlpha = next.first
                                                        saveAsFloat(ctx, "kb_label_alpha", next.first)
                                                        setStrip("Kecerahan label kecil: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(0.85f to "Pudar", 0.92f to "Sedang", 1.0f to "Pekat")
                                                val idx = opts.indexOfFirst { kotlin.math.abs(it.first - kbPanelAlpha) < 0.01f }.let { if (it < 0) 2 else it }
                                                SettingsToggleRow("Opasitas Latar", opts[idx].second, kotlin.math.abs(kbPanelAlpha - 1.0f) >= 0.01f, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbPanelAlpha = next.first
                                                        saveAsFloat(ctx, "kb_panel_alpha", next.first)
                                                        setStrip("Opasitas latar: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(0.7f to "Pudar", 0.85f to "Sedang", 1.0f to "Pekat")
                                                val idx = opts.indexOfFirst { kotlin.math.abs(it.first - kbKeyAlpha) < 0.01f }.let { if (it < 0) 2 else it }
                                                SettingsToggleRow("Opasitas Tombol", opts[idx].second, kotlin.math.abs(kbKeyAlpha - 1.0f) >= 0.01f, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbKeyAlpha = next.first
                                                        saveAsFloat(ctx, "kb_key_alpha", next.first)
                                                        setStrip("Opasitas tombol: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(0.5f to "Pudar", 0.75f to "Sedang", 1.0f to "Pekat")
                                                val idx = opts.indexOfFirst { kotlin.math.abs(it.first - kbPressedAlpha) < 0.01f }.let { if (it < 0) 2 else it }
                                                SettingsToggleRow("Opasitas Tombol Ditekan", opts[idx].second, kotlin.math.abs(kbPressedAlpha - 1.0f) >= 0.01f, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbPressedAlpha = next.first
                                                        saveAsFloat(ctx, "kb_pressed_alpha", next.first)
                                                        setStrip("Opasitas tombol ditekan: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(0 to "0 dp", 12 to "12 dp", 24 to "24 dp", 48 to "48 dp")
                                                val idx = opts.indexOfFirst { it.first == kbMarginBottom }.let { if (it < 0) 0 else it }
                                                SettingsToggleRow("Margin Bawah", opts[idx].second, kbMarginBottom != 0, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbMarginBottom = next.first
                                                        saveAsInt(ctx, "kb_margin_bottom", next.first)
                                                        setStrip("Margin bawah: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(0 to "0 dp", 8 to "8 dp", 16 to "16 dp", 24 to "24 dp")
                                                val idx = opts.indexOfFirst { it.first == kbHMargin }.let { if (it < 0) 0 else it }
                                                SettingsToggleRow("Margin Samping", opts[idx].second, kbHMargin != 0, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbHMargin = next.first
                                                        saveAsInt(ctx, "kb_hmargin", next.first)
                                                        setStrip("Margin samping: " + next.second)
                                                }
                                        }
                                        item {
                                                Column(Modifier.fillMaxWidth().padding(horizontal = settingsPad)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("Lebar Keyboard", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                        Text("${(kbWidthFrac * 100).toInt()}%", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                    }
                                                    Slider(
                                                        value = kbWidthFrac,
                                                        onValueChange = { v ->
                                                            kbWidthFrac = v.coerceIn(0.6f, 1f)
                                                            saveAsFloat(ctx, "kb_width_frac", kbWidthFrac)
                                                        },
                                                        onValueChangeFinished = {
                                                            setStrip("Lebar keyboard keseluruhan: ${(kbWidthFrac * 100).toInt()}% dari lebar layar")
                                                        },
                                                        valueRange = 0.6f..1f,
                                                        steps = 7
                                                    )
                                                }
                                        }
                                        item {
                                                Column(Modifier.fillMaxWidth().padding(horizontal = settingsPad)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("Lebar Tombol", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                        Text("${(kbKeyW * 100).toInt()}%", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                    }
                                                    Slider(
                                                        value = kbKeyW,
                                                        onValueChange = { v ->
                                                            kbKeyW = v.coerceIn(0.5f, 1.5f)
                                                            saveAsFloat(ctx, "kb_key_w", kbKeyW)
                                                            kbHSpace = (((1.5f - kbKeyW) * 8f) + 0.5f).toInt().coerceIn(0, 8)
                                                            saveAsInt(ctx, "kb_hspace", kbHSpace)
                                                        },
                                                        onValueChangeFinished = {
                                                            setStrip("Lebar tombol: ${(kbKeyW * 100).toInt()}% (tombol makin lebar, celah makin sempit)")
                                                        },
                                                        valueRange = 0.5f..1.5f,
                                                        steps = 9
                                                    )
                                                }
                                        }
                                        item {
                                                Column(Modifier.fillMaxWidth().padding(horizontal = settingsPad)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("Panjang Tombol", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                        Text("${(kbKeyLen * 100).toInt()}%", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont)
                                                    }
                                                    Slider(
                                                        value = kbKeyLen,
                                                        onValueChange = { v ->
                                                            kbKeyLen = v.coerceIn(0.5f, 1.5f)
                                                            saveAsFloat(ctx, "kb_key_len", kbKeyLen)
                                                            kbVSpace = (((1.5f - kbKeyLen) * 4f) + 0.5f).toInt().coerceIn(0, 8)
                                                            saveAsInt(ctx, "kb_vspace", kbVSpace)
                                                        },
                                                        onValueChangeFinished = {
                                                            setStrip("Panjang tombol: ${(kbKeyLen * 100).toInt()}% (tombol makin panjang, celah vertikal makin sempit)")
                                                        },
                                                        valueRange = 0.5f..1.5f,
                                                        steps = 9
                                                    )
                                                }
                                        }
                                        item {
                                                val opts = listOf(0 to "0 dp", 8 to "8 dp", 14 to "14 dp")
                                                val idx = opts.indexOfFirst { it.first == kbRadius }.let { if (it < 0) 1 else it }
                                                SettingsToggleRow("Radius Sudut Tombol", opts[idx].second, kbRadius != 8, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbRadius = next.first
                                                        saveAsInt(ctx, "kb_radius", next.first)
                                                        setStrip("Radius sudut tombol: " + next.second)
                                                }
                                        }
                                        item {
                                                val opts = listOf(0.0f to "0 dp", 0.5f to "0,5 dp", 1.5f to "1,5 dp")
                                                val idx = opts.indexOfFirst { kotlin.math.abs(it.first - kbBorder) < 0.01f }.let { if (it < 0) 1 else it }
                                                SettingsToggleRow("Lebar Border Tombol", opts[idx].second, kotlin.math.abs(kbBorder - 0.5f) >= 0.01f, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbBorder = next.first
                                                        saveAsFloat(ctx, "kb_border", next.first)
                                                        setStrip("Lebar border tombol: " + next.second)
                                                }
                                        }
                                        item { SettingsSectionLabel("Papan Klip", settingsSp, appFont, pageW) }
                                        item {
                                                val opts = listOf(0 to "Selamanya", 1 to "1 jam", 2 to "24 jam", 3 to "Sampai aplikasi berhenti")
                                                val idx = opts.indexOfFirst { it.first == kbClipTtl }.let { if (it < 0) 0 else it }
                                                SettingsToggleRow("Simpan Klip", opts[idx].second, kbClipTtl != 0, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                        val next = opts[(idx + 1) % opts.size]
                                                        kbClipTtl = next.first
                                                        saveAsInt(ctx, "kb_clip_ttl", next.first)
                                                        setStrip("Retensi klip: " + next.second)
                                                }
                                        }
                                        item {
                                            SettingsToggleRow("Frasa Cepat", "${kbSnippets.size} frasa", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbSnippetDialog = true
                                            }
                                        }
                                        item {
                                            SettingsNoteRow(
                                                "Frasa cepat: " + kbSnippets.joinToString(" · ").ifEmpty { "(belum ada — tambahkan frasa lewat baris di atas; muncul sebagai chip di keyboard, tekan lama chip untuk menghapusnya)" },
                                                settingsSp, appFont, pageW
                                            )
                                        }
                                        item {
                                            SettingsToggleRow("Kelola Kata Terpelajar", "${kbLearnedWords.size} kata", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbDictWords = KbLearn.loadWordCounts(ctx)
                                                kbDictClearArmed = false
                                                kbDictOpen = true
                                            }
                                            if (kbDictOpen) {
                                                val dictQ = kbDictQuery.trim().lowercase()
                                                val dictFiltered = kbDictWords.entries.filter { dictQ.isEmpty() || it.key.contains(dictQ) }
                                                val dictSorted = if (kbDictSortFreq) dictFiltered.sortedByDescending { it.value } else dictFiltered.sortedBy { it.key }
                                                Dialog(onDismissRequest = { kbDictOpen = false }) {
                                                    Card(Modifier.fillMaxWidth()) {
                                                        Column(Modifier.padding(16.dp).height(560.dp)) {
                                                            Text("Kelola Kata Terpelajar", fontSize = 17.sp, fontFamily = appFont, fontWeight = FontWeight.Bold)
                                                            Spacer(Modifier.height(4.dp))
                                                            Text("${kbDictWords.size} kata tersimpan — dihapus dari sini tidak akan muncul sebagai saran lagi.", fontSize = 12.sp, fontFamily = appFont)
                                                            Spacer(Modifier.height(8.dp))
                                                            OutlinedTextField(
                                                                value = kbDictQuery,
                                                                onValueChange = { kbDictQuery = it },
                                                                label = { Text("Cari kata") },
                                                                singleLine = true,
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                            Spacer(Modifier.height(6.dp))
                                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                Text("${dictSorted.size} kata", fontSize = 12.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                                TextButton(onClick = { kbDictSortFreq = !kbDictSortFreq }) {
                                                                    Text(if (kbDictSortFreq) "Urut: Paling sering" else "Urut: A-Z", fontSize = 12.sp)
                                                                }
                                                            }
                                                            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                                                                items(dictSorted.take(400)) { (word, count) ->
                                                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                        Text(word, fontSize = 14.sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                                        Text("x$count", fontSize = 11.sp, fontFamily = appFont)
                                                                        TextButton(onClick = {
                                                                            KbLearn.removeWord(ctx, word)
                                                                            kbDictWords = KbLearn.loadWordCounts(ctx)
                                                                            kbLearnedWords = KbLearn.loadWords(ctx)
                                                                        }) { Text("Hapus", fontSize = 12.sp) }
                                                                    }
                                                                }
                                                            }
                                                            if (dictSorted.size > 400) {
                                                                Text("Menampilkan 400 pertama — persempit dengan pencarian.", fontSize = 11.sp, fontFamily = appFont)
                                                            }
                                                            Spacer(Modifier.height(6.dp))
                                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                OutlinedTextField(
                                                                    value = kbDictNewWord,
                                                                    onValueChange = { kbDictNewWord = it },
                                                                    label = { Text("Kata baru") },
                                                                    singleLine = true,
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                                Spacer(Modifier.width(8.dp))
                                                                Button(onClick = {
                                                                    val nw = kbDictNewWord.trim().lowercase().filter { it.isLetter() }
                                                                    if (nw.length >= 2) {
                                                                        KbLearn.recordWord(ctx, nw)
                                                                        kbDictNewWord = ""
                                                                        kbDictWords = KbLearn.loadWordCounts(ctx)
                                                                        kbLearnedWords = KbLearn.loadWords(ctx)
                                                                        setStrip("Kata '$nw' ditambahkan ke kamus terpelajar")
                                                                    } else {
                                                                        setStrip("Kata minimal 2 huruf")
                                                                    }
                                                                }) { Text("Tambah") }
                                                            }
                                                            Spacer(Modifier.height(6.dp))
                                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                TextButton(onClick = {
                                                                    if (!kbDictClearArmed) {
                                                                        kbDictClearArmed = true
                                                                    } else {
                                                                        KbLearn.clearAll(ctx)
                                                                        kbDictWords = emptyMap()
                                                                        kbLearnedWords = emptyList()
                                                                        kbBigrams = emptyMap()
                                                                        kbTrigrams = emptyMap()
                                                                        kbPrevWord = ""
                                                                        kbDictClearArmed = false
                                                                        kbDictOpen = false
                                                                        setStrip("Semua kata terpelajar dihapus")
                                                                    }
                                                                }) { Text(if (kbDictClearArmed) "Tap lagi untuk yakin" else "Bersihkan Semua", fontSize = 12.sp) }
                                                                Spacer(Modifier.weight(1f))
                                                                TextButton(onClick = { kbDictOpen = false }) { Text("Tutup") }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow(
                                                "Hapus Kata Terpelajar",
                                                if (kbClearArmed) "Tap lagi!" else "${kbLearnedWords.size} kata",
                                                kbClearArmed, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                            ) {
                                                if (!kbClearArmed) {
                                                    kbClearArmed = true
                                                    setStrip("Tap sekali lagi untuk menghapus semua kata terpelajar")
                                                } else {
                                                    KbLearn.clearAll(ctx)
                                                    kbLearnedWords = emptyList()
                                                    kbBigrams = emptyMap()
                                                    kbTrigrams = emptyMap()
                                                    kbClearArmed = false
                                                    kbPrevWord = ""
                                                    setStrip("Kata terpelajar dan prediksi kata berikutnya dihapus")
                                                }
                                            }
                                        }
                                        item {
                                            SettingsNoteRow(
                                                "Kata terpelajar terbanyak: " + kbLearnedWords.take(30).joinToString(", ").ifEmpty { "(belum ada — muncul setelah Anda mengetik dengan keyboard ini)" },
                                                settingsSp, appFont, pageW
                                            )
                                        }
                                        item {
                                            SettingsToggleRow("Ekspor Kata Terpelajar", "Bagikan", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                val text = KbLearn.exportText(ctx)
                                                if (text.isBlank()) {
                                                    setStrip("Belum ada kata terpelajar untuk diekspor")
                                                } else {
                                                    try {
                                                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(android.content.Intent.EXTRA_SUBJECT, "Kata terpelajar LightBoard")
                                                            putExtra(android.content.Intent.EXTRA_TEXT, text)
                                                        }
                                                        ctx.startActivity(android.content.Intent.createChooser(intent, "Bagikan kata terpelajar"))
                                                    } catch (e: Exception) {
                                                        setStrip("Tidak bisa membuka berbagi")
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Impor Kata Terpelajar", "Pilih file", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbImportLauncher.launch(arrayOf("text/plain", "text/*"))
                                            }
                                        }
                                        item {
                                            SettingsToggleRow(
                                                "Keyboard Sistem",
                                                when {
                                                    imeIsDefault(ctx) -> "Default ✓"
                                                    imeEnabled(ctx) -> "Jadikan Default"
                                                    imeRegistered(ctx) -> "Aktifkan"
                                                    else -> "Pasang"
                                                },
                                                imeEnabled(ctx), settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f
                                            ) {
                                                when {
                                                    imeIsDefault(ctx) -> {
                                                        if (openInputMethodSettings(ctx)) {
                                                            setStrip("LightBoard sudah menjadi keyboard default")
                                                        } else {
                                                            setStrip("Buka Pengaturan Android > Bahasa & masukan > Keyboard di layar")
                                                        }
                                                    }
                                                    imeEnabled(ctx) -> {
                                                        if (showInputMethodPicker(ctx)) {
                                                            setStrip("Pilih LightBoard untuk menjadikannya default")
                                                        } else if (openInputMethodSettings(ctx)) {
                                                            setStrip("Pilih LightBoard sebagai keyboard aktif")
                                                        } else {
                                                            setStrip("Buka Pengaturan Android > Bahasa & masukan > Keyboard di layar, pilih LightBoard")
                                                        }
                                                    }
                                                    else -> {
                                                        if (openInputMethodSettings(ctx)) {
                                                            setStrip("Aktifkan LightBoard, lalu kembali dan ketuk Jadikan Default")
                                                        } else {
                                                            setStrip("Buka Pengaturan Android > Bahasa & masukan > Keyboard di layar, aktifkan LightBoard")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Izin Popup Overlay", if (Settings.canDrawOverlays(ctx)) "Aktif" else "Mati", Settings.canDrawOverlays(ctx), settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                try {
                                                    val pi = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    ctx.startActivity(pi)
                                                    setStrip(if (Settings.canDrawOverlays(ctx)) "Izin popup overlay sudah aktif — halaman izin sistem dibuka" else "Izinkan tampil di atas aplikasi lain untuk popup keyboard, lalu kembali")
                                                } catch (e: Exception) { setStrip("Tidak bisa membuka pengaturan izin") }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Mode Keyboard Sistem", if (kbSysFloating) "Melayang" else "Menempel bawah", kbSysFloating, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                kbSysFloating = !kbSysFloating
                                                saveAsBool(ctx, "kb_sys_floating", kbSysFloating)
                                                setStrip(if (kbSysFloating) "Keyboard sistem: mode melayang" else if (Settings.canDrawOverlays(ctx)) "Popup overlay aktif: keyboard tetap melayang selama izin diberikan" else "Keyboard sistem: menempel di dasar layar")
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Ketuk baris Keyboard Sistem untuk mengaktifkan LightBoard dan menjadikannya default. **Melayang** (default): popup overlay yang bisa diseret lewat ✥, layar tidak bergeser; butuh Izin Popup Overlay di atas. **Menempel bawah** hanya aktif selama izin belum diberikan. Di Xiaomi/MIUI aktifkan juga izin popup latar belakang untuk LightOS (Info aplikasi \u2192 Izin lain).", settingsSp, appFont, pageW)
                                        }
                                        item {
                                            SettingsToggleRow("Salin Log Lifecycle IME", "Salin", true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                copyAndClearImeLog()
                                            }
                                        }
                                        val imeLogNow = lightosPrefs(ctx).getString("kb_ime_log", "") ?: ""
                                        if (imeLogNow.isNotBlank()) {
                                            item {
                                                SettingsNoteRow("Log lifecycle IME terakhir (terbaru di atas):\n" + imeLogNow, settingsSp, appFont, pageW)
                                            }
                                        }
                                        if (kbCrashLog.isNotBlank()) {
                                            item {
                                                SettingsToggleRow("Salin Log Crash Terakhir", "Salin", true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                    copyAndClearCrashLog()
                                                }
                                            }
                                            item {
                                                SettingsNoteRow("Crash terakhir di proses LightOS:\n" + kbCrashLog, settingsSp, appFont, pageW)
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Keyboard LightOS tampil otomatis di halaman AI dan Agen saat kolom perintah disentuh (tanpa tombol khusus) bila Keyboard Melayang aktif; bila mati, kolom perintah memakai keyboard Android yang sedang aktif. Seret tombol ✥ di sudut kanan atas keyboard untuk memindahkannya; ✕ menutupnya. Geser dari tombol huruf ke sudutnya untuk karakter kecil di sudut itu (mis. ke atas dari q = 1, ke bawah dari m = !). Ketuk ⇧ sekali untuk huruf besar berikutnya, dua kali untuk kunci huruf besar. Posisi terakhir tersimpan otomatis. Keyboard juga belajar kata yang Anda ketik (tersimpan hanya di perangkat, maksimal 3.000 kata) dan menyarankan kata berikutnya setelah spasi; geser melintasi huruf untuk glide typing. Koreksi Otomatis memperbaiki kata yang tidak dikenal bila sangat mirip kata kamus saat spasi ditekan (default mati). Geser spasi ke kiri/kanan memindah kursor. Huruf Besar Otomatis mengkapitalkan awal kalimat. Mode Satu Tangan menyusutkan keyboard ke kiri/kanan. Kata terpelajar bisa diekspor/diimpor sebagai teks biasa.", settingsSp, appFont, pageW)
                                        }
                                    }
                                }
                            }

                            LpView.ConfigAgent -> {
                                val agent = AGENTS[selectedAgentId] ?: AGENTS["openclaw"] ?: AGENTS.values.first()
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f)) {
                                    Text(
                                        "Agen",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = LpView.Config }
                                    )
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    LazyColumn(state = settingsListState, modifier = Modifier.fillMaxSize()) {
                                        item { SettingsSectionLabel("Bola Melayang", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Bola AI Melayang", if (floatBubble) "Aktif" else "Mati", floatBubble, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                val wantOn = !floatBubble
                                                if (wantOn && !Settings.canDrawOverlays(ctx)) {
                                                    try {
                                                        val pi = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        ctx.startActivity(pi)
                                                        setStrip("Izinkan tampil di atas aplikasi lain, lalu aktifkan lagi")
                                                    } catch (e: Exception) { setStrip("Tidak bisa membuka pengaturan izin") }
                                                } else {
                                                    floatBubble = wantOn
                                                    saveAsBool(ctx, "as_float_bubble", wantOn)
                                                    if (wantOn) {
                                                        com.letmemidd.lightos.FloatingAi.start(ctx)
                                                        setStrip("Bola AI melayang aktif")
                                                    } else {
                                                        com.letmemidd.lightos.FloatingAi.stop(ctx)
                                                        setStrip("Bola AI melayang mati")
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Bola AI adalah tombol AI yang melayang di atas aplikasi lain. Tahan lalu seret untuk memindahkan; sekali ketuk membuka panel AI LightOS. Membutuhkan izin “Tampilkan di atas aplikasi lain”.", settingsSp, appFont, pageW)
                                        }
                                        item {
                                            SettingsToggleRow("Panel AI (uji sekarang)", "Buka panel", com.letmemidd.lightos.FloatingAi.canShow(ctx), settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                if (com.letmemidd.lightos.FloatingAi.canShow(ctx)) {
                                                    com.letmemidd.lightos.FloatingAi.showPanel(ctx)
                                                    setStrip("Panel AI dibuka")
                                                } else {
                                                    try {
                                                        val pi = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        ctx.startActivity(pi)
                                                        setStrip("Izinkan tampil di atas aplikasi lain, lalu aktifkan Bola AI")
                                                    } catch (e: Exception) { setStrip("Tidak bisa membuka pengaturan izin") }
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Tile Panel AI (QS)", "Tambahkan", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                Toast.makeText(ctx, "Ubin \u201cPanel AI LightOS\u201d bisa ditambahkan dari editor ubin Pengaturan Cepat (ikon pensil setelah tarik panel ke bawah dua kali).", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("GT Trigger (GT 30 Pro): buka Pengaturan GT Trigger, pilih aksi kustom / slot aplikasi pihak ketiga, lalu pilih shortcut \u201cPanel AI\u201d LightOS (tekan lama ikon LightOS untuk melihatnya). Hasilnya sama seperti ketukan pada Bola AI: panel tampil di atas aplikasi yang sedang dibuka. Bola AI harus aktif (izin tampil di atas aplikasi lain).", settingsSp, appFont, pageW)
                                        }
                                        item { SettingsSectionLabel("Briefing & Jadwal", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Riwayat Tugas", if (historyOn) "Aktif" else "Mati", historyOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                historyOn = !historyOn
                                                saveAsBool(ctx, "task_history_on", historyOn)
                                                if (!historyOn) {
                                                    TaskHistory.clear(ctx)
                                                    taskHistory = emptyList()
                                                    setStrip("Riwayat tugas dimatikan dan dihapus")
                                                } else {
                                                    setStrip("Riwayat tugas aktif")
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Briefing Pagi", if (briefingOn) "Aktif" else "Mati", briefingOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                briefingOn = !briefingOn
                                                saveAsBool(ctx, "briefing_on", briefingOn)
                                                if (briefingOn) {
                                                    com.letmemidd.lightos.AgentSchedules.rescheduleBriefing(ctx)
                                                    setStrip("Briefing aktif — berikutnya " + ScheduleUiHints.nextBriefingLabel(ctx))
                                                } else {
                                                    com.letmemidd.lightos.AgentSchedules.cancelBriefing(ctx)
                                                    setStrip("Briefing pagi mati")
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Waktu Briefing", briefingTime, true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                val times = listOf("05:00", "06:00", "07:00", "08:00")
                                                briefingTime = times[(times.indexOf(briefingTime) + 1) % times.size]
                                                saveAsString(ctx, "briefing_time", briefingTime)
                                                if (briefingOn) com.letmemidd.lightos.AgentSchedules.rescheduleBriefing(ctx)
                                                setStrip("Waktu briefing " + briefingTime)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Berita di Briefing", if (briefingNews) "Aktif" else "Mati", briefingNews, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                briefingNews = !briefingNews
                                                saveAsBool(ctx, "briefing_news", briefingNews)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Suara Briefing Offline", if (briefingVoice) "Aktif" else "Mati", briefingVoice, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                briefingVoice = !briefingVoice
                                                saveAsBool(ctx, "briefing_voice", briefingVoice)
                                                if (briefingVoice && !OwnTts.isReady(ctx)) {
                                                    setStrip("Suara offline belum diunduh — briefing tetap tampil sebagai notifikasi")
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Jalankan Briefing Sekarang", "Jalankan", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                com.letmemidd.lightos.AgentSchedules.enqueueBriefingNow(ctx, true)
                                                setStrip("Briefing disusun — hasilnya masuk sebagai notifikasi")
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Briefing berisi jadwal hari ini, notifikasi terakhir, dan (bila aktif) berita terkini plus subjek email terbaru. Jadwal butuh izin Kalender. Jadwal tetap berjalan tanpa izin alarm tepat waktu, hanya kurang presisi.", settingsSp, appFont, pageW)
                                        }
                                        item { SettingsSectionLabel("Pemantau Web", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Pemantau Web Aktif", if (watchOn) "Aktif" else "Mati", watchOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                watchOn = !watchOn
                                                saveAsBool(ctx, "watch_on", watchOn)
                                                com.letmemidd.lightos.AgentSchedules.setWatcherEnabled(ctx, watchOn)
                                                setStrip(if (watchOn) "Pemantau web aktif (cek ±1 jam saat online)" else "Pemantau web mati")
                                            }
                                        }
                                        item {
                                            Row(Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                BasicTextField(
                                                    value = watchQuery,
                                                    onValueChange = { watchQuery = it },
                                                    singleLine = true,
                                                    textStyle = TextStyle(color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont),
                                                    modifier = Modifier.weight(1f)
                                                        .clip(RoundedCornerShape(50))
                                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                        .background(Color.White.copy(alpha = 0.06f))
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    decorationBox = { inner ->
                                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                            if (watchQuery.isEmpty()) {
                                                                Text("Yang dipantau, mis. harga emas hari ini", color = GrayDim, fontSize = settingsSp.sp, fontFamily = appFont, maxLines = 1)
                                                            }
                                                            inner()
                                                        }
                                                    }
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Box(
                                                    Modifier.clip(RoundedCornerShape(50))
                                                        .background(Color.White)
                                                        .clickable {
                                                            if (watchQuery.isBlank()) {
                                                                setStrip("Isi yang mau dipantau dulu")
                                                            } else {
                                                                watchItems = WebWatchStore.add(ctx, watchQuery)
                                                                watchQuery = ""
                                                                if (watchOn) com.letmemidd.lightos.AgentSchedules.setWatcherEnabled(ctx, true)
                                                                setStrip("Pantauan ditambahkan")
                                                            }
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                                ) {
                                                    Text("Tambah", color = Color.Black, fontSize = settingsSp.sp, fontWeight = FontWeight.Bold, fontFamily = appFont, maxLines = 1)
                                                }
                                            }
                                        }
                                        items(watchItems) { q ->
                                            Row(Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(q, color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.weight(1f), maxLines = 1)
                                                Text("✕", color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont, modifier = Modifier.clickable {
                                                    watchItems = WebWatchStore.remove(ctx, q)
                                                }.padding(horizontal = 10.dp, vertical = 4.dp))
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Pemantau memeriksa hasil teratas tiap pantauan sekitar 1 jam sekali saat online, dan memberi notifikasi hanya bila hasilnya berubah. Maksimal 10 pantauan.", settingsSp, appFont, pageW)
                                        }
                                        item { SettingsSectionLabel("Email", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Email Aktif", if (emailOn) "Aktif" else "Mati", emailOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                emailOn = !emailOn
                                                saveAsBool(ctx, "email_on", emailOn)
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Server Email", when (emailHost) {
                                                "imap.gmail.com" -> "Gmail"
                                                "imap-mail.outlook.com" -> "Outlook"
                                                "imap.mail.yahoo.com" -> "Yahoo"
                                                else -> "Kustom"
                                            }, true, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                val hosts = listOf("imap.gmail.com", "imap-mail.outlook.com", "imap.mail.yahoo.com")
                                                val idx = hosts.indexOf(emailHost)
                                                emailHost = hosts[(idx + 1) % hosts.size]
                                                saveAsString(ctx, "email_host", emailHost)
                                            }
                                        }
                                        item {
                                            Row(Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                BasicTextField(
                                                    value = emailAddr,
                                                    onValueChange = { emailAddr = it },
                                                    singleLine = true,
                                                    textStyle = TextStyle(color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont),
                                                    modifier = Modifier.fillMaxWidth()
                                                        .clip(RoundedCornerShape(50))
                                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                        .background(Color.White.copy(alpha = 0.06f))
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    decorationBox = { inner ->
                                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                            if (emailAddr.isEmpty()) {
                                                                Text("Alamat email, mis. nama@gmail.com", color = GrayDim, fontSize = settingsSp.sp, fontFamily = appFont, maxLines = 1)
                                                            }
                                                            inner()
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                        item {
                                            Row(Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                BasicTextField(
                                                    value = emailHost,
                                                    onValueChange = { emailHost = it },
                                                    singleLine = true,
                                                    textStyle = TextStyle(color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont),
                                                    modifier = Modifier.fillMaxWidth()
                                                        .clip(RoundedCornerShape(50))
                                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                        .background(Color.White.copy(alpha = 0.06f))
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    decorationBox = { inner ->
                                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                            if (emailHost.isEmpty()) {
                                                                Text("Server IMAP, mis. imap.gmail.com", color = GrayDim, fontSize = settingsSp.sp, fontFamily = appFont, maxLines = 1)
                                                            }
                                                            inner()
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                        item {
                                            Row(Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                BasicTextField(
                                                    value = emailPw,
                                                    onValueChange = { emailPw = it },
                                                    singleLine = true,
                                                    visualTransformation = PasswordVisualTransformation(),
                                                    textStyle = TextStyle(color = Color.White, fontSize = settingsSp.sp, fontFamily = appFont),
                                                    modifier = Modifier.fillMaxWidth()
                                                        .clip(RoundedCornerShape(50))
                                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                        .background(Color.White.copy(alpha = 0.06f))
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    decorationBox = { inner ->
                                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                            if (emailPw.isEmpty()) {
                                                                Text(
                                                                    if (EmailTools.hasPassword(ctx)) "Kata sandi aplikasi (tersimpan — kosongkan bila tetap)" else "Kata sandi aplikasi",
                                                                    color = GrayDim, fontSize = settingsSp.sp, fontFamily = appFont, maxLines = 1
                                                                )
                                                            }
                                                            inner()
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Simpan & Uji Email", "Uji", EmailTools.hasPassword(ctx), settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                EmailTools.saveAccount(ctx, emailAddr, emailHost, 993, emailAddr, emailPw)
                                                emailPw = ""
                                                scope.launch {
                                                    val result = EmailTools.test(ctx)
                                                    setStrip(result)
                                                }
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Hapus Akun Email", "Hapus", false, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                EmailTools.clearAccount(ctx)
                                                emailAddr = ""
                                                emailHost = "imap.gmail.com"
                                                emailPw = ""
                                                setStrip("Akun email dihapus dari perangkat ini")
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Email dibaca lewat IMAP SSL dengan kata sandi aplikasi (Gmail: myaccount.google.com > Keamanan > Kata sandi aplikasi; Outlook/Yahoo serupa). Kata sandi tersimpan terenkripsi di perangkat dan tidak pernah ditampilkan lagi. Perintah: \u201cbaca email\u201d, \u201ccari email tentang rapat\u201d.", settingsSp, appFont, pageW)
                                        }
                                        item { SettingsSectionLabel("Mode Guru & Agen Otomatis", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsToggleRow("Mode Guru", if (guruOn) "Aktif" else "Mati", guruOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                guruOn = !guruOn
                                                saveAsBool(ctx, "guru_on", guruOn)
                                                setStrip(if (guruOn) "Mode Guru aktif — soal, materi, jurnal dibantu dengan format guru" else "Mode Guru mati")
                                            }
                                        }
                                        item {
                                            SettingsToggleRow("Agen Otomatis", if (autoAgentOn) "Aktif" else "Mati", autoAgentOn, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
                                                autoAgentOn = !autoAgentOn
                                                saveAsBool(ctx, "auto_agent_on", autoAgentOn)
                                                setStrip(if (autoAgentOn) "Agen dipilih otomatis sesuai tugas — Anda tidak perlu memilih agen" else "Agen manual (pakai agen terpilih)")
                                            }
                                        }
                                        item {
                                            SettingsNoteRow("Dengan Agen Otomatis, Hermes menangani materi/soal/riset/ringkasan, OpenClaw menangani eksekusi aplikasi dan tugas bertahap, OpenBot menangani kontrol perangkat cepat. Bila pengenalan ragu, agen terpilih di halaman Agen yang dipakai. Perintah guru: \u201ccatat jurnal: ...\u201d, \u201cjurnal hari ini\u201d, \u201csimpan soal: ...\u201d, \u201ctampilkan bank soal\u201d, \u201ccari bank soal tentang turunan\u201d. Lampirkan Excel (.xlsx) atau CSV di halaman Agen lalu \u201crekap nilai KKM 75\u201d / \u201crekap absen\u201d; foto tabel juga bisa (OCR). Untuk data siswa (nama+nilai), pertimbangkan Sumber=Lokal.", settingsSp, appFont, pageW)
                                        }
                                        item { SettingsSectionLabel("Kunci Profil Agen", settingsSp, appFont, pageW) }
                                        item {
                                            SettingsNoteRow("Profil aktif: " + agent.name + ". Mati = agen ini tidak boleh memakainya sama sekali, juga tidak lewat rencana AI. Ganti agen aktif di halaman Agen.", settingsSp, appFont, pageW)
                                        }
                                        item {
                                            Column(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f)) {
                                                val lockRow: @Composable (String, Boolean, (Boolean) -> Unit) -> Unit = { label, on, setOn ->
                                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Text(label, color = Color.White, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                                        Box(
                                                            Modifier.clip(RoundedCornerShape(50))
                                                                .background(if (on) Color.White else Color.Transparent)
                                                                .border(1.dp, if (on) Color.White else Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                                .clickable { setOn(!on) }
                                                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                                        ) {
                                                            Text(if (on) "Aktif" else "Mati", color = if (on) Color.Black else Color.White, fontSize = (previewH.value * 0.028f * fontScaleFix).sp, fontWeight = FontWeight.Bold, fontFamily = appFont, maxLines = 1)
                                                        }
                                                    }
                                                }
                                                lockRow("Aksi layar (baca/ketuk/ketik)", lockLayar) { v -> lockLayar = v; AgentProfiles.setLocked(ctx, agent.id, "layar", !v) }
                                                lockRow("Riset web", lockWeb) { v -> lockWeb = v; AgentProfiles.setLocked(ctx, agent.id, "web", !v) }
                                                lockRow("Draf balasan", lockKirim) { v -> lockKirim = v; AgentProfiles.setLocked(ctx, agent.id, "kirim", !v) }
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.AiFull -> {
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f, start = pageW * 0.0474f, end = pageW * 0.0474f)) {
                                    Box(Modifier.fillMaxWidth()) {
                                        Text(
                                            asName,
                                            color = Color.White,
                                            fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                            fontWeight = FontWeight.ExtraLight,
                                            fontFamily = appFont,
                                            lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth().clickable { view = aiReturnView }
                                        )
                                        Box(
                                            Modifier.align(Alignment.CenterEnd).size(38.dp).clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    aiJob?.cancel()
                                                    aiJob = null
                                                    aiBusy = false
                                                    aiStreamingText = ""
                                                    aiCurrentQ = ""
                                                    exchanges = emptyList()
                                                    scope.launch(Dispatchers.IO) { LocalLlm.resetConversation() }
                                                    setStrip("Percakapan dihapus")
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            TrashGlyph(20.dp, Color.White.copy(alpha = 0.85f))
                                        }
                                    }
                                    Spacer(Modifier.height(previewH * 0.042f))
                                    val chatSp = previewH.value * 0.0248f * fontScaleFix
                                    val chatLineSp = previewH.value * 0.0337f * fontScaleFix
                                    LazyColumn(state = aiLogState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        itemsIndexed(exchanges, key = { idx, _ -> idx }) { _, ex ->
                                            AiLineRow(text = ex.q, isUser = true, fontFamily = appFont, fontSizeSp = chatSp, lineHeightSp = chatLineSp, bottomPad = 3.dp)
                                            AiLineRow(text = ex.a, isUser = false, fontFamily = appFont, fontSizeSp = chatSp, lineHeightSp = chatLineSp, bottomPad = 6.dp)
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                }
                            }

                            LpView.Agent -> {
                                val agent = AGENTS[selectedAgentId] ?: AGENTS["openclaw"] ?: AGENTS.values.first()
                                Column(Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f, start = pageW * 0.0474f, end = pageW * 0.0474f)) {
                                    Text(
                                        "Agen",
                                        color = Color.White,
                                        fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().clickable { view = agentReturnView }
                                    )
                                    Spacer(Modifier.height(previewH * 0.014f))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                        AGENTS.values.forEach { cand ->
                                            val isSel = cand.id == selectedAgentId
                                            Box(
                                                Modifier.padding(horizontal = 4.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(if (isSel) Color.White else Color.Transparent)
                                                    .border(1.dp, if (isSel) Color.White else Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                    .clickable {
                                                        if (!isSel) {
                                                            aiJob?.cancel()
                                                            aiJob = null
                                                            aiBusy = false
                                                            aiStreamingText = ""
                                                            aiCurrentQ = ""
                                                            selectedAgentId = cand.id
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(cand.name, color = if (isSel) Color.Black else Color.White, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontWeight = FontWeight.Bold, fontFamily = appFont, maxLines = 1)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(previewH * 0.014f))
                                    Text(
                                        agent.tagline,
                                        color = GrayText,
                                        fontSize = (previewH.value * 0.034f * fontScaleFix).sp,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontFamily = appFont,
                                        lineHeight = (previewH.value * 0.0425f * fontScaleFix).sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(previewH * 0.021f))
                                    Text("Tujuan untuk " + agent.name, color = GrayText, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontFamily = appFont, modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(6.dp))
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier.size(previewH * 0.05f)
                                                .clip(RoundedCornerShape(50))
                                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                .background(if (attachedDoc != null) Color.White else Color.Transparent)
                                                .clickable { if (!docBusy) documentLauncher.launch(arrayOf("*/*")) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                if (docBusy) "\u2026" else "+",
                                                color = if (attachedDoc != null) Color.Black else Color.White,
                                                fontSize = (previewH.value * 0.04f * fontScaleFix).sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = appFont,
                                                maxLines = 1
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                    BasicTextField(
                                        value = agentGoalText,
                                        onValueChange = { agentGoalText = it; saveAsString(ctx, "agent_goal_" + selectedAgentId, it) },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = (previewH.value * 0.032f * fontScaleFix).sp, fontFamily = appFont),
                                        modifier = Modifier.weight(1f)
                                            .clip(RoundedCornerShape(50))
                                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        decorationBox = { inner ->
                                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                if (agentGoalText.isEmpty()) {
                                                    Text("mis. selalu jawab singkat dan langsung bertindak", color = GrayDim, fontSize = (previewH.value * 0.032f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                                }
                                                inner()
                                            }
                                        }
                                    )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        if (attachedDoc != null) {
                                            Spacer(Modifier.width(10.dp))
                                            Box(
                                                Modifier.clip(RoundedCornerShape(50))
                                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                    .clickable { attachedDoc = null; docMsg = "Dokumen dilepas." }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text("Lepas dokumen", color = Color.White, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                            }
                                        }
                                    }
                                    if (attachedDoc != null || docMsg.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            attachedDoc?.let { "Dokumen terlampir: " + it.name + if (it.truncated) " (isi panjang, dipangkas)" else "" } ?: docMsg,
                                            color = GrayText,
                                            fontSize = (previewH.value * 0.03f * fontScaleFix).sp,
                                            fontFamily = appFont,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    val runTaskSteps: (String, List<String>) -> Unit = { title, steps ->
                                        val clean = steps.map { it.trim() }.filter { it.isNotEmpty() }.take(6)
                                        if (clean.isNotEmpty() && !aiBusy) {
                                            val sys = agentSysFor(agent.id)
                                            if (clean.size == 1) {
                                                val act = AgentCore.parse(clean[0])
                                                when {
                                                    act is AgentAction.DocumentSummary -> {
                                                        if (attachedDoc == null) {
                                                            startAnswer(title, "Belum ada dokumen yang dilampirkan. Ketuk tombol \u201c+\u201d di atas, pilih berkasnya, lalu jalankan tugas ini lagi.")
                                                        } else {
                                                            startToolAnswer(title, act, sys, agent.id)
                                                        }
                                                    }
                                                    act != null && act !is AgentAction.TaskChain -> startToolAnswer(title, act, sys, agent.id)
                                                    else -> startToolAnswer(title, AgentAction.TaskChain(clean[0]), sys, agent.id)
                                                }
                                            } else {
                                                val rawSteps = clean.joinToString(" lalu ")
                                                val act = AgentCore.parse("kerjakan bertahap: " + rawSteps)
                                                startToolAnswer(title, act ?: AgentAction.TaskChain(rawSteps), sys, agent.id)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(previewH * 0.014f))
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Tugas untuk " + agent.name, color = GrayText, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontFamily = appFont, modifier = Modifier.weight(1f))
                                        Box(
                                            Modifier.clip(RoundedCornerShape(50))
                                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                .clickable { showTaskForm = !showTaskForm }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(if (showTaskForm) "Tutup" else "Atur tugas", color = Color.White, fontSize = (previewH.value * 0.028f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AgentProfiles.defaultsFor(ctx, agent.id).forEach { preset ->
                                            Box(
                                                Modifier.clip(RoundedCornerShape(50))
                                                    .background(Color.White.copy(alpha = 0.10f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                    .clickable { runTaskSteps(preset.title, preset.steps) }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(preset.title, color = Color.White, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                            }
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        customAgentTasks.forEach { task ->
                                            Box(
                                                Modifier.clip(RoundedCornerShape(50))
                                                    .background(Color.White)
                                                    .clickable { runTaskSteps(task.name, task.steps) }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(task.name, color = Color.Black, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontWeight = FontWeight.Bold, fontFamily = appFont, maxLines = 1)
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                Modifier.size(28.dp)
                                                    .clip(CircleShape)
                                                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                                    .clickable {
                                                        customAgentTasks = AgentProfiles.deleteCustom(ctx, agent.id, task.id)
                                                        taskMsg = "Tugas \u201c" + task.name + "\u201d dihapus."
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("✕", color = Color.White, fontSize = (previewH.value * 0.026f * fontScaleFix).sp, fontFamily = appFont)
                                            }
                                            Spacer(Modifier.width(8.dp))
                                        }
                                    }
                                    if (taskHistory.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text("Riwayat tugas", color = GrayText, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontFamily = appFont, modifier = Modifier.fillMaxWidth())
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            taskHistory.forEach { entry ->
                                                Box(
                                                    Modifier.clip(RoundedCornerShape(50))
                                                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50))
                                                        .clickable {
                                                            val act = AgentCore.parse(entry.prompt)
                                                            when {
                                                                act is AgentAction.DocumentSummary && attachedDoc == null -> startAnswer(entry.prompt, "Belum ada dokumen yang dilampirkan. Ketuk tombol \u201c+\u201d di atas dulu, lalu coba lagi.")
                                                                act != null -> startToolAnswer(entry.prompt, act, agentSysFor(agent.id), agent.id)
                                                                else -> {
                                                                    aiInput = TextFieldValue(entry.prompt, TextRange(entry.prompt.length))
                                                                    taskMsg = "Dimuat ke kolom perintah — ubah bila perlu lalu kirim."
                                                                }
                                                            }
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                                ) {
                                                    Text(entry.prompt.take(36), color = Color.White, fontSize = (previewH.value * 0.028f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                                }
                                                Spacer(Modifier.width(8.dp))
                                            }
                                        }
                                    }
                                    if (showTaskForm) {
                                        Spacer(Modifier.height(8.dp))
                                        BasicTextField(
                                            value = newTaskName,
                                            onValueChange = { newTaskName = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = Color.White, fontSize = (previewH.value * 0.032f * fontScaleFix).sp, fontFamily = appFont),
                                            modifier = Modifier.fillMaxWidth()
                                                .clip(RoundedCornerShape(50))
                                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            decorationBox = { inner ->
                                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                    if (newTaskName.isEmpty()) {
                                                        Text("Nama tugas, mis. Briefing pagi", color = GrayDim, fontSize = (previewH.value * 0.032f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                                    }
                                                    inner()
                                                }
                                            }
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        BasicTextField(
                                            value = newTaskSteps,
                                            onValueChange = { newTaskSteps = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = Color.White, fontSize = (previewH.value * 0.032f * fontScaleFix).sp, fontFamily = appFont),
                                            modifier = Modifier.fillMaxWidth()
                                                .clip(RoundedCornerShape(50))
                                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            decorationBox = { inner ->
                                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                                    if (newTaskSteps.isEmpty()) {
                                                        Text("Langkah-langkah, pisahkan dengan \u201clalu\u201d atau \u201c;\u201d", color = GrayDim, fontSize = (previewH.value * 0.032f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                                    }
                                                    inner()
                                                }
                                            }
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                Modifier.clip(RoundedCornerShape(50))
                                                    .background(Color.White)
                                                    .clickable {
                                                        val steps = AgentTasks.splitSteps(newTaskSteps)
                                                        if (steps.isEmpty()) {
                                                            taskMsg = "Isi langkah tugas dulu."
                                                        } else {
                                                            customAgentTasks = AgentProfiles.addCustom(ctx, agent.id, newTaskName, steps)
                                                            newTaskName = ""
                                                            newTaskSteps = ""
                                                            showTaskForm = false
                                                            taskMsg = "Tugas tersimpan untuk " + agent.name + "."
                                                        }
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                                            ) {
                                                Text("Tambah tugas", color = Color.Black, fontSize = (previewH.value * 0.03f * fontScaleFix).sp, fontWeight = FontWeight.Bold, fontFamily = appFont, maxLines = 1)
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "Tugas bawaan mengikuti peran agen ini. Tugas tambahanmu tersimpan khusus untuk agen ini — ketuk tugasnya untuk menjalankannya, ✕ untuk menghapus.",
                                            color = GrayDim,
                                            fontSize = (previewH.value * 0.028f * fontScaleFix).sp,
                                            fontFamily = appFont,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                Modifier.clip(RoundedCornerShape(50))
                                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                    .clickable {
                                                        TaskHistory.clear(ctx)
                                                        taskHistory = emptyList()
                                                        taskMsg = "Riwayat tugas dihapus."
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text("Hapus riwayat tugas", color = Color.White, fontSize = (previewH.value * 0.028f * fontScaleFix).sp, fontFamily = appFont, maxLines = 1)
                                            }
                                        }
                                    }
                                    if (taskMsg.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(taskMsg, color = GrayText, fontSize = (previewH.value * 0.028f * fontScaleFix).sp, fontFamily = appFont, modifier = Modifier.fillMaxWidth())
                                    }
                                    Spacer(Modifier.height(previewH * 0.014f))
                                    LazyColumn(state = aiLogState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        if (exchanges.isEmpty() && aiStreamingText.isEmpty()) {
                                            item {
                                                AiLineRow(text = "Tanya apa saja: perintah perangkat, jadwal, pencarian web, atau tugas bertahap seperti \u201ckerjakan bertahap: baca layar lalu ringkas hasilnya lalu catat hasilnya\u201d. Lampirkan dokumen lewat tombol di atas untuk ditanyakan isinya. Percakapan ini sama dengan halaman AI utama.", isUser = false, fontFamily = appFont, fontSizeSp = previewH.value * 0.034f * fontScaleFix, lineHeightSp = previewH.value * 0.0425f * fontScaleFix, bottomPad = 6.dp)
                                            }
                                        }
                                        itemsIndexed(exchanges, key = { idx, _ -> idx }) { _, ex ->
                                            AiLineRow(text = ex.q, isUser = true, fontFamily = appFont, fontSizeSp = previewH.value * 0.034f * fontScaleFix, lineHeightSp = previewH.value * 0.0425f * fontScaleFix, bottomPad = 3.dp)
                                            AiLineRow(text = ex.a, isUser = false, fontFamily = appFont, fontSizeSp = previewH.value * 0.034f * fontScaleFix, lineHeightSp = previewH.value * 0.0425f * fontScaleFix, bottomPad = 6.dp)
                                        }
                                        if (aiStreamingText.isNotEmpty()) {
                                            item {
                                                AiLineRow(text = aiStreamingText, isUser = false, fontFamily = appFont, fontSizeSp = previewH.value * 0.034f * fontScaleFix, lineHeightSp = previewH.value * 0.0425f * fontScaleFix, bottomPad = 6.dp)
                                            }
                                        }
                                    }
                                }
                            }

                            LpView.Detail -> {
                                val tool = detailTool
                                Column(
                                    Modifier.fillMaxSize().padding(top = previewH * 0.04f + pageH * 0.028f, start = pageW * 0.0474f, end = pageW * 0.0474f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    if (tool != null) {
                                        Text(
                                            tool.label,
                                            color = Color.White,
                                            fontSize = (previewH.value * 0.10f * fontScaleFix).sp,
                                            fontWeight = FontWeight.ExtraLight,
                                            fontFamily = appFont,
                                            lineHeight = (previewH.value * 0.11f * fontScaleFix).sp,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(previewH * 0.021f))
                                        Text(
                                            tool.desc,
                                            color = GrayText,
                                            fontSize = (previewH.value * 0.034f * fontScaleFix).sp,
                                            fontWeight = FontWeight.ExtraLight,
                                            fontFamily = appFont,
                                            lineHeight = (previewH.value * 0.0425f * fontScaleFix).sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    BackPill { view = detailReturnView }
                                    Spacer(Modifier.height(12.dp))
                                }
                            }
                        }

                        // overlays on homescreen + folder (preview parity)
                        if (view == LpView.Tools || view == LpView.Folder) {
                            val (pageCount, activePage) = if (view == LpView.Tools) {
                                pageInfoFor(homeListState, folders.size + 1)
                            } else {
                                pageInfoFor(folderListState, currentFolderTools.size)
                            }
                            if (pageCount > 1) {
                                // scroll dots: centre at 56% of the screen area
                                val dotsHalfH = pageW * 0.0193f * (2 * pageCount - 1) / 2f
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = (-(pageW * 0.0217f)), y = screenH * 0.56f - dotsHalfH)
                                ) {
                                    ScrollDots(pageCount, activePage, pageW)
                                }
                            }
                        }
                        // ---- left body chrome (preview parity) ----
                        if (!statusOn && miniOn) {
                            Box(
                                Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = -zonePad - pageW * 0.00945f, y = pageH * 0.2043f - screenTopY)
                                    .width(pageW * 0.0789f)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(width = pageW * 0.0474f, height = 1.dp).background(Color.White.copy(alpha = 0.18f)))
                                    Spacer(Modifier.height(pageW * 0.0201f))
                                    Box(
                                        Modifier
                                            .width(pageW * 0.0789f)
                                            .pointerInput(Unit) {
                                                detectTapGestures(
                                                    onTap = {
                                                        battPctOn = !battPctOn
                                                        setStrip(if (battPctOn) "Persentase baterai tampil" else "Persentase baterai sembunyi")
                                                    },
                                                    onLongPress = {
                                                        val lvl = batteryPct(ctx).coerceAtLeast(0)
                                                        val st = when {
                                                            batteryCharging(ctx) -> "mengisi daya"
                                                            lvl >= 100 -> "penuh"
                                                            lvl <= 20 -> "lemah"
                                                            else -> "normal"
                                                        }
                                                        openTool(ToolDef("baterai-info", "Baterai", "Level baterai $lvl% ($st). Persentase sedang " + (if (battPctOn) "ditampilkan" else "disembunyikan") + " pada status mini."))
                                                    }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                            if (battPctOn) {
                                                Text("$battLevelNow", color = Color.White.copy(alpha = 0.65f), fontFamily = appFont, fontSize = (pageW.value * 0.0212f * fontScaleFix).sp, lineHeight = (pageW.value * 0.0212f * fontScaleFix).sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                                Spacer(Modifier.height(pageW * 0.0397f))
                                            }
                                            BatteryMiniIcon(battLevelNow, battChargingNow, Color.White.copy(alpha = 0.88f), pageW)
                                        }
                                    }
                                    Spacer(Modifier.height(pageW * 0.0265f))
                                    Box(
                                        Modifier
                                            .size(width = pageW * 0.0789f, height = pageH * 0.0214f)
                                            .pointerInput(Unit) {
                                                detectTapGestures(
                                                    onTap = {
                                                        miniDataOn = !miniDataOn
                                                        setStrip(if (miniDataOn) "Data seluler aktif" else "Data seluler nonaktif")
                                                    },
                                                    onLongPress = { openTool(ToolDef("data-info", "Data Seluler", if (miniDataOn) "Terhubung \u2022 5G" else "Nonaktif")) }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        DataMiniIcon(miniDataOn, pageW)
                                    }
                                    Spacer(Modifier.height(pageW * 0.0265f))
                                    Box(
                                        Modifier
                                            .size(width = pageW * 0.0789f, height = pageH * 0.0214f)
                                            .pointerInput(Unit) {
                                                detectTapGestures(
                                                    onTap = {
                                                        miniWifiOn = !miniWifiOn
                                                        setStrip(if (miniWifiOn) "Wi-Fi aktif" else "Wi-Fi nonaktif")
                                                    },
                                                    onLongPress = { openTool(ToolDef("wifi-info", "Wi-Fi", if (miniWifiOn) "Terhubung ke Wi-Fi rumah \u2022 5 GHz" else "Nonaktif")) }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        WifiMiniIcon(miniWifiOn, pageW)
                                    }
                                    Spacer(Modifier.height(pageW * 0.0265f))
                                    Box(
                                        Modifier
                                            .size(width = pageW * 0.0789f, height = pageH * 0.0214f)
                                            .pointerInput(Unit) {
                                                detectTapGestures(
                                                    onTap = {
                                                        miniBtOn = !miniBtOn
                                                        setStrip(if (miniBtOn) "Bluetooth aktif" else "Bluetooth nonaktif")
                                                    },
                                                    onLongPress = { openTool(ToolDef("bt-info", "Bluetooth", if (miniBtOn) "Aktif \u2022 Tidak ada perangkat terhubung" else "Nonaktif")) }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        BtMiniIcon(miniBtOn, pageW)
                                    }
                                    Spacer(Modifier.height(pageW * 0.0265f))
                                    Box(
                                        Modifier
                                            .size(width = pageW * 0.0789f, height = pageH * 0.0214f)
                                            .pointerInput(Unit) {
                                                detectTapGestures(
                                                    onTap = {
                                                        notifOn = !notifOn
                                                        setStrip(if (notifOn) "Notifikasi di layar tampil" else "Notifikasi di layar sembunyi")
                                                    },
                                                    onLongPress = { }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val bellOn = notifText != null && notifOn && !dndActive
                                        Box(Modifier.size(pageW * 0.0342f)) {
                                            BellMiniIcon(bellOn, pageW * 0.0342f)
                                            if (bellOn) {
                                                Box(
                                                    Modifier
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = pageW * 0.0053f, y = (-1).dp)
                                                        .size(pageW * 0.0132f)
                                                        .clip(CircleShape)
                                                        .background(Color.White)
                                                        .border(1.dp, Color.Black, CircleShape)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(pageW * 0.0159f))
                                    Box(Modifier.size(width = pageW * 0.0474f, height = 1.dp).background(Color.White.copy(alpha = 0.18f)))
                                }
                            }
                        }
                        Box(
                            Modifier
                                .align(Alignment.TopStart)
                                .offset(x = -zonePad - pageW * 0.00945f, y = pageH * 0.4289f - screenTopY - pageH * 0.0179f)
                                .size(width = pageW * 0.0789f, height = pageH * 0.0357f)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = { toggleDnd() },
                                        onLongPress = { }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            MoonMiniIcon(dndActive, dndAnimKey, pageW)
                        }
                        // wheel (knob): its centre aligns with the middle dot
                        Box(
                            Modifier
                                .align(Alignment.TopStart)
                                .offset(x = pageW * 0.0103f - zonePad, y = pageH * 0.5242f - screenTopY - pageH * 0.1048f / 2f)
                        ) {
                            WheelKnob(onStep = { d -> knobStep(d) }, pageW = pageW, pageH = pageH)
                        }
                        Column(
                            Modifier
                                .align(Alignment.TopStart)
                                .offset(x = -zonePad - pageW * 0.00945f, y = pageH * 0.6017f - screenTopY),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(pageH * 0.031f)
                        ) {
                            Box(Modifier.size(width = pageW * 0.0789f, height = pageH * 0.0357f).clickable { selectMode(KnobMode.Nav) }, contentAlignment = Alignment.Center) {
                                NavModeIcon(knobMode == KnobMode.Nav, navAnimKey, pageW)
                            }
                            Box(Modifier.size(width = pageW * 0.0789f, height = pageH * 0.0357f).clickable { selectMode(KnobMode.Volume) }, contentAlignment = Alignment.Center) {
                                when (volSub) {
                                    VolSub.Normal -> NoteModeIcon(knobMode == KnobMode.Volume, volAnimKey, pageW)
                                    VolSub.Vibrate -> VibrateModeIcon(knobMode == KnobMode.Volume, volAnimKey, pageW)
                                    VolSub.Silent -> SilentNoteModeIcon(knobMode == KnobMode.Volume, volAnimKey, pageW)
                                }
                            }
                            Box(Modifier.size(width = pageW * 0.0789f, height = pageH * 0.0357f).clickable { selectMode(KnobMode.Bright) }, contentAlignment = Alignment.Center) {
                                if (brightAuto) SunAutoModeIcon(knobMode == KnobMode.Bright, brightAnimKey, pageW)
                                else SunModeIcon(knobMode == KnobMode.Bright, brightAnimKey, pageW)
                            }
                        }
                        // shutter (right side)
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = zonePad + 7.dp, y = screenH * 0.17f)
                        ) {
                            SideButton(width = 11.dp, height = 46.dp, onClick = onShutter)
                        }
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = zonePad + 6.dp, y = screenH * 0.31f)
                        ) {
                            SideButton(width = 9.dp, height = 34.dp, onClick = {})
                        }
                    }

                    // ---- bottom AI zone (preview parity): echo outline + 26dp controls ----
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = zonePad)
                            .padding(bottom = bottomPad)
                    ) {
                        Box(Modifier.fillMaxWidth().height(echoH)) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .then(gestureZoneModifier)
                                    .border(1.dp, Color.White.copy(alpha = 0.18f))
                                    .padding(start = 10.dp, end = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (echoText.isNotEmpty()) {
                                    Text(
                                        echoText,
                                        color = Color(0xFF8B8B93),
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        fontFamily = appFont,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = -(pageW * 0.0667f), y = 0.dp)
                                    .size(width = pageW * 0.0474f, height = 1.dp)
                                    .background(Color.White.copy(alpha = 0.18f))
                            )
                            Box(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .offset(x = -(pageW * 0.0667f), y = 0.dp)
                                    .size(width = pageW * 0.0474f, height = 1.dp)
                                    .background(Color.White.copy(alpha = 0.18f))
                            )
                            Box(
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = -zonePad - pageW * 0.0135f, y = 0.dp)
                                    .size(pageW * 0.087f)
                                    .clickable {
                                        gearAnimKey++
                                        view = LpView.Config
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                GearIconTop(gearAnimKey, pageW)
                            }
                        }
                        Spacer(Modifier.height(echoGap))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                        MicAiButton(aiListening, micAnimKey, controlsH) { micAnimKey++; onMic() }
                        BasicTextField(
                            value = aiInput,
                            onValueChange = { v ->
                                aiInput = v
                                kbPendingCorr = null
                                kbResetTracker(v.text.substring(0, v.selection.min))
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 11.sp, fontFamily = appFont),
                            // v1.13.0: visible blinking cursor (white,
                            // font-sized, native field behaviour) —
                            // the default black cursor was invisible
                            // on the black homescreen background.
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { if (aiBusy) stopAi() else if (asrRecording) stopOwnRecording() else if (aiListening) { try { onDeviceRecog?.stopListening() } catch (e: Exception) { } } else { sendAnimKey++; onSendText() } }),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { aiInputFocused = it.isFocused }
                                .height(controlsH)
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 15.dp),
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                    if (aiInput.text.isEmpty()) {
                                        Text("perintah...", color = GrayDim, fontSize = 11.sp, fontFamily = appFont, maxLines = 1)
                                    }
                                    inner()
                                }
                            }
                        )
                        SendAiButton(sendAnimKey, controlsH) { if (aiBusy) stopAi() else if (asrRecording) stopOwnRecording() else if (aiListening) { try { onDeviceRecog?.stopListening() } catch (e: Exception) { } } else { sendAnimKey++; onSendText() } }
                        SpeakerAiButton(voiceOn, voiceAnimKey, controlsH) {
                            voiceAnimKey++
                            voiceOn = !voiceOn
                            saveVoiceOn(ctx, voiceOn)
                            if (!voiceOn) {
                                stopOwnTts()
                                try { tts?.stop() } catch (e: Exception) { }
                            }
                        }
                        }

                    }
                }
                // garis area layar: border lp-screen persis preview (inset zonePad, tinggi lp-screen)
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(x = zonePad, y = borderTopY)
                        .size(width = pageW - zonePad * 2, height = echoTopY - borderTopY - pageH * 0.0054f)
                        .border(1.dp, Color.White.copy(alpha = 0.22f))
                )
                val kbPrefixNow = aiInput.text.substring(0, aiInput.selection.min)
                val kbSuggestionsNow = (listOfNotNull(kbPendingCorr) +
                    KbSuggest.suggestionsFor(kbPrefixNow, kbLearnedWords, kbBigrams, kbTrigrams, phrases = kbPhrases))
                    .distinct().take(5)
                if (kbVisible && (view == LpView.AiFull || view == LpView.Agent)) {
                    FloatingKeyboard(
                        fontFamily = appFont,
                        heightFraction = kbHeightFrac,
                        widthFraction = kbWidthFrac,
                        showNumbers = kbNumbers,
                        initialOffX = kbOffX,
                        initialOffY = kbOffY,
                        onMoved = { x, y ->
                            kbOffX = x; kbOffY = y
                            saveAsFloat(ctx, "kb_off_x", x)
                            saveAsFloat(ctx, "kb_off_y", y)
                        },
                        onInsert = { t ->
                            if (t == " " && kbAutocompleteSpace && kbPendingCorr != null) {
                                kbAcceptCorrection()
                            } else {
                                kbTypeInsert(t)
                            }
                        },
                        onBackspace = {
                            kbPendingCorr = null
                            if (aiInput.text.isNotEmpty()) kbPushUndo()
                            val fullText = aiInput.text
                            val s0 = aiInput.selection.min
                            val s1 = aiInput.selection.max
                            when {
                                s1 > s0 -> kbSetText(fullText.removeRange(s0, s1), s0)
                                s0 > 0 -> kbSetText(fullText.removeRange(s0 - 1, s0), s0 - 1)
                            }
                            kbResetTracker(aiInput.text.substring(0, aiInput.selection.min))
                        },
                        onEnter = {
                            if (kbEnterSend) {
                                if (!aiBusy) { sendAnimKey++; onSendText() }
                            } else {
                                kbTypeInsert("\n")
                            }
                        },
                        onClose = { kbVisible = false; focusManager.clearFocus() },
                        onVoice = { onMic() },
                        previewText = if (kbGlidePreview.isNotEmpty()) kbGlidePreview else aiInput.text,
                        showPreview = kbPreview,
                        suggestions = if (kbSuggest) kbSuggestionsNow else emptyList(),
                        onSuggestion = { w ->
                            if (w == kbPendingCorr) {
                                kbAcceptCorrection()
                            } else {
                                val fullText = aiInput.text
                                val b0 = fullText.substring(0, aiInput.selection.min)
                                val a0 = fullText.substring(aiInput.selection.max)
                                kbPushUndo()
                                val addSpace = kbSuggSpace
                                val nb = KbSuggest.replaceLastWord(b0, w) + if (addSpace) " " else ""
                                kbSetText(nb + a0, nb.length)
                                if (addSpace) {
                                    kbCurWord = ""
                                    kbLearnWord(w)
                                } else {
                                    kbCurWord = w.lowercase()
                                }
                            }
                        },
                        learnedWords = kbLearnedWords,
                        onGlideWord = if (kbGlide) ({ w: String -> kbGlideCommit(w) }) else null,
                        onGlidePreview = if (kbGlide) ({ kbGlidePreview = it ?: "" }) else null,
                        glideOn = kbGlide,
                        onToggleGlide = {
                            kbGlide = !kbGlide
                            saveAsBool(ctx, "kb_glide", kbGlide)
                        },
                        onCursorLeft = { kbMoveCursor(-1) },
                        onCursorRight = { kbMoveCursor(1) },
                        onCursorUp = { kbMoveCursorLine(-1) },
                        onCursorDown = { kbMoveCursorLine(1) },
                        layoutStyle = kbLayoutStyle,
                        onRedo = { kbDoRedo() },
                        onCut = { kbCutSelection() },
                        onCopy = { kbCopySelection() },
                        onDeleteWordBack = { kbDeleteWordBack() },
                        onDeleteWordForward = { kbDeleteWordForward() },
                        onDeleteForward = { kbDeleteForwardChar() },
                        onSwitchLayout = { d -> kbSwitchLayout(d) },
                        onOpenKbSettings = { view = LpView.ConfigKeyboard },
                        onSelectAll = { kbSelectAll() },
                        oneHandMode = kbOneHand,
                        lightTheme = kbThemeLight,
                        fontScale = kbFontScale,
                        onUndo = { kbDoUndo() },
                        snippets = kbSnippets,
                        onSnippet = { kbTypeInsert(it) },
                        onSnippetRemove = { snip ->
                            KbSnippets.remove(ctx, snip)
                            kbSnippets = KbSnippets.load(ctx)
                        }
                    )
                }
                if (screenOff) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .clickable { screenOff = false }
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun AiLineRow(text: String, isUser: Boolean, fontFamily: FontFamily, fontSizeSp: Float, lineHeightSp: Float, bottomPad: Dp) {
    // No speaker labels: user messages right-aligned, assistant left-aligned.
    // Spacing: 3dp inside a Q/A pair, 6dp between turns (chosen layout C).
    Text(
        text,
        color = if (isUser) Color(0xFFFAFAFA) else Color(0xFFE4E4E7),
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        fontFamily = fontFamily,
        textAlign = if (isUser) TextAlign.End else TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(bottom = bottomPad)
    )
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

// --- thin-stroke mini/mode icons (preview parity, 24-unit viewBox) ---

private fun stroke24(width: Float = 1.6f): Stroke =
    Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun path24(block: Path.() -> Unit): Path = Path().apply(block)

private fun piecewise(p: Float, vararg stops: Pair<Float, Float>): Float {
    if (p <= stops.first().first) return stops.first().second
    for (i in 1 until stops.size) {
        val (x1, y1) = stops[i]
        if (p <= x1) {
            val (x0, y0) = stops[i - 1]
            val t = if (x1 == x0) 0f else (p - x0) / (x1 - x0)
            return y0 + (y1 - y0) * t
        }
    }
    return stops.last().second
}

@Composable
private fun rememberAnimProgress(animKey: Int, easing: CubicBezierEasing): Animatable<Float, AnimationVector1D> {
    val progress = remember { Animatable(0f) }
    val ctx = LocalContext.current
    LaunchedEffect(animKey) {
        if (animKey > 0 && !reducedMotion(ctx)) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(1000, easing = easing))
        }
    }
    return progress
}

@Composable
private fun ThinIconCanvas(size: Dp, modifier: Modifier = Modifier, content: DrawScope.() -> Unit) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        // pivot must be origin: DrawTransform.scale defaults pivot=center, which
        // shifted every glyph toward the top-left by C*(1-s)
        withTransform({ scale(s, s, Offset.Zero) }) { content() }
    }
}

@Composable
private fun BatteryMiniIcon(level: Int, charging: Boolean, color: Color, pageW: Dp) {
    val low = level in 0..20
    val blink = remember { Animatable(1f) }
    LaunchedEffect(low) {
        if (low) {
            while (true) {
                blink.animateTo(0.3f, tween(600))
                blink.animateTo(1f, tween(600))
            }
        } else {
            blink.snapTo(1f)
        }
    }
    ThinIconCanvas(size = pageW * 0.0421f, modifier = Modifier.graphicsLayer { alpha = blink.value }) {
        drawRoundRect(color, Offset(2.5f, 8f), Size(16f, 8f), CornerRadius(2.5f, 2.5f), style = stroke24())
        drawLine(color, Offset(21.5f, 10.5f), Offset(21.5f, 13.5f), 1.6f, StrokeCap.Round)
        val w = 10.3f * level.coerceIn(0, 100) / 100f
        if (w > 0.5f) {
            drawRoundRect(color, Offset(5f, 10.3f), Size(w, 3.4f), CornerRadius(1f, 1f))
        }
        if (charging) {
            val bolt = path24 {
                moveTo(11.8f, 8.7f); lineTo(8.7f, 12.5f); lineTo(11f, 12.5f)
                lineTo(10f, 15.3f); lineTo(13.4f, 11.4f); lineTo(11.1f, 11.4f)
                lineTo(12.1f, 8.7f); close()
            }
            drawPath(bolt, Color.White)
        }
    }
}

@Composable
private fun DataMiniIcon(on: Boolean, pageW: Dp) {
    val color = if (on) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.38f)
    ThinIconCanvas(size = pageW * 0.0342f) {
        val bars = listOf(
            Offset(5f, 17f) to Offset(5f, 14.5f),
            Offset(9.3f, 17f) to Offset(9.3f, 12f),
            Offset(13.6f, 17f) to Offset(13.6f, 9.5f),
            Offset(17.9f, 17f) to Offset(17.9f, 7f)
        )
        bars.forEachIndexed { idx, (a, b) ->
            val c = if (idx == 3) color.copy(alpha = color.alpha * 0.38f) else color
            drawLine(c, a, b, 1.8f, StrokeCap.Round)
        }
    }
}

@Composable
private fun WifiMiniIcon(on: Boolean, pageW: Dp) {
    val color = if (on) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.38f)
    ThinIconCanvas(size = pageW * 0.0342f) {
        // preview parity: M5 12.7a10.5 10.5 0 0 1 14 0 / M8.4 15.9a5.5 5.5 0 0 1 7.2 0 / dot r1.1 filled
        // SVG arcs: centres below the chords -> shallow caps, not semicircles
        drawArc(color, 228.2f, 83.6f, false, Offset(1.5f, 10.03f), Size(21f, 21f), style = stroke24())
        drawArc(color, 229.1f, 81.7f, false, Offset(6.5f, 14.56f), Size(11f, 11f), style = stroke24())
        drawCircle(color, 1.1f, Offset(12f, 19.2f))
    }
}

@Composable
private fun BtMiniIcon(on: Boolean, pageW: Dp) {
    val color = if (on) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.38f)
    ThinIconCanvas(size = pageW * 0.0342f) {
        val p = path24 {
            moveTo(7f, 7f); lineTo(17f, 17f); lineTo(12f, 22f); lineTo(12f, 2f)
            lineTo(17f, 7f); lineTo(7f, 17f)
        }
        drawPath(p, color, style = stroke24())
    }
}

@Composable
private fun BellMiniIcon(on: Boolean, iconSize: Dp) {
    val color = if (on) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.38f)
    ThinIconCanvas(size = iconSize) {
        val body = path24 {
            moveTo(18f, 9f)
            arcTo(Rect(Offset(6f, 3f), Size(12f, 12f)), 0f, -180f, true)
            quadraticBezierTo(6f, 15f, 3.5f, 16f)
            lineTo(20.5f, 16f)
            quadraticBezierTo(18f, 15f, 18f, 9f)
            close()
        }
        drawPath(body, color, style = stroke24())
        val clapper = path24 {
            moveTo(10f, 20f)
            arcTo(Rect(Offset(10f, 20f), Size(4f, 4f)), 180f, 180f, true)
        }
        drawPath(clapper, color, style = stroke24())
    }
}

@Composable
private fun MoonMiniIcon(on: Boolean, animKey: Int, pageW: Dp) {
    val color = if (on) Color.White else Color.White.copy(alpha = 0.42f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f))
    val starAlpha by animateFloatAsState(if (on) 1f else 0f, tween(250))
    val rot = piecewise(progress.value, 0f to 0f, 0.3f to -8f, 0.62f to 5f, 1f to 0f)
    val sx = piecewise(progress.value, 0f to 1f, 0.3f to 0.92f, 0.62f to 1.05f, 1f to 1f)
    val sy = piecewise(progress.value, 0f to 1f, 0.3f to 1.06f, 0.62f to 0.95f, 1f to 1f)
    ThinIconCanvas(
        size = pageW * 0.0342f,
        modifier = Modifier.graphicsLayer {
            rotationZ = rot; scaleX = sx; scaleY = sy
            transformOrigin = TransformOrigin(0.5f, 0.8f)
        }
    ) {
        withTransform({ translate(-1.2f, 0.8f); scale(0.84f, 0.84f) }) {
            val moon = path24 {
                moveTo(21f, 12.8f)
                arcTo(Rect(Offset(3f, 3f), Size(18f, 18f)), 5f, 260f, true)
                quadraticBezierTo(7.5f, 12f, 21f, 12.8f)
                close()
            }
            drawPath(moon, color, style = stroke24(1.9f))
        }
        if (starAlpha > 0.01f) {
            val c = color.copy(alpha = color.alpha * starAlpha)
            val star = path24 {
                moveTo(19.2f, 11.5f); lineTo(19.9f, 13.3f); lineTo(21.8f, 13.4f)
                lineTo(20.3f, 14.6f); lineTo(20.8f, 16.4f); lineTo(19.2f, 15.3f)
                lineTo(17.6f, 16.4f); lineTo(18.1f, 14.6f); lineTo(16.6f, 13.4f)
                lineTo(18.5f, 13.3f); close()
            }
            drawPath(star, c, style = stroke24())
            drawLine(c, Offset(17.2f, 4.1f), Offset(17.2f, 7.9f), 1.6f, StrokeCap.Round)
            drawLine(c, Offset(15.3f, 6f), Offset(19.1f, 6f), 1.6f, StrokeCap.Round)
        }
    }
}

@Composable
private fun NavModeIcon(active: Boolean, animKey: Int, pageW: Dp) {
    val color = if (active) Color.White else Color.White.copy(alpha = 0.42f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f))
    val pop = piecewise(progress.value, 0f to 1f, 0.3f to 0.9f, 0.65f to 1.06f, 1f to 1f)
    val chev = (Math.sin(progress.value.toDouble() * Math.PI) * 3.3).toFloat()
    ThinIconCanvas(
        size = pageW * 0.0342f,
        modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }
    ) {
        withTransform({ translate(0f, -chev) }) {
            drawPath(path24 {
                moveTo(5.5f, 9.5f); lineTo(12f, 4f); lineTo(18.5f, 9.5f)
            }, color, style = stroke24())
        }
        withTransform({ translate(0f, chev) }) {
            drawPath(path24 {
                moveTo(5.5f, 14.5f); lineTo(12f, 20f); lineTo(18.5f, 14.5f)
            }, color, style = stroke24())
        }
    }
}

@Composable
private fun NoteModeIcon(active: Boolean, animKey: Int, pageW: Dp) {
    val color = if (active) Color.White else Color.White.copy(alpha = 0.42f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
    val rot = piecewise(progress.value, 0f to 0f, 0.25f to -6f, 0.55f to 4f, 0.8f to -2f, 1f to 0f)
    val sx = piecewise(progress.value, 0f to 1f, 0.25f to 0.96f, 0.55f to 1.04f, 0.8f to 0.99f, 1f to 1f)
    val sy = piecewise(progress.value, 0f to 1f, 0.25f to 1.05f, 0.55f to 0.95f, 0.8f to 1.01f, 1f to 1f)
    ThinIconCanvas(
        size = pageW * 0.0342f,
        modifier = Modifier.graphicsLayer {
            rotationZ = rot; scaleX = sx; scaleY = sy
            transformOrigin = TransformOrigin(0.5f, 0.85f)
        }
    ) {
        drawPath(path24 {
            moveTo(9.5f, 18f); lineTo(9.5f, 6.5f); lineTo(19f, 4.5f); lineTo(19f, 16f)
        }, color, style = stroke24())
        drawCircle(color, 2.6f, Offset(7f, 18f), style = stroke24())
        drawCircle(color, 2.6f, Offset(16.5f, 16f), style = stroke24())
    }
}

@Composable
private fun SunModeIcon(active: Boolean, animKey: Int, pageW: Dp) {
    val color = if (active) Color.White else Color.White.copy(alpha = 0.42f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
    val raysRot = piecewise(progress.value, 0f to 0f, 0.4f to 18f, 1f to 45f)
    val raysScale = piecewise(progress.value, 0f to 1f, 0.4f to 1.18f, 1f to 1f)
    ThinIconCanvas(size = pageW * 0.0342f) {
        withTransform({ scale(raysScale, raysScale, Offset(12f, 12f)) }) {
            drawCircle(color, 3.2f, Offset(12f, 12f), style = stroke24())
        }
        withTransform({
            rotate(raysRot, Offset(12f, 12f))
            scale(raysScale, raysScale, Offset(12f, 12f))
        }) {
            val rays = listOf(
                Offset(12f, 4.4f) to Offset(12f, 6.4f),
                Offset(12f, 17.6f) to Offset(12f, 19.6f),
                Offset(4.4f, 12f) to Offset(6.4f, 12f),
                Offset(17.6f, 12f) to Offset(19.6f, 12f),
                Offset(8.1f, 8.1f) to Offset(6.7f, 6.7f),
                Offset(15.9f, 8.1f) to Offset(17.3f, 6.7f),
                Offset(8.1f, 15.9f) to Offset(6.7f, 17.3f),
                Offset(15.9f, 15.9f) to Offset(17.3f, 17.3f)
            )
            rays.forEach { (a, b) -> drawLine(color, a, b, 1.6f, StrokeCap.Round) }
        }
    }
}

@Composable
private fun VibrateModeIcon(active: Boolean, animKey: Int, pageW: Dp) {
    val color = if (active) Color.White else Color.White.copy(alpha = 0.42f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
    val rot = piecewise(progress.value, 0f to 0f, 0.25f to -6f, 0.55f to 4f, 0.8f to -2f, 1f to 0f)
    val sx = piecewise(progress.value, 0f to 1f, 0.25f to 0.96f, 0.55f to 1.04f, 0.8f to 0.99f, 1f to 1f)
    val sy = piecewise(progress.value, 0f to 1f, 0.25f to 1.05f, 0.55f to 0.95f, 0.8f to 1.01f, 1f to 1f)
    ThinIconCanvas(
        size = pageW * 0.0342f,
        modifier = Modifier.graphicsLayer {
            rotationZ = rot; scaleX = sx; scaleY = sy
            transformOrigin = TransformOrigin(0.5f, 0.85f)
        }
    ) {
        drawRoundRect(color, topLeft = Offset(8.6f, 3.2f), size = Size(6.8f, 17.6f), cornerRadius = CornerRadius(1.8f, 1.8f), style = stroke24())
        drawArc(color, 90f, 180f, false, topLeft = Offset(2.2f, 9.4f), size = Size(5.2f, 5.2f), style = stroke24())
        drawArc(color, -90f, 180f, false, topLeft = Offset(16.6f, 9.4f), size = Size(5.2f, 5.2f), style = stroke24())
        drawArc(color, 139f, 82f, false, topLeft = Offset(0.5f, 4.4f), size = Size(15.2f, 15.2f), style = stroke24())
        drawArc(color, -41f, 82f, false, topLeft = Offset(8.3f, 4.4f), size = Size(15.2f, 15.2f), style = stroke24())
    }
}

@Composable
private fun SilentNoteModeIcon(active: Boolean, animKey: Int, pageW: Dp) {
    val color = if (active) Color.White else Color.White.copy(alpha = 0.42f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
    val rot = piecewise(progress.value, 0f to 0f, 0.25f to -6f, 0.55f to 4f, 0.8f to -2f, 1f to 0f)
    val sx = piecewise(progress.value, 0f to 1f, 0.25f to 0.96f, 0.55f to 1.04f, 0.8f to 0.99f, 1f to 1f)
    val sy = piecewise(progress.value, 0f to 1f, 0.25f to 1.05f, 0.55f to 0.95f, 0.8f to 1.01f, 1f to 1f)
    ThinIconCanvas(
        size = pageW * 0.0342f,
        modifier = Modifier.graphicsLayer {
            rotationZ = rot; scaleX = sx; scaleY = sy
            transformOrigin = TransformOrigin(0.5f, 0.85f)
        }
    ) {
        drawPath(path24 {
            moveTo(9.5f, 18f); lineTo(9.5f, 6.5f); lineTo(19f, 4.5f); lineTo(19f, 16f)
        }, color, style = stroke24())
        drawCircle(color, 2.6f, Offset(7f, 18f), style = stroke24())
        drawCircle(color, 2.6f, Offset(16.5f, 16f), style = stroke24())
        drawLine(color, Offset(3.8f, 3.8f), Offset(20.2f, 20.2f), 1.6f, StrokeCap.Round)
    }
}

@Composable
private fun SunAutoModeIcon(active: Boolean, animKey: Int, pageW: Dp) {
    val color = if (active) Color.White else Color.White.copy(alpha = 0.42f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
    val raysRot = piecewise(progress.value, 0f to 0f, 0.4f to 18f, 1f to 45f)
    val raysScale = piecewise(progress.value, 0f to 1f, 0.4f to 1.18f, 1f to 1f)
    ThinIconCanvas(size = pageW * 0.0342f) {
        withTransform({ scale(raysScale, raysScale, Offset(12f, 12f)) }) {
            drawCircle(color, 4f, Offset(12f, 12f), style = stroke24())
            drawPath(path24 {
                moveTo(12f, 8.6f); lineTo(9.6f, 15.4f)
                moveTo(12f, 8.6f); lineTo(14.4f, 15.4f)
                moveTo(10.4f, 13.2f); lineTo(13.6f, 13.2f)
            }, color, style = stroke24())
        }
        withTransform({
            rotate(raysRot, Offset(12f, 12f))
            scale(raysScale, raysScale, Offset(12f, 12f))
        }) {
            val rays = listOf(
                Offset(12f, 3.6f) to Offset(12f, 5.4f),
                Offset(12f, 18.6f) to Offset(12f, 20.4f),
                Offset(3.6f, 12f) to Offset(5.4f, 12f),
                Offset(18.6f, 12f) to Offset(20.4f, 12f),
                Offset(6f, 6f) to Offset(7.3f, 7.3f),
                Offset(18f, 6f) to Offset(16.7f, 7.3f),
                Offset(6f, 18f) to Offset(7.3f, 16.7f),
                Offset(18f, 18f) to Offset(16.7f, 16.7f)
            )
            rays.forEach { (a, b) -> drawLine(color, a, b, 1.6f, StrokeCap.Round) }
        }
    }
}

@Composable
private fun GearIconTop(animKey: Int, pageW: Dp) {
    val color = Color.White.copy(alpha = 0.88f)
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
    val rot = piecewise(progress.value, 0f to 0f, 0.18f to 35f, 0.68f to 150f, 0.85f to 196f, 1f to 180f)
    val sc = piecewise(progress.value, 0f to 1f, 0.18f to 0.94f, 0.68f to 1.03f, 0.85f to 1.01f, 1f to 1f)
    ThinIconCanvas(
        size = pageW * 0.0395f,
        modifier = Modifier.graphicsLayer { rotationZ = rot; scaleX = sc; scaleY = sc }
    ) {
        val gear = path24 {
            moveTo(18f, 9.5f)
            lineTo(20.2f, 10.8f); lineTo(20.2f, 13.2f); lineTo(18f, 14.5f)
            lineTo(18.6f, 17f); lineTo(17f, 18.6f); lineTo(14.5f, 18f)
            lineTo(13.2f, 20.2f); lineTo(10.8f, 20.2f); lineTo(9.5f, 18f)
            lineTo(7f, 18.6f); lineTo(5.4f, 17f); lineTo(6f, 14.5f)
            lineTo(3.8f, 13.2f); lineTo(3.8f, 10.8f); lineTo(6f, 9.5f)
            lineTo(5.4f, 7f); lineTo(7f, 5.4f); lineTo(9.5f, 6f)
            lineTo(10.8f, 3.8f); lineTo(13.2f, 3.8f); lineTo(14.5f, 6f)
            lineTo(17f, 5.4f); lineTo(18.6f, 7f); close()
        }
        drawPath(gear, color, style = stroke24())
        drawCircle(color, 2.6f, Offset(12f, 12f), style = stroke24())
    }
}

@Composable
internal fun MicAiButton(listening: Boolean, animKey: Int, dia: Dp, onClick: () -> Unit) {
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.42f, 0f, 0.58f, 1f))
    val rot = piecewise(progress.value, 0f to 0f, 0.22f to -7f, 0.45f to 5f, 0.68f to -3f, 1f to 0f)
    val sx = piecewise(progress.value, 0f to 1f, 0.22f to 0.94f, 0.45f to 1.05f, 0.68f to 0.98f, 1f to 1f)
    val sy = piecewise(progress.value, 0f to 1f, 0.22f to 1.05f, 0.45f to 0.95f, 0.68f to 1.02f, 1f to 1f)
    val fg = if (listening) Color.Black else Color(0xFFE4E4E7)
    Box(
        Modifier.size(dia).clip(CircleShape)
            .background(if (listening) Color(0xFFF5F5F4) else Color.Transparent)
            .border(1.dp, if (listening) Color(0xFFF5F5F4) else Color.White.copy(alpha = 0.35f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ThinIconCanvas(
            size = dia * 0.5f,
            modifier = Modifier.graphicsLayer {
                rotationZ = rot; scaleX = sx; scaleY = sy
                transformOrigin = TransformOrigin(0.5f, 0.8f)
            }
        ) {
            drawRoundRect(fg, Offset(9f, 2.8f), Size(6f, 11f), CornerRadius(3f, 3f), style = stroke24())
            val arc = path24 {
                moveTo(5.5f, 10.5f)
                arcTo(Rect(Offset(5.5f, 4f), Size(13f, 13f)), 180f, -180f, true)
            }
            drawPath(arc, fg, style = stroke24())
            drawLine(fg, Offset(12f, 17f), Offset(12f, 20.5f), 1.6f, StrokeCap.Round)
        }
    }
}

@Composable
internal fun SendAiButton(animKey: Int, dia: Dp, onClick: () -> Unit) {
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.5f, 0.05f, 0.75f, 0.4f))
    val tx = piecewise(progress.value, 0f to 0f, 0.08f to 3.7f, 0.4f to 44f, 0.44f to 44f, 0.46f to -44f, 0.5f to -44f, 0.82f to -3.7f, 1f to 0f)
    val ty = piecewise(progress.value, 0f to 0f, 0.08f to -3.7f, 0.4f to -44f, 0.44f to -44f, 0.46f to 44f, 0.5f to 44f, 0.82f to 3.7f, 1f to 0f)
    val sc = piecewise(progress.value, 0f to 1f, 0.08f to 1.08f, 0.4f to 1.12f, 0.5f to 1.12f, 0.82f to 1.02f, 1f to 1f)
    val al = piecewise(progress.value, 0f to 1f, 0.4f to 1f, 0.44f to 0f, 0.46f to 0f, 0.5f to 1f, 1f to 1f)
    val fg = Color(0xFFE4E4E7)
    Box(
        Modifier.size(dia).clip(CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ThinIconCanvas(size = dia * 0.5f) {
            withTransform({ translate(tx, ty); scale(sc, sc) }) {
                val c = fg.copy(alpha = fg.alpha * al)
                drawPath(path24 { moveTo(21f, 3f); lineTo(10.5f, 13.5f) }, c, style = stroke24())
                drawPath(path24 {
                    moveTo(21f, 3f); lineTo(14.5f, 21f); lineTo(10.5f, 13.5f); lineTo(3f, 9.5f); close()
                }, c, style = stroke24())
            }
        }
    }
}

@Composable
private fun SpeakerAiButton(on: Boolean, animKey: Int, dia: Dp, onClick: () -> Unit) {
    val progress = rememberAnimProgress(animKey, CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f))
    val pop = piecewise(progress.value, 0f to 1f, 0.3f to 0.9f, 0.65f to 1.06f, 1f to 1f)
    val fg = Color(0xFFE4E4E7)
    fun waveT(delay: Float): Float =
        if (animKey == 0) 1f else ((progress.value - delay) / 0.56f).coerceIn(0f, 1f)
    Box(
        Modifier.size(dia).clip(CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ThinIconCanvas(
            size = dia * 0.5f,
            modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }
        ) {
            drawPath(path24 {
                moveTo(11f, 5f); lineTo(6.5f, 9f); lineTo(3.5f, 9f)
                lineTo(3.5f, 15f); lineTo(6.5f, 15f); lineTo(11f, 19f); close()
            }, fg, style = stroke24())
            if (on) {
                val t1 = waveT(0f)
                val t2 = waveT(0.16f)
                withTransform({
                    translate(-1f * (1f - t1), 0f)
                    scale(0.5f + 0.5f * t1, 0.5f + 0.5f * t1, Offset(15f, 12f))
                }) {
                    drawPath(path24 {
                        moveTo(15f, 9.5f); quadraticBezierTo(19f, 12f, 15f, 14.5f)
                    }, fg.copy(alpha = fg.alpha * t1), style = stroke24())
                }
                withTransform({
                    translate(-1f * (1f - t2), 0f)
                    scale(0.5f + 0.5f * t2, 0.5f + 0.5f * t2, Offset(17.8f, 12f))
                }) {
                    drawPath(path24 {
                        moveTo(17.8f, 7f); quadraticBezierTo(21.5f, 12f, 17.8f, 17f)
                    }, fg.copy(alpha = fg.alpha * t2), style = stroke24())
                }
            } else {
                val t = if (animKey == 0) 1f else (progress.value / 0.6f).coerceIn(0f, 1f)
                val xr = if (animKey == 0) 0f else piecewise(progress.value, 0f to -25f, 0.42f to 0f, 1f to 0f)
                val xs = if (animKey == 0) 1f else piecewise(progress.value, 0f to 0.4f, 0.42f to 1.08f, 0.6f to 1f, 1f to 1f)
                withTransform({
                    rotate(xr, Offset(17.5f, 12f))
                    scale(xs, xs, Offset(17.5f, 12f))
                }) {
                    val c = fg.copy(alpha = fg.alpha * t)
                    drawLine(c, Offset(15.9f, 10.4f), Offset(19.1f, 13.6f), 1.6f, StrokeCap.Round)
                    drawLine(c, Offset(19.1f, 10.4f), Offset(15.9f, 13.6f), 1.6f, StrokeCap.Round)
                }
            }
        }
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
private fun pageInfoFor(state: LazyListState, total: Int): Pair<Int, Int> {
    val info by remember(state, total) {
        derivedStateOf {
            val layout = state.layoutInfo
            val rowPx = layout.visibleItemsInfo.firstOrNull()?.size ?: 0
            val vp = layout.viewportSize.height
            if (total <= 0 || rowPx <= 0 || vp <= 0) {
                1 to 0
            } else {
                val capacity = vp.toFloat() / rowPx.toFloat()
                val pages = ceil(total.toFloat() / capacity).toInt().coerceAtLeast(1)
                val offsetPx = state.firstVisibleItemIndex * rowPx + state.firstVisibleItemScrollOffset
                val active = floor(offsetPx.toFloat() / vp.toFloat()).toInt().coerceIn(0, pages - 1)
                pages to active
            }
        }
    }
    return info
}

@Composable
private fun PopLabel(
    text: String,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    reduced: Boolean,
    onClick: () -> Unit,
    dragModifier: Modifier = Modifier,
    onTextWidth: ((Int) -> Unit)? = null
) {
    val scale = remember(text) { Animatable(1f) }
    val interaction = remember { MutableInteractionSource() }
    val popScope = rememberCoroutineScope()
    LaunchedEffect(interaction) {
        interaction.interactions.collect { inter ->
            if (inter is PressInteraction.Press && !reduced) {
                popScope.launch {
                    val easing = CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f)
                    scale.animateTo(0.88f, animationSpec = tween(durationMillis = 300, easing = easing))
                    scale.animateTo(1.06f, animationSpec = tween(durationMillis = 350, easing = easing))
                    scale.animateTo(1f, animationSpec = tween(durationMillis = 350, easing = easing))
                }
            }
        }
    }
    Box(
        dragModifier
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFamily = fontFamily,
            maxLines = 1,
            onTextLayout = { result -> onTextWidth?.invoke(result.size.width) },
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
        )
    }
}

@Composable
private fun TrashGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.075f
        drawLine(color, Offset(w * 0.08f, h * 0.22f), Offset(w * 0.92f, h * 0.22f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.38f, h * 0.22f), Offset(w * 0.40f, h * 0.10f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.40f, h * 0.10f), Offset(w * 0.60f, h * 0.10f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.60f, h * 0.10f), Offset(w * 0.62f, h * 0.22f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.20f, h * 0.22f), Offset(w * 0.27f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.80f, h * 0.22f), Offset(w * 0.73f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.27f, h * 0.88f), Offset(w * 0.73f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.42f, h * 0.36f), Offset(w * 0.44f, h * 0.74f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.58f, h * 0.36f), Offset(w * 0.56f, h * 0.74f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun PlusGlyph(size: Dp, color: Color, strokeFraction: Float) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * strokeFraction
        val cx = w / 2f
        val cy = h / 2f
        val ext = w * 7f / 24f
        drawLine(color, Offset(cx, cy - ext), Offset(cx, cy + ext), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(cx - ext, cy), Offset(cx + ext, cy), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun FormRow(text: String, rowH: Dp, fontSize: TextUnit, fontFamily: FontFamily, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(rowH)
            .background(if (selected) Color.White else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) Color.Black else Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFamily = fontFamily,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String, textSp: Int, fontFamily: FontFamily, pageW: Dp) {
    Text(
        text.uppercase(Locale.forLanguageTag("id-ID")),
        color = GrayDim,
        fontSize = (textSp * 0.92f).sp,
        letterSpacing = 1.6.sp,
        fontFamily = fontFamily,
        modifier = Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun SettingsSegRow(
    label: String,
    options: List<String>,
    selected: String,
    textSp: Int,
    pad: Dp,
    fontFamily: FontFamily,
    pageW: Dp,
    onSelect: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = pad, bottom = pad),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.White, fontSize = textSp.sp, fontFamily = fontFamily, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(pageW * 0.0158f)) {
                options.forEach { opt ->
                    val sel = opt == selected
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) Color.White else Color.Transparent)
                            .border(1.dp, if (sel) Color.White else Color.White.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .clickable { onSelect(opt) }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            opt,
                            color = if (sel) Color.Black else Color.White,
                            fontSize = textSp.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            fontFamily = fontFamily,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
    }
}

@Composable
private fun SettingsTextRow(
    label: String,
    value: String,
    textSp: Int,
    pad: Dp,
    fontFamily: FontFamily,
    pageW: Dp,
    password: Boolean = false,
    onValue: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = pad, bottom = pad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.White, fontSize = textSp.sp, fontFamily = fontFamily, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = textSp.sp, fontFamily = fontFamily),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = pageW * 0.0316f)
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
    }
}

@Composable
private fun SettingsNoteRow(text: String, textSp: Int, fontFamily: FontFamily, pageW: Dp) {
    Text(
        text,
        color = GrayQ,
        fontSize = (textSp * 0.92f).sp,
        lineHeight = (textSp * 1.45f).sp,
        fontFamily = fontFamily,
        modifier = Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, bottom = 8.dp)
    )
}

@Composable
private fun SettingsMenuRow(label: String, textSp: Int, pad: Dp, fontFamily: FontFamily, pageW: Dp, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth()
                .clickable { onClick() }
                .padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = pad, bottom = pad)
        ) {
            Text(label, color = Color.White, fontSize = textSp.sp, fontFamily = fontFamily, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
    }
}

// v1.12.0: extracted from the giant settings lambda (JVM
// method-size limit) — owns its own remembered state.
@Composable
private fun KeyPreviewToggleRow(
    ctx: Context,
    settingsSp: Int,
    settingsPad: Dp,
    appFont: FontFamily,
    pageW: Dp,
    setStrip: (String) -> Unit
) {
    var on by remember { mutableStateOf(loadAsBool(ctx, "kb_key_preview", false)) }
    SettingsToggleRow("Preview Tombol", if (on) "Aktif" else "Mati", on, settingsSp, settingsPad, appFont, pageW, pillMinWidth = pageW * 0.2263f) {
        on = !on
        saveAsBool(ctx, "kb_key_preview", on)
        setStrip(if (on) "Huruf tombol muncul besar di atas tombol selama ditekan (ketukan saja, bukan glide)" else "Preview tombol mati")
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    pillText: String,
    on: Boolean,
    textSp: Int,
    pad: Dp,
    fontFamily: FontFamily,
    pageW: Dp,
    pillMinWidth: Dp = 0.dp,
    onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth().padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = pad, bottom = pad).clickable { onClick() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = textSp.sp, fontFamily = fontFamily, maxLines = 1)
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (on) Color.White else Color.Transparent)
                .border(1.dp, if (on) Color.White else Color.White.copy(alpha = 0.4f), RoundedCornerShape(50))
                .widthIn(min = pillMinWidth)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                pillText,
                color = if (on) Color.Black else Color.White,
                fontSize = textSp.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                fontFamily = fontFamily,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
    }
}

@Composable
private fun SettingsDropdownRow(
    label: String,
    selectedLabel: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    textSp: Int,
    pad: Dp,
    fontFamily: FontFamily,
    pageW: Dp,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }
                .padding(start = pageW * 0.0474f, end = pageW * 0.0474f, top = pad, bottom = pad),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.White, fontSize = textSp.sp, fontFamily = fontFamily, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    selectedLabel,
                    color = Color.White,
                    fontSize = textSp.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (expanded) "▴" else "▾",
                    color = GrayDim,
                    fontSize = textSp.sp,
                    fontFamily = fontFamily
                )
            }
        }
        if (expanded) {
            val scrollState = rememberScrollState()
            Column(
                Modifier.padding(start = pageW * 0.0474f, end = pageW * 0.0474f, bottom = pad)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .heightIn(max = 168.dp)
                    .verticalScroll(scrollState)
            ) {
                options.forEach { (value, labelText) ->
                    val sel = value == selectedValue
                    Text(
                        (if (sel) "✓  " else "     ") + labelText,
                        color = if (sel) Color.White else GrayDim,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        fontSize = textSp.sp,
                        fontFamily = fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onSelect(value); expanded = false }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = pageW * 0.0474f).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
    }
}

@Composable
private fun ScrollDots(pages: Int, active: Int, pageW: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(pageW * 0.0193f)) {
        repeat(pages) { i ->
            Box(
                Modifier
                    .size(pageW * 0.0193f)
                    .clip(CircleShape)
                    .background(if (i == active) Color.White else Color.Transparent)
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
            )
        }
    }
}

@Composable
private fun WheelKnob(onStep: (Int) -> Unit, pageW: Dp, pageH: Dp) {
    Box(
        Modifier
            .size(width = pageW * 0.10f, height = pageH * 0.1048f)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onStep(1) })
            }
            .pointerInput(Unit) {
                var acc = 0f
                var lastSteps = 0
                var moved = false
                detectDragGestures(
                    onDragStart = { acc = 0f; lastSteps = 0; moved = false },
                    onDragEnd = { if (!moved) onStep(1); moved = false; lastSteps = 0 },
                    onDragCancel = { moved = false; lastSteps = 0 }
                ) { change, dragAmount ->
                    acc += dragAmount.y
                    val totalSteps = (-acc / (pageH * 0.0149f).toPx()).toInt()
                    val delta = totalSteps - lastSteps
                    if (delta != 0) {
                        moved = true
                        lastSteps = totalSteps
                        onStep(delta)
                        change.consume()
                    }
                }
            }
    ) {
        val shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 3.dp, bottomEnd = 3.dp)
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .size(width = pageW * 0.0395f, height = pageH * 0.1048f)
                .clip(shape)
                .background(Color(0xFF050505))
                .border(1.dp, Color.Black, shape)
        ) {
            Column(Modifier.fillMaxSize()) {
                repeat(29) { idx ->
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
