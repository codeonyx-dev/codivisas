package com.codeonyx.codivisas.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.codeonyx.codivisas.data.local.ThemeModes
import com.codeonyx.codivisas.data.local.UserPreferences
import com.codeonyx.codivisas.domain.AppPalette
import com.codeonyx.codivisas.ui.theme.PaletteManager

/** Colores del widget según la paleta y el tema elegidos en la app. */
data class WidgetColors(
    val dark: Boolean,
    val background: Int,
    val backgroundRes: Int,
    val text: Int,
    val muted: Int,
    val positive: Int,
    val negative: Int,
    val logo: Int
)

object WidgetTheme {

    fun isDark(context: Context, themeMode: String): Boolean = when (themeMode) {
        ThemeModes.LIGHT -> false
        ThemeModes.DARK -> true
        else -> {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            night == Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun colors(context: Context, prefs: UserPreferences): WidgetColors {
        val palette = AppPalette.from(prefs.palette)
        val dark = isDark(context, prefs.themeMode)
        val background = if (dark) palette.darkSurface else palette.container
        val text = if (dark) 0xFFF8FAFC else palette.primaryDark
        val muted = if (dark) 0xFFD1D5DB else 0xFF334155
        return WidgetColors(
            dark = dark,
            background = background.toInt(),
            backgroundRes = backgroundRes(palette, dark),
            text = text.toInt(),
            muted = muted.toInt(),
            positive = if (dark) 0xFF86EFAC.toInt() else 0xFF14532D.toInt(),
            negative = if (dark) 0xFFFCA5A5.toInt() else 0xFF991B1B.toInt(),
            logo = PaletteManager.logoForeground(palette)
        )
    }

    fun backgroundRes(palette: AppPalette, dark: Boolean): Int = when (palette) {
        AppPalette.AZUL -> if (dark) com.codeonyx.codivisas.R.drawable.widget_bg_azul_dark else com.codeonyx.codivisas.R.drawable.widget_bg_azul_light
        AppPalette.ONIX -> if (dark) com.codeonyx.codivisas.R.drawable.widget_bg_onix_dark else com.codeonyx.codivisas.R.drawable.widget_bg_onix_light
        AppPalette.MORADO -> if (dark) com.codeonyx.codivisas.R.drawable.widget_bg_morado_dark else com.codeonyx.codivisas.R.drawable.widget_bg_morado_light
        AppPalette.ESMERALDA -> if (dark) com.codeonyx.codivisas.R.drawable.widget_bg_esmeralda_dark else com.codeonyx.codivisas.R.drawable.widget_bg_esmeralda_light
    }

    fun backgroundBitmap(colors: WidgetColors, width: Int = 480, height: Int = 240): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.background }
        val radius = 48f
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, paint)
        return bmp
    }
}
