package com.joshuagomez.shifttracker.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.joshuagomez.shifttracker.data.model.DeductionCategory
import com.joshuagomez.shifttracker.data.model.DeductionEntity
import com.joshuagomez.shifttracker.domain.ShiftCalculator
import com.joshuagomez.shifttracker.ui.theme.ShiftPalette
import com.joshuagomez.shifttracker.ui.components.MetricCard
import com.joshuagomez.shifttracker.ui.viewmodel.ShiftUiState
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeductionsScreen(
    state: ShiftUiState,
    onAddDeduction: (
        category: DeductionCategory,
        description: String,
        amountCrc: BigDecimal,
        dateEpochMillis: Long
    ) -> Unit,
    onDeleteDeduction: (DeductionEntity) -> Unit
) {
    val context = LocalContext.current
    val zone = ShiftCalculator.zoneId()
    val today = Instant.ofEpochMilli(state.nowMillis).atZone(zone).toLocalDate()

    var selectedCategory by remember { mutableStateOf(DeductionCategory.ADELANTO) }
    var menuExpanded by remember { mutableStateOf(false) }
    var descriptionText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(today) }

    val summary = state.periodSummary

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ShiftPalette.ScreenBackgroundBrush),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Deducciones",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Adelantos, rebajas y otros descuentos. No alteran las horas trabajadas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard(
                    title = "Salario bruto",
                    value = ShiftCalculator.formatCrc(summary.allTimeGrossCrc),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Deducciones",
                    value = ShiftCalculator.formatCrc(summary.totalDeductionsCrc),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            MetricCard(
                title = "Salario neto",
                value = ShiftCalculator.formatCrc(summary.netTotalCrc),
                subtitle = "Bruto menos total de deducciones registradas",
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Form to add deduction
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Registrar deducción manual", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    ExposedDropdownMenuBox(
                        expanded = menuExpanded,
                        onExpandedChange = { menuExpanded = !menuExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedCategory.labelEs,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Tipo") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DeductionCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.labelEs) },
                                    onClick = {
                                        selectedCategory = cat
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = descriptionText,
                        onValueChange = { descriptionText = it },
                        label = { Text("Descripción") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Monto (₡)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d -> selectedDate = LocalDate.of(y, m + 1, d) },
                                    selectedDate.year,
                                    selectedDate.monthValue - 1,
                                    selectedDate.dayOfMonth
                                ).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Fecha: ${ShiftCalculator.formatDate(selectedDate.atStartOfDay(zone).toInstant().toEpochMilli())}")
                        }
                    }

                    Button(
                        onClick = {
                            val amt = amountText.toBigDecimalOrNull() ?: BigDecimal.ZERO
                            val millis = selectedDate.atStartOfDay(zone).toInstant().toEpochMilli()
                            onAddDeduction(selectedCategory, descriptionText, amt, millis)
                            amountText = ""
                            descriptionText = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar deducción")
                    }
                }
            }
        }

        items(state.deductions, key = { it.id }) { ded ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${ded.category.labelEs} • ${ded.description}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Fecha: ${ShiftCalculator.formatDate(ded.dateEpochMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "- ${ShiftCalculator.formatCrc(ded.amountCrc)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    IconButton(onClick = { onDeleteDeduction(ded) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar deducción")
                    }
                }
            }
        }
    }
}
