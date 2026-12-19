package com.joshuagomez.shifttracker.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.joshuagomez.shifttracker.domain.ShiftCalculator
import com.joshuagomez.shifttracker.ui.theme.ShiftPalette
import com.joshuagomez.shifttracker.ui.components.MetricCard
import com.joshuagomez.shifttracker.ui.viewmodel.ShiftUiState
import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.TemporalAdjusters

@Composable
fun EarningsScreen(
    state: ShiftUiState,
    onExportWeeklyXlsx: (java.time.LocalDate) -> Unit,
    onExportMonthlyXlsx: (java.time.LocalDate) -> Unit
) {
    val zone = ShiftCalculator.zoneId()
    val today = Instant.ofEpochMilli(state.nowMillis).atZone(zone).toLocalDate()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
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
                text = "Ganancias y Resumen",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Moneda: Colones (CRC, ₡) • Pago semanal: Lunes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard(
                    title = "Salario diario (hoy)",
                    value = ShiftCalculator.formatCrc(summary.todayGrossCrc),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Ganancias semanales",
                    value = ShiftCalculator.formatCrc(summary.weekGrossCrc),
                    subtitle = "Semana del ${ShiftCalculator.formatDate(monday.atStartOfDay(zone).toInstant().toEpochMilli())}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard(
                    title = "Ganancias mensuales",
                    value = ShiftCalculator.formatCrc(summary.monthGrossCrc),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Ganancias acumuladas",
                    value = ShiftCalculator.formatCrc(summary.allTimeGrossCrc),
                    subtitle = "Total horas: ${summary.totalPaidHours}h",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Balance General", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total salario bruto acumulado:")
                        Text(ShiftCalculator.formatCrc(summary.allTimeGrossCrc), fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total deducciones:")
                        Text(ShiftCalculator.formatCrc(summary.totalDeductionsCrc), color = MaterialTheme.colorScheme.error)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total neto estimado:", fontWeight = FontWeight.Bold)
                        Text(
                            ShiftCalculator.formatCrc(summary.netTotalCrc),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Exportar Reportes Excel (.xlsx)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Incluye logo, datos de panadería y empleado, tabla detallada, fórmulas y totales en CRC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onExportWeeklyXlsx(monday) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Exportar Semanal")
                        }
                        OutlinedButton(
                            onClick = { onExportMonthlyXlsx(today.withDayOfMonth(1)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Exportar Mensual")
                        }
                    }
                }
            }
        }
    }
}
