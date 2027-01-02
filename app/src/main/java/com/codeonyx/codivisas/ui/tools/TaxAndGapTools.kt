package com.codeonyx.codivisas.ui.tools

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.MoneyMath
import com.codeonyx.codivisas.domain.PrecisionMode
import com.codeonyx.codivisas.domain.PriceTools
import com.codeonyx.codivisas.domain.VeNumber
import com.codeonyx.codivisas.ui.MainViewModel
import com.codeonyx.codivisas.ui.appViewModel
import com.codeonyx.codivisas.ui.theme.RateDown
import com.codeonyx.codivisas.ui.theme.RateUp
import java.math.BigDecimal

@Composable
fun IvaIgtfScreen(viewModel: MainViewModel = appViewModel()) {
    val dashboard by viewModel.dashboard.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val precision = PrecisionMode.from(preferences.precisionMode)
    val usdRate = dashboard?.bcvRates?.get("USD")?.exactRate() ?: BigDecimal.ZERO

    var amount by remember { mutableStateOf("100") }
    var includesIva by remember { mutableStateOf(false) }
    var applyIgtf by remember { mutableStateOf(true) }

    val r = PriceTools.taxes(
        amount = parseToolDecimal(amount),
        amountIncludesIva = includesIva,
        applyIgtf = applyIgtf
    )

    ToolScaffold {
        ToolIntro(stringResource(R.string.tool_iva_intro))
        PrecisionToggle(precision, viewModel::setPrecisionMode, Modifier.fillMaxWidth())
        ToolPanel {
            ToolNumberField(
                amount, { amount = it },
                stringResource(R.string.tool_iva_amount), "$",
                stringResource(R.string.tool_iva_amount_helper)
            )
            Text(stringResource(R.string.tool_iva_question), fontWeight = FontWeight.SemiBold)
            ToolChoiceFlow(maxItemsInEachRow = 2) {
                FilterChip(
                    selected = !includesIva, onClick = { includesIva = false },
                    label = { Text(stringResource(R.string.tool_iva_add)) }, colors = toolChipColors()
                )
                FilterChip(
                    selected = includesIva, onClick = { includesIva = true },
                    label = { Text(stringResource(R.string.tool_iva_extract)) }, colors = toolChipColors()
                )
            }
            ToolChoiceFlow(maxItemsInEachRow = 1) {
                FilterChip(
                    selected = applyIgtf, onClick = { applyIgtf = !applyIgtf },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.tool_iva_igtf)) }, colors = toolChipColors()
                )
            }
        }
        if (r.total > BigDecimal.ZERO) {
            val detail = buildString {
                append("Base: ${MoneyMath.formatAmount(r.base, precision)} · IVA 16 %: ${MoneyMath.formatAmount(r.iva, precision)}")
                if (applyIgtf) append(" · IGTF 3 %: ${MoneyMath.formatAmount(r.igtf, precision)}")
                if (usdRate > BigDecimal.ZERO) {
                    val ves = MoneyMath.convertToVes(r.total, usdRate)
                    append("\n≈ ${MoneyMath.formatAmount(ves, precision)} Bs. a tasa BCV")
                }
            }
            ToolResultCard(
                title = stringResource(R.string.tool_iva_total),
                value = "$ ${MoneyMath.formatAmount(r.total, precision)}",
                detail = detail
            )
        } else {
            ToolEmptyResult(stringResource(R.string.tool_empty_title), stringResource(R.string.tool_empty_amount))
        }
    }
}

private enum class GapCompare { USDT, EUR, MANUAL }

