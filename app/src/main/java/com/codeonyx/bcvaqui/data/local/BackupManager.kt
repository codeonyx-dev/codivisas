package com.codeonyx.bcvaqui.data.local

import android.content.Context
import com.codeonyx.bcvaqui.data.model.PaymentContact
import com.codeonyx.bcvaqui.domain.AppPalette
import com.codeonyx.bcvaqui.domain.Debt
import com.codeonyx.bcvaqui.domain.SavingsGoal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SpreadBackup(
    val version: Int = 1,
    val createdAt: Long = 0,
    val debts: List<Debt> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val paymentContacts: List<PaymentContact> = emptyList(),
    /** Paleta de colores (AppPalette.name). Null en respaldos antiguos: no se cambia. */
    val palette: String? = null
)

object BackupLimits {
    const val MAX_IMPORT_BYTES = 5 * 1024 * 1024
}

/** Respaldo local (deudas, ahorros, métodos de pago y paleta) vía selector de archivos. */
object BackupManager {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    suspend fun exportPlain(context: Context): String = exportPayload(context)

    suspend fun exportEncrypted(context: Context, password: CharArray): String {
        val plain = exportPayload(context)
        return BackupCrypto.encrypt(plain, password)
    }

    private suspend fun exportPayload(context: Context): String {
        val fin = FinanceRepository(context)
        val prefs = PreferencesRepository(context).preferences.first()
        return json.encodeToString(
            SpreadBackup.serializer(),
            SpreadBackup(2, System.currentTimeMillis(), fin.debts.first(), fin.goals.first(), prefs.paymentContacts, prefs.palette)
        )
    }

    suspend fun import(context: Context, raw: String, password: CharArray? = null): String {
        val bytes = raw.toByteArray(Charsets.UTF_8)
        if (bytes.size > BackupLimits.MAX_IMPORT_BYTES) {
            throw BackupImportException("El archivo supera el límite de 5 MB")
        }
        val plain = when {
            BackupCrypto.isEncrypted(raw) -> {
                val pwd = password ?: throw BackupImportException("Se requiere contraseña para este respaldo cifrado")
                BackupCrypto.decrypt(raw, pwd)
            }
            else -> raw
        }
        val backup = runCatching { json.decodeFromString(SpreadBackup.serializer(), plain) }
            .getOrElse { throw BackupImportException("Archivo de respaldo no válido", it) }
        validate(backup)

        val fin = FinanceRepository(context)
        val prefsRepo = PreferencesRepository(context)
        val financeSnap = fin.readRawSnapshot()
        val prefs = prefsRepo.preferences.first()
        val paletteBefore = prefs.palette
        val contactsBefore = prefs.paymentContacts

        try {
            fin.replaceDebtsAndGoals(backup.debts, backup.goals)
            prefsRepo.setPaymentContacts(backup.paymentContacts)
            val palette = backup.palette?.let { name -> AppPalette.entries.firstOrNull { it.name == name } }
            if (palette != null) {
                prefsRepo.setPalette(palette.name)
                withContext(Dispatchers.Main) {
                    com.codeonyx.bcvaqui.ui.theme.PaletteStore.write(context, palette)
                }
                com.codeonyx.bcvaqui.ui.theme.PaletteManager.applyLauncherIcon(context, palette)
                com.codeonyx.bcvaqui.widget.Widgets.updateAll(context)
            }
            com.codeonyx.bcvaqui.worker.WorkScheduler.rescheduleDebtReminders(context)
        } catch (e: Exception) {
            fin.restoreRawSnapshot(financeSnap)
            prefsRepo.setPaymentContacts(contactsBefore)
            prefsRepo.setPalette(paletteBefore)
            throw BackupImportException("No se pudo restaurar el respaldo; se revirtieron los cambios", e)
        }

        val extra = backup.palette?.let { p -> AppPalette.entries.firstOrNull { it.name == p }?.label }?.let { " · paleta $it" } ?: ""
        return "${backup.debts.size} deudas, ${backup.goals.size} metas y ${backup.paymentContacts.size} métodos de pago$extra"
    }

    private fun validate(backup: SpreadBackup) {
        if (backup.debts.size > 5_000 || backup.goals.size > 5_000 || backup.paymentContacts.size > 5_000) {
            throw BackupImportException("El respaldo contiene demasiados registros")
        }
    }
}