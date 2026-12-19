package com.joshuagomez.shifttracker.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.joshuagomez.shifttracker.data.model.AguinaldoPeriodSummary
import com.joshuagomez.shifttracker.data.model.AppSettings
import com.joshuagomez.shifttracker.data.model.DeductionCategory
import com.joshuagomez.shifttracker.data.model.DeductionEntity
import com.joshuagomez.shifttracker.data.model.PeriodEarningsSummary
import com.joshuagomez.shifttracker.data.model.ShiftEntity
import com.joshuagomez.shifttracker.data.model.ShiftSummaryRow
import com.joshuagomez.shifttracker.data.repository.ShiftRepository
import com.joshuagomez.shifttracker.domain.ShiftCalculator
import com.joshuagomez.shifttracker.export.ExcelExporter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

enum class HistoryFilterMode(val labelEs: String) {
    DAY("Día"),
    WEEK("Semana"),
    MONTH("Mes"),
    YEAR("Año")
}

data class ShiftUiState(
    val nowMillis: Long = System.currentTimeMillis(),
    val activeShift: ShiftEntity? = null,
    val activeElapsedSeconds: Long = 0L,
    val completedShifts: List<ShiftEntity> = emptyList(),
    val deductions: List<DeductionEntity> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val periodSummary: PeriodEarningsSummary = PeriodEarningsSummary(
        todayGrossCrc = BigDecimal.ZERO,
        weekGrossCrc = BigDecimal.ZERO,
        monthGrossCrc = BigDecimal.ZERO,
        allTimeGrossCrc = BigDecimal.ZERO,
        totalDeductionsCrc = BigDecimal.ZERO,
        netTotalCrc = BigDecimal.ZERO,
        totalPaidHours = BigDecimal.ZERO,
        todayPaidMinutes = 0L
    ),
    val shiftRows: List<ShiftSummaryRow> = emptyList(),
    val aguinaldoPeriods: List<AguinaldoPeriodSummary> = emptyList(),
    val backups: List<File> = emptyList(),
    val lastExportedFile: File? = null
)

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class ShareXlsx(val file: File) : UiEvent
}

