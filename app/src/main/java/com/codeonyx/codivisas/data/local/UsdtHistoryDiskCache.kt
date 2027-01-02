package com.codeonyx.codivisas.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class UsdtDayRate(
    val date: String,
    val buy: Double
)

/** Registro diario del USDT compra (Binance P2P). Un valor por fecha de Caracas. */
class UsdtHistoryDiskCache(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(UsdtDayRate.serializer())

    suspend fun read(): List<UsdtDayRate> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) emptyList() else json.decodeFromString(serializer, file.readText())
        }.getOrDefault(emptyList())
    }

    suspend fun record(date: String, buy: Double) = withContext(Dispatchers.IO) {
        if (date.length < 10 || buy <= 0.0) return@withContext
        val current = runCatching {
            if (!file.exists()) emptyList() else json.decodeFromString(serializer, file.readText())
        }.getOrDefault(emptyList())
        val next = (current.filterNot { it.date == date } + UsdtDayRate(date, buy))
            .sortedBy { it.date }
            .takeLast(MAX_ENTRIES)
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(serializer, next))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
        Unit
    }

    companion object {
        const val FILE_NAME = "usdt_history.json"
        const val MAX_ENTRIES = 400
    }
}
