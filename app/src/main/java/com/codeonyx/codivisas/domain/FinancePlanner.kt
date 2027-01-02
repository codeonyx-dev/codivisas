package com.codeonyx.codivisas.domain

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max

enum class Frequency(val label: String, val plural: String) {
    SEMANAL("Semanal", "semana"),
    QUINCENAL("Quincenal", "quincena"),
    MENSUAL("Mensual", "mes");

    fun advance(date: LocalDate, steps: Long): LocalDate = when (this) {
        SEMANAL -> date.plusWeeks(steps)
        QUINCENAL -> date.plusDays(15 * steps)
        MENSUAL -> date.plusMonths(steps)
    }

    /** Períodos completos (al menos 1) entre [from] y [to]. */
    fun periodsBetween(from: LocalDate, to: LocalDate): Int {
        if (!to.isAfter(from)) return 1
        val n = when (this) {
            SEMANAL -> ChronoUnit.DAYS.between(from, to) / 7.0
            QUINCENAL -> ChronoUnit.DAYS.between(from, to) / 15.0
            MENSUAL -> {
                val m = ChronoUnit.MONTHS.between(from, to)
                (if (from.plusMonths(m).isBefore(to)) m + 1 else m).toDouble()
            }
        }
        return max(1, ceil(n - 1e-9).toInt())
    }
}

enum class Money { USD, VES }

@Serializable
data class Movement(
    val id: String,
    val epochDay: Long,
    val amount: Double,
    val note: String = ""
)

@Serializable
data class Debt(
    val id: String,
    /** true = "Debo"; false = "Me deben". */
    val iOwe: Boolean,
    val person: String,
    val amount: Double,
    val currency: Money = Money.USD,
    val startEpochDay: Long,
    val dueEpochDay: Long? = null,
    val installments: Int = 0,
    val frequency: Frequency = Frequency.MENSUAL,
    val notes: String = "",
    val payments: List<Movement> = emptyList(),
    val archived: Boolean = false,
    val markedPaid: Boolean = false,
    val remindDaysBefore: Int = 1
)

@Serializable
data class SavingsGoal(
    val id: String,
    val name: String,
    val emoji: String = "🎯",
    val target: Double,
    val currency: Money = Money.USD,
    val createdEpochDay: Long,
    val targetEpochDay: Long,
    val frequency: Frequency = Frequency.MENSUAL,
    val movements: List<Movement> = emptyList(),
    /** Tasa BCV al crear la meta (para mostrar la erosión de metas en Bs). */
    val rateAtCreation: Double? = null
)

data class DebtStatus(
    val paid: Double,
    val remaining: Double,
    val progress: Float,
    val installmentAmount: Double?,
    val nextDue: LocalDate?,
    val nextAmount: Double,
    val overdue: Boolean,
    val daysToNext: Long?,
    val settled: Boolean
)

data class DebtTotals(
    val deboUsd: Double,
    val meDebenUsd: Double,
    val netUsd: Double,
    val netVes: Double?
)

data class GoalStatus(
    val saved: Double,
    val remaining: Double,
    val progress: Float,
    val requiredPerPeriod: Double,
    val periodsLeft: Int,
    val expectedByNow: Double,
    /** Positivo = atrasado esa cantidad; ≤0 = al día. */
    val behindBy: Double,
    val projectedDate: LocalDate?,
    val complete: Boolean
)

object FinancePlanner {
    fun installmentAmount(total: Double, count: Int): Double =
        if (count <= 0) FxCalculator.finiteOrZero(total)
        else MoneyMath.split(MoneyMath.of(FxCalculator.finiteOrZero(total)), count).toDouble()

    fun schedule(start: LocalDate, count: Int, frequency: Frequency): List<LocalDate> =
        (1..count.coerceAtLeast(0)).map { frequency.advance(start, it.toLong()) }

    fun sanitizeDebt(debt: Debt): Debt = debt.copy(
        person = VeNumber.clampDescription(debt.person),
        amount = sanitizeStoredAmount(debt.amount),
        notes = VeNumber.clampDescription(debt.notes),
        payments = debt.payments.map { it.copy(amount = sanitizeStoredAmount(it.amount), note = VeNumber.clampDescription(it.note)) },
        installments = debt.installments.coerceIn(0, 120)
    )

    fun sanitizeGoal(goal: SavingsGoal): SavingsGoal = goal.copy(
        name = VeNumber.clampDescription(goal.name),
        target = sanitizeStoredAmount(goal.target),
        movements = goal.movements.map { it.copy(amount = sanitizeStoredSigned(it.amount), note = VeNumber.clampDescription(it.note)) }
    )