class ShiftViewModel(
    private val repository: ShiftRepository,
    private val excelExporter: ExcelExporter
) : ViewModel() {

    private val tickerMillis = MutableStateFlow(System.currentTimeMillis())
    private val backupsFlow = MutableStateFlow(repository.listLocalBackups())
    private val exportedFileFlow = MutableStateFlow<File?>(null)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UiEvent> = _events

    init {
        viewModelScope.launch {
            while (true) {
                tickerMillis.value = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val uiState: StateFlow<ShiftUiState> = combine(
        repository.activeShiftFlow,
        repository.completedShiftsFlow,
        repository.deductionsFlow,
        repository.settingsFlow,
        tickerMillis,
        backupsFlow,
        exportedFileFlow
    ) { args ->
        val active = args[0] as ShiftEntity?
        val completed = args[1] as List<ShiftEntity>
        @Suppress("UNCHECKED_CAST")
        val deds = args[2] as List<DeductionEntity>
        val settings = args[3] as AppSettings
        val now = args[4] as Long
        @Suppress("UNCHECKED_CAST")
        val backups = args[5] as List<File>
        val exported = args[6] as File?

        val elapsed = if (active != null) ShiftCalculator.elapsedSecondsForActiveShift(active, now) else 0L
        val summary = ShiftCalculator.calculatePeriodSummary(completed, active, deds, settings, now)
        val rows = ShiftCalculator.buildShiftRows(completed, deds, settings, now)
        val aguinaldo = ShiftCalculator.calculateAguinaldoPeriods(completed, settings, now)

        ShiftUiState(
            nowMillis = now,
            activeShift = active,
            activeElapsedSeconds = elapsed,
            completedShifts = completed,
            deductions = deds,
            settings = settings,
            periodSummary = summary,
            shiftRows = rows,
            aguinaldoPeriods = aguinaldo,
            backups = backups,
            lastExportedFile = exported
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ShiftUiState()
    )

    fun clockIn() {
        viewModelScope.launch {
            val rate = uiState.value.settings.hourlyRateCrc
            repository.clockIn(rate, System.currentTimeMillis())
                .onSuccess { _events.tryEmit(UiEvent.Message("Jornada iniciada (CLOCK IN).")) }
                .onFailure { _events.tryEmit(UiEvent.Message(it.message ?: "No se pudo iniciar la jornada.")) }
        }
    }

    fun clockOut(unpaidBreakMinutes: Int, notes: String) {
        viewModelScope.launch {
            repository.clockOut(unpaidBreakMinutes, notes, System.currentTimeMillis())
                .onSuccess { _events.tryEmit(UiEvent.Message("Jornada finalizada y guardada (CLOCK OUT).")) }
                .onFailure { _events.tryEmit(UiEvent.Message(it.message ?: "No se pudo finalizar la jornada.")) }
        }
    }

    fun addPreviousShift(
        clockInMillis: Long,
        clockOutMillis: Long,
        unpaidBreakMinutes: Int,
        hourlyRateCrc: BigDecimal,
        notes: String,
        deductionAmountCrc: BigDecimal?,
        deductionCategory: DeductionCategory,
        deductionDescription: String
    ) {
        viewModelScope.launch {
            repository.addPreviousShift(
                clockInMillis = clockInMillis,
                clockOutMillis = clockOutMillis,
                unpaidBreakMinutes = unpaidBreakMinutes,
                hourlyRateCrc = hourlyRateCrc,
                notes = notes,
                deductionAmountCrc = deductionAmountCrc,
                deductionCategory = deductionCategory,
                deductionDescription = deductionDescription
            ).onSuccess {
                _events.tryEmit(UiEvent.Message("Turno manual agregado correctamente."))
            }.onFailure {
                _events.tryEmit(UiEvent.Message(it.message ?: "Error al agregar turno manual."))
            }
        }
    }

    fun updateManualShift(
        shiftId: Long,
        clockInMillis: Long,
        clockOutMillis: Long,
        unpaidBreakMinutes: Int,
        hourlyRateCrc: BigDecimal,
        notes: String
    ) {
        viewModelScope.launch {
            repository.updateManualShift(shiftId, clockInMillis, clockOutMillis, unpaidBreakMinutes, hourlyRateCrc, notes)
                .onSuccess { _events.tryEmit(UiEvent.Message("Turno manual actualizado.")) }
                .onFailure { _events.tryEmit(UiEvent.Message(it.message ?: "No se pudo actualizar el turno.")) }
        }
    }

    fun deleteShift(shift: ShiftEntity) {
        viewModelScope.launch {
            repository.deleteShift(shift)
                .onSuccess { _events.tryEmit(UiEvent.Message("Registro eliminado.")) }
                .onFailure { _events.tryEmit(UiEvent.Message(it.message ?: "No se pudo eliminar.")) }
        }
    }

    fun addDeduction(
        category: DeductionCategory,
        description: String,
        amountCrc: BigDecimal,
        dateEpochMillis: Long
    ) {
        viewModelScope.launch {
            repository.addDeduction(category, description, amountCrc, dateEpochMillis)
                .onSuccess { _events.tryEmit(UiEvent.Message("Deducción registrada.")) }
                .onFailure { _events.tryEmit(UiEvent.Message(it.message ?: "Error al registrar deducción.")) }
        }
    }

    fun deleteDeduction(deduction: DeductionEntity) {
        viewModelScope.launch {
            repository.deleteDeduction(deduction)
                .onSuccess { _events.tryEmit(UiEvent.Message("Deducción eliminada.")) }
        }
    }

    fun updateHourlyRate(rateText: String) {
        val parsed = rateText.replace(",", "").trim().toBigDecimalOrNull()
        if (parsed == null || parsed <= BigDecimal.ZERO) {
            _events.tryEmit(UiEvent.Message("Ingresá una tarifa por hora válida mayor a ₡0."))
            return
        }
        viewModelScope.launch {
            repository.updateHourlyRate(parsed)
            _events.tryEmit(UiEvent.Message("Tarifa actualizada a ${ShiftCalculator.formatCrc(parsed)}/h para turnos nuevos."))
        }
    }

    fun updateBakeryName(name: String) {
        viewModelScope.launch {
            repository.updateBakeryName(name)
            _events.tryEmit(UiEvent.Message("Nombre de panadería guardado."))
        }
    }

    fun updateEmployeeName(name: String) {
        viewModelScope.launch {
            repository.updateEmployeeName(name)
            _events.tryEmit(UiEvent.Message("Nombre de empleado guardado."))
        }
    }

    fun setLogoFromUri(uri: Uri) {
        viewModelScope.launch {
            repository.saveLogoLocally(uri)
                .onSuccess { savedUri ->
                    repository.updateLogoUri(savedUri)
                    _events.tryEmit(UiEvent.Message("Logo guardado localmente."))
                }
                .onFailure { _events.tryEmit(UiEvent.Message(it.message ?: "No se pudo guardar el logo.")) }
        }
    }

    fun removeLogo() {
        viewModelScope.launch {
            repository.removeLocalLogo()
            repository.updateLogoUri(null)
            _events.tryEmit(UiEvent.Message("Logo eliminado. Se usará el icono provisional."))
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch { repository.updateDarkTheme(enabled) }
    }

    fun updateOvertime(enabled: Boolean, multiplierText: String, regularHoursText: String) {
        val mult = multiplierText.replace(",", ".").trim().toBigDecimalOrNull() ?: BigDecimal("1.5")
        val regHours = regularHoursText.replace(",", ".").trim().toBigDecimalOrNull() ?: BigDecimal("8")
        if (mult < BigDecimal.ONE || regHours <= BigDecimal.ZERO) {
            _events.tryEmit(UiEvent.Message("Revisá el multiplicador (≥ 1.0) y las horas regulares (> 0)."))
            return
        }
        viewModelScope.launch {
            repository.updateOvertimeConfig(enabled, mult, regHours)
            _events.tryEmit(UiEvent.Message("Configuración de horas extra guardada."))
        }
    }

    fun exportWeeklyXlsx(weekStart: LocalDate) {
        viewModelScope.launch {
            val state = uiState.value
            excelExporter.exportWeeklyReport(
                weekStart = weekStart,
                shifts = state.completedShifts,
                deductions = state.deductions,
                settings = state.settings
            ).onSuccess { file ->
                exportedFileFlow.value = file
                _events.tryEmit(UiEvent.Message("Excel semanal generado: ${file.name}"))
                _events.tryEmit(UiEvent.ShareXlsx(file))
            }.onFailure {
                _events.tryEmit(UiEvent.Message("Error al generar Excel: ${it.message}"))
            }
        }
    }

    fun exportMonthlyXlsx(yearMonthDate: LocalDate) {
        viewModelScope.launch {
            val state = uiState.value
            excelExporter.exportMonthlyReport(
                yearMonthDate = yearMonthDate,
                shifts = state.completedShifts,
                deductions = state.deductions,
                settings = state.settings
            ).onSuccess { file ->
                exportedFileFlow.value = file
                _events.tryEmit(UiEvent.Message("Excel mensual generado: ${file.name}"))
                _events.tryEmit(UiEvent.ShareXlsx(file))
            }.onFailure {
                _events.tryEmit(UiEvent.Message("Error al generar Excel: ${it.message}"))
            }
        }
    }

    fun createBackup() {
        viewModelScope.launch {
            repository.createLocalBackupJson()
                .onSuccess {
                    backupsFlow.value = repository.listLocalBackups()
                    _events.tryEmit(UiEvent.Message("Copia de seguridad local creada."))
                }
                .onFailure { _events.tryEmit(UiEvent.Message("Error al crear copia: ${it.message}")) }
        }
    }

    fun restoreBackup(file: File) {
        viewModelScope.launch {
            repository.restoreFromBackupFile(file)
                .onSuccess {
                    backupsFlow.value = repository.listLocalBackups()
                    _events.tryEmit(UiEvent.Message("Datos restaurados desde ${file.name}."))
                }
                .onFailure { _events.tryEmit(UiEvent.Message("Error al restaurar: ${it.message}")) }
        }
    }

    fun formatCurrentDate(nowMillis: Long): String =
        ShiftCalculator.formatDayName(nowMillis) + ", " + ShiftCalculator.formatDate(nowMillis)

    fun formatStartTime(epochMillis: Long): String =
        ShiftCalculator.formatTime(epochMillis)

    fun dateFromMillis(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ShiftCalculator.zoneId()).toLocalDate()

    class Factory(
        private val repository: ShiftRepository,
        private val excelExporter: ExcelExporter
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ShiftViewModel(repository, excelExporter) as T
        }
    }
}
