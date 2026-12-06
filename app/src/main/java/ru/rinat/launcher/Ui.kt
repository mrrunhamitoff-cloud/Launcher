package ru.rinat.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable

const val MATCH = -1
const val WRAP = -2

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun withAlpha(color: Int, alpha: Int): Int = (alpha shl 24) or (color and 0x00FFFFFF)

fun roundRect(color: Int, radius: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable {
    val d = GradientDrawable()
    d.shape = GradientDrawable.RECTANGLE
    d.cornerRadius = radius
    d.setColor(color)
    if (strokePx > 0) d.setStroke(strokePx, strokeColor)
    return d
}

fun circle(color: Int): GradientDrawable {
    val d = GradientDrawable()
    d.shape = GradientDrawable.OVAL
    d.setColor(color)
    return d
}

fun darken(color: Int, f: Float): Int {
    val r = (Color.red(color) * f).toInt()
    val g = (Color.green(color) * f).toInt()
    val b = (Color.blue(color) * f).toInt()
    return Color.rgb(r, g, b)
}

fun colorHex(color: Int): String = String.format("#%06X", color and 0x00FFFFFF)

/** Фон, который виден, когда нет картинок (или выбран однотонный режим). */
fun buildBg(ctx: Context, cfg: Cfg): Drawable {
    val c = cfg.bgColor
    val dark = darken(c, 0.35f)
    val d: GradientDrawable
    when (cfg.bgEffect) {
        0 -> {
            d = GradientDrawable()
            d.setColor(c)
        }
        1 -> {
            d = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c, dark))
        }
        else -> {
            d = GradientDrawable()
            d.setGradientType(GradientDrawable.RADIAL_GRADIENT)
            d.setGradientRadius(ctx.dp(900).toFloat())
            d.setGradientCenter(0.7f, 0.35f)
            d.setColors(intArrayOf(c, dark))
        }
    }
    return d
}
