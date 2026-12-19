package com.joshuagomez.shifttracker.data.local

import androidx.room.TypeConverter
import com.joshuagomez.shifttracker.data.model.DeductionCategory
import java.math.BigDecimal

class Converters {
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? = value?.takeIf { it.isNotBlank() }?.let { BigDecimal(it) }

    @TypeConverter
    fun fromCategory(category: DeductionCategory): String = category.name

    @TypeConverter
    fun toCategory(name: String): DeductionCategory =
        runCatching { DeductionCategory.valueOf(name) }.getOrDefault(DeductionCategory.OTRO)
}
