package com.royalshield.app.ui.components

import android.graphics.*
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private fun ease(x: Float): Float {
    val p = x.coerceIn(0f, 1f)
    return p * p * (3 - 2 * p)
}

private fun createTaglineBitmap(text: String): Bitmap {
    val width = 800
    val height = 106
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 40f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.14f
        shader = LinearGradient(
            0f,
            24f,
            0f,
            82f,
            intArrayOf(
                0xFFFFF4C2.toInt(),
                0xFFFFCF55.toInt(),
                0xFFC9921A.toInt(),
                0xFFFFE28A.toInt()
            ),
            floatArrayOf(0f, 0.42f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    val fm = textPaint.fontMetrics
    val baseline = height / 2f - (fm.ascent + fm.descent) / 2f
    canvas.drawText(text, width / 2f, baseline, textPaint)
    return bmp
}

private class RoyalSplashScene(val crest: Bitmap, @Suppress("UNUSED_PARAMETER") unusedTitle: Bitmap) {
    val title: Bitmap = createTaglineBitmap("SCAN - DETECT - PROTECT")
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    val halo = RadialGradient(0f, -100f, 485f, 0xff452207.toInt(), Color.BLACK, Shader.TileMode.CLAMP)
    val rect = RectF()
    val rng = Random(891)
    val dots = buildList {
        val scaled = title
        val mask = scaled
        for (y in 1 until 106 step 3) {
            for (x in 1 until 800 step 3) {
                if (Color.red(mask.getPixel(x, y)) >= 100 && Color.alpha(mask.getPixel(x, y)) >= 80) {
                    add(
                        floatArrayOf(
                            x.toFloat(),
                            y.toFloat(),
                            350 * rng.nextFloat() - 175,
                            190 + 470 * rng.nextFloat(),
                            rng.nextFloat() * 0.26f,
                            1f + rng.nextFloat() * 2f
                        )
                    )
                }
            }
        }
    }
    val dust = List(140) {
        floatArrayOf(
            rng.nextFloat() * 1100 - 550,
            rng.nextFloat() * 1480 - 740,
            0.6f + rng.nextFloat() * 1.5f,
            rng.nextFloat() * 7
        )
    }

    fun draw(c: android.graphics.Canvas, t: Float, w: Float, h: Float) {
        val p = paint
        val scale = min(w / 1000f, h / 1030f)
        c.drawColor(Color.BLACK)
        c.save()
        c.translate(w / 2f, h / 2f)
        c.scale(scale, scale)
        p.shader = halo
        p.alpha = (255 * ease(t / 0.6f)).toInt()
        c.drawCircle(0f, -100f, 485f, p)
        p.shader = null
        val k = 0.9f + 0.1f * ease(t / 0.85f)
        rect.set(-300 * k, -112 - 300 * k, 300 * k, -112 + 300 * k)
        p.alpha = (56 + 199 * ease(t / 0.52f)).toInt()
        p.xfermode = null
        c.drawBitmap(crest, null, rect, p)
        p.xfermode = add
        p.color = 0xffffcb68.toInt()
        for ((x, y, r, phase) in dust) {
            p.alpha = ((90 + 65 * sin(t * 3 + phase)) * ease(t / 0.5f)).toInt()
            c.drawCircle(x + 8 * sin(t + phase), y - 18 * r * t, r * 0.6f, p)
        }
        for (dot in dots) {
            val (x, y, a, b, d) = dot
            val u = (t - 0.18f - x * 0.00152f - d) / 0.82f
            if (u <= 0 || u >= 1.18f) continue
            val q = 1 - ease(u)
            p.alpha = (250 * (1 - 0.42f * q) * ease(u * 5) * (1 - ease((u - 0.92f) / 0.26f))).toInt()
            c.drawCircle(x - 400 + q * (400 - x + a + 125 * sin(u * 4 + d * 10)), y + 225 - b * q, dot[5], p)
        }
        val end = 1000 * (t - 1.19f) / 1.52f
        p.alpha = 255
        if (end > 0) {
            c.save()
            c.clipRect(-400f, 225f, end - 400, 331f)
            rect.set(-400f, 225f, 400f, 331f)
            c.drawBitmap(title, null, rect, p)
            c.restore()
            if (end < 800) c.drawCircle(end - 400, 277f, 4f, p)
        }
        val length = 360 * ease((t - 1.69f) / 0.72f)
        p.alpha = 150
        c.drawRect(-length, 374f, length, 376f, p)
        c.drawCircle(0f, 375f, length / 100f, p)
        p.xfermode = null
        c.restore()
    }
}

@Composable
fun RoyalSplash(
    @DrawableRes crestId: Int,
    @DrawableRes titleId: Int,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    onFinished: () -> Unit
) {
    val res = LocalContext.current.resources
    val scene = remember(res, crestId, titleId) {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        RoyalSplashScene(
            BitmapFactory.decodeResource(res, crestId, opts),
            BitmapFactory.decodeResource(res, titleId, opts)
        )
    }
    val time = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            time.snapTo(3.1f)
        } else {
            time.animateTo(3.1f, tween(3100, easing = LinearEasing))
        }
        finish()
    }
    Canvas(modifier.fillMaxSize().semantics { contentDescription = "Royal Shield" }) {
        scene.draw(drawContext.canvas.nativeCanvas, time.value, size.width, size.height)
    }
}
