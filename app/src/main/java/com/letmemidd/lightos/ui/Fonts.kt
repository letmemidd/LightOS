package com.letmemidd.lightos.ui

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

// Embedded font families, converted from the same Fontsource latin subsets
// used by the HTML preview (preview/fonts). Weights mirror the preview:
// 300 Light, 400 Normal, 600 SemiBold, 700 Bold.
//
// Fonts are loaded from assets via Compose's Font(path, assetManager, ...)
// instead of res/font resource fonts: on the target device (Infinix XOS)
// resource-font loading fell back to the heavy system font, so every weight
// rendered with the same chunky system face. Asset loading pins the exact
// typeface files.

private val familyCache = mutableMapOf<String, FontFamily>()

private fun assetFamily(ctx: Context, base: String): FontFamily {
    fun f(file: String, weight: FontWeight) = Font(
        path = "fonts/$file",
        assetManager = ctx.assets,
        weight = weight,
        style = FontStyle.Normal,
        // Pin the wght axis explicitly: relying on the default left the
        // variation settings empty on this Compose version, so every
        // requested weight fell back to the same heavy system face.
        variationSettings = FontVariation.Settings(weight, FontStyle.Normal)
    )
    return FontFamily(
        listOf(
            f("${base}_300.ttf", FontWeight.Light),
            f("${base}_400.ttf", FontWeight.Normal),
            f("${base}_600.ttf", FontWeight.SemiBold),
            f("${base}_700.ttf", FontWeight.Bold)
        )
    )
}

val FONT_CYCLE = listOf("sistem", "roboto", "inter", "opensans")

fun fontFamilyFor(ctx: Context, id: String): FontFamily {
    val base = when (id) {
        "inter" -> "inter"
        "opensans" -> "open_sans"
        else -> "roboto" // "sistem" and "roboto": embedded Roboto (system font lacks Light)
    }
    return familyCache.getOrPut(base) { assetFamily(ctx.applicationContext, base) }
}

fun fontDisplayName(id: String): String = when (id) {
    "inter" -> "Inter"
    "opensans" -> "Open Sans"
    "roboto" -> "Roboto"
    else -> "Sistem"
}
