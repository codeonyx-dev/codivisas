package com.codeonyx.codivisas.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.data.local.ThemeModes
import com.codeonyx.codivisas.data.local.UserPreferences
import com.codeonyx.codivisas.domain.AppPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WidgetThemeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun everyPaletteMeetsContrastInLightAndDark() {
        for (palette in AppPalette.entries) {
            for (mode in listOf(ThemeModes.LIGHT, ThemeModes.DARK)) {
                val colors = WidgetTheme.colors(
                    context,
                    UserPreferences(palette = palette.name, themeMode = mode)
                )
                val bg = colors.background.toLong() and 0xFFFFFFFFL
                assertTrue(
                    "${palette.name} $mode text",
                    AppPalette.contrast(colors.text.toLong() and 0xFFFFFFFFL, bg) >= 4.5
                )
                assertTrue(
                    "${palette.name} $mode muted",
                    AppPalette.contrast(colors.muted.toLong() and 0xFFFFFFFFL, bg) >= 4.5
                )
                assertTrue(
                    "${palette.name} $mode positive",
                    AppPalette.contrast(colors.positive.toLong() and 0xFFFFFFFFL, bg) >= 4.5
                )
                assertTrue(
                    "${palette.name} $mode negative",
                    AppPalette.contrast(colors.negative.toLong() and 0xFFFFFFFFL, bg) >= 4.5
                )
            }
        }
    }

    @Test
    fun forcedLightIgnoresSystemAndUsesPaletteLogo() {
        val colors = WidgetTheme.colors(
            context,
            UserPreferences(palette = "MORADO", themeMode = ThemeModes.LIGHT)
        )
        assertEquals(false, colors.dark)
        assertEquals(
            com.codeonyx.codivisas.ui.theme.PaletteManager.logoForeground(AppPalette.MORADO),
            colors.logo
        )
    }
}
