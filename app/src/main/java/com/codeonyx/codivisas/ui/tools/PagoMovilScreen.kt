package com.codeonyx.codivisas.ui.tools

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.MoneyMath
import com.codeonyx.codivisas.domain.PagoMovilBankFee
import com.codeonyx.codivisas.domain.PagoMovilFee
import com.codeonyx.codivisas.domain.PrecisionMode
import com.codeonyx.codivisas.ui.MainViewModel
import com.codeonyx.codivisas.ui.appViewModel
import java.math.BigDecimal
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PagoMovilScreen(viewModel: MainViewModel = appViewModel()) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val precision = PrecisionMode.from(prefs.precisionMode)
    val banks = prefs.pagoMovilBanks.ifEmpty { PagoMovilFee.DEFAULT_BANKS }
    val context = LocalContext.current

    var amount by remember { mutableStateOf("1000") }
    var inverse by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf(prefs.pagoMovilSelectedBankId) }
    var bankMenu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PagoMovilBankFee?>(null) }
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(prefs.pagoMovilSelectedBankId, banks) {
        val saved = prefs.pagoMovilSelectedBankId
        if (saved.isNotBlank() && banks.any { it.id == saved }) {
            selectedId = saved
        } else if (banks.none { it.id == selectedId }) {
            selectedId = banks.firstOrNull()?.id.orEmpty()
        }
    }

    val selected = banks.firstOrNull { it.id == selectedId } ?: banks.first()
    val parsed = parseToolDecimal(amount)
    val quote = if (inverse) PagoMovilFee.quoteArrive(parsed, selected) else PagoMovilFee.quoteSend(parsed, selected)

    fun selectBank(id: String) {
        selectedId = id
        viewModel.setPagoMovilSelectedBankId(id)
        bankMenu = false
    }

    ToolScaffold {
        ToolIntro("Calcula la comisión de Pago Móvil y el total a debitar. La regla cambia por banco: puedes editar el monto fijo, el umbral y el porcentaje.")
        PrecisionToggle(precision, viewModel::setPrecisionMode, Modifier.fillMaxWidth())

        ToolPanel {
            Text(stringResource(R.string.pago_movil_bank), fontWeight = FontWeight.SemiBold)
            ExposedDropdownMenuBox(
                expanded = bankMenu,
                onExpandedChange = { bankMenu = it }
            ) {
                OutlinedTextField(
                    value = selected.name,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenu) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = bankMenu,
                    onDismissRequest = { bankMenu = false }
                ) {
                    banks.forEach { bank ->
                        DropdownMenuItem(
                            text = { Text(bank.name) },
                            onClick = { selectBank(bank.id) }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pago_movil_edit_bank)) },
                        onClick = {
                            bankMenu = false
                            editing = selected
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pago_movil_add_bank)) },
                        onClick = {
                            bankMenu = false
                            adding = true
                        }
                    )
                }
            }
            Text(
                "Regla de ${selected.name}: ${PagoMovilFee.displayFixed(selected)} Bs. si el monto es menor a ${MoneyMath.formatAmount(selected.thresholdAmount(), PrecisionMode.TWO_DECIMALS)} Bs.; si no, ${PagoMovilFee.displayPercent(selected)} %.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ToolPanel {
            Text("¿Qué quieres calcular?", fontWeight = FontWeight.SemiBold)
            SegmentedChoice(
                options = listOf(false, true),
                selected = inverse,
                label = { if (it) "Quiero que llegue" else "Voy a enviar" },
                onSelect = { inverse = it }
            )
            ToolNumberField(
                amount,
                { amount = it },
                if (inverse) "Monto que debe llegar" else "Monto a enviar",
                "Bs.",
                "La comisión por defecto es 14 Bs. bajo 4.667 Bs. y 0,3 % desde ese monto. Varía por banco."
            )
        }

        if (parsed > BigDecimal.ZERO) {
            ToolResultCard(
                title = if (inverse) "Debes enviar" else "Total a debitar",
                value = "${MoneyMath.formatAmount(if (inverse) quote.sendAmount else quote.totalDebit, precision)} Bs.",
                detail = "Comisión ${MoneyMath.formatAmount(quote.fee, precision)} Bs. · " +
                    if (quote.usedFixed) "monto fijo" else "${PagoMovilFee.displayPercent(selected)} %",
                accent = MaterialTheme.colorScheme.primary
            )
            ToolPanel {
                Text("Llega: ${MoneyMath.formatAmount(quote.arrives, precision)} Bs.")
                Text("Total a debitar: ${MoneyMath.formatAmount(quote.totalDebit, precision)} Bs.")
                Button(
                    onClick = {
                        val text = PagoMovilFee.shareText(selected.name, quote, inverse, precision)
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                },
                                "Compartir Pago Móvil"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Compartir resultado") }
            }
        } else {
            ToolPanel { Text("Escribe un monto mayor que cero.") }
        }
    }

    if (adding || editing != null) {
        BankFeeDialog(
            initial = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { saved ->
                val next = if (editing != null) banks.map { if (it.id == saved.id) saved else it } else banks + saved
                viewModel.savePagoMovilBanks(next)
                selectBank(saved.id)
                adding = false
                editing = null
            },
            onDelete = editing?.let { current ->
                {
                    val next = banks.filterNot { it.id == current.id }.ifEmpty { PagoMovilFee.DEFAULT_BANKS }
                    viewModel.savePagoMovilBanks(next)
                    selectBank(next.first().id)
                    editing = null
                }
            }
        )
    }
}

@Composable
private fun BankFeeDialog(
    initial: PagoMovilBankFee?,
    onDismiss: () -> Unit,
    onSave: (PagoMovilBankFee) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var fixed by remember { mutableStateOf(PagoMovilFee.toEditorInput(initial?.fixedFee ?: PagoMovilBankFee.DEFAULT_FIXED)) }
    var threshold by remember {
        mutableStateOf(
            PagoMovilFee.displayThreshold(
                initial ?: PagoMovilBankFee(id = "", name = "", threshold = PagoMovilBankFee.DEFAULT_THRESHOLD)
            )
        )
    }
    var percent by remember { mutableStateOf(PagoMovilFee.toEditorInput(initial?.percent ?: PagoMovilBankFee.DEFAULT_PERCENT)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Agregar banco" else "Editar banco") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Nombre del banco") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ToolNumberField(fixed, { fixed = it }, "Comisión fija", "Bs.")
                ToolNumberField(threshold, { threshold = it }, "Umbral", "Bs.", "Por debajo se cobra el monto fijo.")
                ToolNumberField(percent, { percent = it }, "Porcentaje", "%")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val id = initial?.id ?: UUID.randomUUID().toString()
                onSave(
                    PagoMovilFee.sanitize(
                        PagoMovilBankFee(
                            id = id,
                            name = name,
                            bankCode = initial?.bankCode.orEmpty(),
                            fixedFee = fixed,
                            threshold = threshold,
                            percent = percent
                        )
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Eliminar") }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}
