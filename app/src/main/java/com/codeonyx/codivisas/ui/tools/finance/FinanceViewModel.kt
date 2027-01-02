package com.codeonyx.codivisas.ui.tools.finance

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codeonyx.codivisas.data.local.FinanceRepository
import com.codeonyx.codivisas.worker.WorkScheduler
import com.codeonyx.codivisas.domain.Debt
import com.codeonyx.codivisas.domain.Movement
import com.codeonyx.codivisas.domain.SavingsGoal
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class FinanceViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = FinanceRepository(app)

    val debts: StateFlow<List<Debt>> = repo.debts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val goals: StateFlow<List<SavingsGoal>> = repo.goals.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun newId(): String = UUID.randomUUID().toString()

    fun saveDebt(debt: Debt, onFirstDebt: (() -> Unit)? = null) = viewModelScope.launch {
        val wasEmpty = repo.debts.first().isEmpty()
        val safe = com.codeonyx.codivisas.domain.FinancePlanner.sanitizeDebt(debt).copy(
            amount = com.codeonyx.codivisas.domain.VeNumber.clampAmount(debt.amount)
        )
        repo.updateDebts { list -> if (list.any { it.id == safe.id }) list.map { if (it.id == safe.id) safe else it } else list + safe }
        WorkScheduler.rescheduleDebtReminders(getApplication())
        if (wasEmpty) onFirstDebt?.invoke()
    }

    fun deleteDebt(id: String) = viewModelScope.launch {
        repo.updateDebts { l -> l.filterNot { it.id == id } }
        WorkScheduler.rescheduleDebtReminders(getApplication())
    }

    fun addPayment(id: String, amount: Double, note: String) = viewModelScope.launch {
        val safeAmount = com.codeonyx.codivisas.domain.VeNumber.clampAmount(amount)
        val safeNote = com.codeonyx.codivisas.domain.VeNumber.clampDescription(note)
        repo.updateDebts { l -> l.map { if (it.id == id) it.copy(payments = it.payments + Movement(newId(), LocalDate.now().toEpochDay(), safeAmount, safeNote)) else it } }
    }

    fun setDebtFlags(id: String, paid: Boolean? = null, archived: Boolean? = null) = viewModelScope.launch {
        repo.updateDebts { l -> l.map { if (it.id == id) it.copy(markedPaid = paid ?: it.markedPaid, archived = archived ?: it.archived) else it } }
    }

    fun saveGoal(goal: SavingsGoal) = viewModelScope.launch {
        val safe = com.codeonyx.codivisas.domain.FinancePlanner.sanitizeGoal(goal).copy(
            target = com.codeonyx.codivisas.domain.VeNumber.clampAmount(goal.target)
        )
        repo.updateGoals { list -> if (list.any { it.id == safe.id }) list.map { if (it.id == safe.id) safe else it } else list + safe }
    }

    fun deleteGoal(id: String) = viewModelScope.launch { repo.updateGoals { l -> l.filterNot { it.id == id } } }

    /** [amount] positivo = depósito, negativo = retiro. */
    fun addMovement(id: String, amount: Double, note: String) = viewModelScope.launch {
        val safeNote = com.codeonyx.codivisas.domain.VeNumber.clampDescription(note)
        val safeAmount = if (amount.isFinite()) amount.coerceIn(-com.codeonyx.codivisas.domain.VeNumber.MAX_AMOUNT, com.codeonyx.codivisas.domain.VeNumber.MAX_AMOUNT) else 0.0
        repo.updateGoals { l -> l.map { if (it.id == id) it.copy(movements = it.movements + Movement(newId(), LocalDate.now().toEpochDay(), safeAmount, safeNote)) else it } }
    }
}
