package com.joshuagomez.shifttracker.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal

@Entity(
    tableName = "shifts",
    indices = [Index(value = ["clockInEpochMillis"]), Index(value = ["isActive"])]
)
data class ShiftEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val clockInEpochMillis: Long,
    val clockOutEpochMillis: Long? = null,
    val unpaidBreakMinutes: Int = 0,
    val hourlyRateCrc: BigDecimal,
    val isManual: Boolean = false,
    val isActive: Boolean = false,
    val notes: String = "",
    val createdAtEpochMillis: Long
)

@Entity(
    tableName = "deductions",
    indices = [Index(value = ["dateEpochMillis"]), Index(value = ["shiftId"])]
)
data class DeductionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val shiftId: Long? = null,
    val category: DeductionCategory,
    val description: String,
    val amountCrc: BigDecimal,
    val dateEpochMillis: Long
)

enum class DeductionCategory(val labelEs: String) {
    ADELANTO("Adelanto"),
    REBAJA("Rebaja"),
    OTRO("Otro descuento")
}

data class AppSettings(
    val hourlyRateCrc: BigDecimal = BigDecimal("1300"),
    val bakeryName: String = "Panadería",
    val employeeName: String = "Joshua Gómez",
    val logoUriString: String? = null,
    val darkThemeEnabled: Boolean = true,
    val overtimeEnabled: Boolean = false,
    val overtimeMultiplier: BigDecimal = BigDecimal("1.5"),
    val regularDailyHours: BigDecimal = BigDecimal("8")
)

data class ShiftSummaryRow(
    val shift: ShiftEntity,
    val grossPayCrc: BigDecimal,
    val deductionsCrc: BigDecimal,
    val netPayCrc: BigDecimal,
    val paidMinutes: Long
)

data class PeriodEarningsSummary(
    val todayGrossCrc: BigDecimal,
    val weekGrossCrc: BigDecimal,
    val monthGrossCrc: BigDecimal,
    val allTimeGrossCrc: BigDecimal,
    val totalDeductionsCrc: BigDecimal,
    val netTotalCrc: BigDecimal,
    val totalPaidHours: BigDecimal,
    val todayPaidMinutes: Long
)

data class AguinaldoPeriodSummary(
    val label: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val computableWagesCrc: BigDecimal,
    val estimatedAguinaldoCrc: BigDecimal,
    val shiftCount: Int
)
