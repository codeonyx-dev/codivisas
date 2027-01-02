package com.codeonyx.codivisas.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.Toast
import androidx.core.content.FileProvider
import com.codeonyx.codivisas.domain.AppPalette
import com.codeonyx.codivisas.domain.BcvCalendar
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.MoneyMath
import com.codeonyx.codivisas.domain.PrecisionMode
import com.codeonyx.codivisas.ui.theme.PaletteStore
import java.io.File
import java.io.FileOutputStream

data class RateShareCard(
    val usd: Double?,
    val eur: Double?,
    val usdt: Double?,
    val gapPercent: Double?,
    val valueDate: String?,
    val precision: PrecisionMode = PrecisionMode.TWO_DECIMALS
)

enum class RateShareFormat(val width: Int, val height: Int, val fileTag: String) {
    STORY(1080, 1920, "historia"),
    SQUARE(1080, 1080, "cuadrada")
}

object RateShareImage {

    fun share(context: Context, card: RateShareCard, format: RateShareFormat) {
        runCatching {
            val bitmap = draw(context, card, format)
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val file = File(dir, "tasa_codivisas_${format.fileTag}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            bitmap.recycle()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "Tasas del día · Codivisas")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir tasa del día"))
        }.onFailure { error ->
            Toast.makeText(
                context,
                "No se pudo generar la imagen: ${error.message ?: "error"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun draw(context: Context, card: RateShareCard, format: RateShareFormat): Bitmap {
        val palette = PaletteStore.read(context)
        return draw(card, format, palette, logo = { canvas, cx, cy, r ->
            val drawable = androidx.core.content.ContextCompat.getDrawable(
                context,
                com.codeonyx.codivisas.ui.theme.PaletteManager.logoForeground(palette)
            )
            if (drawable != null) {
                val inset = (r * 0.18f).toInt()
                drawable.setBounds(
                    (cx - r).toInt() + inset,
                    (cy - r).toInt() + inset,
                    (cx + r).toInt() - inset,
                    (cy + r).toInt() - inset
                )
                drawable.draw(canvas)
            }
        })
    }

    internal fun draw(
        card: RateShareCard,
        format: RateShareFormat,
        palette: AppPalette,
        logo: ((Canvas, Float, Float, Float) -> Unit)? = null
    ): Bitmap {
        val w = format.width
        val h = format.height
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bg = palette.primaryDark.toInt()
        val accent = palette.accent.toInt()
        val onBg = AppPalette.onColor(palette.primaryDark).toInt()
        canvas.drawColor(bg)

        val story = format == RateShareFormat.STORY
        val top = if (story) 160f else 72f
        val logoR = if (story) 54f else 42f
        val logoCx = w / 2f
        val logoCy = top + logoR
        canvas.drawCircle(logoCx, logoCy, logoR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primary.toInt() })
        logo?.invoke(canvas, logoCx, logoCy, logoR)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onBg
            textSize = if (story) 56f else 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Tasa del día", logoCx, logoCy + logoR + if (story) 90f else 64f, titlePaint)

        val dateText = dateLine(card.valueDate)
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = if (story) 32f else 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(dateText, logoCx, logoCy + logoR + if (story) 140f else 104f, datePaint)

        val rows = listOf(
            "Dólar BCV" to card.usd,
            "Euro BCV" to card.eur,
            "USDT" to card.usdt
        )
        val cardTop = if (story) 520f else 280f
        val rowH = if (story) 220f else 150f
        val side = 72f
        rows.forEachIndexed { i, (label, value) ->
            val topY = cardTop + i * (rowH + 24f)
            val rect = RectF(side, topY, w - side, topY + rowH)
            canvas.drawRoundRect(rect, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x33FFFFFF
            })
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = onBg
                textSize = if (story) 32f else 26f
                textAlign = Paint.Align.LEFT
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = if (story) 64f else 48f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val shown = value?.takeIf { it > 0 }?.let {
                "${MoneyMath.formatRate(it, card.precision)} Bs"
            } ?: "—"
            canvas.drawText(label, side + 40f, topY + rowH * 0.42f, labelPaint)
            canvas.drawText(shown, w - side - 40f, topY + rowH * 0.68f, valuePaint)
        }

        val gapY = cardTop + 3 * (rowH + 24f) + if (story) 40f else 16f
        val gapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onBg
            textSize = if (story) 36f else 28f
            textAlign = Paint.Align.CENTER
        }
        val gapText = card.gapPercent?.let {
            "Brecha BCV/USDT ${FxCalculator.format2(it)} %"
        } ?: "Brecha BCV/USDT —"
        canvas.drawText(gapText, logoCx, gapY, gapPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onBg
            alpha = 200
            textSize = if (story) 28f else 24f
            textAlign = Paint.Align.CENTER
        }
        val playPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = if (story) 26f else 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Codivisas · Codeonyx", logoCx, h - if (story) 140f else 88f, brandPaint)
        canvas.drawText("Descárgala en Google Play", logoCx, h - if (story) 96f else 52f, playPaint)
        return bitmap
    }

    /** Fecha valor de la tasa dibujada. No usa la fecha de hoy si la tasa es de otro día. */
    fun dateLine(valueDate: String?): String =
        BcvCalendar.valueDate(valueDate)?.let { BcvCalendar.vigenteDesde(it) }
            ?: "Vigente desde: —"
}
