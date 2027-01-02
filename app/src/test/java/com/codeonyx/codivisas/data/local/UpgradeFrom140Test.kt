package com.codeonyx.codivisas.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.domain.Debt
import com.codeonyx.codivisas.domain.Money
import com.codeonyx.codivisas.domain.SavingsGoal
import com.codeonyx.codivisas.ui.theme.PaletteStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Datos que Codivisas 1.4.0 (versionCode 8) dejaba en el teléfono.
 * 1.4.1 y 1.4.2 no cambiaron el nombre del DataStore ni las claves existentes: al leerlos
 * deben seguir ahí. Las claves nuevas tienen valor por defecto.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class UpgradeFrom140Test {

    @Test
    fun dataWrittenLike140SurvivesOn141() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesRepository(context)
        val finance = FinanceRepository(context)

        prefs.setSelectedCurrency("EUR")
        prefs.setLiteMode(true)
        prefs.setPalette("MORADO")
        prefs.setThemeMode(ThemeModes.DARK)
        prefs.setHasSeenOnboarding(true)
        prefs.setMerchantMarginPercent(12.5)
        PaletteStore.write(context, com.codeonyx.codivisas.domain.AppPalette.MORADO)

        val debt = Debt(
            id = "d1",
            iOwe = true,
            person = "Ana",
            amount = 150.0,
            currency = Money.USD,
            startEpochDay = 20_000,
            notes = "préstamo"
        )
        val goal = SavingsGoal(
            id = "g1",
            name = "Fondo",
            target = 500.0,
            createdEpochDay = 20_000,
            targetEpochDay = 20_100,
            rateAtCreation = 40.5
        )
        finance.replaceDebtsAndGoals(listOf(debt), listOf(goal))

        val historyFile = File(context.filesDir, "bcv_history.json")
        // JSON de 1.4.0: sin los campos exactos que añadió 1.4.1.
        historyFile.writeText(
            """[{"USD":36.5,"EUR":39.1,"updated_at":"2026-12-31","effective_date":"2026-12-31","date":"2026-12-31","source":"bcv"}]"""
        )

        val loaded = PreferencesRepository(context).preferences.first()
        assertEquals("EUR", loaded.selectedCurrency)
        assertTrue(loaded.liteMode)
        assertEquals("MORADO", loaded.palette)
        assertEquals(ThemeModes.DARK, loaded.themeMode)
        assertTrue(loaded.hasSeenOnboarding)
        assertEquals(12.5, loaded.merchantMarginPercent, 0.0)
        assertEquals("2", loaded.precisionMode)
        assertEquals("USDT", loaded.gapCompareMode)
        assertEquals("", loaded.gapCustomLabel)
        assertEquals(com.codeonyx.codivisas.domain.AppPalette.MORADO, PaletteStore.read(context))

        val debts = FinanceRepository(context).debts.first()
        assertEquals(1, debts.size)
        assertEquals("Ana", debts.first().person)
        assertEquals(150.0, debts.first().amount, 0.0)
        assertEquals("préstamo", debts.first().notes)
        val goals = FinanceRepository(context).goals.first()
        assertEquals("Fondo", goals.first().name)
        assertEquals(40.5, goals.first().rateAtCreation!!, 0.0)

        val history = PreferencesRepository(context).historyDiskCache().read()
        assertEquals(1, history.size)
        assertEquals(36.5, history.first().USD!!, 0.0)
        assertEquals("2026-12-31", history.first().effectiveDate)
        assertEquals("36.5", history.first().usdExact)

        prefs.setGapManual("MANUAL", "dólar efectivo", "1200")
        val again = PreferencesRepository(context).preferences.first()
        assertEquals("MANUAL", again.gapCompareMode)
        assertEquals("dólar efectivo", again.gapCustomLabel)
        assertEquals("1200", again.gapManualRate)
        assertFalse(again.gapCustomLabel.isBlank())

        // 1.4.2: claves nuevas con valor por defecto; historial y USDT diario no pisan bcv_history.json.
        assertTrue(again.notifyNewBcvRate)
        assertFalse(again.notifyNewBcvEur)
        assertFalse(again.newRatePromptSeen)
        assertTrue(again.pagoMovilBanks.isEmpty())
        prefs.usdtHistoryDiskCache().record("2027-01-02", 1200.0)
        assertEquals(1, prefs.usdtHistoryDiskCache().read().size)
        assertEquals(36.5, prefs.historyDiskCache().read().first().USD!!, 0.0)
    }
}
