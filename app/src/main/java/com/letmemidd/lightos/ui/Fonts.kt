package com.letmemidd.lightos.ui

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

// Embedded font families, converted from the same Fontsource latin subsets
// used by the HTML preview (preview/fonts). Weights mirror the preview:
// 300 Light, 400 Normal, 600 SemiBold, 700 Bold.
//
// Fonts are loaded from assets directly as Android Typefaces (wrapped in
// Compose AndroidFont.Typeface) so each weight file is pinned exactly:
// on the target device (Infinix XOS) Compose's asset/resource font loading
// fell back to the heavy system font for every weight.

private val familyCache = mutableMapOf<String, FontFamily>()

private class FileTypeface(
    private val typeface: Typeface,
    weight: FontWeight
) : AndroidFont.Typeface(weight, FontStyle.Normal) {
    override fun getDelegate(request: AndroidFont.Request): android.graphics.Typeface = typeface
}

private fun assetFamily(ctx: Context, base: String): FontFamily {
    fun f(file: String, weight: FontWeight): AndroidFont.Typeface {
        val tf = try {
            Typeface.createFromAsset(ctx.applicationContext.assets, "fonts/$file")
        } catch (e: Exception) {
            null
        } ?: Typeface.DEFAULT
        return FileTypeface(tf, weight)
    }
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
    // "sistem" must display the device's own system font (FontFamily.Default),
    // exactly as the Android system renders it. The embedded families are only
    // used when Roboto/Inter/Open Sans is explicitly chosen.
    if (id == "sistem") return FontFamily.Default
    val base = when (id) {
        "inter" -> "inter"
        "opensans" -> "open_sans"
        else -> "roboto"
    }
    return familyCache.getOrPut(base) { assetFamily(ctx.applicationContext, base) }
}

fun fontDisplayName(id: String): String = when (id) {
    "inter" -> "Inter"
    "opensans" -> "Open Sans"
    "roboto" -> "Roboto"
    else -> "Sistem"
}
