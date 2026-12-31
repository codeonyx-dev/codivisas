package com.codeonyx.codivisas.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Respaldos exportados por Codivisas 1.3.1 (com.codeonyx.bcvaqui) no incluyen el package:
 * solo JSON de deudas, metas y métodos de pago. El paquete nuevo debe poder importarlos.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class BackupLegacyImportTest {

    @Test
    fun legacy131SampleImports() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = javaClass.classLoader!!.getResource("backup_131_sample.json")!!.readText()

        val summary = BackupManager.import(context, raw)

        val fin = FinanceRepository(context)
        val debts = fin.debts.first()
        val goals = fin.goals.first()
        val contacts = PreferencesRepository(context).preferences.first().paymentContacts

        assertEquals(1, debts.size)
        assertEquals("Ana", debts.first().person)
        assertEquals(1, goals.size)
        assertEquals("Fondo emergencia", goals.first().name)
        assertEquals(1, contacts.size)
        assertEquals("Juan", contacts.first().displayName)
        assertTrue(summary.contains("1 deudas"))
    }

    @Test
    fun legacy131SampleHasNoPaletteField() {
        val raw = javaClass.classLoader!!.getResource("backup_131_sample.json")!!.readText()
        val backup = kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
        }.decodeFromString(SpreadBackup.serializer(), raw)
        assertEquals(1, backup.version)
        assertNull(backup.palette)
    }
}