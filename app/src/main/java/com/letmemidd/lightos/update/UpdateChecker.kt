package com.letmemidd.lightos.update

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val downloadUrl: String,
    val releaseUrl: String,
    val releaseName: String
)

private const val LATEST_RELEASE_API_URL =
    "https://api.github.com/repos/letmemidd/LightOS/releases/latest"

fun getInstalledVersionName(context: Context): String {
    return runCatching {
        packageInfoOf(context).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "0.0.0"
}

@Suppress("DEPRECATION")
private fun packageInfoOf(context: Context): android.content.pm.PackageInfo {
    return context.packageManager.getPackageInfo(context.packageName, 0)
}

/**
 * Blocking GitHub API call. Call this from Dispatchers.IO.
 */
fun checkForLatestUpdate(): UpdateInfo {
    val connection = (URL(LATEST_RELEASE_API_URL).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10_000
        readTimeout = 15_000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "LightOS-Android")
    }

    try {
        val responseCode = connection.responseCode
        if (responseCode !in 200..299) {
            error("GitHub API returned HTTP $responseCode")
        }

        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val root = JSONObject(body)
        val tag = root.optString("tag_name").trim()
        val versionName = tag.removePrefix("v").removePrefix("V")
        val releaseUrl = root.optString("html_url")
        var downloadUrl = releaseUrl

        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                if (
                    assetName.endsWith(".apk", ignoreCase = true) &&
                    !assetName.contains("debug", ignoreCase = true)
                ) {
                    val url = asset.optString("browser_download_url")
                    if (url.isNotBlank()) {
                        downloadUrl = url
                        break
                    }
                }
            }
        }

        return UpdateInfo(
            versionName = versionName,
            downloadUrl = downloadUrl,
            releaseUrl = releaseUrl,
            releaseName = root.optString("name").ifBlank { tag }
        )
    } finally {
        connection.disconnect()
    }
}

fun isNewerVersion(latestVersion: String, currentVersion: String): Boolean {
    val latest = parseVersionParts(latestVersion)
    val current = parseVersionParts(currentVersion)
    val maxParts = maxOf(latest.size, current.size)

    for (i in 0 until maxParts) {
        val latestPart = latest.getOrElse(i) { 0 }
        val currentPart = current.getOrElse(i) { 0 }
        if (latestPart != currentPart) {
            return latestPart > currentPart
        }
    }
    return false
}

private fun parseVersionParts(version: String): List<Int> {
    return version
        .trim()
        .removePrefix("v")
        .removePrefix("V")
        .split('.', '-', '_', '+')
        .mapNotNull { part -> part.takeWhile { it.isDigit() }.toIntOrNull() }
}
