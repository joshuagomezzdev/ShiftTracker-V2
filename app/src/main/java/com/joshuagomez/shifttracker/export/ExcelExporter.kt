package com.joshuagomez.shifttracker.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.joshuagomez.shifttracker.R
import com.joshuagomez.shifttracker.data.model.AppSettings
import com.joshuagomez.shifttracker.data.model.DeductionEntity
import com.joshuagomez.shifttracker.data.model.ShiftEntity
import com.joshuagomez.shifttracker.domain.ShiftCalculator
import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class ExcelExporter(private val context: Context) {

    fun exportWeeklyReport(
        weekStart: LocalDate,
        shifts: List<ShiftEntity>,
        deductions: List<DeductionEntity>,
        settings: AppSettings
    ): Result<File> {
        val weekEnd = weekStart.plusDays(6)
        val zone = ShiftCalculator.zoneId()
        val startMillis = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val endExclusiveMillis = weekEnd.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val weekShifts = shifts.filter {
            !it.isActive && it.clockInEpochMillis >= startMillis && it.clockInEpochMillis < endExclusiveMillis
        }.sortedBy { it.clockInEpochMillis }

        val weekDeductions = deductions.filter {
            it.dateEpochMillis >= startMillis && it.dateEpochMillis < endExclusiveMillis
        }

        val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale("es", "CR"))
        val periodLabel = "Semana del ${weekStart.format(fmt)} al ${weekEnd.format(fmt)}"
        val fileName = "ShiftTracker_Semanal_${weekStart.toString().replace("-", "")}.xlsx"

        return buildWorkbookFile(
            sheetTitle = "Reporte Semanal",
            periodLabel = periodLabel,
            fileName = fileName,
            filteredShifts = weekShifts,
            filteredDeductions = weekDeductions,
            settings = settings
        )
    }

    fun exportMonthlyReport(
        yearMonthDate: LocalDate,
        shifts: List<ShiftEntity>,
        deductions: List<DeductionEntity>,
        settings: AppSettings
    ): Result<File> {
        val monthStart = yearMonthDate.withDayOfMonth(1)
        val monthEnd = monthStart.plusMonths(1).minusDays(1)
        val zone = ShiftCalculator.zoneId()
        val startMillis = monthStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val endExclusiveMillis = monthStart.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val monthShifts = shifts.filter {
            !it.isActive && it.clockInEpochMillis >= startMillis && it.clockInEpochMillis < endExclusiveMillis
        }.sortedBy { it.clockInEpochMillis }

        val monthDeductions = deductions.filter {
            it.dateEpochMillis >= startMillis && it.dateEpochMillis < endExclusiveMillis
        }

        val fmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es", "CR"))
        val periodLabel = "Mes: ${monthStart.format(fmt).replaceFirstChar { it.titlecase() }}"
        val fileName = "ShiftTracker_Mensual_${monthStart.year}_${String.format(Locale.US, "%02d", monthStart.monthValue)}.xlsx"

        return buildWorkbookFile(
            sheetTitle = "Reporte Mensual",
            periodLabel = periodLabel,
            fileName = fileName,
            filteredShifts = monthShifts,
            filteredDeductions = monthDeductions,
            settings = settings
        )
    }

    private fun buildWorkbookFile(
        sheetTitle: String,
        periodLabel: String,
        fileName: String,
        filteredShifts: List<ShiftEntity>,
        filteredDeductions: List<DeductionEntity>,
        settings: AppSettings
    ): Result<File> {
        return runCatching {
            val workbook = XSSFWorkbook()
            val sheet = workbook.createSheet(sheetTitle)

            // Styles
            val navyFont = workbook.createFont().apply {
                bold = true
                fontHeightInPoints = 14
                color = IndexedColors.WHITE.index
            }
            val headerFont = workbook.createFont().apply {
                bold = true
                fontHeightInPoints = 10
                color = IndexedColors.WHITE.index
            }
            val metaBoldFont = workbook.createFont().apply {
                bold = true
                fontHeightInPoints = 10
                color = IndexedColors.DARK_BLUE.index
            }
            val regularFont = workbook.createFont().apply {
                fontHeightInPoints = 10
                color = IndexedColors.BLACK.index
            }
            val totalFont = workbook.createFont().apply {
                bold = true
                fontHeightInPoints = 10
                color = IndexedColors.DARK_BLUE.index
            }

            val bannerStyle = workbook.createCellStyle().apply {
                fillForegroundColor = IndexedColors.DARK_BLUE.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                setFont(navyFont)
                alignment = HorizontalAlignment.LEFT
                verticalAlignment = VerticalAlignment.CENTER
            }

            val tableHeaderStyle = workbook.createCellStyle().apply {
                fillForegroundColor = IndexedColors.GREY_80_PERCENT.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                setFont(headerFont)
                alignment = HorizontalAlignment.CENTER
                verticalAlignment = VerticalAlignment.CENTER
                borderTop = BorderStyle.THIN
                borderBottom = BorderStyle.THIN
                borderLeft = BorderStyle.THIN
                borderRight = BorderStyle.THIN
            }

            fun dataCellStyle(align: HorizontalAlignment, formatString: String? = null, isBold: Boolean = false) =
                workbook.createCellStyle().apply {
                    setFont(if (isBold) totalFont else regularFont)
                    alignment = align
                    verticalAlignment = VerticalAlignment.CENTER
                    borderTop = BorderStyle.THIN
                    borderBottom = BorderStyle.THIN
                    borderLeft = BorderStyle.THIN
                    borderRight = BorderStyle.THIN
                    if (isBold) {
                        fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
                        fillPattern = FillPatternType.SOLID_FOREGROUND
                    }
                    if (formatString != null) {
                        dataFormat = workbook.createDataFormat().getFormat(formatString)
                    }
                }

            val textCenterStyle = dataCellStyle(HorizontalAlignment.CENTER)
            val textLeftStyle = dataCellStyle(HorizontalAlignment.LEFT)
            val hoursStyle = dataCellStyle(HorizontalAlignment.RIGHT, "0.00")
              val currencyStyle = dataCellStyle(HorizontalAlignment.RIGHT, "\"₡\"#,##0.00")
            val totalHoursStyle = dataCellStyle(HorizontalAlignment.RIGHT, "0.00", isBold = true)
              val totalCurrencyStyle = dataCellStyle(HorizontalAlignment.RIGHT, "\"₡\"#,##0.00", isBold = true)
            val totalLabelStyle = dataCellStyle(HorizontalAlignment.RIGHT, isBold = true)

            // Banner row (Row 0)
            sheet.addMergedRegion(CellRangeAddress(0, 0, 2, 9))
            val row0 = sheet.createRow(0).apply { heightInPoints = 32f }
            row0.createCell(2).apply {
                setCellValue("SHIFT TRACKER — ${settings.bakeryName.uppercase(Locale("es", "CR"))}")
                cellStyle = bannerStyle
            }

            // Metadata rows (Rows 1..4)
            val generatedStr = ShiftCalculator.formatDateTime(System.currentTimeMillis())
            val metaRows = listOf(
                "Panadería:" to settings.bakeryName,
                "Empleado:" to settings.employeeName,
                "Período:" to periodLabel,
                "Fecha de generación:" to generatedStr
            )
            metaRows.forEachIndexed { idx, (label, value) ->
                val r = sheet.createRow(idx + 1).apply { heightInPoints = 18f }
                r.createCell(2).apply {
                    setCellValue(label)
                    cellStyle = workbook.createCellStyle().apply { setFont(metaBoldFont) }
                }
                r.createCell(3).apply {
                    setCellValue(value)
                    cellStyle = workbook.createCellStyle().apply { setFont(regularFont) }
                }
            }

            // Insert logo image (custom if configured, otherwise fallback drawable)
            loadLogoPngBytes(settings.logoUriString)?.let { pngBytes ->
                val pictureIdx = workbook.addPicture(pngBytes, XSSFWorkbook.PICTURE_TYPE_PNG)
                val drawing = sheet.createDrawingPatriarch()
                val anchor = workbook.creationHelper.createClientAnchor().apply {
                    setCol1(0)
                    setRow1(0)
                    setCol2(2)
                    setRow2(5)
                }
                drawing.createPicture(anchor, pictureIdx)
            }

            // Table header on Row 6
            val headers = listOf(
                "Fecha",
                "Día",
                "Hora de entrada",
                "Hora de salida",
                "Descansos",
                "Horas trabajadas",
                "Tarifa por hora",
                "Salario bruto",
                "Deducciones",
                "Salario neto"
            )
            val headerRowIdx = 6
            val headerRow = sheet.createRow(headerRowIdx).apply { heightInPoints = 24f }
            headers.forEachIndexed { colIdx, title ->
                headerRow.createCell(colIdx).apply {
                    setCellValue(title)
                    cellStyle = tableHeaderStyle
                }
            }

            // Group deductions by shiftId; also collect unassigned deductions in the period
            val dedByShift = filteredDeductions.filter { it.shiftId != null }.groupBy { it.shiftId }
            val unassignedDedTotal = filteredDeductions.filter { it.shiftId == null }
                .fold(java.math.BigDecimal.ZERO) { acc, d -> acc.add(d.amountCrc) }

            val firstDataRowIdx = headerRowIdx + 1
            var currentRowIdx = firstDataRowIdx

            for (shift in filteredShifts) {
                val r = sheet.createRow(currentRowIdx).apply { heightInPoints = 20f }
                val paidMins = ShiftCalculator.paidMinutes(shift)
                val paidHoursDouble = paidMins / 60.0
                val rateDouble = shift.hourlyRateCrc.toDouble()
                val grossVal = ShiftCalculator.calculateGrossPay(shift, settings)
                val shiftDedVal = dedByShift[shift.id].orEmpty()
                    .fold(java.math.BigDecimal.ZERO) { acc, d -> acc.add(d.amountCrc) }

                r.createCell(0).apply {
                    setCellValue(ShiftCalculator.formatDate(shift.clockInEpochMillis))
                    cellStyle = textCenterStyle
                }
                r.createCell(1).apply {
                    setCellValue(ShiftCalculator.formatDayName(shift.clockInEpochMillis))
                    cellStyle = textLeftStyle
                }
                r.createCell(2).apply {
                    setCellValue(ShiftCalculator.formatTime(shift.clockInEpochMillis))
                    cellStyle = textCenterStyle
                }
                r.createCell(3).apply {
                    setCellValue(shift.clockOutEpochMillis?.let { ShiftCalculator.formatTime(it) } ?: "--:--")
                    cellStyle = textCenterStyle
                }
                r.createCell(4).apply {
                    setCellValue("${shift.unpaidBreakMinutes} min")
                    cellStyle = textCenterStyle
                }
                r.createCell(5).apply {
                    setCellValue(paidHoursDouble)
                    cellStyle = hoursStyle
                }
                r.createCell(6).apply {
                    setCellValue(rateDouble)
                    cellStyle = currencyStyle
                }
                // Gross formula: Horas trabajadas * Tarifa por hora (or explicit calculated fallback)
                val excelRowNum = currentRowIdx + 1
                r.createCell(7).apply {
                    cellFormula = "F$excelRowNum*G$excelRowNum"
                    cellStyle = currencyStyle
                }
                r.createCell(8).apply {
                    setCellValue(shiftDedVal.toDouble())
                    cellStyle = currencyStyle
                }
                r.createCell(9).apply {
                    cellFormula = "H$excelRowNum-I$excelRowNum"
                    cellStyle = currencyStyle
                }
                currentRowIdx++
            }

            if (unassignedDedTotal > java.math.BigDecimal.ZERO) {
                val r = sheet.createRow(currentRowIdx).apply { heightInPoints = 20f }
                r.createCell(0).apply {
                    setCellValue(periodLabel)
                    cellStyle = textLeftStyle
                }
                r.createCell(1).apply { setCellValue("Ajuste/Deducción"); cellStyle = textLeftStyle }
                for (c in 2..4) r.createCell(c).apply { setCellValue("-"); cellStyle = textCenterStyle }
                r.createCell(5).apply { setCellValue(0.0); cellStyle = hoursStyle }
                r.createCell(6).apply { setCellValue(0.0); cellStyle = currencyStyle }
                r.createCell(7).apply { setCellValue(0.0); cellStyle = currencyStyle }
                r.createCell(8).apply { setCellValue(unassignedDedTotal.toDouble()); cellStyle = currencyStyle }
                r.createCell(9).apply {
                    val excelRowNum = currentRowIdx + 1
                    cellFormula = "H$excelRowNum-I$excelRowNum"
                    cellStyle = currencyStyle
                }
                currentRowIdx++
            }

            val lastDataRowIdx = currentRowIdx - 1

            // Totals Row (Summary)
            val totalRow = sheet.createRow(currentRowIdx).apply { heightInPoints = 22f }
            totalRow.createCell(4).apply {
                setCellValue("TOTALES:")
                cellStyle = totalLabelStyle
            }
            if (lastDataRowIdx >= firstDataRowIdx) {
                val rStart = firstDataRowIdx + 1
                val rEnd = lastDataRowIdx + 1
                totalRow.createCell(5).apply {
                    cellFormula = "SUM(F$rStart:F$rEnd)"
                    cellStyle = totalHoursStyle
                }
                totalRow.createCell(6).apply {
                    setCellValue("")
                    cellStyle = totalLabelStyle
                }
                totalRow.createCell(7).apply {
                    cellFormula = "SUM(H$rStart:H$rEnd)"
                    cellStyle = totalCurrencyStyle
                }
                totalRow.createCell(8).apply {
                    cellFormula = "SUM(I$rStart:I$rEnd)"
                    cellStyle = totalCurrencyStyle
                }
                totalRow.createCell(9).apply {
                    cellFormula = "SUM(J$rStart:J$rEnd)"
                    cellStyle = totalCurrencyStyle
                }
            } else {
                totalRow.createCell(5).apply { setCellValue(0.0); cellStyle = totalHoursStyle }
                totalRow.createCell(6).apply { setCellValue(""); cellStyle = totalLabelStyle }
                totalRow.createCell(7).apply { setCellValue(0.0); cellStyle = totalCurrencyStyle }
                totalRow.createCell(8).apply { setCellValue(0.0); cellStyle = totalCurrencyStyle }
                totalRow.createCell(9).apply { setCellValue(0.0); cellStyle = totalCurrencyStyle }
            }

            // Explicit column widths (avoiding AWT autosize issues on Android)
            val colWidths = listOf(14, 14, 15, 15, 13, 18, 17, 17, 16, 17)
            colWidths.forEachIndexed { idx, chars ->
                sheet.setColumnWidth(idx, chars * 256)
            }

            val outDir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
            val outFile = File(outDir, fileName)
            FileOutputStream(outFile).use { fos ->
                workbook.write(fos)
            }
            workbook.close()
            outFile
        }
    }

    private fun loadLogoPngBytes(logoUriString: String?): ByteArray? {
        return runCatching {
            val bitmap: Bitmap? = if (!logoUriString.isNullOrBlank()) {
                val uri = Uri.parse(logoUriString)
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            } else {
                val drawable = ContextCompat.getDrawable(context, R.drawable.ic_placeholder_bakery)
                drawable?.let {
                    val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    it.setBounds(0, 0, 128, 128)
                    it.draw(canvas)
                    bmp
                }
            }
            bitmap?.let { bmp ->
                val scaled = Bitmap.createScaledBitmap(bmp, 120, 120, true)
                ByteArrayOutputStream().use { baos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 95, baos)
                    baos.toByteArray()
                }
            }
        }.getOrNull()
    }

    fun shareXlsxFile(file: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
