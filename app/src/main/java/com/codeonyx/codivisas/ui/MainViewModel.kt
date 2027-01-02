package com.codeonyx.codivisas.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codeonyx.codivisas.data.local.PreferencesRepository
import com.codeonyx.codivisas.data.local.UserPreferences
import com.codeonyx.codivisas.data.model.BcvRateResponse
import com.codeonyx.codivisas.data.model.FxDashboard
import com.codeonyx.codivisas.data.model.PaymentContact
import com.codeonyx.codivisas.data.repository.FxRepository
import com.codeonyx.codivisas.widget.Widgets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val preferencesRepository = PreferencesRepository(application)
    private val repository = FxRepository(preferencesRepository)

    val preferences: StateFlow<UserPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000), UserPreferences())

    private val _dashboard = MutableStateFlow<FxDashboard?>(null)
    val dashboard: StateFlow<FxDashboard?> = _dashboard.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _history = MutableStateFlow<List<BcvRateResponse>>(emptyList())
    val history: StateFlow<List<BcvRateResponse>> = _history.asStateFlow()

    private val _historyLoading = MutableStateFlow(false)
    val historyLoading: StateFlow<Boolean> = _historyLoading.asStateFlow()

    private val _historyError = MutableStateFlow<String?>(null)
    val historyError: StateFlow<String?> = _historyError.asStateFlow()

    private val _market = MutableStateFlow<com.codeonyx.codivisas.data.repository.MarketSeries?>(null)
    val market: StateFlow<com.codeonyx.codivisas.data.repository.MarketSeries?> = _market.asStateFlow()

    private val _marketLoading = MutableStateFlow(false)
    val marketLoading: StateFlow<Boolean> = _marketLoading.asStateFlow()

    private val _historyChart = MutableStateFlow<com.codeonyx.codivisas.domain.HistoryChartSeries?>(null)
    val historyChart: StateFlow<com.codeonyx.codivisas.domain.HistoryChartSeries?> = _historyChart.asStateFlow()

    fun loadMarket() {
        if (_marketLoading.value) return
        viewModelScope.launch {
            _marketLoading.value = true
            _market.value = repository.fetchMarketSeries(ensureFreshHistory = true)
            _marketLoading.value = false
        }
    }

    fun setMerchantMargin(percent: Double) {
        viewModelScope.launch { preferencesRepository.setMerchantMarginPercent(percent) }
    }

    init {
        refresh(manual = false)
    }

    /** [manual] true en pull-to-refresh: omite caché HTTP y fuerza histórico BCV si toca. */
    fun refresh(manual: Boolean = false) {
        viewModelScope.launch {
            _isLoading.value = true
            repository.refreshDashboard(
                forceNetwork = true,
                forceFreshHttp = manual,
                forceBcvHistory = manual
            ).fold(
                onSuccess = { dashboard ->
                    _dashboard.value = dashboard
                    Widgets.updateAll(getApplication())
                },
                onFailure = {
                    repository.refreshDashboard(forceNetwork = false).onSuccess { cached ->
                        _dashboard.value = cached
                    }
                }
            )
            _isLoading.value = false
        }
    }

    fun loadHistory(days: Int = 30) {
        viewModelScope.launch {
            _historyLoading.value = true
            _historyError.value = null
            repository.fetchHistory(days).fold(
                onSuccess = { _history.value = it },
                onFailure = { _historyError.value = it.message ?: "No se pudo cargar el histórico" }
            )
            _historyChart.value = runCatching { repository.fetchHistoryChart(days) }.getOrNull()
            _historyLoading.value = false
        }
    }

    fun setSelectedCurrency(code: String) {
        viewModelScope.launch {
            preferencesRepository.setSelectedCurrency(code)
            Widgets.updateAll(getApplication())
        }
    }

    fun setNotificationInterval(hours: Int) {
        viewModelScope.launch {
            preferencesRepository.setNotificationIntervalHours(hours)
            com.codeonyx.codivisas.worker.WorkScheduler.schedulePeriodicRateCheck(getApplication())
            if (hours > 0) {
                com.codeonyx.codivisas.worker.WorkScheduler.enqueueImmediateRateCheck(getApplication())
            }
        }
    }

    fun setPalette(palette: com.codeonyx.codivisas.domain.AppPalette) {
        viewModelScope.launch {
            com.codeonyx.codivisas.ui.theme.PaletteStore.write(getApplication(), palette)
            preferencesRepository.setPalette(palette.name)
            // El ícono (activity-alias) se cambia aparte: desactivarlo aquí mata la app.
            Widgets.updateAll(getApplication())
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
            Widgets.updateAll(getApplication())
        }
    }

    fun addCalculatorHistory(entry: String) {
        viewModelScope.launch { preferencesRepository.addCalculatorHistory(entry) }
    }

    fun clearCalculatorHistory() {
        viewModelScope.launch { preferencesRepository.clearCalculatorHistory() }
    }

    val tourRequested = kotlinx.coroutines.flow.MutableStateFlow(false)
    fun replayTour() { tourRequested.value = true }

    fun setNotifySource(key: String, on: Boolean) = viewModelScope.launch {
        preferencesRepository.setNotifySource(key, on)
    }
    fun setQuietHours(enabled: Boolean, start: Int, end: Int) = viewModelScope.launch {
        preferencesRepository.setQuietHours(enabled, start, end)
    }
    fun setDebtReminders(on: Boolean) = viewModelScope.launch {
        preferencesRepository.setDebtReminders(on)
        com.codeonyx.codivisas.worker.WorkScheduler.rescheduleDebtReminders(getApplication())
    }
    fun setNotifyNewBcvRate(on: Boolean) = viewModelScope.launch {
        preferencesRepository.setNotifyNewBcvRate(on)
        com.codeonyx.codivisas.worker.WorkScheduler.schedulePeriodicRateCheck(getApplication())
    }
    fun setNotifyNewBcvEur(on: Boolean) = viewModelScope.launch {
        preferencesRepository.setNotifyNewBcvEur(on)
        com.codeonyx.codivisas.worker.WorkScheduler.schedulePeriodicRateCheck(getApplication())
    }
    fun markNewRatePromptSeen() = viewModelScope.launch {
        preferencesRepository.setNewRatePromptSeen(true)
    }
    fun savePagoMovilBanks(banks: List<com.codeonyx.codivisas.domain.PagoMovilBankFee>) = viewModelScope.launch {
        preferencesRepository.setPagoMovilBanks(banks)
    }
    fun setPagoMovilSelectedBankId(id: String) = viewModelScope.launch {
        preferencesRepository.setPagoMovilSelectedBankId(id)
    }
    fun setLiteMode(on: Boolean) = viewModelScope.launch { preferencesRepository.setLiteMode(on) }
    fun setPrecisionMode(mode: com.codeonyx.codivisas.domain.PrecisionMode) = viewModelScope.launch {
        preferencesRepository.setPrecisionMode(mode.id)
    }
    fun setGapManual(compareMode: String, customLabel: String, manualRate: String) = viewModelScope.launch {
        preferencesRepository.setGapManual(compareMode, customLabel, manualRate)
    }

    fun completeOnboarding() {
        tourRequested.value = false
        viewModelScope.launch {
            preferencesRepository.setHasSeenOnboarding(true)
        }
    }

    fun setAlertThresholdPercent(percent: Double) {
        viewModelScope.launch {
            preferencesRepository.setAlertThresholdPercent(percent)
            Widgets.updateAll(getApplication())
        }
    }

    fun addDondeCurrency(code: String) {
        viewModelScope.launch {
            val current = preferences.value.dondeCurrencies
            if (code !in current) {
                preferencesRepository.setDondeCurrencies(current + code)
            }
        }
    }

    fun removeDondeCurrency(code: String) {
        viewModelScope.launch {
            val current = preferences.value.dondeCurrencies
            if (current.size > 1) {
                preferencesRepository.setDondeCurrencies(current.filter { it != code })
            }
        }
    }

    fun toggleDondeCurrency(code: String) {
        viewModelScope.launch {
            val current = preferences.value.dondeCurrencies
            val next = if (code in current) {
                if (current.size <= 1) current else current.filter { it != code }
            } else {
                current + code
            }
            preferencesRepository.setDondeCurrencies(next)
        }
    }

    fun setDefaultPaymentContact(id: String) {
        viewModelScope.launch { preferencesRepository.setDefaultPaymentContact(id) }
    }

    fun savePaymentContact(contact: PaymentContact) {
        viewModelScope.launch {
            preferencesRepository.upsertPaymentContact(contact)
        }
    }

    fun deletePaymentContact(id: String) {
        viewModelScope.launch {
            preferencesRepository.deletePaymentContact(id)
        }
    }
}
