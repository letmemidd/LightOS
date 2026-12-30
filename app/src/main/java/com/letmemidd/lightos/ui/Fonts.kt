package com.letmemidd.lightos.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.letmemidd.lightos.R

// Embedded font families, converted from the same Fontsource latin subsets
// used by the HTML preview (preview/fonts). Weights mirror the preview:
// 300 Light, 400 Normal, 600 SemiBold, 700 Bold.

private val RobotoFamily = FontFamily(
    Font(R.font.roboto_300, FontWeight.Light),
    Font(R.font.roboto_400, FontWeight.Normal),
    Font(R.font.roboto_600, FontWeight.SemiBold),
    Font(R.font.roboto_700, FontWeight.Bold)
)

private val InterFamily = FontFamily(
    Font(R.font.inter_300, FontWeight.Light),
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold)
)

private val OpenSansFamily = FontFamily(
    Font(R.font.open_sans_300, FontWeight.Light),
    Font(R.font.open_sans_400, FontWeight.Normal),
    Font(R.font.open_sans_600, FontWeight.SemiBold),
    Font(R.font.open_sans_700, FontWeight.Bold)
)

val FONT_CYCLE = listOf("sistem", "roboto", "inter", "opensans")

fun fontFamilyFor(id: String): FontFamily = when (id) {
    "inter" -> InterFamily
    "opensans" -> OpenSansFamily
    "roboto" -> RobotoFamily
    else -> RobotoFamily // "sistem": font sistem Android adalah Roboto; pakai Roboto tertanam agar bobot Light tersedia persis seperti preview
}

fun fontDisplayName(id: String): String = when (id) {
    "inter" -> "Inter"
    "opensans" -> "Open Sans"
    "roboto" -> "Roboto"
    else -> "Sistem"
}
