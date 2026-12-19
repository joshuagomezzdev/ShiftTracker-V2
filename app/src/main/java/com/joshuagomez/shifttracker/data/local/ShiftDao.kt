package com.joshuagomez.shifttracker.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.joshuagomez.shifttracker.data.model.DeductionEntity
import com.joshuagomez.shifttracker.data.model.ShiftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ShiftDao {
    @Query("SELECT * FROM shifts WHERE isActive = 1 LIMIT 1")
    fun observeActiveShift(): Flow<ShiftEntity?>

    @Query("SELECT * FROM shifts WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveShiftOnce(): ShiftEntity?

    @Query("SELECT * FROM shifts WHERE id = :id LIMIT 1")
    suspend fun getShiftById(id: Long): ShiftEntity?

    @Query("SELECT * FROM shifts WHERE isActive = 0 ORDER BY clockInEpochMillis DESC")
    fun observeCompletedShifts(): Flow<List<ShiftEntity>>

    @Query("SELECT * FROM shifts WHERE isActive = 0 ORDER BY clockInEpochMillis DESC")
    suspend fun getCompletedShiftsOnce(): List<ShiftEntity>

    @Query("SELECT * FROM shifts WHERE isActive = 0 AND clockInEpochMillis >= :startMillis AND clockInEpochMillis < :endMillis ORDER BY clockInEpochMillis ASC")
    suspend fun getCompletedShiftsInRange(startMillis: Long, endMillis: Long): List<ShiftEntity>

    @Query("SELECT COUNT(*) FROM shifts WHERE isActive = 1")
    suspend fun countActiveShifts(): Int

    @Query("SELECT COUNT(*) FROM shifts WHERE clockInEpochMillis = :clockInMillis AND isManual = :isManual")
    suspend fun countDuplicateShift(clockInMillis: Long, isManual: Boolean): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertShift(shift: ShiftEntity): Long

    @Update
    suspend fun updateShift(shift: ShiftEntity)

    @Delete
    suspend fun deleteShift(shift: ShiftEntity)

    @Query("DELETE FROM deductions WHERE shiftId = :shiftId")
    suspend fun deleteDeductionsByShiftId(shiftId: Long)

    @Transaction
    suspend fun deleteShiftAndDeductions(shift: ShiftEntity) {
        deleteDeductionsByShiftId(shift.id)
        deleteShift(shift)
    }

    @Query("SELECT * FROM deductions ORDER BY dateEpochMillis DESC, id DESC")
    fun observeAllDeductions(): Flow<List<DeductionEntity>>

    @Query("SELECT * FROM deductions ORDER BY dateEpochMillis DESC, id DESC")
    suspend fun getAllDeductionsOnce(): List<DeductionEntity>

    @Query("SELECT * FROM deductions WHERE dateEpochMillis >= :startMillis AND dateEpochMillis < :endMillis ORDER BY dateEpochMillis DESC")
    suspend fun getDeductionsInRange(startMillis: Long, endMillis: Long): List<DeductionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDeduction(deduction: DeductionEntity): Long

    @Update
    suspend fun updateDeduction(deduction: DeductionEntity)

    @Delete
    suspend fun deleteDeduction(deduction: DeductionEntity)

    @Query("DELETE FROM shifts")
    suspend fun clearAllShifts()

    @Query("DELETE FROM deductions")
    suspend fun clearAllDeductions()

    @Transaction
    suspend fun restoreBackupData(shifts: List<ShiftEntity>, deductions: List<DeductionEntity>) {
        clearAllDeductions()
        clearAllShifts()
        for (s in shifts) {
            insertShift(s)
        }
        for (d in deductions) {
            insertDeduction(d)
        }
    }
}
