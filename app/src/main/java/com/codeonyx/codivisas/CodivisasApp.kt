package com.codeonyx.codivisas

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.codeonyx.codivisas.data.api.NetworkModule
import com.codeonyx.codivisas.ui.theme.PaletteManager
import com.codeonyx.codivisas.worker.WorkScheduler

class CodivisasApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkModule.init(this)
        createNotificationChannels()
        WorkScheduler.scheduleAllBackgroundWork(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                // El alias viejo se apaga al salir: desactivarlo en primer plano destruye la tarea.
                PaletteManager.applyLauncherIconWhenBackgrounded(this@CodivisasApp)
            }
        })
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RATE_CHANGES,
                getString(R.string.channel_rate_changes),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_NEW_BCV_RATE,
                getString(R.string.channel_new_bcv_rate),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.channel_new_bcv_rate_desc)
            }
        )
    }

    companion object {
        const val CHANNEL_RATE_CHANGES = "codivisas_rate_changes"
        const val CHANNEL_NEW_BCV_RATE = "codivisas_new_bcv_rate"
    }
}
