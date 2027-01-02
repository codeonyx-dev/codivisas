package com.codeonyx.codivisas.ui.theme

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.AppPalette

/** Aplica la paleta fuera de Compose: ícono del launcher (activity-alias) y tema del splash. */
object PaletteManager {

    fun aliasComponent(context: Context, p: AppPalette) =
        ComponentName(context.packageName, "${context.packageName}.${p.launcherAlias}")

    /**
     * Habilita el alias nuevo sin desactivar todavía el que está en uso.
     * Desactivar el alias con el que se abrió la tarea hace que Android mate el proceso.
     */
    fun enableLauncherIcon(context: Context, palette: AppPalette) {
        val pm = context.packageManager
        runCatching {
            pm.setComponentEnabledSetting(
                aliasComponent(context, palette),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    /** Desactiva los alias que no corresponden a [palette]. Llamar cuando la tarea ya no depende de ellos. */
    fun disableOtherLauncherIcons(context: Context, palette: AppPalette) {
        val pm = context.packageManager
        runCatching {
            AppPalette.entries.filter { it != palette }.forEach {
                pm.setComponentEnabledSetting(
                    aliasComponent(context, it),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    /** Habilita solo el alias de la paleta elegida (DONT_KILL_APP). Habilita primero el nuevo para no quedar sin ícono. */
    fun applyLauncherIcon(context: Context, palette: AppPalette) {
        enableLauncherIcon(context, palette)
        disableOtherLauncherIcons(context, palette)
    }

    fun isAliasEnabled(context: Context, palette: AppPalette): Boolean = runCatching {
        when (context.packageManager.getComponentEnabledSetting(aliasComponent(context, palette))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> palette == AppPalette.DEFAULT
            else -> false
        }
    }.getOrDefault(false)

    /** Alias habilitado actualmente según PackageManager (o null si no se puede leer). */
    fun currentLauncherPalette(context: Context): AppPalette? = runCatching {
        AppPalette.entries.firstOrNull { isAliasEnabled(context, it) }
    }.getOrNull()

    fun iconNeedsUpdate(context: Context, palette: AppPalette): Boolean =
        AppPalette.entries.any { candidate ->
            val enabled = isAliasEnabled(context, candidate)
            if (candidate == palette) !enabled else enabled
        }

    /**
     * Cambia el ícono de forma controlada: avisa, habilita el alias nuevo, reabre la app
     * por ese alias y deja que el nuevo arranque desactive los demás.
     */
    fun restartToApplyLauncherIcon(activity: Activity, palette: AppPalette) {
        enableLauncherIcon(activity, palette)
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = aliasComponent(activity, palette)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        activity.startActivity(intent)
        activity.finishAffinity()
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

    /** Android 13+: el sistema recuerda el tema del splash para los próximos arranques. */
    fun applySplash(activity: Activity, palette: AppPalette) {
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching { activity.splashScreen.setSplashScreenTheme(splashTheme(palette)) }
        }
    }

    /**
     * Sincroniza ícono y splash si no coinciden con la paleta guardada.
     * Si esta tarea se abrió por un alias que habría que desactivar, reinicia por el alias nuevo.
     */
    fun sync(activity: Activity, palette: AppPalette) {
        applySplash(activity, palette)
        if (!iconNeedsUpdate(activity, palette)) {
            disableOtherLauncherIcons(activity, palette)
            return
        }
        enableLauncherIcon(activity, palette)
        val launched = activity.intent?.component
        val launchedAlias = launched != null && AppPalette.entries.any { aliasComponent(activity, it) == launched }
        if (launchedAlias && launched != aliasComponent(activity, palette)) {
            restartToApplyLauncherIcon(activity, palette)
            return
        }
        disableOtherLauncherIcons(activity, palette)
    }
}
