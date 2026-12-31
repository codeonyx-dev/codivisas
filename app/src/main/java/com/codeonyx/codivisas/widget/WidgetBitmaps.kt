package com.codeonyx.codivisas.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min

object WidgetBitmaps {

    fun sparkline(
        values: List<Double>,
        width: Int,
        height: Int,
        lineColor: Int,
        fillTop: Int,
        fillBottom: Int,
    ): Bitmap? {
        if (values.size < 2 || width < 8 || height < 8) return null
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val minV = values.min()
        val maxV = values.max()
        val range = max(maxV - minV, 0.01)
        val padX = width * 0.04f
        val padY = height * 0.12f
        val innerW = width - padX * 2
        val innerH = height - padY * 2
        val pts = values.mapIndexed { i, v ->
            val x = padX + innerW * i / (values.lastIndex.coerceAtLeast(1))
            val y = padY + innerH - ((v - minV) / range * innerH).toFloat()
            x to y
        }
        val linePath = Path().apply {
            moveTo(pts.first().first, pts.first().second)
            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val cur = pts[i]
                val cx = (prev.first + cur.first) / 2f
                cubicTo(cx, prev.second, cx, cur.second, cur.first, cur.second)
            }
        }
        val fillPath = Path(linePath).apply {
            lineTo(pts.last().first, height.toFloat())
            lineTo(pts.first().first, height.toFloat())
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), fillTop, fillBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(fillPath, fillPaint)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = max(2f, height * 0.045f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, stroke)
        return bmp
    }

    fun spreadComparisonBar(
        bcv: Double,
        p2p: Double,
        width: Int,
        height: Int,
        trackColor: Int,
        bcvColor: Int,
        p2pColor: Int,
    ): Bitmap? {
        if (width < 8 || height < 8 || bcv <= 0 || p2p <= 0) return null
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val radius = height / 2f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, track)
        val total = max(bcv + p2p, 0.01)
        val bcvW = (width * (bcv / total)).toFloat().coerceIn(1f, width.toFloat())
        val bcvPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bcvColor }
        canvas.drawRoundRect(0f, 0f, bcvW, height.toFloat(), radius, radius, bcvPaint)
        val p2pPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p2pColor }
        canvas.drawRoundRect(bcvW, 0f, width.toFloat(), height.toFloat(), radius, radius, p2pPaint)
        return bmp
    }
}