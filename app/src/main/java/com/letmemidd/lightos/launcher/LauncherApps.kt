package com.letmemidd.lightos.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import java.util.Locale

data class LauncherApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap
)

/**
 * Loads user-visible launcher activities installed on the device.
 *
 * The manifest declares a MAIN/LAUNCHER `<queries>` intent, which gives this
 * home-screen app the package visibility it needs on Android 11+ without
 * requesting the broad QUERY_ALL_PACKAGES permission.
 */
fun loadLauncherApps(context: Context): List<LauncherApp> {
    val packageManager = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolveInfos = runCatching {
        packageManager.queryIntentActivities(launcherIntent, 0)
    }.getOrDefault(emptyList())

    return resolveInfos
        .asSequence()
        .filter { it.activityInfo.packageName != context.packageName }
        .map { resolveInfo ->
            val packageName = resolveInfo.activityInfo.packageName
            val label = resolveInfo.loadLabel(packageManager)
                ?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: packageName
            val drawable = runCatching { resolveInfo.loadIcon(packageManager) }.getOrNull()
                ?: ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon)

            LauncherApp(
                label = label,
                packageName = packageName,
                icon = drawableToImageBitmap(drawable)
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.ROOT) }
        .toList()
}

fun launchLauncherApp(context: Context, app: LauncherApp) {
    val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
    if (intent == null) {
        showToast(context, "Aplikasi ${app.label} tidak dapat dibuka.")
        return
    }

    runCatching { context.startActivity(intent) }
        .onFailure { showToast(context, "Aplikasi ${app.label} tidak dapat dibuka.") }
}

fun openAppInfo(context: Context, app: LauncherApp) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${app.packageName}")
    )
    runCatching { context.startActivity(intent) }
        .onFailure { showToast(context, "Info aplikasi tidak tersedia.") }
}

fun isDefaultHome(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        return roleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true
    }

    val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolved = context.packageManager.resolveActivity(homeIntent, 0)
    return resolved?.activityInfo?.packageName == context.packageName
}

fun openDefaultHomeSettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    runCatching { context.startActivity(intent) }
        .onFailure { showToast(context, "Pengaturan aplikasi default tidak tersedia.") }
}

private fun drawableToImageBitmap(drawable: Drawable?): ImageBitmap {
    val size = 192
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)

    if (drawable == null) {
        bitmap.eraseColor(android.graphics.Color.rgb(31, 41, 55))
        return bitmap.asImageBitmap()
    }

    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
}

private fun showToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
