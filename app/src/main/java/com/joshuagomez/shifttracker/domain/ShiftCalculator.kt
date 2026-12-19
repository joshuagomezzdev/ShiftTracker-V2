package com.joshuagomez.shifttracker.domain

import com.joshuagomez.shifttracker.data.model.AguinaldoPeriodSummary
import com.joshuagomez.shifttracker.data.model.AppSettings
import com.joshuagomez.shifttracker.data.model.DeductionEntity
import com.joshuagomez.shifttracker.data.model.PeriodEarningsSummary
import com.joshuagomez.shifttracker.data.model.ShiftEntity
import com.joshuagomez.shifttracker.data.model.ShiftSummaryRow
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.max

object ShiftCalculator {

    private val crcLocale = Locale("es", "CR")
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", crcLocale)
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", crcLocale)
    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", crcLocale)
    private val dayNameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", crcLocale)

    fun zoneId(): ZoneId = ZoneId.systemDefault()

    fun paidMinutes(shift: ShiftEntity, nowMillis: Long = System.currentTimeMillis()): Long {
        val endMillis = if (shift.isActive) nowMillis else (shift.clockOutEpochMillis ?: shift.clockInEpochMillis)
        val totalMillis = max(0L, endMillis - shift.clockInEpochMillis)
        val totalMinutes = totalMillis / 60_000L
        val breakMinutes = max(0, shift.unpaidBreakMinutes).toLong()
        return max(0L, totalMinutes - breakMinutes)
    }

    fun elapsedSecondsForActiveShift(shift: ShiftEntity, nowMillis: Long = System.currentTimeMillis()): Long {
        val totalMillis = max(0L, nowMillis - shift.clockInEpochMillis)
        val breakMillis = max(0, shift.unpaidBreakMinutes).toLong() * 60_000L
        return max(0L, (totalMillis - breakMillis) / 1000L)
    }

    fun formatHms(totalSeconds: Long): String {
        val safe = max(0L, totalSeconds)
        val hrs = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    }

    fun formatHoursDecimal(minutes: Long): BigDecimal {
        return BigDecimal(minutes).divide(BigDecimal("60"), 2, RoundingMode.HALF_UP)
    }

    fun calculateGrossPay(
        shift: ShiftEntity,
        settings: AppSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): BigDecimal {
        val minutes = paidMinutes(shift, nowMillis)
        if (minutes <= 0L) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)

        val hours = BigDecimal(minutes).divide(BigDecimal("60"), 6, RoundingMode.HALF_UP)
        val baseRate = shift.hourlyRateCrc

        if (!settings.overtimeEnabled) {
            return hours.multiply(baseRate).setScale(2, RoundingMode.HALF_UP)
        }

