package com.codeonyx.codivisas.ui.theme

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.domain.AppPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PaletteManagerRestartTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aliasChangesAlwaysUseDontKillApp() {
        assertEquals(PackageManager.DONT_KILL_APP, PaletteManager.COMPONENT_CHANGE_FLAGS)
    }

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
    fun prepareKeepsOldAliasUntilBackgroundApply() {
        PaletteManager.applyLauncherIcon(context, AppPalette.AZUL)
        PaletteStore.write(context, AppPalette.ESMERALDA)
        PaletteManager.prepareLauncherIcon(context, AppPalette.ESMERALDA)
        assertTrue(PaletteManager.isAliasEnabled(context, AppPalette.ESMERALDA))
        assertTrue(
            "El alias de la tarea actual sigue habilitado hasta salir de la app",
            PaletteManager.isAliasEnabled(context, AppPalette.AZUL)
        )
        PaletteManager.applyLauncherIconWhenBackgrounded(context)
        assertTrue(PaletteManager.isAliasEnabled(context, AppPalette.ESMERALDA))
        assertFalse(PaletteManager.isAliasEnabled(context, AppPalette.AZUL))
    }

    @Test
    fun syncDoesNotDisableTheAliasThatOpenedTheTask() {
        PaletteManager.applyLauncherIcon(context, AppPalette.AZUL)
        val intent = Intent().setComponent(PaletteManager.aliasComponent(context, AppPalette.AZUL))
        val activity = Robolectric.buildActivity(Activity::class.java, intent).setup().get()
        PaletteStore.write(activity, AppPalette.ONIX)
        PaletteManager.sync(activity, AppPalette.ONIX)
        assertTrue(PaletteManager.isAliasEnabled(activity, AppPalette.ONIX))
        assertTrue(
            "Apagar el alias con el que se abrió la tarea la destruye en HyperOS",
            PaletteManager.isAliasEnabled(activity, AppPalette.AZUL)
        )
        assertTrue(PaletteManager.launchedFromOtherAlias(activity, AppPalette.ONIX))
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
