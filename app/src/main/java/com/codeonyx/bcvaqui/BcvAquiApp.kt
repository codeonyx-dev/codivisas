package com.codeonyx.bcvaqui

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.codeonyx.bcvaqui.data.api.NetworkModule
import com.codeonyx.bcvaqui.worker.WorkScheduler

class BcvAquiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkModule.init(this)
        createNotificationChannels()
        WorkScheduler.scheduleAllBackgroundWork(this)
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
    }

    companion object {
        const val CHANNEL_RATE_CHANGES = "rate_changes"
    }
}
