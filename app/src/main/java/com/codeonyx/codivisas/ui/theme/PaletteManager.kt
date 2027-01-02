package com.codeonyx.codivisas.ui.theme

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.AppPalette

/** Aplica la paleta fuera de Compose: ícono del launcher (activity-alias) y tema del splash. */
object PaletteManager {

    private const val RELAUNCH_REQUEST = 71_042
    private const val RELAUNCH_DELAY_MS = 350L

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

    fun launcherRestartIntent(context: Context, palette: AppPalette): Intent =
        Intent.makeRestartActivityTask(aliasComponent(context, palette)).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

    /**
     * Programa la reapertura por el alias nuevo ANTES de que el proceso pueda morir
     * al desactivar el alias viejo. AlarmManager sobrevive al kill en HyperOS/MIUI y Android 15.
     */
    fun scheduleLauncherRelaunch(context: Context, palette: AppPalette) {
        val app = context.applicationContext
        val pending = PendingIntent.getActivity(
            app,
            RELAUNCH_REQUEST,
            launcherRestartIntent(app, palette),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerElapsed = SystemClock.elapsedRealtime() + RELAUNCH_DELAY_MS
        val triggerRtc = System.currentTimeMillis() + RELAUNCH_DELAY_MS
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerElapsed, pending)
            } else {
                alarm.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerElapsed, pending)
            }
        } catch (_: Exception) {
            runCatching { alarm.set(AlarmManager.RTC_WAKEUP, triggerRtc, pending) }
        }
    }

    fun cancelScheduledRelaunch(context: Context) {
        val app = context.applicationContext
        val alarm = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        AppPalette.entries.forEach { palette ->
            val pending = PendingIntent.getActivity(
                app,
                RELAUNCH_REQUEST,
                launcherRestartIntent(app, palette),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return@forEach
            runCatching { alarm.cancel(pending) }
            runCatching { pending.cancel() }
        }
    }

    /**
     * Cambia el ícono de forma controlada: habilita el alias nuevo, programa el relanzamiento,
     * intenta abrir ya el alias nuevo y cierra la tarea. El arranque siguiente desactiva los demás.
     * Nunca desactiva el alias viejo antes de tener el nuevo habilitado.
     */
    fun restartToApplyLauncherIcon(activity: Activity, palette: AppPalette) {
        enableLauncherIcon(activity, palette)
        scheduleLauncherRelaunch(activity, palette)
        runCatching { activity.startActivity(launcherRestartIntent(activity, palette)) }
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
        cancelScheduledRelaunch(activity)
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
