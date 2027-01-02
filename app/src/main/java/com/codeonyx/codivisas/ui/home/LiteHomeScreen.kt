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
import com.codeonyx.codivisas.domain.VeNumber
import com.codeonyx.codivisas.ui.MainViewModel
import com.codeonyx.codivisas.ui.theme.BcvGold
import com.codeonyx.codivisas.ui.theme.BrandColors
import com.codeonyx.codivisas.ui.tools.PrecisionToggle
import com.codeonyx.codivisas.ui.tools.copyText

/** Modo lite: solo el dólar BCV en grande y un convertidor simple. */
@Composable
fun LiteHomeScreen(viewModel: MainViewModel) {
    val dashboard by viewModel.dashboard.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val precision = PrecisionMode.from(preferences.precisionMode)
    val rateExact = dashboard?.bcvRates?.get("USD")?.exactRate()
        ?: MoneyMath.of(preferences.lastKnownUsdRate ?: 0.0)
    val rate = rateExact.toDouble()
    var input by remember { mutableStateOf("") }
    var dollarsToBs by remember { mutableStateOf(true) }
    val amount = VeNumber.parseDecimal(input)
    val result = when {
        rateExact <= java.math.BigDecimal.ZERO -> java.math.BigDecimal.ZERO
        dollarsToBs -> MoneyMath.convertToVes(amount, rateExact)
        else -> MoneyMath.convertFromVes(amount, rateExact)
    }
    val resultPlain = MoneyMath.formatAmount(result, precision)
    val resultText = if (dollarsToBs) "$resultPlain Bs." else "$resultPlain $"
    val fromText = if (dollarsToBs) "${MoneyMath.formatAmount(amount, precision)} $" else "${MoneyMath.formatAmount(amount, precision)} Bs."
    val vigente = com.codeonyx.codivisas.domain.BcvCalendar.vigenteDesde(dashboard?.bcvValueDate ?: dashboard?.bcvUpdatedAt)
    val shareText = buildString {
        append("$fromText = $resultText\nDólar BCV: ${MoneyMath.formatRate(rateExact, precision)} Bs.")
        if (vigente != null) append("\n$vigente")
        append("\n— Codivisas")
    }
    val rateText = if (rate > 0) MoneyMath.formatRate(rateExact, precision) else "—"
    val rateSize = if (rateText.length > 10) 36.sp else 60.sp

    // Cabe sin scroll en un teléfono normal; en pantallas muy pequeñas hace scroll como respaldo.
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
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("DÓLAR BCV HOY", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleSmall,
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
                com.codeonyx.codivisas.domain.BcvCalendar.vigenteDesde(dashboard?.bcvValueDate ?: dashboard?.bcvUpdatedAt)
                    ?: "Bs. por dólar",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
            )
            dashboard?.nextBcvUsd?.let { next ->
                val nextDate = com.codeonyx.codivisas.domain.BcvCalendar.valueDate(next.date)
                Text(
                    nextDate?.let {
                        com.codeonyx.codivisas.domain.BcvCalendar.proximaTasa(
                            MoneyMath.formatRate(next.rate, precision),
                            it
                        )
                    } ?: "Próxima tasa: Bs. ${MoneyMath.formatRate(next.rate, precision)}",
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
            PrecisionToggle(precision, viewModel::setPrecisionMode, lightOnDark = true)
        }
        Spacer(Modifier.height(10.dp))
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigToggle("$ → Bs.", dollarsToBs, Modifier.weight(1f)) { dollarsToBs = true }
                    BigToggle("Bs. → $", !dollarsToBs, Modifier.weight(1f)) { dollarsToBs = false }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = VeNumber.sanitize(it) },
                    label = { Text(if (dollarsToBs) "¿Cuántos dólares?" else "¿Cuántos bolívares?", fontSize = 16.sp) },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    singleLine = true,
                    trailingIcon = if (input.isNotEmpty()) { { IconButton({ input = "" }) { Icon(Icons.Default.Close, "Borrar") } } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Son ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AnimatedContent(resultText, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lite") {
                        Text(it, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1,
                            softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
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
private fun BigToggle(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    if (selected) Button(onClick, modifier.height(46.dp)) { Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    else OutlinedButton(onClick, modifier.height(46.dp)) { Text(label, fontSize = 18.sp) }
}
