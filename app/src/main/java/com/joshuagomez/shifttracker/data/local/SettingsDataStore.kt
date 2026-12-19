package com.joshuagomez.shifttracker.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.joshuagomez.shifttracker.data.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "shift_tracker_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val HOURLY_RATE = stringPreferencesKey("hourly_rate_crc")
        val BAKERY_NAME = stringPreferencesKey("bakery_name")
        val EMPLOYEE_NAME = stringPreferencesKey("employee_name")
        val LOGO_URI = stringPreferencesKey("logo_uri")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
        val OVERTIME_ENABLED = booleanPreferencesKey("overtime_enabled")
        val OVERTIME_MULTIPLIER = stringPreferencesKey("overtime_multiplier")
        val REGULAR_DAILY_HOURS = stringPreferencesKey("regular_daily_hours")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            hourlyRateCrc = prefs[Keys.HOURLY_RATE]?.toBigDecimalOrNull() ?: BigDecimal("1300"),
            bakeryName = prefs[Keys.BAKERY_NAME]?.takeIf { it.isNotBlank() } ?: "Panadería",
            employeeName = prefs[Keys.EMPLOYEE_NAME]?.takeIf { it.isNotBlank() } ?: "Joshua Gómez",
            logoUriString = prefs[Keys.LOGO_URI]?.takeIf { it.isNotBlank() },
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            overtimeEnabled = prefs[Keys.OVERTIME_ENABLED] ?: false,
            overtimeMultiplier = prefs[Keys.OVERTIME_MULTIPLIER]?.toBigDecimalOrNull() ?: BigDecimal("1.5"),
            regularDailyHours = prefs[Keys.REGULAR_DAILY_HOURS]?.toBigDecimalOrNull() ?: BigDecimal("8")
        )
    }

    suspend fun updateHourlyRate(rate: BigDecimal) {
        context.settingsDataStore.edit { it[Keys.HOURLY_RATE] = rate.toPlainString() }
    }

    suspend fun updateBakeryName(name: String) {
        context.settingsDataStore.edit { it[Keys.BAKERY_NAME] = name.trim().ifEmpty { "Panadería" } }
    }

    suspend fun updateEmployeeName(name: String) {
        context.settingsDataStore.edit { it[Keys.EMPLOYEE_NAME] = name.trim().ifEmpty { "Joshua Gómez" } }
    }

    suspend fun updateLogoUri(uriString: String?) {
        context.settingsDataStore.edit {
            if (uriString == null) it.remove(Keys.LOGO_URI) else it[Keys.LOGO_URI] = uriString
        }
    }

    suspend fun updateDarkTheme(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun updateOvertimeConfig(enabled: Boolean, multiplier: BigDecimal, regularDailyHours: BigDecimal) {
        context.settingsDataStore.edit {
            it[Keys.OVERTIME_ENABLED] = enabled
            it[Keys.OVERTIME_MULTIPLIER] = multiplier.toPlainString()
            it[Keys.REGULAR_DAILY_HOURS] = regularDailyHours.toPlainString()
        }
    }
}
