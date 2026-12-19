package com.joshuagomez.shifttracker.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joshuagomez.shifttracker.data.model.ShiftSummaryRow
import com.joshuagomez.shifttracker.domain.ShiftCalculator
import com.joshuagomez.shifttracker.ui.components.*
import com.joshuagomez.shifttracker.ui.viewmodel.ShiftUiState
import com.joshuagomez.shifttracker.ui.theme.ShiftPalette
import com.joshuagomez.shifttracker.ui.theme.TabularAmountStyle
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun DashboardScreen(
    state: ShiftUiState,
    onClockIn: () -> Unit,
    onClockOut: (unpaidBreakMinutes: Int, notes: String) -> Unit,
    onOpenAddPreviousShift: () -> Unit,
    onOpenAguinaldo: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onOpenDeductions: () -> Unit = {}
) {
    val isWorking = state.activeShift != null
    var showClockOutDialog by remember { mutableStateOf(false) }
    var selectedPeriodIndex by remember { mutableIntStateOf(0) }

    val zone = ShiftCalculator.zoneId()
    val today = Instant.ofEpochMilli(state.nowMillis).atZone(zone).toLocalDate()
    val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val lastMonday = thisMonday.minusWeeks(1)

    val periodBounds = remember(selectedPeriodIndex, today) {
        when (selectedPeriodIndex) {
            0, 1 -> thisMonday to thisMonday.plusDays(6)
            2 -> lastMonday to lastMonday.plusDays(6)
            else -> today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
        }
    }

    val prevBounds = remember(selectedPeriodIndex, today) {
        when (selectedPeriodIndex) {
            0, 1 -> lastMonday to lastMonday.plusDays(6)
            2 -> lastMonday.minusWeeks(1) to lastMonday.minusWeeks(1).plusDays(6)
            else -> {
                val prevMonth = today.minusMonths(1)
                prevMonth.withDayOfMonth(1) to prevMonth.withDayOfMonth(prevMonth.lengthOfMonth())
            }
        }
    }

    val currentRows = remember(state.shiftRows, periodBounds) {
        state.shiftRows.filter { row ->
            val d = Instant.ofEpochMilli(row.shift.clockInEpochMillis).atZone(zone).toLocalDate()
            !d.isBefore(periodBounds.first) && !d.isAfter(periodBounds.second)
        }
    }

    val prevRows = remember(state.shiftRows, prevBounds) {
        state.shiftRows.filter { row ->
            val d = Instant.ofEpochMilli(row.shift.clockInEpochMillis).atZone(zone).toLocalDate()
            !d.isBefore(prevBounds.first) && !d.isAfter(prevBounds.second)
        }
    }

    val activePeriodGross = remember(state.activeShift, state.nowMillis, periodBounds, state.settings) {
        val active = state.activeShift ?: return@remember BigDecimal.ZERO
        val d = Instant.ofEpochMilli(active.clockInEpochMillis).atZone(zone).toLocalDate()
        if (!d.isBefore(periodBounds.first) && !d.isAfter(periodBounds.second)) {
            ShiftCalculator.calculateGrossPay(active, state.settings, state.nowMillis)
        } else BigDecimal.ZERO
    }

    val activePeriodMinutes = remember(state.activeShift, state.nowMillis, periodBounds) {
        val active = state.activeShift ?: return@remember 0L
        val d = Instant.ofEpochMilli(active.clockInEpochMillis).atZone(zone).toLocalDate()
        if (!d.isBefore(periodBounds.first) && !d.isAfter(periodBounds.second)) {
            ShiftCalculator.paidMinutes(active, state.nowMillis)
        } else 0L
    }

    val periodGross = currentRows.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.grossPayCrc) }.add(activePeriodGross)
    val periodMinutes = currentRows.sumOf { it.paidMinutes } + activePeriodMinutes
    val prevGross = prevRows.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.grossPayCrc) }
    val prevMinutes = prevRows.sumOf { it.paidMinutes }

    val deltaGross = periodGross.subtract(prevGross)
    val deltaMinutes = periodMinutes - prevMinutes
    val isDeltaPositive = deltaGross >= BigDecimal.ZERO
    val deltaPercentText = if (prevGross > BigDecimal.ZERO) {
        val pct = deltaGross.multiply(BigDecimal("100")).divide(prevGross, 0, RoundingMode.HALF_UP)
        if (pct >= BigDecimal.ZERO) "+$pct%" else "$pct%"
    } else {
        if (periodGross > BigDecimal.ZERO) "+100%" else "0%"
    }

    val rangeFormatter = remember { DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH) }
    val periodRangeLabel = "${periodBounds.first.format(rangeFormatter)} – ${periodBounds.second.format(rangeFormatter)}"

    val dailyBars = remember(currentRows, periodBounds, today, state.activeShift, state.nowMillis, state.settings) {
        val chartStart = if (selectedPeriodIndex == 3) today.minusDays(6) else periodBounds.first
        (0..6).map { offset ->
            val date = chartStart.plusDays(offset.toLong())
            val dayRows = currentRows.filter {
                Instant.ofEpochMilli(it.shift.clockInEpochMillis).atZone(zone).toLocalDate() == date
            }
            var total = dayRows.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.grossPayCrc) }
            val active = state.activeShift
            if (active != null && Instant.ofEpochMilli(active.clockInEpochMillis).atZone(zone).toLocalDate() == date) {
                total = total.add(ShiftCalculator.calculateGrossPay(active, state.settings, state.nowMillis))
            }
            val label = if (total > BigDecimal.ZERO) {
                "₡${total.setScale(0, RoundingMode.HALF_UP).toPlainString()}"
            } else "₡0"
            DailyBarItem(
                dayLabel = date.dayOfMonth.toString(),
                amountLabel = label,
                value = total.toFloat(),
                isHighlighted = date == today
            )
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "clock_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    if (showClockOutDialog && state.activeShift != null) {
        var breakText by remember { mutableStateOf(state.activeShift.unpaidBreakMinutes.toString()) }
        var notesText by remember { mutableStateOf(state.activeShift.notes) }

        AlertDialog(
            onDismissRequest = { showClockOutDialog = false },
            containerColor = ShiftPalette.CardSurfaceElevated,
            title = { Text("Confirmar CLOCK OUT", fontWeight = FontWeight.Bold, color = ShiftPalette.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "¿Deseás finalizar la jornada iniciada a las ${ShiftCalculator.formatTime(state.activeShift.clockInEpochMillis)}?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ShiftPalette.TextMuted
                    )
                    OutlinedTextField(
                        value = breakText,
                        onValueChange = { breakText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Descanso no pagado (minutos)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notas del turno (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val mins = breakText.toIntOrNull() ?: 0
                        showClockOutDialog = false
                        onClockOut(mins, notesText)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShiftPalette.UnpaidRed, contentColor = Color.White)
                ) {
                    Text("Confirmar CLOCK OUT")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClockOutDialog = false }) {
                    Text("Cancelar", color = ShiftPalette.TextMuted)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ShiftPalette.ScreenBackgroundBrush),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header: Bakery Title + Logo + Quick Shortcuts (Aguinaldo & About)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    BakeryLogoAvatar(
                        logoUriString = state.settings.logoUriString,
                        bakeryName = state.settings.bakeryName,
                        size = 44.dp
                    )
                    Column {
                        Text(
                            text = "${state.settings.bakeryName} «${state.settings.employeeName}»",
                            color = ShiftPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = ShiftCalculator.formatDayName(state.nowMillis) + ", " + ShiftCalculator.formatDate(state.nowMillis),
                            color = ShiftPalette.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeaderIconBadge(icon = Icons.Outlined.CardGiftcard, contentDescription = "Aguinaldo", onClick = onOpenAguinaldo)
                    HeaderIconBadge(icon = Icons.Outlined.Info, contentDescription = "Acerca de", onClick = onOpenAbout)
                }
            }
        }

        // Primary Action Card: Clock In / Active Timer + Quick Log / Log Shift
        item {
            GlassCard(
                borderBrush = if (isWorking) {
                    Brush.verticalGradient(listOf(ShiftPalette.AccentCyan, ShiftPalette.AccentBlue.copy(alpha = 0.35f)))
                } else {
                    Brush.verticalGradient(listOf(ShiftPalette.CardBorder, Color(0x0A7CB8FF)))
                }
            ) {
                if (isWorking && state.activeShift != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(ShiftPalette.AccentCyan.copy(alpha = pulseAlpha))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "WORKING · Entrada ${ShiftCalculator.formatTime(state.activeShift.clockInEpochMillis)}",
                                color = ShiftPalette.AccentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = ShiftCalculator.formatHms(state.activeElapsedSeconds),
                            color = ShiftPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isWorking) {
                                Brush.horizontalGradient(listOf(ShiftPalette.UnpaidRed, Color(0xFFDC2626)))
                            } else {
                                ShiftPalette.PrimaryActionBrush
                            }
                        )
                        .clickable {
                            if (isWorking) showClockOutDialog = true else onClockIn()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isWorking) Icons.Outlined.StopCircle else Icons.Outlined.AccessTime,
                            contentDescription = null,
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isWorking) "Clock Out" else "Clock In",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryGlassButton(
                        label = "Quick Log",
                        icon = Icons.Outlined.PlaylistAddCheck,
                        onClick = onOpenAddPreviousShift,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryGlassButton(
                        label = "Log Shift",
                        icon = Icons.Outlined.Add,
                        onClick = onOpenAddPreviousShift,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Analytics Card: Period Filter + Earnings Total + Animated Bars + Delta + Gross/Deductions
        item {
            GlassCard {
                PeriodFilterRow(
                    options = listOf("Current Period", "This Week", "Last Week", "This Month"),
                    selectedIndex = selectedPeriodIndex,
                    onSelect = { selectedPeriodIndex = it }
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = periodRangeLabel,
                            color = ShiftPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${ShiftCalculator.formatDurationMinutes(periodMinutes)} worked",
                            color = ShiftPalette.TextMuted,
                            fontSize = 13.sp
                        )
                    }
                    AnimatedContent(
                        targetState = ShiftCalculator.formatCrc(periodGross),
                        label = "period_total"
                    ) { totalText ->
                        Text(
                            text = totalText,
                            color = ShiftPalette.AccentCyan,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            style = TabularAmountStyle
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                AnimatedEarningsBarChart(items = dailyBars)

                Spacer(modifier = Modifier.height(16.dp))

                // Comparison Pill vs Last Period
                val deltaColor = if (isDeltaPositive) ShiftPalette.AccentCyan else ShiftPalette.WarningAmber
                val deltaBg = if (isDeltaPositive) Color(0x263B82F6) else Color(0x26F59E0B)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x147CB8FF))
                        .border(1.dp, ShiftPalette.CardBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(deltaBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDeltaPositive) Icons.Outlined.TrendingUp else Icons.Outlined.TrendingDown,
                            contentDescription = null,
                            tint = deltaColor
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val sign = if (deltaGross > BigDecimal.ZERO) "+" else ""
                            Text(
                                text = "$sign${ShiftCalculator.formatCrc(deltaGross)}",
                                color = deltaColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                style = TabularAmountStyle
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = deltaPercentText,
                                color = deltaColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(deltaBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        val minSign = if (deltaMinutes > 0) "+" else if (deltaMinutes < 0) "-" else ""
                        Text(
                            text = "vs last period · $minSign${ShiftCalculator.formatDurationMinutes(kotlin.math.abs(deltaMinutes))}",
                            color = ShiftPalette.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Split Summary: Net Earned vs Deductions
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Net Earned", color = ShiftPalette.TextMuted, fontSize = 13.sp)
                        Text(
                            text = ShiftCalculator.formatCrc(state.periodSummary.netTotalCrc),
                            color = ShiftPalette.AccentCyan,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            style = TabularAmountStyle
                        )
                        Text(
                            text = "${state.periodSummary.totalPaidHours}h total",
                            color = ShiftPalette.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Deductions", color = ShiftPalette.TextMuted, fontSize = 13.sp)
                        Text(
                            text = ShiftCalculator.formatCrc(state.periodSummary.totalDeductionsCrc),
                            color = ShiftPalette.UnpaidRed,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            style = TabularAmountStyle
                        )
                        Text(
                            text = "${state.deductions.size} entries",
                            color = ShiftPalette.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Remaining / Aguinaldo Summary Card
        item {
            val currentAguinaldo = state.aguinaldoPeriods.firstOrNull()
            GlassCard(onClick = onOpenAguinaldo) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Estimated Aguinaldo (÷ 12)",
                            color = ShiftPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${currentAguinaldo?.shiftCount ?: state.completedShifts.size} shifts · tap to view details",
                            color = ShiftPalette.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = ShiftCalculator.formatCrc(currentAguinaldo?.estimatedAguinaldoCrc ?: BigDecimal.ZERO),
                        color = ShiftPalette.AccentCyan,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        style = TabularAmountStyle
                    )
                }
            }
        }

        // Recent Shifts Card
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent shifts",
                        color = ShiftPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "See all",
                        color = ShiftPalette.AccentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onOpenHistory)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                val recent: List<ShiftSummaryRow> = state.shiftRows.take(3)
                if (recent.isEmpty()) {
                    Text(
                        text = "No shifts logged yet. Tap Clock In or Log Shift to begin.",
                        color = ShiftPalette.TextMuted,
                        fontSize = 13.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        recent.forEach { row: ShiftSummaryRow ->
                            RecentShiftRowItem(row = row, onClick = onOpenHistory)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentShiftRowItem(
    row: ShiftSummaryRow,
    onClick: () -> Unit
) {
    val s = row.shift
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "${ShiftCalculator.formatDayName(s.clockInEpochMillis)}, ${ShiftCalculator.formatDate(s.clockInEpochMillis)}",
                color = ShiftPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            val endStr = s.clockOutEpochMillis?.let { ShiftCalculator.formatTime(it) } ?: "--:--"
            Text(
                text = "${ShiftCalculator.formatTime(s.clockInEpochMillis)} – $endStr · ${ShiftCalculator.formatDurationMinutes(row.paidMinutes)}",
                color = ShiftPalette.TextMuted,
                fontSize = 12.sp
            )
        }
        Text(
            text = ShiftCalculator.formatCrc(row.netPayCrc),
            color = if (row.deductionsCrc > BigDecimal.ZERO) ShiftPalette.WarningAmber else ShiftPalette.AccentCyan,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            style = TabularAmountStyle
        )
    }
}

@Composable
private fun SecondaryGlassButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x147CB8FF))
            .border(1.dp, ShiftPalette.CardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = ShiftPalette.TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, color = ShiftPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HeaderIconBadge(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x1A7CB8FF))
            .border(1.dp, ShiftPalette.CardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = ShiftPalette.TextPrimary, modifier = Modifier.size(18.dp))
    }
}
