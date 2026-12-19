package com.joshuagomez.shifttracker.data.repository

import android.content.Context
import android.net.Uri
import com.joshuagomez.shifttracker.data.local.SettingsDataStore
import com.joshuagomez.shifttracker.data.local.ShiftDao
import com.joshuagomez.shifttracker.data.model.AppSettings
import com.joshuagomez.shifttracker.data.model.DeductionCategory
import com.joshuagomez.shifttracker.data.model.DeductionEntity
import com.joshuagomez.shifttracker.data.model.ShiftEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ShiftRepository(
    private val context: Context,
    private val shiftDao: ShiftDao,
    private val settingsDataStore: SettingsDataStore
) {
    val activeShiftFlow: Flow<ShiftEntity?> = shiftDao.observeActiveShift()
    val completedShiftsFlow: Flow<List<ShiftEntity>> = shiftDao.observeCompletedShifts()
    val deductionsFlow: Flow<List<DeductionEntity>> = shiftDao.observeAllDeductions()
    val settingsFlow: Flow<AppSettings> = settingsDataStore.settingsFlow

    suspend fun clockIn(hourlyRateCrc: BigDecimal, nowMillis: Long = System.currentTimeMillis()): Result<Long> {
        val existingActive = shiftDao.getActiveShiftOnce()
        if (existingActive != null || shiftDao.countActiveShifts() > 0) {
            return Result.failure(IllegalStateException("Ya existe una jornada activa. Realizá CLOCK OUT primero."))
        }
        val shift = ShiftEntity(
            clockInEpochMillis = nowMillis,
            clockOutEpochMillis = null,
            unpaidBreakMinutes = 0,
            hourlyRateCrc = hourlyRateCrc,
            isManual = false,
            isActive = true,
            notes = "",
            createdAtEpochMillis = nowMillis
        )
        return runCatching { shiftDao.insertShift(shift) }
    }

    suspend fun clockOut(
        unpaidBreakMinutes: Int = 0,
        notes: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val active = shiftDao.getActiveShiftOnce()
            ?: return Result.failure(IllegalStateException("No hay ninguna jornada activa."))

        if (nowMillis < active.clockInEpochMillis) {
            return Result.failure(IllegalArgumentException("La hora de salida no puede ser anterior a la entrada."))
        }

        val totalMinutes = (nowMillis - active.clockInEpochMillis) / 60_000L
        if (unpaidBreakMinutes < 0 || unpaidBreakMinutes.toLong() > totalMinutes) {
            return Result.failure(IllegalArgumentException("El descanso no pagado excede la duración de la jornada."))
        }

        val updated = active.copy(
            clockOutEpochMillis = nowMillis,
            unpaidBreakMinutes = unpaidBreakMinutes,
            notes = notes.trim(),
            isActive = false
        )
        return runCatching { shiftDao.updateShift(updated) }
    }

    suspend fun addPreviousShift(
        clockInMillis: Long,
        clockOutMillis: Long,
        unpaidBreakMinutes: Int,
        hourlyRateCrc: BigDecimal,
        notes: String,
        deductionAmountCrc: BigDecimal?,
        deductionCategory: DeductionCategory,
        deductionDescription: String
    ): Result<Long> {
        if (clockOutMillis <= clockInMillis) {
            return Result.failure(IllegalArgumentException("La hora de salida debe ser posterior a la hora de entrada."))
        }
        val durationMins = (clockOutMillis - clockInMillis) / 60_000L
        if (unpaidBreakMinutes < 0 || unpaidBreakMinutes.toLong() > durationMins) {
            return Result.failure(IllegalArgumentException("El descanso no pagado no puede superar la duración del turno."))
        }
        if (hourlyRateCrc <= BigDecimal.ZERO) {
            return Result.failure(IllegalArgumentException("La tarifa por hora debe ser mayor a ₡0."))
        }
        if (shiftDao.countDuplicateShift(clockInMillis, isManual = true) > 0) {
            return Result.failure(IllegalArgumentException("Ya existe un registro manual con esa misma fecha y hora de entrada."))
        }

        val now = System.currentTimeMillis()
        val shift = ShiftEntity(
            clockInEpochMillis = clockInMillis,
            clockOutEpochMillis = clockOutMillis,
            unpaidBreakMinutes = unpaidBreakMinutes,
            hourlyRateCrc = hourlyRateCrc,
            isManual = true,
            isActive = false,
            notes = notes.trim(),
            createdAtEpochMillis = now
        )

        return runCatching {
            val shiftId = shiftDao.insertShift(shift)
            if (deductionAmountCrc != null && deductionAmountCrc > BigDecimal.ZERO) {
                val desc = deductionDescription.trim().ifEmpty { "Deducción de turno manual" }
                shiftDao.insertDeduction(
                    DeductionEntity(
                        shiftId = shiftId,
                        category = deductionCategory,
                        description = desc,
                        amountCrc = deductionAmountCrc,
                        dateEpochMillis = clockInMillis
                    )
                )
            }
            shiftId
        }
    }

    suspend fun updateManualShift(
        shiftId: Long,
        clockInMillis: Long,
        clockOutMillis: Long,
        unpaidBreakMinutes: Int,
        hourlyRateCrc: BigDecimal,
        notes: String
    ): Result<Unit> {
        val current = shiftDao.getShiftById(shiftId)
            ?: return Result.failure(IllegalArgumentException("No se encontró el turno."))
        if (!current.isManual || current.isActive) {
            return Result.failure(IllegalStateException("Solo se pueden editar turnos manuales completados."))
        }
        if (clockOutMillis <= clockInMillis) {
            return Result.failure(IllegalArgumentException("La salida debe ser posterior a la entrada."))
        }
        val durationMins = (clockOutMillis - clockInMillis) / 60_000L
        if (unpaidBreakMinutes < 0 || unpaidBreakMinutes.toLong() > durationMins) {
            return Result.failure(IllegalArgumentException("El descanso excede la duración del turno."))
        }
        if (hourlyRateCrc <= BigDecimal.ZERO) {
            return Result.failure(IllegalArgumentException("La tarifa por hora debe ser mayor a ₡0."))
        }

        return runCatching {
            shiftDao.updateShift(
                current.copy(
                    clockInEpochMillis = clockInMillis,
                    clockOutEpochMillis = clockOutMillis,
                    unpaidBreakMinutes = unpaidBreakMinutes,
                    hourlyRateCrc = hourlyRateCrc,
                    notes = notes.trim()
                )
            )
        }
    }

    suspend fun deleteShift(shift: ShiftEntity): Result<Unit> {
        if (shift.isActive) {
            return Result.failure(IllegalStateException("No se puede eliminar una jornada activa."))
        }
        return runCatching { shiftDao.deleteShiftAndDeductions(shift) }
    }

    suspend fun addDeduction(
        category: DeductionCategory,
        description: String,
        amountCrc: BigDecimal,
        dateEpochMillis: Long,
        shiftId: Long? = null
    ): Result<Long> {
        if (amountCrc <= BigDecimal.ZERO) {
            return Result.failure(IllegalArgumentException("El monto debe ser mayor a ₡0."))
        }
        val cleanDesc = description.trim().ifEmpty { category.labelEs }
        return runCatching {
            shiftDao.insertDeduction(
                DeductionEntity(
                    shiftId = shiftId,
                    category = category,
                    description = cleanDesc,
                    amountCrc = amountCrc,
                    dateEpochMillis = dateEpochMillis
                )
            )
        }
    }

    suspend fun deleteDeduction(deduction: DeductionEntity): Result<Unit> {
        return runCatching { shiftDao.deleteDeduction(deduction) }
    }

    suspend fun updateHourlyRate(rate: BigDecimal) = settingsDataStore.updateHourlyRate(rate)
    suspend fun updateBakeryName(name: String) = settingsDataStore.updateBakeryName(name)
    suspend fun updateEmployeeName(name: String) = settingsDataStore.updateEmployeeName(name)
    suspend fun updateLogoUri(uriString: String?) = settingsDataStore.updateLogoUri(uriString)
    suspend fun updateDarkTheme(enabled: Boolean) = settingsDataStore.updateDarkTheme(enabled)
    suspend fun updateOvertimeConfig(enabled: Boolean, multiplier: BigDecimal, regularDailyHours: BigDecimal) =
        settingsDataStore.updateOvertimeConfig(enabled, multiplier, regularDailyHours)

    fun saveLogoLocally(pickedUri: Uri): Result<String> {
        return runCatching {
            val logoDir = File(context.filesDir, "branding").apply { mkdirs() }
            val destFile = File(logoDir, "bakery_logo.png")
            context.contentResolver.openInputStream(pickedUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("No se pudo leer la imagen seleccionada.")
            Uri.fromFile(destFile).toString()
        }
    }

    fun removeLocalLogo() {
        val logoDir = File(context.filesDir, "branding")
        File(logoDir, "bakery_logo.png").delete()
    }

    suspend fun createLocalBackupJson(): Result<File> {
        return runCatching {
            val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(backupDir, "ShiftTracker_Backup_$stamp.json")

            val shifts = shiftDao.getCompletedShiftsOnce()
            val active = shiftDao.getActiveShiftOnce()
            val allShifts = if (active != null) listOf(active) + shifts else shifts
            val deductions = shiftDao.getAllDeductionsOnce()

            val root = JSONObject().apply {
                put("app", "Shift Tracker")
                put("version", "1.0.0")
                put("credit", "Made by Joshua Gómez")
                put("exportedAtEpochMillis", System.currentTimeMillis())

                put("shifts", JSONArray().apply {
                    for (s in allShifts) {
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("clockInEpochMillis", s.clockInEpochMillis)
                            put("clockOutEpochMillis", s.clockOutEpochMillis ?: JSONObject.NULL)
                            put("unpaidBreakMinutes", s.unpaidBreakMinutes)
                            put("hourlyRateCrc", s.hourlyRateCrc.toPlainString())
                            put("isManual", s.isManual)
                            put("isActive", s.isActive)
                            put("notes", s.notes)
                            put("createdAtEpochMillis", s.createdAtEpochMillis)
                        })
                    }
                })

                put("deductions", JSONArray().apply {
                    for (d in deductions) {
                        put(JSONObject().apply {
                            put("id", d.id)
                            put("shiftId", d.shiftId ?: JSONObject.NULL)
                            put("category", d.category.name)
                            put("description", d.description)
                            put("amountCrc", d.amountCrc.toPlainString())
                            put("dateEpochMillis", d.dateEpochMillis)
                        })
                    }
                })
            }

            file.writeText(root.toString(2), Charsets.UTF_8)
            file
        }
    }

    fun listLocalBackups(): List<File> {
        val dir = File(context.filesDir, "backups")
        if (!dir.exists()) return emptyList()
        return dir.listFiles()?.filter { it.isFile && it.extension == "json" }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    suspend fun restoreFromBackupFile(file: File): Result<Unit> {
        return runCatching {
            val content = file.readText(Charsets.UTF_8)
            val root = JSONObject(content)
            val shiftsArr = root.optJSONArray("shifts") ?: JSONArray()
            val deductionsArr = root.optJSONArray("deductions") ?: JSONArray()

            val shifts = mutableListOf<ShiftEntity>()
            for (i in 0 until shiftsArr.length()) {
                val o = shiftsArr.getJSONObject(i)
                shifts.add(
                    ShiftEntity(
                        id = o.optLong("id", 0L),
                        clockInEpochMillis = o.getLong("clockInEpochMillis"),
                        clockOutEpochMillis = if (o.isNull("clockOutEpochMillis")) null else o.getLong("clockOutEpochMillis"),
                        unpaidBreakMinutes = o.optInt("unpaidBreakMinutes", 0),
                        hourlyRateCrc = BigDecimal(o.getString("hourlyRateCrc")),
                        isManual = o.optBoolean("isManual", false),
                        isActive = o.optBoolean("isActive", false),
                        notes = o.optString("notes", ""),
                        createdAtEpochMillis = o.optLong("createdAtEpochMillis", o.getLong("clockInEpochMillis"))
                    )
                )
            }

            val deductions = mutableListOf<DeductionEntity>()
            for (i in 0 until deductionsArr.length()) {
                val o = deductionsArr.getJSONObject(i)
                val catName = o.optString("category", DeductionCategory.OTRO.name)
                deductions.add(
                    DeductionEntity(
                        id = o.optLong("id", 0L),
                        shiftId = if (o.isNull("shiftId")) null else o.getLong("shiftId"),
                        category = runCatching { DeductionCategory.valueOf(catName) }.getOrDefault(DeductionCategory.OTRO),
                        description = o.optString("description", ""),
                        amountCrc = BigDecimal(o.getString("amountCrc")),
                        dateEpochMillis = o.getLong("dateEpochMillis")
                    )
                )
            }

            shiftDao.restoreBackupData(shifts, deductions)
        }
    }
}
