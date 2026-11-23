package com.xennmap.presentation.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.ceil

/** Local text images keep numeric depths and measurement markers independent of font downloads. */
internal object MapTextBitmapFactory {
    fun depth(context: Context, label: String, dark: Boolean): Bitmap = create(
        context, label, 11f, 1.5f,
        if (dark) "#c5e6ed" else "#214956", if (dark) "#17242c" else "#f8f4f0",
    )

    fun measurement(context: Context, label: String, dark: Boolean): Bitmap = create(
        context, label, 13f, 2f,
        if (dark) "#ffffff" else "#112d3a", if (dark) "#17242c" else "#ffffff",
    )

    private fun create(context: Context, label: String, sizeDp: Float, haloDp: Float, foreground: String, background: String): Bitmap {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val halo = haloDp * density
        val padding = halo + density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textSize = sizeDp * density
        }
        val width = ceil(paint.measureText(label) + 2 * padding).toInt().coerceAtLeast(1)
        val height = ceil(paint.descent() - paint.ascent() + 2 * padding).toInt().coerceAtLeast(1)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            // MapLibre converts pixels back to logical dimensions using this ratio.
            this.density = metrics.densityDpi
            val canvas = Canvas(this)
            val baseline = padding - paint.ascent()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * halo
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = Color.parseColor(background)
            canvas.drawText(label, padding, baseline, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor(foreground)
            canvas.drawText(label, padding, baseline, paint)
        }
    }
}
