package com.codeonyx.codivisas.widget

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.AppPalette
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WidgetColorContrastTest {

    private val base: Context = ApplicationProvider.getApplicationContext()

    @Test fun rateAndSpreadPairsMeetWcagAaInLightAndDark() {
        for (night in listOf(false, true)) {
            val ctx = themed(night)
            val rateBg = ctx.getColor(R.color.widget_rate_bg).toArgbLong()
            val spreadBg = ctx.getColor(R.color.widget_spread_bg).toArgbLong()
            val pill = blend(rateBg, 0xFFFFFFFF, alphaFromColor(ctx.getColor(R.color.widget_pill_bg)))
            val tile = blend(rateBg, 0xFFFFFFFF, alphaFromColor(ctx.getColor(R.color.widget_tile_bg)))

            assertContrast("rate text on bg", ctx.getColor(R.color.widget_rate_text), rateBg, ctx)
            assertContrast("rate label on bg", ctx.getColor(R.color.widget_rate_text_label), rateBg, ctx)
            assertContrast("rate mut on bg", ctx.getColor(R.color.widget_rate_text_mut), rateBg, ctx)
            assertContrast("rate text on pill", ctx.getColor(R.color.widget_rate_text), pill, ctx)
            assertContrast("rate text on tile", ctx.getColor(R.color.widget_rate_text), tile, ctx)

            assertContrast("spread text on bg", ctx.getColor(R.color.widget_spread_text), spreadBg, ctx)
            assertContrast("spread label on bg", ctx.getColor(R.color.widget_spread_text_label), spreadBg, ctx)
            assertContrast("spread mut on bg", ctx.getColor(R.color.widget_spread_text_mut), spreadBg, ctx)

            assertContrast("positive on rate", ctx.getColor(R.color.widget_positive), rateBg, ctx)
            assertContrast("negative on rate", ctx.getColor(R.color.widget_negative), rateBg, ctx)
            assertContrast("positive on spread", ctx.getColor(R.color.widget_positive), spreadBg, ctx)
            assertContrast("negative on spread", ctx.getColor(R.color.widget_negative), spreadBg, ctx)
        }
    }

    private fun assertContrast(name: String, foreground: Int, background: Long, ctx: Context) {
        val ratio = AppPalette.contrast(foreground.toArgbLong(), background)
        assertTrue("$name ratio=$ratio (night=${isNight(ctx)})", ratio >= 4.5)
    }

    private fun themed(night: Boolean): Context {
        val cfg = Configuration(base.resources.configuration)
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        return base.createConfigurationContext(cfg)
    }

    private fun isNight(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun Int.toArgbLong(): Long = this.toLong() and 0xFFFFFFFFL

    private fun alphaFromColor(argb: Int): Double = ((argb ushr 24) and 0xFF) / 255.0

    private fun blend(bg: Long, fg: Long, alpha: Double): Long {
        fun ch(bgCh: Long, fgCh: Long): Long {
            val v = fgCh * alpha + bgCh * (1 - alpha)
            return v.roundToInt().toLong().coerceIn(0, 255)
        }
        val br = (bg shr 16) and 0xFF
        val bb = bg and 0xFF
        val bgG = (bg shr 8) and 0xFF
        val fr = (fg shr 16) and 0xFF
        val fgG = (fg shr 8) and 0xFF
        val fb = fg and 0xFF
        return 0xFF000000L or (ch(br, fr) shl 16) or (ch(bgG, fgG) shl 8) or ch(bb, fb)
    }
}