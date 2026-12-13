package ru.rinat.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.PathInterpolator

/**
 * Значения оформления взяты из ресурсов оригинального лаунчера Яндекс ТВ (com.yandex.tv.home 3.320.28):
 * высота пункта меню 40dp, текст 18sp, значок 24dp, скругление 20dp, ширина меню 280dp,
 * свечение 250x180dp, масштаб карточки при выборе 110%, анимации 250 мс (fast_out_slow_in).
 */
val FAST_OUT_SLOW_IN = PathInterpolator(0.4f, 0f, 0.2f, 1f)

/** Затемнение слева под меню: чёрный, затем 16% чёрного на 60% ширины, затем прозрачный. */
class ScrimView(ctx: Context) : View(ctx) {
    private val paint = Paint()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        paint.shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(0xFF000000.toInt(), 0x28000000, 0x00000000),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}

/** Фиолетовое свечение за выбранным пунктом меню (форма и цвет сняты с картинки оригинала). */
class GlowView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stops = floatArrayOf(0f, 0.15f, 0.33f, 0.55f, 0.78f, 1f)
    private val alphas = intArrayOf(54, 52, 35, 13, 2, 0)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val rh = 0.9f * w
        val ratio = 0.54f
        val colors = IntArray(alphas.size) { Color.argb(alphas[it], 104, 51, 254) }
        paint.shader = RadialGradient(0f, 0f, rh, colors, stops, Shader.TileMode.CLAMP)
        val cx = 0.1f * w
        val cy = h / 2f
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(1f, ratio)
        canvas.drawRect(-cx, -cy / ratio, w - cx, cy / ratio, paint)
        canvas.restore()
    }
}
