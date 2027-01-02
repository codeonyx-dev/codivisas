package com.codeonyx.codivisas.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import com.codeonyx.codivisas.data.local.PreferencesRepository
import com.codeonyx.codivisas.data.repository.FxRepository
import com.codeonyx.codivisas.notification.NotificationHelper
import com.codeonyx.codivisas.widget.Widgets
import kotlinx.coroutines.flow.first

/** Trabajo periódico unificado: refresca tasas, avisa si cambió y actualiza widgets. */
class RateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = RateSync.run(applicationContext)
}

object RateSync {
    suspend fun run(context: Context): Result {
        val preferencesRepository = PreferencesRepository(context)
        val repository = FxRepository(preferencesRepository)
        val prefs = preferencesRepository.preferences.first()

        return repository.refreshDashboard(forceNetwork = true).fold(
            onSuccess = { dashboard ->
                if (dashboard.isFromCache) {
                    Widgets.updateAll(context)
                    return@fold Result.retry()
                }
                maybeNotifyNewBcvRate(context, preferencesRepository, prefs, dashboard)
                if (prefs.notificationIntervalHours > 0) {
                    val current = mapOf(
                        com.codeonyx.codivisas.domain.NotifySource.BCV_USD to dashboard.bcvRates["USD"]?.rateToVes,
                        com.codeonyx.codivisas.domain.NotifySource.BCV_EUR to dashboard.bcvRates["EUR"]?.rateToVes,
                        com.codeonyx.codivisas.domain.NotifySource.USDT to dashboard.binanceUsdtVes
                    )
                    val enabled = buildSet {
                        if (prefs.notifyBcvUsd) add(com.codeonyx.codivisas.domain.NotifySource.BCV_USD)
                        if (prefs.notifyBcvEur) add(com.codeonyx.codivisas.domain.NotifySource.BCV_EUR)
                        if (prefs.notifyUsdt) add(com.codeonyx.codivisas.domain.NotifySource.USDT)
                    }
                    val quiet = com.codeonyx.codivisas.domain.RateNotifier.isQuietHour(
                        java.time.LocalTime.now().hour, prefs.quietHoursEnabled, prefs.quietStartHour, prefs.quietEndHour
                    )
                    val decision = com.codeonyx.codivisas.domain.RateNotifier.decide(
                        current, preferencesRepository.notifyBaselines(), enabled, prefs.alertThresholdPercent, quiet
                    )
                    preferencesRepository.setNotifyBaselines(decision.baselines)
                    NotificationHelper.showRateNotifications(context, decision.notifications)
                }
                Widgets.updateAll(context)
                Result.success()
            },
            onFailure = { Result.retry() }
        )
    }

    private suspend fun maybeNotifyNewBcvRate(
        context: Context,
        preferencesRepository: PreferencesRepository,
        prefs: com.codeonyx.codivisas.data.local.UserPreferences,
        dashboard: com.codeonyx.codivisas.data.model.FxDashboard
    ) {
        val today = com.codeonyx.codivisas.domain.BcvCalendar.today()
        val upcoming = com.codeonyx.codivisas.domain.NewRateAlert.upcomingFrom(
            nextDate = dashboard.nextBcvUsd?.date ?: dashboard.nextBcvRates["USD"]?.updatedAt
                ?: dashboard.nextBcvRates["EUR"]?.updatedAt,
            nextUsd = dashboard.nextBcvUsd?.rate ?: dashboard.nextBcvRates["USD"]?.rateToVes,
            nextEur = dashboard.nextBcvRates["EUR"]?.rateToVes,
            today = today
        )
        val decision = com.codeonyx.codivisas.domain.NewRateAlert.decide(
            upcoming = upcoming,
            currentUsd = dashboard.bcvRates["USD"]?.exactRate(),
            currentEur = dashboard.bcvRates["EUR"]?.exactRate(),
            lastNotifiedUsdDate = prefs.lastNotifiedNewUsdDate,
            lastNotifiedEurDate = prefs.lastNotifiedNewEurDate,
            notifyUsd = prefs.notifyNewBcvRate,
            notifyEur = prefs.notifyNewBcvEur
        )
        if (decision.notifiedUsdDate != prefs.lastNotifiedNewUsdDate ||
            decision.notifiedEurDate != prefs.lastNotifiedNewEurDate
        ) {
            preferencesRepository.setLastNotifiedNewRate(decision.notifiedUsdDate, decision.notifiedEurDate)
        }
        NotificationHelper.showNewRateNotices(context, decision.notices)
    }
}