    fun debtStatus(debt: Debt, today: LocalDate): DebtStatus {
        val safe = sanitizeDebt(debt)
        val paidBd = safe.payments.fold(java.math.BigDecimal.ZERO) { acc, p ->
            acc.add(MoneyMath.of(FxCalculator.finiteOrZero(p.amount)))
        }
        val paid = paidBd.toDouble()
        val remainingBd = MoneyMath.of(safe.amount).subtract(paidBd).max(java.math.BigDecimal.ZERO)
        val remaining = remainingBd.toDouble()
        val settled = safe.markedPaid || remaining <= 0.005
        val progress = when {
            settled -> 1f
            safe.amount <= 0.0 -> 0f
            else -> (paid / safe.amount).toFloat().let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
        }
        val start = runCatching { LocalDate.ofEpochDay(safe.startEpochDay) }.getOrElse { today }
        var nextDue: LocalDate? = null
        var nextAmount = remaining
        var cuota: Double? = null
        if (safe.installments > 0) {
            cuota = installmentAmount(safe.amount, safe.installments)
            val dates = schedule(start, safe.installments, safe.frequency)
            // Cuotas cubiertas por lo abonado (con tolerancia de redondeo).
            val covered = if (cuota > 0.0) ((paid + 0.01) / cuota).toInt().coerceIn(0, safe.installments) else safe.installments
            if (!settled && covered < safe.installments) {
                nextDue = dates.getOrNull(covered)
                val owedUpToNext = cuota * (covered + 1)
                nextAmount = minOf(remaining, (owedUpToNext - paid).coerceAtLeast(0.0))
            }
        } else if (!settled) {
            nextDue = safe.dueEpochDay?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() }
        }
        val overdue = !settled && nextDue != null && nextDue.isBefore(today)
        return DebtStatus(
            paid, remaining, progress, cuota, nextDue, if (settled) 0.0 else nextAmount, overdue,
            nextDue?.let { ChronoUnit.DAYS.between(today, it) }, settled
        )
    }

    fun debtTotals(debts: List<Debt>, rate: Double, today: LocalDate): DebtTotals {
        var debo = java.math.BigDecimal.ZERO
        var meDeben = java.math.BigDecimal.ZERO
        debts.filter { !it.archived }.forEach { debt ->
            val remaining = MoneyMath.of(debtStatus(debt, today).remaining)
            val usd = when {
                debt.currency == Money.USD -> remaining
                rate.isFinite() && rate > 0.0 -> remaining.divide(MoneyMath.of(rate), MoneyMath.MC)
                else -> java.math.BigDecimal.ZERO
            }
            if (debt.iOwe) debo = debo.add(usd) else meDeben = meDeben.add(usd)
        }
        val net = meDeben.subtract(debo)
        val netVes = if (rate.isFinite() && rate > 0.0) net.multiply(MoneyMath.of(rate), MoneyMath.MC).toDouble() else null
        return DebtTotals(debo.toDouble(), meDeben.toDouble(), net.toDouble(), netVes)
    }

    fun toUsd(amount: Double, currency: Money, rate: Double): Double {
        val safe = FxCalculator.finiteOrZero(amount)
        return if (currency == Money.USD) safe else if (rate.isFinite() && rate > 0) FxCalculator.finiteOrZero(safe / rate) else 0.0
    }

    fun toVes(amount: Double, currency: Money, rate: Double): Double {
        val safe = FxCalculator.finiteOrZero(amount)
        return if (currency == Money.VES) safe else FxCalculator.safeMul(safe, rate)
    }

    private fun sanitizeStoredAmount(value: Double): Double =
        if (!value.isFinite() || value < 0.0) 0.0 else value

    private fun sanitizeStoredSigned(value: Double): Double =
        if (!value.isFinite()) 0.0 else value

    fun goalStatus(goal: SavingsGoal, today: LocalDate): GoalStatus {
        val safe = sanitizeGoal(goal)
        val saved = FxCalculator.round2(safe.movements.sumOf { FxCalculator.finiteOrZero(it.amount) }.coerceAtLeast(0.0))
        val remaining = FxCalculator.round2((safe.target - saved).coerceAtLeast(0.0))
        val complete = remaining <= 0.005
        val created = runCatching { LocalDate.ofEpochDay(safe.createdEpochDay) }.getOrElse { today }
        val target = runCatching { LocalDate.ofEpochDay(safe.targetEpochDay) }.getOrElse { today }
        val periodsLeft = safe.frequency.periodsBetween(today, target)
        val required = if (complete) 0.0 else FxCalculator.round2(remaining / periodsLeft)
        val totalDays = ChronoUnit.DAYS.between(created, target).coerceAtLeast(1)
        val elapsed = ChronoUnit.DAYS.between(created, today).coerceIn(0, totalDays)
        val expected = FxCalculator.round2(FxCalculator.safeMul(safe.target, elapsed.toDouble()) / totalDays)
        val behind = FxCalculator.round2(expected - saved)
        val progress = if (safe.target <= 0.0) 0f else (saved / safe.target).toFloat().let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
        return GoalStatus(
            saved, remaining, progress, required, periodsLeft,
            expected, if (complete) 0.0 else behind, projectedCompletion(safe, saved, today), complete
        )
    }

    /** Fecha estimada según el ritmo real (ahorro neto / días desde la creación). */
    fun projectedCompletion(goal: SavingsGoal, saved: Double, today: LocalDate): LocalDate? {
        if (saved >= goal.target) return today
        val days = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(goal.createdEpochDay), today).coerceAtLeast(1)
        if (saved <= 0) return null
        val perDay = saved / days
        val daysNeeded = ceil((goal.target - saved) / perDay).toLong()
        return if (daysNeeded > 365L * 50) null else today.plusDays(daysNeeded)
    }

    /** Pérdida % del valor en $ de un monto en Bs entre dos tasas. */
    fun erosionPercent(rateThen: Double?, rateNow: Double): Double? {
        if (rateThen == null || rateThen <= 0 || rateNow <= 0) return null
        return FxCalculator.round2((1 - rateThen / rateNow) * 100.0)
    }

    /** Deudas que deben avisarse hoy: próximo pago dentro de [Debt.remindDaysBefore] días o vencido. */
    fun debtsToRemind(debts: List<Debt>, today: LocalDate): List<Pair<Debt, DebtStatus>> =
        debts.filter { !it.archived && it.remindDaysBefore >= 0 }
            .map { it to debtStatus(it, today) }
            .filter { (d, s) -> !s.settled && s.daysToNext != null && s.daysToNext <= d.remindDaysBefore }
}
