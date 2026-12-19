package com.joshuagomez.shifttracker.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joshuagomez.shifttracker.data.model.DeductionCategory
import com.joshuagomez.shifttracker.data.model.ShiftEntity
import com.joshuagomez.shifttracker.data.model.ShiftSummaryRow
import com.joshuagomez.shifttracker.domain.ShiftCalculator
import com.joshuagomez.shifttracker.ui.components.GlassCard
import com.joshuagomez.shifttracker.ui.components.PeriodFilterRow
import com.joshuagomez.shifttracker.ui.theme.ShiftPalette
import com.joshuagomez.shifttracker.ui.theme.TabularAmountStyle
import com.joshuagomez.shifttracker.ui.viewmodel.HistoryFilterMode
import com.joshuagomez.shifttracker.ui.viewmodel.ShiftUiState
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: ShiftUiState,
    openAddDialogInitially: Boolean = false,
    onConsumeInitialAddDialog: () -> Unit = {},
    onAddPreviousShift: (
        clockInMillis: Long,
        clockOutMillis: Long,
        unpaidBreakMinutes: Int,
        hourlyRateCrc: BigDecimal,
        notes: String,
        deductionAmountCrc: BigDecimal?,
        deductionCategory: DeductionCategory,
        deductionDescription: String
    ) -> Unit,
    onUpdateManualShift: (
        shiftId: Long,
        clockInMillis: Long,
        clockOutMillis: Long,
        unpaidBreakMinutes: Int,
        hourlyRateCrc: BigDecimal,
        notes: String
    ) -> Unit,
    onDeleteShift: (ShiftEntity) -> Unit,
    onExportWeekly: (LocalDate) -> Unit,
    onExportMonthly: (LocalDate) -> Unit
) {
    val context = LocalContext.current
    val zone = ShiftCalculator.zoneId()
    val today = Instant.ofEpochMilli(state.nowMillis).atZone(zone).toLocalDate()

    var filterMode by remember { mutableStateOf(HistoryFilterMode.WEEK) }
    var anchorDate by remember { mutableStateOf(today) }
    var showAddDialog by remember(openAddDialogInitially) { mutableStateOf(openAddDialogInitially) }
    var editingShift by remember { mutableStateOf<ShiftEntity?>(null) }
    var selectedRowForSheet by remember { mutableStateOf<ShiftSummaryRow?>(null) }

    if (openAddDialogInitially) {
        onConsumeInitialAddDialog()
    }

    val filteredRows = remember(state.shiftRows, filterMode, anchorDate) {
        state.shiftRows.filter { row ->
            val d = Instant.ofEpochMilli(row.shift.clockInEpochMillis).atZone(zone).toLocalDate()
            when (filterMode) {
                HistoryFilterMode.DAY -> d == anchorDate
                HistoryFilterMode.WEEK -> {
                    val start = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val end = start.plusDays(6)
                    !d.isBefore(start) && !d.isAfter(end)
                }
                HistoryFilterMode.MONTH -> d.year == anchorDate.year && d.month == anchorDate.month
                HistoryFilterMode.YEAR -> d.year == anchorDate.year
            }
        }
    }

    val filteredMinutes = filteredRows.sumOf { it.paidMinutes }
    val filteredGross = filteredRows.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.grossPayCrc) }
    val filteredDeductions = filteredRows.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.deductionsCrc) }
    val filteredNet = filteredRows.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.netPayCrc) }

    val rangeFormatter = remember { DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH) }
    val rangeHeaderText = remember(filterMode, anchorDate) {
        when (filterMode) {
            HistoryFilterMode.DAY -> ShiftCalculator.formatDate(anchorDate.atStartOfDay(zone).toInstant().toEpochMilli())
            HistoryFilterMode.WEEK -> {
                val start = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                "${start.format(rangeFormatter)} – ${start.plusDays(6).format(rangeFormatter)}"
            }
            HistoryFilterMode.MONTH -> anchorDate.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
            HistoryFilterMode.YEAR -> anchorDate.year.toString()
        }
    }

    if (showAddDialog) {
        PreviousShiftFormDialog(
            title = "Log Shift / Turno Anterior",
            initialDate = anchorDate,
            initialStart = LocalTime.of(8, 0),
            initialEnd = LocalTime.of(16, 0),
            initialBreakMinutes = 0,
            initialRate = state.settings.hourlyRateCrc,
            initialNotes = "",
            showDeductionFields = true,
            onDismiss = { showAddDialog = false },
            onConfirm = { inMillis, outMillis, breakMins, rate, notes, dedAmt, dedCat, dedDesc ->
                showAddDialog = false
                onAddPreviousShift(inMillis, outMillis, breakMins, rate, notes, dedAmt, dedCat, dedDesc)
            }
        )
    }

    val editTarget = editingShift
    if (editTarget != null) {
        val zdtIn = Instant.ofEpochMilli(editTarget.clockInEpochMillis).atZone(zone)
        val zdtOut = Instant.ofEpochMilli(editTarget.clockOutEpochMillis ?: editTarget.clockInEpochMillis).atZone(zone)
        PreviousShiftFormDialog(
            title = "Edit shift",
            initialDate = zdtIn.toLocalDate(),
            initialStart = zdtIn.toLocalTime(),
            initialEnd = zdtOut.toLocalTime(),
            initialBreakMinutes = editTarget.unpaidBreakMinutes,
            initialRate = editTarget.hourlyRateCrc,
            initialNotes = editTarget.notes,
            showDeductionFields = false,
            onDismiss = { editingShift = null },
            onConfirm = { inMillis, outMillis, breakMins, rate, notes, _, _, _ ->
                editingShift = null
                onUpdateManualShift(editTarget.id, inMillis, outMillis, breakMins, rate, notes)
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ShiftPalette.ScreenBackgroundBrush)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Shifts",
                        color = ShiftPalette.TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = {
                                val monday = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                                onExportWeekly(monday)
                            }
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = "Exportar Excel semanal", tint = ShiftPalette.TextPrimary)
                        }
                        IconButton(
                            onClick = { onExportMonthly(anchorDate.withDayOfMonth(1)) }
                        ) {
                            Icon(Icons.Outlined.CalendarMonth, contentDescription = "Exportar Excel mensual", tint = ShiftPalette.AccentCyan)
                        }
                    }
                }
            }

            // Filter Row + Date Picker Chip
            item {
                GlassCard {
                    val modes = HistoryFilterMode.entries
                    val selectedIdx = modes.indexOf(filterMode).coerceAtLeast(0)
                    PeriodFilterRow(
                        options = listOf("Day", "Week", "Month", "Year"),
                        selectedIndex = selectedIdx,
                        onSelect = { idx -> filterMode = modes[idx] }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, ShiftPalette.CardBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    DatePickerDialog(
                                        context,
                                        { _, y, m, d -> anchorDate = LocalDate.of(y, m + 1, d) },
                                        anchorDate.year,
                                        anchorDate.monthValue - 1,
                                        anchorDate.dayOfMonth
                                    ).show()
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text("Pick date", color = ShiftPalette.TextPrimary, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, ShiftPalette.CardBorder, RoundedCornerShape(10.dp))
                                .clickable { anchorDate = today }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text("Today", color = ShiftPalette.AccentCyan, fontSize = 13.sp)
                        }
                    }
                }
            }

            // Range Navigator Card
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                anchorDate = when (filterMode) {
                                    HistoryFilterMode.DAY -> anchorDate.minusDays(1)
                                    HistoryFilterMode.WEEK -> anchorDate.minusWeeks(1)
                                    HistoryFilterMode.MONTH -> anchorDate.minusMonths(1)
                                    HistoryFilterMode.YEAR -> anchorDate.minusYears(1)
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous", tint = ShiftPalette.TextMuted)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(rangeHeaderText, color = ShiftPalette.TextMuted, fontSize = 13.sp)
                            Text(
                                text = ShiftCalculator.formatCrc(filteredNet),
                                color = ShiftPalette.AccentCyan,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                style = TabularAmountStyle
                            )
                        }
                        IconButton(
                            onClick = {
                                anchorDate = when (filterMode) {
                                    HistoryFilterMode.DAY -> anchorDate.plusDays(1)
                                    HistoryFilterMode.WEEK -> anchorDate.plusWeeks(1)
                                    HistoryFilterMode.MONTH -> anchorDate.plusMonths(1)
                                    HistoryFilterMode.YEAR -> anchorDate.plusYears(1)
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next", tint = ShiftPalette.TextMuted)
                        }
                    }
                }
            }

            if (filteredRows.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            text = "No shifts found in this period.",
                            color = ShiftPalette.TextMuted,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                items(filteredRows, key = { it.shift.id }) { row ->
                    ShiftGlassRowCard(
                        row = row,
                        onClick = { selectedRowForSheet = row }
                    )
                }
            }
        }

        // Bottom Docked "+ Log Shift" Tab & 4-Stat Summary Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            Surface(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .clickable { showAddDialog = true },
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                color = ShiftPalette.CardSurfaceElevated,
                border = BorderStroke(1.dp, ShiftPalette.CardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = ShiftPalette.AccentCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Shift", color = ShiftPalette.AccentCyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ShiftPalette.CardSurfaceElevated)
                    .border(1.dp, ShiftPalette.CardBorder)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HistorySummaryStat("Hours", ShiftCalculator.formatDurationMinutes(filteredMinutes), ShiftPalette.TextPrimary)
                HistorySummaryStat("Gross", ShiftCalculator.formatCrc(filteredGross), ShiftPalette.TextPrimary)
                HistorySummaryStat("Deducted", ShiftCalculator.formatCrc(filteredDeductions), ShiftPalette.UnpaidRed)
                HistorySummaryStat("Net", ShiftCalculator.formatCrc(filteredNet), ShiftPalette.AccentCyan)
            }
        }

        // Bottom Sheet for Shift Actions (Edit, Export, Delete)
        selectedRowForSheet?.let { row ->
            val s = row.shift
            ModalBottomSheet(
                onDismissRequest = { selectedRowForSheet = null },
                containerColor = ShiftPalette.CardSurfaceElevated
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${ShiftCalculator.formatDayName(s.clockInEpochMillis)}, ${ShiftCalculator.formatDate(s.clockInEpochMillis)}",
                                color = ShiftPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val endStr = s.clockOutEpochMillis?.let { ShiftCalculator.formatTime(it) } ?: "--:--"
                            Text(
                                text = "${if (s.isManual) "Manual" else "Clock In/Out"} · ${ShiftCalculator.formatTime(s.clockInEpochMillis)} – $endStr",
                                color = ShiftPalette.AccentCyan,
                                fontSize = 13.sp
                            )
                        }
                        Text(
                            text = ShiftCalculator.formatCrc(row.netPayCrc),
                            color = ShiftPalette.AccentCyan,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            style = TabularAmountStyle
                        )
                    }

                    GlassCard(
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Text("Duration & Rate", color = ShiftPalette.TextMuted, fontSize = 11.sp)
                        Text(
                            text = "${ShiftCalculator.formatDurationMinutes(row.paidMinutes)} (${ShiftCalculator.formatCrc(s.hourlyRateCrc)}/h)",
                            color = ShiftPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (s.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Note: ${s.notes}", color = ShiftPalette.TextMuted, fontSize = 12.sp)
                        }
                    }

                    if (s.isManual) {
                        SheetActionButton(label = "Edit shift", icon = Icons.Outlined.Edit) {
                            selectedRowForSheet = null
                            editingShift = s
                        }
                    }

                    SheetActionButton(label = "Export week .xlsx", icon = Icons.Outlined.Download) {
                        selectedRowForSheet = null
                        val d = Instant.ofEpochMilli(s.clockInEpochMillis).atZone(zone).toLocalDate()
                        onExportWeekly(d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
                    }

                    Button(
                        onClick = {
                            selectedRowForSheet = null
                            onDeleteShift(s)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ShiftPalette.UnpaidRed),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete shift", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ShiftGlassRowCard(
    row: ShiftSummaryRow,
    onClick: () -> Unit
) {
    val s = row.shift
    GlassCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${ShiftCalculator.formatDayName(s.clockInEpochMillis)}, ${ShiftCalculator.formatDate(s.clockInEpochMillis)}",
                    color = ShiftPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                val endStr = s.clockOutEpochMillis?.let { ShiftCalculator.formatTime(it) } ?: "--:--"
                Text(
                    text = "${ShiftCalculator.formatTime(s.clockInEpochMillis)} – $endStr",
                    color = ShiftPalette.TextMuted,
                    fontSize = 13.sp
                )
                Text(
                    text = "${ShiftCalculator.formatDurationMinutes(row.paidMinutes)} · Break ${s.unpaidBreakMinutes}m",
                    color = ShiftPalette.TextMuted,
                    fontSize = 12.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = ShiftCalculator.formatCrc(row.netPayCrc),
                    color = if (row.deductionsCrc > BigDecimal.ZERO) ShiftPalette.WarningAmber else ShiftPalette.AccentCyan,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    style = TabularAmountStyle
                )
                Spacer(modifier = Modifier.height(6.dp))
                val badgeBg = if (s.isManual) Color(0x263B82F6) else Color(0x2660A5FA)
                val badgeText = if (s.isManual) "MANUAL" else "CLOCK IN/OUT"
                Text(
                    text = badgeText,
                    color = ShiftPalette.AccentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun HistorySummaryStat(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = ShiftPalette.TextMuted, fontSize = 11.sp)
        Text(value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TabularAmountStyle)
    }
}

@Composable
private fun SheetActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x147CB8FF))
            .border(1.dp, ShiftPalette.CardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = ShiftPalette.TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, color = ShiftPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviousShiftFormDialog(
    title: String,
    initialDate: LocalDate,
    initialStart: LocalTime,
    initialEnd: LocalTime,
    initialBreakMinutes: Int,
    initialRate: BigDecimal,
    initialNotes: String,
    showDeductionFields: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        clockInMillis: Long,
        clockOutMillis: Long,
        unpaidBreakMinutes: Int,
        hourlyRateCrc: BigDecimal,
        notes: String,
        deductionAmountCrc: BigDecimal?,
        deductionCategory: DeductionCategory,
        deductionDescription: String
    ) -> Unit
) {
    val context = LocalContext.current
    val zone = ShiftCalculator.zoneId()

    var selectedDate by remember { mutableStateOf(initialDate) }
    var startTime by remember { mutableStateOf(initialStart) }
    var endTime by remember { mutableStateOf(initialEnd) }
    var breakText by remember { mutableStateOf(initialBreakMinutes.toString()) }
    var rateText by remember { mutableStateOf(initialRate.toPlainString()) }
    var notesText by remember { mutableStateOf(initialNotes) }

    var dedAmountText by remember { mutableStateOf("") }
    var dedDescText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(DeductionCategory.ADELANTO) }
    var catMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ShiftPalette.CardSurfaceElevated,
        title = { Text(title, fontWeight = FontWeight.Bold, color = ShiftPalette.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Fecha: $selectedDate", style = MaterialTheme.typography.bodyMedium, color = ShiftPalette.TextPrimary)
                    TextButton(onClick = {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> selectedDate = LocalDate.of(y, m + 1, d) },
                            selectedDate.year,
                            selectedDate.monthValue - 1,
                            selectedDate.dayOfMonth
                        ).show()
                    }) { Text("Elegir fecha", color = ShiftPalette.AccentCyan) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(context, { _, h, min -> startTime = LocalTime.of(h, min) }, startTime.hour, startTime.minute, true).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Entrada ${String.format("%02d:%02d", startTime.hour, startTime.minute)}") }

                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(context, { _, h, min -> endTime = LocalTime.of(h, min) }, endTime.hour, endTime.minute, true).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Salida ${String.format("%02d:%02d", endTime.hour, endTime.minute)}") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = breakText,
                        onValueChange = { breakText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Descanso (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Tarifa ₡/h") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showDeductionFields) {
                    ExposedDropdownMenuBox(
                        expanded = catMenuExpanded,
                        onExpandedChange = { catMenuExpanded = !catMenuExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedCategory.labelEs,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Tipo de deducción (opcional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = catMenuExpanded,
                            onDismissRequest = { catMenuExpanded = false }
                        ) {
                            DeductionCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.labelEs) },
                                    onClick = {
                                        selectedCategory = cat
                                        catMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = dedAmountText,
                            onValueChange = { dedAmountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Monto deducción ₡") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dedDescText,
                            onValueChange = { dedDescText = it },
                            label = { Text("Detalle") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val inMillis = selectedDate.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
                    val outDate = if (endTime.isBefore(startTime)) selectedDate.plusDays(1) else selectedDate
                    val outMillis = outDate.atTime(endTime).atZone(zone).toInstant().toEpochMilli()
                    val breakMins = breakText.toIntOrNull() ?: 0
                    val rate = rateText.toBigDecimalOrNull() ?: initialRate
                    val dedAmt = dedAmountText.toBigDecimalOrNull()
                    onConfirm(inMillis, outMillis, breakMins, rate, notesText, dedAmt, selectedCategory, dedDescText)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShiftPalette.AccentBlue)
            ) {
                Text("Guardar", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = ShiftPalette.TextMuted) }
        }
    )
}
