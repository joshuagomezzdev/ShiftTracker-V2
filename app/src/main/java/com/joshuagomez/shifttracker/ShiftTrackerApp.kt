package com.joshuagomez.shifttracker

import android.app.Application
import com.joshuagomez.shifttracker.data.local.SettingsDataStore
import com.joshuagomez.shifttracker.data.local.ShiftDatabase
import com.joshuagomez.shifttracker.data.repository.ShiftRepository
import com.joshuagomez.shifttracker.export.ExcelExporter

class ShiftTrackerApp : Application() {
    lateinit var repository: ShiftRepository
        private set
    lateinit var excelExporter: ExcelExporter
        private set

    override fun onCreate() {
        super.onCreate()
        val database = ShiftDatabase.getInstance(this)
        val settingsDataStore = SettingsDataStore(this)
        repository = ShiftRepository(this, database.shiftDao(), settingsDataStore)
        excelExporter = ExcelExporter(this)
    }
}
