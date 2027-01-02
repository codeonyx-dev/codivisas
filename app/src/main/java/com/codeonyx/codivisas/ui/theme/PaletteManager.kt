package com.codeonyx.codivisas.ui.theme

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.AppPalette

/** Aplica la paleta fuera de Compose: ícono del launcher (activity-alias) y tema del splash. */
object PaletteManager {

    /** Siempre DONT_KILL_APP: cambiar un alias no debe matar el proceso. */
    const val COMPONENT_CHANGE_FLAGS = PackageManager.DONT_KILL_APP

    fun aliasComponent(context: Context, p: AppPalette) =
        ComponentName(context.packageName, "${context.packageName}.${p.launcherAlias}")

    /**
     * Habilita el alias nuevo sin desactivar todavía el que está en uso.
     * Desactivar el alias con el que se abrió la tarea elimina esa tarea.
     */
    fun enableLauncherIcon(context: Context, palette: AppPalette) {
        val pm = context.packageManager
        runCatching {
            pm.setComponentEnabledSetting(
                aliasComponent(context, palette),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                COMPONENT_CHANGE_FLAGS
            )
        }
    }

    /** Desactiva los alias que no corresponden a [palette]. Solo cuando la tarea ya no depende de ellos. */
    fun disableOtherLauncherIcons(context: Context, palette: AppPalette) {
        val pm = context.packageManager
        runCatching {
            AppPalette.entries.filter { it != palette }.forEach {
                pm.setComponentEnabledSetting(
                    aliasComponent(context, it),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    COMPONENT_CHANGE_FLAGS
                )
            }
        }
    }

    /** Habilita solo el alias de la paleta elegida. Habilita primero el nuevo para no quedar sin ícono. */
    fun applyLauncherIcon(context: Context, palette: AppPalette) {
        enableLauncherIcon(context, palette)
        disableOtherLauncherIcons(context, palette)
    }

    /**
     * Deja listo el ícono nuevo sin tocar la tarea actual.
     * El alias viejo se apaga al pasar a segundo plano, con DONT_KILL_APP.
     */
    fun prepareLauncherIcon(context: Context, palette: AppPalette) {
        enableLauncherIcon(context, palette)
    }

    /** Aplica el ícono guardado cuando la app ya no está en primer plano. */
    fun applyLauncherIconWhenBackgrounded(context: Context) {
        applyLauncherIcon(context, PaletteStore.read(context))
    }

    fun isAliasEnabled(context: Context, palette: AppPalette): Boolean = runCatching {
        when (context.packageManager.getComponentEnabledSetting(aliasComponent(context, palette))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> palette == AppPalette.DEFAULT
            else -> false
        }
    }.getOrDefault(false)

    fun currentLauncherPalette(context: Context): AppPalette? = runCatching {
        AppPalette.entries.firstOrNull { isAliasEnabled(context, it) }
    }.getOrNull()

    fun iconNeedsUpdate(context: Context, palette: AppPalette): Boolean =
        AppPalette.entries.any { candidate ->
            val enabled = isAliasEnabled(context, candidate)
            if (candidate == palette) !enabled else enabled
        }

    fun launchedFromOtherAlias(activity: Activity, palette: AppPalette): Boolean {
        val launched = activity.intent?.component ?: return false
        val launchedAlias = AppPalette.entries.any { aliasComponent(activity, it) == launched }
        return launchedAlias && launched != aliasComponent(activity, palette)
    }

    fun splashTheme(p: AppPalette): Int = when (p) {
        AppPalette.AZUL -> R.style.Theme_Codivisas_Splash_Azul
        AppPalette.ONIX -> R.style.Theme_Codivisas_Splash_Onix
        AppPalette.MORADO -> R.style.Theme_Codivisas_Splash_Morado
        AppPalette.ESMERALDA -> R.style.Theme_Codivisas_Splash_Esmeralda
    }

    fun logoForeground(p: AppPalette): Int = when (p) {
        AppPalette.AZUL -> R.drawable.ic_launcher_foreground_azul
        AppPalette.ONIX -> R.drawable.ic_launcher_foreground_onix
        AppPalette.MORADO -> R.drawable.ic_launcher_foreground_morado
        AppPalette.ESMERALDA -> R.drawable.ic_launcher_foreground_esmeralda
    }

    fun applySplash(activity: Activity, palette: AppPalette) {
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching { activity.splashScreen.setSplashScreenTheme(splashTheme(palette)) }
        }
    }

    /**
     * Sincroniza splash e ícono. Si la tarea se abrió por el alias viejo, solo habilita el nuevo:
     * apagar el alias de la tarea actual la destruye en HyperOS/Android 15.
     */
    fun sync(activity: Activity, palette: AppPalette) {
        applySplash(activity, palette)
        if (!iconNeedsUpdate(activity, palette)) {
            disableOtherLauncherIcons(activity, palette)
            return
        }
        enableLauncherIcon(activity, palette)
        if (!launchedFromOtherAlias(activity, palette)) {
            disableOtherLauncherIcons(activity, palette)
        }
    }
}
