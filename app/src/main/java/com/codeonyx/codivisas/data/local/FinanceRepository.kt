package com.codeonyx.codivisas.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.codeonyx.codivisas.domain.Debt
import com.codeonyx.codivisas.domain.SavingsGoal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Deudas y ahorros: DataStore local (en datastore/, excluido del respaldo). */
private val Context.financeStore: DataStore<Preferences> by preferencesDataStore(name = "codivisas_finanzas")

class FinanceRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val debtSer = ListSerializer(Debt.serializer())
    private val goalSer = ListSerializer(SavingsGoal.serializer())
    private val DEBTS = stringPreferencesKey("debts_json")
    private val GOALS = stringPreferencesKey("goals_json")
    private val DEBTS_RAW_BACKUP = stringPreferencesKey("debts_json_raw_backup")
    private val GOALS_RAW_BACKUP = stringPreferencesKey("goals_json_raw_backup")
    private val LAST_REMIND = androidx.datastore.preferences.core.longPreferencesKey("last_reminder_day")

    val debts: Flow<List<Debt>> = context.financeStore.data.map { prefs ->
        readDebtsList(prefs).value.map { com.codeonyx.codivisas.domain.FinancePlanner.sanitizeDebt(it) }
    }
    val goals: Flow<List<SavingsGoal>> = context.financeStore.data.map { prefs ->
        readGoalsList(prefs).value.map { com.codeonyx.codivisas.domain.FinancePlanner.sanitizeGoal(it) }
    }

    private data class ListDecode<T>(val value: List<T>, val corrupt: Boolean)

    private fun readDebtsList(prefs: Preferences): ListDecode<Debt> = decodeList(prefs[DEBTS], debtSer, prefs[DEBTS_RAW_BACKUP])
    private fun readGoalsList(prefs: Preferences): ListDecode<SavingsGoal> = decodeList(prefs[GOALS], goalSer, prefs[GOALS_RAW_BACKUP])

    private fun <T> decodeList(raw: String?, ser: kotlinx.serialization.KSerializer<List<T>>, backupRaw: String?): ListDecode<T> {
        if (raw.isNullOrBlank()) return ListDecode(emptyList(), false)
        return runCatching { json.decodeFromString(ser, raw) }.fold(
            onSuccess = { ListDecode(it, false) },
            onFailure = {
                if (!backupRaw.isNullOrBlank()) {
                    runCatching { json.decodeFromString(ser, backupRaw) }.fold(
                        onSuccess = { cached -> ListDecode(cached, true) },
                        onFailure = { ListDecode(emptyList(), true) }
                    )
                } else {
                    ListDecode(emptyList(), true)
                }
            }
        )
    }

    suspend fun readRawSnapshot(): FinanceRawSnapshot {
        val prefs = context.financeStore.data.first()
        return FinanceRawSnapshot(
            debtsJson = prefs[DEBTS],
            goalsJson = prefs[GOALS],
            debtsBackupJson = prefs[DEBTS_RAW_BACKUP],
            goalsBackupJson = prefs[GOALS_RAW_BACKUP],
        )
    }

    suspend fun restoreRawSnapshot(snapshot: FinanceRawSnapshot) {
        context.financeStore.edit { prefs ->
            snapshot.debtsJson?.let { prefs[DEBTS] = it } ?: prefs.remove(DEBTS)
            snapshot.goalsJson?.let { prefs[GOALS] = it } ?: prefs.remove(GOALS)
            snapshot.debtsBackupJson?.let { prefs[DEBTS_RAW_BACKUP] = it } ?: prefs.remove(DEBTS_RAW_BACKUP)
            snapshot.goalsBackupJson?.let { prefs[GOALS_RAW_BACKUP] = it } ?: prefs.remove(GOALS_RAW_BACKUP)
        }
    }

    suspend fun replaceDebtsAndGoals(debts: List<Debt>, goals: List<SavingsGoal>) {
        context.financeStore.edit { prefs ->
            val debtsJson = json.encodeToString(debtSer, debts)
            val goalsJson = json.encodeToString(goalSer, goals)
            prefs[DEBTS] = debtsJson
            prefs[GOALS] = goalsJson
            prefs[DEBTS_RAW_BACKUP] = debtsJson
            prefs[GOALS_RAW_BACKUP] = goalsJson
        }
    }

    suspend fun updateDebts(transform: (List<Debt>) -> List<Debt>) {
        context.financeStore.edit { prefs ->
            val current = readDebtsList(prefs)
            if (current.corrupt) throw FinanceDataCorruptException()
            val encoded = json.encodeToString(debtSer, transform(current.value))
            prefs[DEBTS] = encoded
            prefs[DEBTS_RAW_BACKUP] = encoded
        }
    }

    suspend fun updateGoals(transform: (List<SavingsGoal>) -> List<SavingsGoal>) {
        context.financeStore.edit { prefs ->
            val current = readGoalsList(prefs)
            if (current.corrupt) throw FinanceDataCorruptException()
            val encoded = json.encodeToString(goalSer, transform(current.value))
            prefs[GOALS] = encoded
            prefs[GOALS_RAW_BACKUP] = encoded
        }
    }

    /** Devuelve true (y marca el día) solo la primera vez que se llama en [epochDay]. */
    suspend fun claimReminderDay(epochDay: Long): Boolean {
        var claimed = false
        context.financeStore.edit {
            if (it[LAST_REMIND] != epochDay) { it[LAST_REMIND] = epochDay; claimed = true }
        }
        return claimed
    }
}

data class FinanceRawSnapshot(
    val debtsJson: String?,
    val goalsJson: String?,
    val debtsBackupJson: String?,
    val goalsBackupJson: String?,
)