package com.codeonyx.codivisas.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.domain.AppPalette
import com.codeonyx.codivisas.ui.theme.PaletteManager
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReceiptLogoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun receiptUsesRealCodivisasLogoForEveryPalette() {
        val dir = File("/opt/cursor/artifacts/receipts")
        dir.mkdirs()
        val data = ReceiptData(
            currencyCode = "USD",
            rateToVes = 950.77,
            foreignAmount = 1.0,
            vesAmount = 950.77,
            updatedAt = "2027-01-02"
        )
        for (palette in AppPalette.entries) {
            PaletteStore.write(context, palette)
            assertEquals(
                "logo de ${palette.name}",
                PaletteManager.logoForeground(palette),
                when (palette) {
                    AppPalette.AZUL -> com.codeonyx.codivisas.R.drawable.ic_launcher_foreground_azul
                    AppPalette.ONIX -> com.codeonyx.codivisas.R.drawable.ic_launcher_foreground_onix
                    AppPalette.MORADO -> com.codeonyx.codivisas.R.drawable.ic_launcher_foreground_morado
                    AppPalette.ESMERALDA -> com.codeonyx.codivisas.R.drawable.ic_launcher_foreground_esmeralda
                }
            )
            val bitmap = ReceiptShareHelper.drawReceiptBitmap(context, data)
            val out = File(dir, "comprobante_${palette.name.lowercase()}.png")
            FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue("PNG vacío ${palette.name}", out.length() > 2_000)

            val density = context.resources.displayMetrics.density
            val cx = (50f * density).toInt()
            val cy = (52f * density).toInt()
            val radius = (18f * density).toInt()
            var white = 0
            var sampled = 0
            for (y in (cy - radius)..(cy + radius)) {
                for (x in (cx - radius)..(cx + radius)) {
                    val pixel = bitmap.getPixel(x, y)
                    sampled++
                    if (Color.red(pixel) > 230 && Color.green(pixel) > 230 && Color.blue(pixel) > 230) {
                        white++
                    }
                }
            }
            assertTrue(
                "El logo de ${palette.name} no muestra la C blanca de Codivisas (blancos=$white de $sampled)",
                white > 20
            )
            bitmap.recycle()
        }
    }
}
