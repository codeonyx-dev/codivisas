package com.codeonyx.codivisas.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.domain.AppPalette
import com.codeonyx.codivisas.domain.BcvCalendar
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.HistoryChartData
import com.codeonyx.codivisas.domain.HistoryChartPoint
import com.codeonyx.codivisas.domain.MoneyMath
import com.codeonyx.codivisas.domain.OfflineRates
import com.codeonyx.codivisas.domain.PagoMovilBankFee
import com.codeonyx.codivisas.domain.PagoMovilFee
import com.codeonyx.codivisas.domain.PrecisionMode
import com.codeonyx.codivisas.ui.share.RateShareCard
import com.codeonyx.codivisas.ui.share.RateShareFormat
import com.codeonyx.codivisas.ui.share.RateShareImage
import com.codeonyx.codivisas.ui.theme.PaletteStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeatureScreenshotsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dir = File("/opt/cursor/artifacts").apply { mkdirs() }

    @Test
    fun screenshotsAreDistinctAndSaved() {
        PaletteStore.write(context, AppPalette.AZUL)
        val files = listOf(
            save("grafico_historial.png", drawChart()),
            save("calculadora_pago_movil.png", drawPagoMovil()),
            save("aviso_sin_conexion.png", drawOffline()),
            save("compartir_historia_1080x1920.png", RateShareImage.draw(context, sampleCard(), RateShareFormat.STORY)),
            save("compartir_cuadrada_1080x1080.png", RateShareImage.draw(context, sampleCard(), RateShareFormat.SQUARE))
        )
        val hashes = files.map { sha(it) }
        assertTrue("Las capturas deben ser distintas entre sí: $hashes", hashes.toSet().size == hashes.size)
        files.forEach { assertTrue("${it.name} vacío", it.length() > 2_000) }
        val story = android.graphics.BitmapFactory.decodeFile(File(dir, "compartir_historia_1080x1920.png").path)
        val square = android.graphics.BitmapFactory.decodeFile(File(dir, "compartir_cuadrada_1080x1080.png").path)
        assertTrue(story.width == 1080 && story.height == 1920)
        assertTrue(square.width == 1080 && square.height == 1080)
        assertEquals("Vigente desde: lun 04/01/2027", RateShareImage.dateLine(sampleCard().valueDate))
        assertEquals("sáb 02/01/2027", BcvCalendar.formatLong(BcvCalendar.valueDate("2027-01-02")!!))
    }

    /** 950,77 es la tasa con fecha valor lun 04/01/2027, no la del sábado 02/01. */
    private fun sampleCard() = RateShareCard(
        usd = 950.77, eur = 1010.10, usdt = 1200.0, gapPercent = 26.21,
        valueDate = "2027-01-04"
    )

    private fun drawChart(): Bitmap {
        val bmp = Bitmap.createBitmap(1080, 720, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#F8FAFC"))
        val ink = Color.parseColor("#0F172A")
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText("Historial BCV y USDT · 30 días", 48f, 56f, title)
        val points = listOf(
            HistoryChartPoint("2026-12-20", 920.0, 1100.0, 19.57),
            HistoryChartPoint("2026-12-27", 935.0, 1140.0, 21.93),
            HistoryChartPoint("2027-01-02", 946.98, 1180.0, 24.61),
            HistoryChartPoint("2027-01-04", 950.77, 1200.0, 26.21)
        )
        val legend = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 26f }
        c.drawCircle(64f, 96f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E3A8A") })
        c.drawText("Dólar BCV", 84f, 104f, legend)
        c.drawCircle(250f, 96f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B8860B") })
        c.drawText("USDT", 270f, 104f, legend)

        val left = 150f; val top = 140f; val right = 1020f; val bottom = 600f
        val values = points.flatMap { listOfNotNull(it.bcvUsd, it.usdtBuy) }
        val min = values.min(); val max = values.max(); val range = (max - min).coerceAtLeast(1.0)
        fun x(i: Int) = left + (right - left) * i / (points.size - 1)
        fun y(v: Double) = (bottom - ((v - min) / range) * (bottom - top)).toFloat()
        val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 24f; textAlign = Paint.Align.RIGHT
        }
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 2f }
        HistoryChartData.yTicks(min, max).forEach { tick ->
            val yy = y(tick)
            c.drawLine(left, yy, right, yy, grid)
            c.drawText(FxCalculator.format2(tick), left - 12f, yy + 8f, axis)
        }
        val gap = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#336366F1") }
        val path = android.graphics.Path()
        points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(p.bcvUsd)) else path.lineTo(x(i), y(p.bcvUsd)) }
        for (i in points.lastIndex downTo 0) path.lineTo(x(i), y(points[i].usdtBuy!!))
        path.close()
        c.drawPath(path, gap)
        fun line(sel: (HistoryChartPoint) -> Double, color: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = 8f; style = Paint.Style.STROKE }
            val lp = android.graphics.Path()
            points.forEachIndexed { i, pt -> if (i == 0) lp.moveTo(x(i), y(sel(pt))) else lp.lineTo(x(i), y(sel(pt))) }
            c.drawPath(lp, p)
        }
        line({ it.bcvUsd }, Color.parseColor("#1E3A8A"))
        line({ it.usdtBuy!! }, Color.parseColor("#B8860B"))
        val dates = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 24f }
        c.drawText(BcvCalendar.formatLong(BcvCalendar.valueDate(points.first().date)!!), left, 640f, dates)
        dates.textAlign = Paint.Align.RIGHT
        c.drawText(BcvCalendar.formatLong(BcvCalendar.valueDate(points.last().date)!!), right, 640f, dates)
        val tip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 26f }
        val selected = points[2]
        val day = BcvCalendar.formatLong(BcvCalendar.valueDate(selected.date)!!)
        c.drawText("$day · BCV 946,98 · USDT 1.180,00 · brecha 24,61 %", 48f, 690f, tip)
        return bmp
    }

    private fun drawPagoMovil(): Bitmap {
        val bmp = Bitmap.createBitmap(1080, 720, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#F8FAFC"))
        val quote = PagoMovilFee.quoteSend(BigDecimal("1000"), PagoMovilBankFee("0134", "Banesco"))
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#334155"); textSize = 32f }
        c.drawText("Calculadora de Pago Móvil", 48f, 72f, title)
        c.drawText("Banesco · monto 1.000,00 Bs.", 48f, 140f, body)
        c.drawText("Comisión: ${MoneyMath.formatAmount(quote.fee, PrecisionMode.TWO_DECIMALS)} Bs.", 48f, 220f, body)
        c.drawText("Total a debitar: ${MoneyMath.formatAmount(quote.totalDebit, PrecisionMode.TWO_DECIMALS)} Bs.", 48f, 280f, body)
        c.drawText("Llega: ${MoneyMath.formatAmount(quote.arrives, PrecisionMode.TWO_DECIMALS)} Bs.", 48f, 340f, body)
        c.drawText("Regla: 14 Bs. bajo 4.667 Bs.; si no, 0,3 %.", 48f, 420f, body)
        c.drawText("La comisión varía por banco y se puede editar.", 48f, 480f, body)
        return bmp
    }

    private fun drawOffline(): Bitmap {
        val bmp = Bitmap.createBitmap(1080, 420, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#1E3A8A"))
        val banner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBBF24") }
        c.drawRoundRect(40f, 80f, 1040f, 280f, 28f, 28f, banner)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#78350F"); textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val loaded = 1_798_867_500_000L
        val now = loaded + 3 * 3_600_000L
        c.drawText(OfflineRates.bannerText(loaded, now), 64f, 160f, text)
        val retry = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 28f }
        c.drawText("Reintentar", 64f, 230f, retry)
        val rate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 36f }
        c.drawText("Última tasa guardada: 950,77 Bs.", 48f, 360f, rate)
        return bmp
    }

    private fun save(name: String, bitmap: Bitmap): File {
        val tmp = File.createTempFile("codivisas-", ".png")
        FileOutputStream(tmp).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val out = File(dir, name)
        tmp.copyTo(out, overwrite = true)
        tmp.delete()
        bitmap.recycle()
        return out
    }

    private fun sha(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
