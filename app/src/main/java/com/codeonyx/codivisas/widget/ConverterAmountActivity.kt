package com.codeonyx.codivisas.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.lifecycleScope
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.ConverterWidgetLogic
import com.codeonyx.codivisas.domain.VeNumber
import com.codeonyx.codivisas.ui.theme.CodivisasTheme
import kotlinx.coroutines.launch

/** Diálogo liviano para monto personalizado del widget convertidor (sin abrir la app principal). */
class ConverterAmountActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)

        val initial = ConverterWidgetStore.read(this, widgetId)
        setContent {
            CodivisasTheme {
                var text by rememberSaveable { mutableStateOf(VeNumber.toInput(initial.amount)) }
                Dialog(onDismissRequest = { finish() }) {
                    Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp) {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                stringResource(R.string.widget_converter_amount_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = VeNumber.sanitize(it) },
                                label = { Text(stringResource(R.string.widget_converter_amount_hint)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(Modifier.fillMaxWidth()) {
                                TextButton(onClick = { finish() }, modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val amount = VeNumber.parse(text)
                                        if (amount > 0.0) {
                                            val next = ConverterWidgetLogic.withAmount(initial, amount)
                                            ConverterWidgetStore.write(this@ConverterAmountActivity, widgetId, next)
                                            lifecycleScope.launch {
                                                val snap = Widgets.loadSnapshot(applicationContext)
                                                val mgr = AppWidgetManager.getInstance(applicationContext)
                                                ConverterWidgetProvider.updateWidget(
                                                    applicationContext,
                                                    mgr,
                                                    widgetId,
                                                    snap
                                                )
                                                finish()
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.action_ok))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}