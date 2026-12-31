package com.codeonyx.bcvaqui.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.codeonyx.bcvaqui.data.local.FinanceRepository
import com.codeonyx.bcvaqui.data.local.PreferencesRepository
import com.codeonyx.bcvaqui.domain.FinancePlanner
import com.codeonyx.bcvaqui.notification.NotificationHelper
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** Recordatorio diario de deudas, independiente del sync de tasas. */
class DebtReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = PreferencesRepository(applicationContext).preferences.first()
        if (!prefs.debtReminders) return Result.success()
        val repo = FinanceRepository(applicationContext)
        val today = LocalDate.now()
        val due = FinancePlanner.debtsToRemind(repo.debts.first(), today)
        if (due.isEmpty()) {
            WorkScheduler.rescheduleDebtReminders(applicationContext)
            return Result.success()
        }
        if (!repo.claimReminderDay(today.toEpochDay())) return Result.success()
        val overdue = due.count { it.second.overdue }
        val title = if (overdue > 0) "Tienes $overdue pago(s) vencido(s)" else "Pagos próximos"
        val body = due.take(4).joinToString("\n") { (d, s) ->
            val who = if (d.iOwe) "Pagar a ${d.person}" else "Cobrar a ${d.person}"
            val cur = if (d.currency == com.codeonyx.bcvaqui.domain.Money.USD) "$" else "Bs"
            val whenTxt = when {
                s.daysToNext!! < 0 -> "vencido hace ${-s.daysToNext} d"
                s.daysToNext == 0L -> "hoy"
                else -> "en ${s.daysToNext} d"
            }
            "$who: $cur ${com.codeonyx.bcvaqui.domain.FxCalculator.format2(s.nextAmount)} ($whenTxt)"
        }
        NotificationHelper.showDebtReminder(applicationContext, title, body)
        return Result.success()
    }
}