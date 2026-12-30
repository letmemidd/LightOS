package com.letmemidd.lightos.ui

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.letmemidd.lightos.R

// Embedded font families from the same Fontsource latin subsets used by the
// HTML preview (preview/fonts). Weights mirror the preview:
// 300 Light, 400 Normal, 600 SemiBold, 700 Bold.
//
// Each weight file is referenced directly (R.font.*_300 etc.) so the resolver
// always pins the exact typeface file for the requested weight. (Loading via
// Compose's asset Font(path, assetManager) rendered every weight with the
// heavy system face on the target device, Infinix XOS.)

private val familyCache = mutableMapOf<String, FontFamily>()

private fun fontRes(base: String, weight: FontWeight): Int = when (base) {
    "inter" -> when (weight) {
        FontWeight.Light -> R.font.inter_300
        FontWeight.SemiBold -> R.font.inter_600
        FontWeight.Bold -> R.font.inter_700
        else -> R.font.inter_400
    }
    "open_sans" -> when (weight) {
        FontWeight.Light -> R.font.open_sans_300
        FontWeight.SemiBold -> R.font.open_sans_600
        FontWeight.Bold -> R.font.open_sans_700
        else -> R.font.open_sans_400
    }
    else -> when (weight) {
        FontWeight.Light -> R.font.roboto_300
        FontWeight.SemiBold -> R.font.roboto_600
        FontWeight.Bold -> R.font.roboto_700
        else -> R.font.roboto_400
    }
}

private fun assetFamily(base: String): FontFamily = FontFamily(
    listOf(
        Font(fontRes(base, FontWeight.Light), FontWeight.Light),
        Font(fontRes(base, FontWeight.Normal), FontWeight.Normal),
        Font(fontRes(base, FontWeight.SemiBold), FontWeight.SemiBold),
        Font(fontRes(base, FontWeight.Bold), FontWeight.Bold)
    )
)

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
    return familyCache.getOrPut(base) { assetFamily(base) }
}

fun fontDisplayName(id: String): String = when (id) {
    "inter" -> "Inter"
    "opensans" -> "Open Sans"
    "roboto" -> "Roboto"
    else -> "Sistem"
}
