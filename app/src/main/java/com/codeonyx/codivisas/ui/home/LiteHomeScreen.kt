package com.codeonyx.codivisas.ui.home

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.MoneyMath
import com.codeonyx.codivisas.domain.PrecisionMode
import com.codeonyx.codivisas.domain.RateSources
import com.codeonyx.codivisas.domain.VeNumber
import com.codeonyx.codivisas.ui.MainViewModel
import com.codeonyx.codivisas.ui.theme.BcvGold
import com.codeonyx.codivisas.ui.theme.BrandColors
import com.codeonyx.codivisas.ui.tools.PrecisionToggle
import com.codeonyx.codivisas.ui.tools.copyText

private val liteCurrencies = listOf("USD", "EUR", RateSources.BINANCE_USDT)

/** Modo lite: tasa grande y un convertidor simple, con dólar, euro o USDT. */
@Composable
fun LiteHomeScreen(viewModel: MainViewModel) {
    val dashboard by viewModel.dashboard.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val precision = PrecisionMode.from(preferences.precisionMode)
    val currency = preferences.selectedCurrency.takeIf { it in liteCurrencies } ?: "USD"
    val symbol = FxCalculator.currencySymbol(currency)
    val rateExact = when (currency) {
        RateSources.BINANCE_USDT -> MoneyMath.of(
            dashboard?.binanceUsdtVes ?: preferences.lastKnownBinanceUsdtVes ?: 0.0
        )
        else -> dashboard?.bcvRates?.get(currency)?.exactRate()
            ?: MoneyMath.of(if (currency == "USD") preferences.lastKnownUsdRate ?: 0.0 else 0.0)
    }
    val rate = rateExact.toDouble()
    var input by remember { mutableStateOf("") }
    var toBs by remember { mutableStateOf(true) }
    val amount = VeNumber.parseDecimal(input)
    val result = when {
        rateExact <= java.math.BigDecimal.ZERO -> java.math.BigDecimal.ZERO
        toBs -> MoneyMath.convertToVes(amount, rateExact)
        else -> MoneyMath.convertFromVes(amount, rateExact)
    }
    val resultPlain = MoneyMath.formatAmount(result, precision)
    val resultText = if (toBs) "$resultPlain Bs." else "$resultPlain $symbol"
    val fromText = if (toBs) "${MoneyMath.formatAmount(amount, precision)} $symbol" else "${MoneyMath.formatAmount(amount, precision)} Bs."
    val bcvDate = currency != RateSources.BINANCE_USDT
    val vigente = if (bcvDate) {
        com.codeonyx.codivisas.domain.HomeRateStatus.vigenteLine(
            dashboard?.bcvValueDate ?: dashboard?.bcvUpdatedAt ?: preferences.lastKnownUpdatedAt,
            loading = isLoading || dashboard == null
        )
    } else {
        "USDT · Binance P2P"
    }
    val rateLabel = when (currency) {
        "EUR" -> "Euro BCV"
        RateSources.BINANCE_USDT -> "USDT"
        else -> "Dólar BCV"
    }
    val shareText = buildString {
        append("$fromText = $resultText\n$rateLabel: ${MoneyMath.formatRate(rateExact, precision)} Bs.")
        if (vigente != null) append("\n$vigente")
        append("\n— Codivisas")
    }
    val rateText = if (rate > 0) MoneyMath.formatRate(rateExact, precision) else if (isLoading || dashboard == null) "Cargando tasa…" else "—"
    val rateSize = if (rateText.length > 10) 36.sp else 60.sp
    val title = when (currency) {
        "EUR" -> "EURO BCV HOY"
        RateSources.BINANCE_USDT -> "USDT HOY"
        else -> "DÓLAR BCV HOY"
    }
    val amountLabel = when {
        !toBs -> "¿Cuántos bolívares?"
        currency == "EUR" -> "¿Cuántos euros?"
        currency == RateSources.BINANCE_USDT -> "¿Cuántos USDT?"
        else -> "¿Cuántos dólares?"
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(BrandColors.heroGradient))) {
    val minH = maxHeight
    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = minH)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (dashboard?.isFromCache == true) {
                com.codeonyx.codivisas.ui.home.OfflineBanner(
                    message = com.codeonyx.codivisas.domain.OfflineRates.bannerText(
                        dashboard?.loadedAtMs ?: preferences.lastFetchEpochMs
                    ),
                    onRetry = { viewModel.refresh(manual = true) }
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                liteCurrencies.forEach { code ->
                    val selected = currency == code
                    val label = when (code) {
                        "EUR" -> "Euro BCV"
                        RateSources.BINANCE_USDT -> "USDT"
                        else -> "Dólar BCV"
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.setSelectedCurrency(code) },
                        label = {
                            Text(
                                label,
                                maxLines = 1,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.12f),
                            labelColor = Color.White,
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Color(0xFF0F172A)
                        )
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh(manual = true) }, enabled = !isLoading,
                    contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Icon(Icons.Default.Refresh, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isLoading) "Actualizando…" else "Actualizar", color = Color.White, fontSize = 15.sp)
                }
            }
            Text(rateText, color = BcvGold, fontSize = rateSize,
                lineHeight = rateSize, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(
                vigente ?: "Bs. por $symbol",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
            )
            if (bcvDate) {
                val next = if (currency == "USD") dashboard?.nextBcvUsd else null
                val nextEur = dashboard?.nextBcvRates?.get("EUR")
                val nextRate = when (currency) {
                    "USD" -> next?.rate
                    "EUR" -> nextEur?.rateToVes
                    else -> null
                }
                val nextDate = com.codeonyx.codivisas.domain.BcvCalendar.valueDate(
                    if (currency == "USD") next?.date else nextEur?.updatedAt
                )
                if (nextRate != null && nextDate != null) {
                    Text(
                        com.codeonyx.codivisas.domain.BcvCalendar.proximaTasa(
                            MoneyMath.formatRate(nextRate, precision),
                            nextDate
                        ),
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }
            PrecisionToggle(precision, viewModel::setPrecisionMode, lightOnDark = true)
        }
        Spacer(Modifier.height(10.dp))
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DirectionToggle(symbol, toBs = true, selected = toBs, modifier = Modifier.weight(1f)) { toBs = true }
                    DirectionToggle(symbol, toBs = false, selected = !toBs, modifier = Modifier.weight(1f)) { toBs = false }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = VeNumber.sanitize(it) },
                    label = { Text(amountLabel, fontSize = 16.sp) },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    singleLine = true,
                    trailingIcon = if (input.isNotEmpty()) { { IconButton({ input = "" }) { Icon(Icons.Default.Close, "Borrar") } } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Son ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AnimatedContent(resultText, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lite", modifier = Modifier.weight(1f)) {
                        com.codeonyx.codivisas.ui.AutoSizeSingleLineText(
                            text = it,
                            fontSize = 32.sp,
                            minFontSize = 14.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { copyText(context, resultPlain) },
                        modifier = Modifier.weight(1f).height(50.dp)) {
                        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("Copiar", fontSize = 17.sp)
                    }
                    Button(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, shareText) }
                        runCatching { context.startActivity(Intent.createChooser(send, "Compartir")) }
                    }, modifier = Modifier.weight(1f).height(50.dp)) {
                        Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Enviar", fontSize = 17.sp)
                    }
                }
            }
        }
        TextButton(onClick = { viewModel.setLiteMode(false) }, modifier = Modifier.padding(top = 4.dp)) {
            Text("Volver al modo completo", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    }
}

@Composable
private fun DirectionToggle(
    symbol: String,
    toBs: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(if (toBs) symbol else "Bs.", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                modifier = Modifier.padding(horizontal = 4.dp).size(18.dp)
            )
            Text(if (toBs) "Bs." else symbol, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    if (selected) Button(onClick, modifier.height(46.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { content() }
    else OutlinedButton(onClick, modifier.height(46.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { content() }
}
