package com.xennmap.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.xennmap.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, vararg weights: FontWeight) = FontFamily(
    weights.map { w -> Font(res, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight))) },
)

private val W = arrayOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

/** Nunito (SIL OFL): rounded and friendly. Titles, headings and the big helm numbers. */
val Nunito = variable(R.font.nunito_variable, *W)

/** Inter (SIL OFL): highly legible. Body text, labels, buttons and small stats. */
val Inter = variable(R.font.inter_variable, *W)

/** Tabular figures so changing numbers (speed, distance) don't jitter. */
private const val TNUM = "tnum"

/**
 * Clean, high-contrast typography for outdoor use.
 * Both fonts are bundled in res/font, so the app stays fully offline-capable.
 * The smallest text is 12 sp: anything smaller is unreadable on a moving boat.
 */
private fun typography(bold: Boolean): Typography {
    // Sunlight theme: one weight step heavier so strokes survive glare.
    fun w(normal: FontWeight, heavy: FontWeight) = if (bold) heavy else normal
    return Typography(
        headlineMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp),
        headlineSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = TextStyle(fontFamily = Nunito, fontWeight = w(FontWeight.Bold, FontWeight.ExtraBold), fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontFamily = Nunito, fontWeight = w(FontWeight.Bold, FontWeight.ExtraBold), fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp),
        bodyLarge = TextStyle(fontFamily = Inter, fontWeight = w(FontWeight.Normal, FontWeight.Medium), fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = Inter, fontWeight = w(FontWeight.Normal, FontWeight.Medium), fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = Inter, fontWeight = w(FontWeight.Normal, FontWeight.Medium), fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontFamily = Inter, fontWeight = w(FontWeight.SemiBold, FontWeight.Bold), fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
        labelMedium = TextStyle(fontFamily = Inter, fontWeight = w(FontWeight.Medium, FontWeight.SemiBold), fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.3.sp),
        labelSmall = TextStyle(fontFamily = Inter, fontWeight = w(FontWeight.Medium, FontWeight.SemiBold), fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    )
}

val XennTypography = typography(bold = false)
internal val XennSunTypography = typography(bold = true)

/** Glanceable numbers for the helm: distance, bearing, speed. Tabular-feel, tight line height. */
@Immutable
data class HelmTypography(
    /** The one number that matters most (e.g. distance to go). */
    val display: TextStyle = TextStyle(fontFeatureSettings = TNUM, fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.5).sp),
    /** Secondary helm numbers (bearing, ETA, SOG/COG). */
    val large: TextStyle = TextStyle(fontFeatureSettings = TNUM, fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp),
    /** Caption under a helm number. */
    val caption: TextStyle = TextStyle(fontFeatureSettings = TNUM, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.8.sp, textAlign = TextAlign.Start),
    /** Small stats under the helm numbers (speed, ETA, direction, accuracy). */
    val stat: TextStyle = TextStyle(fontFeatureSettings = TNUM, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp),
)