@Composable
fun BrechaScreen(viewModel: MainViewModel = appViewModel()) {
    val dashboard by viewModel.dashboard.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val precision = PrecisionMode.from(preferences.precisionMode)
    val official = dashboard?.bcvRates?.get("USD")?.rateToVes ?: 0.0
    val usdt = dashboard?.binanceUsdtVes ?: preferences.lastKnownBinanceUsdtVes ?: 0.0
    val eur = dashboard?.bcvRates?.get("EUR")?.rateToVes ?: 0.0

    var compare by rememberSaveable { mutableStateOf(GapCompare.USDT) }
    var customLabel by rememberSaveable { mutableStateOf("") }
    var officialInput by rememberSaveable(official) { mutableStateOf(VeNumber.toInput(official)) }
    var gapHydrated by rememberSaveable { mutableStateOf(false) }
    var savedManualRate by rememberSaveable { mutableStateOf("") }
    val prefill = when (compare) {
        GapCompare.USDT -> usdt
        GapCompare.EUR -> eur
        GapCompare.MANUAL -> VeNumber.parseDecimal(preferences.gapManualRate).toDouble()
    }
    var marketInput by rememberSaveable(compare, prefill) {
        mutableStateOf(
            if (compare == GapCompare.MANUAL && preferences.gapManualRate.isNotBlank()) preferences.gapManualRate
            else VeNumber.toInput(prefill)
        )
    }
    val gapContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        if (!gapHydrated) {
            // Leer DataStore directo: el StateFlow del ViewModel empieza con valores por defecto.
            val saved = com.codeonyx.codivisas.data.local.PreferencesRepository(gapContext).preferences.first()
            compare = GapCompare.entries.firstOrNull { it.name == saved.gapCompareMode } ?: GapCompare.USDT
            customLabel = saved.gapCustomLabel
            savedManualRate = saved.gapManualRate
            if (compare == GapCompare.MANUAL && saved.gapManualRate.isNotBlank()) {
                marketInput = saved.gapManualRate
            }
            gapHydrated = true
        }
    }
    LaunchedEffect(gapHydrated, compare, customLabel, marketInput) {
        if (gapHydrated) {
            val manual = if (compare == GapCompare.MANUAL) marketInput else savedManualRate
            if (compare == GapCompare.MANUAL) savedManualRate = marketInput
            viewModel.setGapManual(compare.name, customLabel, manual)
        }
    }

    val o = parseToolDecimal(officialInput)
    val m = parseToolDecimal(marketInput)
    val check = if (officialInput.isBlank() || marketInput.isBlank()) {
        PriceTools.GapCheck.Invalid(stringResource(R.string.tool_gap_empty))
    } else {
        PriceTools.evaluateGap(o, m)
    }
    val compareLabel = when (compare) {
        GapCompare.USDT -> stringResource(R.string.gap_compare_usdt)
        GapCompare.EUR -> stringResource(R.string.gap_compare_eur)
        GapCompare.MANUAL -> customLabel.ifBlank { stringResource(R.string.gap_compare_manual) }
    }

    ToolScaffold {
        ToolIntro(stringResource(R.string.tool_gap_intro))
        PrecisionToggle(precision, viewModel::setPrecisionMode, Modifier.fillMaxWidth())
        ToolPanel {
            Text(stringResource(R.string.gap_compare_with), style = MaterialTheme.typography.labelLarge)
            val gapLabels = GapCompare.entries.associateWith {
                stringResource(when (it) {
                    GapCompare.USDT -> R.string.gap_compare_usdt
                    GapCompare.EUR -> R.string.gap_compare_eur
                    GapCompare.MANUAL -> R.string.gap_compare_manual
                })
            }
            SegmentedChoice(GapCompare.entries, compare, { gapLabels.getValue(it) }, { compare = it })
            if (compare == GapCompare.MANUAL) {
                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { customLabel = it.take(30) },
                    label = { Text(stringResource(R.string.gap_custom_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            ToolNumberField(
                officialInput, { officialInput = it }, stringResource(R.string.tool_gap_official), "Bs.",
                helper = if (officialInput.isNotBlank() && o <= BigDecimal.ZERO) "La tasa debe ser mayor que 0." else null
            )
            ToolNumberField(
                marketInput, { marketInput = it },
                stringResource(R.string.gap_compare_field, compareLabel), "Bs.",
                helper = when {
                    marketInput.isNotBlank() && m <= BigDecimal.ZERO -> "La tasa debe ser mayor que 0."
                    prefill <= 0.0 && compare != GapCompare.MANUAL -> stringResource(R.string.gap_no_rate)
                    else -> null
                }
            )
        }
        when (check) {
            is PriceTools.GapCheck.Ok -> {
                val gap = check.result
                ToolResultCard(
                    title = stringResource(R.string.gap_result_vs, compareLabel),
                    value = "${MoneyMath.formatPercent(gap.percent, precision)} %",
                    detail = "Diferencia: ${MoneyMath.formatAmount(gap.difference, precision)} Bs. por dólar. " +
                        PriceTools.gapExplanation(o, m, "BCV", compareLabel, precision),
                    accent = if (gap.percent >= BigDecimal.ZERO) RateDown else RateUp
                )
            }
            is PriceTools.GapCheck.Invalid -> {
                ToolEmptyResult(stringResource(R.string.tool_empty_title), check.message)
            }
        }
    }
}
