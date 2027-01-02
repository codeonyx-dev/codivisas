package com.codeonyx.codivisas.ui.theme

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.domain.AppPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PaletteManagerRestartTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun enableNewAliasBeforeDisablingTheOldOne() {
        PaletteManager.applyLauncherIcon(context, AppPalette.AZUL)
        PaletteManager.enableLauncherIcon(context, AppPalette.MORADO)
        assertTrue(PaletteManager.isAliasEnabled(context, AppPalette.MORADO))
        assertTrue(
            "Nunca deben quedar todos los alias apagados",
            AppPalette.entries.any { PaletteManager.isAliasEnabled(context, it) }
        )
        PaletteManager.disableOtherLauncherIcons(context, AppPalette.MORADO)
        assertTrue(PaletteManager.isAliasEnabled(context, AppPalette.MORADO))
        assertTrue(AppPalette.entries.filter { it != AppPalette.MORADO }.none { PaletteManager.isAliasEnabled(context, it) })
    }

    @Test
    fun restartIntentTargetsNewLauncherAlias() {
        val intent = PaletteManager.launcherRestartIntent(context, AppPalette.ESMERALDA)
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue(intent.categories!!.contains(Intent.CATEGORY_LAUNCHER))
        assertEquals(
            PaletteManager.aliasComponent(context, AppPalette.ESMERALDA),
            intent.component
        )
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    @Test
    fun schedulesRelaunchAlarmForNewAlias() {
        PaletteManager.scheduleLauncherRelaunch(context, AppPalette.ONIX)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val scheduled = shadowOf(alarm).scheduledAlarms
        assertTrue("Debe programar el relanzamiento", scheduled.isNotEmpty())
    }

    @Test
    fun defaultAzulAliasStaysEnabledOnFreshInstall() {
        val state = context.packageManager.getComponentEnabledSetting(
            PaletteManager.aliasComponent(context, AppPalette.AZUL)
        )
        assertTrue(
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        )
    }
}
