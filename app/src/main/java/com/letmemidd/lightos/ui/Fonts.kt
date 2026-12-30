package com.letmemidd.lightos.ui

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.letmemidd.lightos.R

// Embedded font families from the same Fontsource latin subsets used by the
// HTML preview (preview/fonts). Weights mirror the preview:
// 200 ExtraLight, 300 Light, 400 Normal, 600 SemiBold, 700 Bold.
//
// Each weight file is loaded directly as an Android Typeface (framework
// loader via ResourcesCompat) and wrapped in a custom AndroidFont, so the
// resolver pins the exact typeface file for the requested weight. Compose's
// built-in asset/resource Font loading fell back to the heavy system face
// for every weight on the target device (Infinix XOS), which made Light
// titles render bold in every font.

private val familyCache = mutableMapOf<String, FontFamily>()

private class FileFont(
    override val weight: FontWeight,
    private val resId: Int
) : AndroidFont(FontLoadingStrategy.Blocking, Loader) {
    override val style: FontStyle = FontStyle.Normal

    object Loader : AndroidFont.TypefaceLoader {
        override fun loadBlocking(context: Context, font: AndroidFont): Typeface {
            val f = font as FileFont
            return try {
                ResourcesCompat.getFont(context, f.resId) ?: Typeface.DEFAULT
            } catch (e: Exception) {
                Typeface.DEFAULT
            }
        }

        override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface =
            loadBlocking(context, font)
    }
}

private fun fontRes(base: String, weight: FontWeight): Int = when (base) {
    "inter" -> when (weight) {
        FontWeight.ExtraLight -> R.font.inter_200
        FontWeight.Light -> R.font.inter_300
        FontWeight.SemiBold -> R.font.inter_600
        FontWeight.Bold -> R.font.inter_700
        else -> R.font.inter_400
    }
    "open_sans" -> when (weight) {
        FontWeight.ExtraLight -> R.font.open_sans_200
        FontWeight.Light -> R.font.open_sans_300
        FontWeight.SemiBold -> R.font.open_sans_600
        FontWeight.Bold -> R.font.open_sans_700
        else -> R.font.open_sans_400
    }
    else -> when (weight) {
        FontWeight.ExtraLight -> R.font.roboto_200
        FontWeight.Light -> R.font.roboto_300
        FontWeight.SemiBold -> R.font.roboto_600
        FontWeight.Bold -> R.font.roboto_700
        else -> R.font.roboto_400
    }
}

private fun assetFamily(base: String): FontFamily = FontFamily(
    listOf(
        FileFont(FontWeight.ExtraLight, fontRes(base, FontWeight.ExtraLight)),
        FileFont(FontWeight.Light, fontRes(base, FontWeight.Light)),
        FileFont(FontWeight.Normal, fontRes(base, FontWeight.Normal)),
        FileFont(FontWeight.SemiBold, fontRes(base, FontWeight.SemiBold)),
        FileFont(FontWeight.Bold, fontRes(base, FontWeight.Bold))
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