        val regularCap = settings.regularDailyHours.max(BigDecimal.ZERO)
        return if (hours <= regularCap) {
            hours.multiply(baseRate).setScale(2, RoundingMode.HALF_UP)
        } else {
            val regularPay = regularCap.multiply(baseRate)
            val extraHours = hours.subtract(regularCap)
            val extraPay = extraHours.multiply(baseRate).multiply(settings.overtimeMultiplier)
            regularPay.add(extraPay).setScale(2, RoundingMode.HALF_UP)
        }
    }

    fun buildShiftRows(
        shifts: List<ShiftEntity>,
        deductions: List<DeductionEntity>,
        settings: AppSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ShiftSummaryRow> {
        val deductionsByShift = deductions.filter { it.shiftId != null }.groupBy { it.shiftId }
        return shifts.map { shift ->
            val gross = calculateGrossPay(shift, settings, nowMillis)
            val shiftDeductions = deductionsByShift[shift.id].orEmpty()
                .fold(BigDecimal.ZERO) { acc, d -> acc.add(d.amountCrc) }
                .setScale(2, RoundingMode.HALF_UP)
            val net = gross.subtract(shiftDeductions).setScale(2, RoundingMode.HALF_UP)
            ShiftSummaryRow(
                shift = shift,
                grossPayCrc = gross,
                deductionsCrc = shiftDeductions,
                netPayCrc = net,
                paidMinutes = paidMinutes(shift, nowMillis)
            )
        }
    }

    fun calculatePeriodSummary(
        completedShifts: List<ShiftEntity>,
        activeShift: ShiftEntity?,
        deductions: List<DeductionEntity>,
        settings: AppSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): PeriodEarningsSummary {
        val zone = zoneId()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val startOfDayMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDayMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        // Weekly pay on Mondays: week runs Monday 00:00 to next Monday 00:00
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val startOfWeekMillis = monday.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfWeekMillis = monday.plusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val firstOfMonth = today.withDayOfMonth(1)
        val startOfMonthMillis = firstOfMonth.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfMonthMillis = firstOfMonth.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()

        var todayGross = BigDecimal.ZERO
        var weekGross = BigDecimal.ZERO
        var monthGross = BigDecimal.ZERO
        var allTimeGross = BigDecimal.ZERO
        var totalPaidMinutes = 0L
        var todayPaidMins = 0L

        for (shift in completedShifts) {
            val gross = calculateGrossPay(shift, settings, nowMillis)
            val mins = paidMinutes(shift, nowMillis)
            allTimeGross = allTimeGross.add(gross)
            totalPaidMinutes += mins

            val t = shift.clockInEpochMillis
            if (t in startOfDayMillis until endOfDayMillis) {
                todayGross = todayGross.add(gross)
                todayPaidMins += mins
            }
            if (t in startOfWeekMillis until endOfWeekMillis) {
                weekGross = weekGross.add(gross)
            }
            if (t in startOfMonthMillis until endOfMonthMillis) {
                monthGross = monthGross.add(gross)
            }
        }

        if (activeShift != null) {
            val activeGross = calculateGrossPay(activeShift, settings, nowMillis)
            val activeMins = paidMinutes(activeShift, nowMillis)
            allTimeGross = allTimeGross.add(activeGross)
            totalPaidMinutes += activeMins
            if (activeShift.clockInEpochMillis in startOfDayMillis until endOfDayMillis) {
                todayGross = todayGross.add(activeGross)
                todayPaidMins += activeMins
            }
            if (activeShift.clockInEpochMillis in startOfWeekMillis until endOfWeekMillis) {
                weekGross = weekGross.add(activeGross)
            }
            if (activeShift.clockInEpochMillis in startOfMonthMillis until endOfMonthMillis) {
                monthGross = monthGross.add(activeGross)
            }
        }

        val totalDeductions = deductions.fold(BigDecimal.ZERO) { acc, d -> acc.add(d.amountCrc) }
            .setScale(2, RoundingMode.HALF_UP)
        val netTotal = allTimeGross.subtract(totalDeductions).setScale(2, RoundingMode.HALF_UP)

        return PeriodEarningsSummary(
            todayGrossCrc = todayGross.setScale(2, RoundingMode.HALF_UP),
            weekGrossCrc = weekGross.setScale(2, RoundingMode.HALF_UP),
            monthGrossCrc = monthGross.setScale(2, RoundingMode.HALF_UP),
            allTimeGrossCrc = allTimeGross.setScale(2, RoundingMode.HALF_UP),
            totalDeductionsCrc = totalDeductions,
            netTotalCrc = netTotal,
            totalPaidHours = formatHoursDecimal(totalPaidMinutes),
            todayPaidMinutes = todayPaidMins
        )
    }

    // Costa Rica Aguinaldo period: Dec 1 (year-1) to Nov 30 (year)
    fun aguinaldoPeriodBounds(referenceDate: LocalDate): Pair<LocalDate, LocalDate> {
        return if (referenceDate.monthValue == 12) {
            val start = LocalDate.of(referenceDate.year, 12, 1)
            val end = LocalDate.of(referenceDate.year + 1, 11, 30)
            start to end
        } else {
            val start = LocalDate.of(referenceDate.year - 1, 12, 1)
            val end = LocalDate.of(referenceDate.year, 11, 30)
            start to end
        }
    }

    fun calculateAguinaldoPeriods(
        completedShifts: List<ShiftEntity>,
        settings: AppSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AguinaldoPeriodSummary> {
        val zone = zoneId()
        val currentDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val (curStart, curEnd) = aguinaldoPeriodBounds(currentDate)

        // Build list of periods present in shifts + current period
        val periodStarts = linkedSetOf<LocalDate>()
        periodStarts.add(curStart)

        for (s in completedShifts) {
            val d = Instant.ofEpochMilli(s.clockInEpochMillis).atZone(zone).toLocalDate()
            val (pStart, _) = aguinaldoPeriodBounds(d)
            periodStarts.add(pStart)
        }

        return periodStarts.sortedDescending().map { startDate ->
            val endDate = LocalDate.of(startDate.year + 1, 11, 30)
            val startMillis = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val endExclusiveMillis = endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

            val matching = completedShifts.filter {
                it.clockInEpochMillis >= startMillis && it.clockInEpochMillis < endExclusiveMillis
            }
            val wages = matching.fold(BigDecimal.ZERO) { acc, shift ->
                acc.add(calculateGrossPay(shift, settings, nowMillis))
            }.setScale(2, RoundingMode.HALF_UP)

            val estimated = wages.divide(BigDecimal("12"), 2, RoundingMode.HALF_UP)
            val label = "01/12/${startDate.year} al 30/11/${endDate.year}"

            AguinaldoPeriodSummary(
                label = label,
                startEpochMillis = startMillis,
                endEpochMillis = endExclusiveMillis - 1,
                computableWagesCrc = wages,
                estimatedAguinaldoCrc = estimated,
                shiftCount = matching.size
            )
        }
    }

    fun formatCrc(amount: BigDecimal): String {
        val formatter = NumberFormat.getCurrencyInstance(crcLocale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return formatter.format(amount)
    }

    fun formatDate(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId()).toLocalDate().format(dateFormatter)

    fun formatTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId()).toLocalTime().format(timeFormatter)

    fun formatDateTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId()).toLocalDateTime().format(dateTimeFormatter)

    fun formatDayName(epochMillis: Long): String {
        val raw = Instant.ofEpochMilli(epochMillis).atZone(zoneId()).toLocalDate().format(dayNameFormatter)
        return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(crcLocale) else it.toString() }
    }

    fun formatDurationMinutes(minutes: Long): String {
        val safe = max(0L, minutes)
        val h = safe / 60L
        val m = safe % 60L
        return "${h}h ${m}m"
    }

    fun daysBetween(startMillis: Long, endMillis: Long): Long {
        val z = zoneId()
        val d1 = Instant.ofEpochMilli(startMillis).atZone(z).toLocalDate()
        val d2 = Instant.ofEpochMilli(endMillis).atZone(z).toLocalDate()
        return ChronoUnit.DAYS.between(d1, d2)
    }
}
