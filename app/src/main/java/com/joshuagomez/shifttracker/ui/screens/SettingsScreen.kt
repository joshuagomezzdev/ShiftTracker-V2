package com.joshuagomez.shifttracker.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.joshuagomez.shifttracker.domain.ShiftCalculator
import com.joshuagomez.shifttracker.ui.theme.ShiftPalette
import com.joshuagomez.shifttracker.ui.components.BakeryLogoAvatar
import com.joshuagomez.shifttracker.ui.viewmodel.ShiftUiState
import java.io.File

@Composable
fun SettingsScreen(
    state: ShiftUiState,
    onUpdateRate: (String) -> Unit,
    onUpdateBakeryName: (String) -> Unit,
    onUpdateEmployeeName: (String) -> Unit,
    onPickLogo: (Uri) -> Unit,
    onRemoveLogo: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onUpdateOvertime: (enabled: Boolean, multiplierText: String, regularHoursText: String) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: (File) -> Unit
) {
    var rateText by remember(state.settings.hourlyRateCrc) { mutableStateOf(state.settings.hourlyRateCrc.toPlainString()) }
    var bakeryText by remember(state.settings.bakeryName) { mutableStateOf(state.settings.bakeryName) }
    var employeeText by remember(state.settings.employeeName) { mutableStateOf(state.settings.employeeName) }

    var overtimeEnabled by remember(state.settings.overtimeEnabled) { mutableStateOf(state.settings.overtimeEnabled) }
    var overtimeMultText by remember(state.settings.overtimeMultiplier) { mutableStateOf(state.settings.overtimeMultiplier.toPlainString()) }
    var regularHoursText by remember(state.settings.regularDailyHours) { mutableStateOf(state.settings.regularDailyHours.toPlainString()) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            onPickLogo(uri)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ShiftPalette.ScreenBackgroundBrush),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Cambiar la tarifa solo aplica a jornadas nuevas; el historial conserva su tarifa original.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Rate & Branding
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Tarifa y Datos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Tarifa por hora (CRC ₡)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { onUpdateRate(rateText) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Guardar tarifa por hora")
                    }

                    OutlinedTextField(
                        value = bakeryText,
                        onValueChange = { bakeryText = it },
                        label = { Text("Nombre de la panadería") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { onUpdateBakeryName(bakeryText) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Guardar nombre de panadería")
                    }

                    OutlinedTextField(
                        value = employeeText,
                        onValueChange = { employeeText = it },
                        label = { Text("Nombre del empleado") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { onUpdateEmployeeName(employeeText) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Guardar nombre de empleado")
                    }
                }
            }
        }

        // Logo customization
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Logo de la Panadería", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BakeryLogoAvatar(
                            logoUriString = state.settings.logoUriString,
                            bakeryName = state.settings.bakeryName,
                            size = 64.dp
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            Button(
                                onClick = { imagePickerLauncher.launch("image/*") },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (state.settings.logoUriString != null) "Cambiar logo" else "Importar logo")
                            }
                            if (state.settings.logoUriString != null) {
                                OutlinedButton(onClick = onRemoveLogo, modifier = Modifier.fillMaxWidth()) {
                                    Text("Eliminar logo")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Theme & Optional Overtime
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tema oscuro (predeterminado)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Switch(checked = state.settings.darkThemeEnabled, onCheckedChange = onToggleDarkTheme)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Horas extraordinarias (opcional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (overtimeEnabled) "Activadas según tu configuración" else "Desactivadas por defecto",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = overtimeEnabled, onCheckedChange = { overtimeEnabled = it })
                    }

                    if (overtimeEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = regularHoursText,
                                onValueChange = { regularHoursText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Horas base/día") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = overtimeMultText,
                                onValueChange = { overtimeMultText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Multiplicador") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onUpdateOvertime(overtimeEnabled, overtimeMultText, regularHoursText) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar configuración de extras")
                    }
                }
            }
        }

        // Local Backups
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Copias de seguridad locales", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Button(onClick = onCreateBackup, modifier = Modifier.fillMaxWidth()) {
                        Text("Crear copia de seguridad ahora")
                    }
                }
            }
        }

        items(state.backups, key = { it.absolutePath }) { backupFile ->
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(backupFile.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = ShiftCalculator.formatDateTime(backupFile.lastModified()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { onRestoreBackup(backupFile) }) {
                        Text("Restaurar")
                    }
                }
            }
        }
    }
}
