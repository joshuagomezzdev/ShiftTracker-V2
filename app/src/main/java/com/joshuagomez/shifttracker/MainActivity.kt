package com.joshuagomez.shifttracker

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.joshuagomez.shifttracker.ui.screens.AboutScreen
import com.joshuagomez.shifttracker.ui.screens.AguinaldoScreen
import com.joshuagomez.shifttracker.ui.screens.DashboardScreen
import com.joshuagomez.shifttracker.ui.screens.DeductionsScreen
import com.joshuagomez.shifttracker.ui.screens.EarningsScreen
import com.joshuagomez.shifttracker.ui.screens.HistoryScreen
import com.joshuagomez.shifttracker.ui.screens.SettingsScreen
import com.joshuagomez.shifttracker.ui.theme.ShiftPalette
import com.joshuagomez.shifttracker.ui.theme.ShiftTrackerTheme
import com.joshuagomez.shifttracker.ui.viewmodel.ShiftViewModel
import com.joshuagomez.shifttracker.ui.viewmodel.UiEvent

private enum class BottomNavDest(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("dashboard", "Home", Icons.Outlined.Home),
    SHIFTS("history", "Shifts", Icons.Outlined.List),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#0D172B"))
        )
        super.onCreate(savedInstanceState)
        val app = application as ShiftTrackerApp
        val factory = ShiftViewModel.Factory(app.repository, app.excelExporter)

        setContent {
            val viewModel: ShiftViewModel = viewModel(factory = factory)
            val state by viewModel.uiState.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(Unit) {
                viewModel.events.collect { event ->
                    when (event) {
                        is UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                        is UiEvent.ShareXlsx -> {
                            val shareIntent = app.excelExporter.shareXlsxFile(event.file)
                            startActivity(Intent.createChooser(shareIntent, "Compartir reporte .xlsx"))
                        }
                    }
                }
            }

            ShiftTrackerTheme(darkTheme = state.settings.darkThemeEnabled) {
                ShiftTrackerNavGraph(
                    viewModel = viewModel,
                    state = state,
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }
}

@Composable
private fun ShiftTrackerNavGraph(
    viewModel: ShiftViewModel,
    state: com.joshuagomez.shifttracker.ui.viewmodel.ShiftUiState,
    snackbarHostState: SnackbarHostState
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var openAddPreviousShiftOnHistory by remember { mutableStateOf(false) }

    val showBottomBar = BottomNavDest.entries.any { it.route == currentRoute }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ShiftPalette.BgBottom,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = ShiftPalette.CardSurfaceElevated,
                    contentColor = ShiftPalette.TextPrimary
                ) {
                    BottomNavDest.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ShiftPalette.AccentCyan,
                                selectedTextColor = ShiftPalette.AccentCyan,
                                indicatorColor = Color(0x2E3B82F6),
                                unselectedIconColor = ShiftPalette.TextMuted,
                                unselectedTextColor = ShiftPalette.TextMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BottomNavDest.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(BottomNavDest.HOME.route) {
                DashboardScreen(
                    state = state,
                    onClockIn = viewModel::clockIn,
                    onClockOut = viewModel::clockOut,
                    onOpenAddPreviousShift = {
                        openAddPreviousShiftOnHistory = true
                        navController.navigate(BottomNavDest.SHIFTS.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenAguinaldo = { navController.navigate("aguinaldo") },
                    onOpenAbout = { navController.navigate("about") },
                    onOpenHistory = {
                        navController.navigate(BottomNavDest.SHIFTS.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDeductions = { navController.navigate("deductions") }
                )
            }

            composable(BottomNavDest.SHIFTS.route) {
                HistoryScreen(
                    state = state,
                    openAddDialogInitially = openAddPreviousShiftOnHistory,
                    onConsumeInitialAddDialog = { openAddPreviousShiftOnHistory = false },
                    onAddPreviousShift = viewModel::addPreviousShift,
                    onUpdateManualShift = viewModel::updateManualShift,
                    onDeleteShift = viewModel::deleteShift,
                    onExportWeekly = viewModel::exportWeeklyXlsx,
                    onExportMonthly = viewModel::exportMonthlyXlsx
                )
            }

            composable("earnings") {
                EarningsScreen(
                    state = state,
                    onExportWeeklyXlsx = viewModel::exportWeeklyXlsx,
                    onExportMonthlyXlsx = viewModel::exportMonthlyXlsx
                )
            }

            composable("deductions") {
                DeductionsScreen(
                    state = state,
                    onAddDeduction = viewModel::addDeduction,
                    onDeleteDeduction = viewModel::deleteDeduction
                )
            }

            composable(BottomNavDest.SETTINGS.route) {
                SettingsScreen(
                    state = state,
                    onUpdateRate = viewModel::updateHourlyRate,
                    onUpdateBakeryName = viewModel::updateBakeryName,
                    onUpdateEmployeeName = viewModel::updateEmployeeName,
                    onPickLogo = viewModel::setLogoFromUri,
                    onRemoveLogo = viewModel::removeLogo,
                    onToggleDarkTheme = viewModel::toggleDarkTheme,
                    onUpdateOvertime = viewModel::updateOvertime,
                    onCreateBackup = viewModel::createBackup,
                    onRestoreBackup = viewModel::restoreBackup
                )
            }

            composable("aguinaldo") {
                AguinaldoScreen(
                    state = state,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("about") {
                AboutScreen(
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
