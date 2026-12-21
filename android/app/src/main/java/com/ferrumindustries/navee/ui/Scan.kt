package com.ferrumindustries.navee.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ferrumindustries.navee.data.Privacy
import com.ferrumindustries.navee.model.AppUiState
import com.ferrumindustries.navee.model.DiscoveredDevice
import com.ferrumindustries.navee.model.Screen
import com.ferrumindustries.navee.ui.theme.Ferrum

@Composable
fun ScanScreen(
    ui: AppUiState,
    onScan: () -> Unit,
    onStop: () -> Unit,
    onSelect: (DiscoveredDevice) -> Unit,
    onDiagnose: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    FerrumPage(
        title = "Bluetooth-Scanner",
        subtitle = "Manuell starten, manuell beenden",
        onBack = onBack,
        bottomBar = { FerrumBottomBar(Screen.SCAN, onNavigate) },
    ) {
        if (ui.engineError != null) {
            item { NoteCard(ui.engineError, Ferrum.Red, "Engine") }
        }
        item {
            PrimaryAction(
                text = if (ui.scanning) "Suche beenden" else "Suche starten",
                onClick = if (ui.scanning) onStop else onScan,
            )
        }
        if (ui.scanError != null) {
            item {
                Column {
                    NoteCard(ui.scanError, Ferrum.Orange, "Bluetooth")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (ui.scanError.contains("aus", ignoreCase = true)) {
                            SecondaryAction(
                                text = "Bluetooth einschalten",
                                onClick = onEnableBluetooth,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onOpenSettings) {
                        Text(
                            "App-Einstellungen für Berechtigungen",
                            style = MaterialTheme.typography.labelMedium,
                            color = Ferrum.Cyan,
                        )
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (ui.scanning) "SUCHE AKTIV" else "GEFUNDEN",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ui.scanning) Ferrum.Cyan else Ferrum.Metal,
                )
                Text(
                    "${ui.devices.size} Gerät(e)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Ferrum.TextDim,
                )
            }
        }
        if (ui.devices.isEmpty()) {
            item {
                EmptyState(
                    if (ui.scanning) {
                        "Suche läuft. Roller einschalten und Handy-App trennen."
                    } else {
                        "Noch keine Geräte. Suche starten. Es wird keine Verbindung automatisch aufgebaut."
                    },
                )
            }
        }
        for (device in ui.devices) {
            item(key = device.address) {
                DeviceRow(
                    device = device,
                    selected = ui.selected?.address == device.address,
                    onClick = { onSelect(device) },
                )
            }
        }
        val selected = ui.selected
        if (selected != null) {
            item {
                SectionCard(title = "Ausgewählt") {
                    DataRow("Gerät", selected.name, demo = selected.isDemo)
                    DataRow(
                        "Adresse",
                        Privacy.maskAddress(selected.address),
                        Origin.DERIVED,
                        selected.isDemo,
                    )
                    DataRow("Signal", "${selected.rssi} dBm", demo = selected.isDemo)
                    SecondaryAction(
                        text = if (selected.isDemo) "Demo-Diagnose starten" else "Diagnose starten",
                        enabled = !ui.diagnosis.running && selected.isNavee,
                        onClick = onDiagnose,
                    )
                    Text(
                        if (selected.isDemo) {
                            "Simulation ohne Bluetooth-Verbindung. Es werden keine Daten " +
                                "gesendet und keine echten Werte gelesen."
                        } else {
                            "Es werden nur 0x70, 0x72, 0x73 und 0x74 gelesen. " +
                                "Die Sitzung endet mit dem Trennen der Verbindung."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Ferrum.TextDim,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        item {
            Text(
                "Die Suche endet nach 12 Sekunden. Kein Hintergrundscan, keine automatische Verbindung.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
            )
        }
    }
}

@Composable
private fun DeviceRow(device: DiscoveredDevice, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) Ferrum.Cyan else Ferrum.Outline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Ferrum.Surface)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(34.dp)
                .background(if (device.isNavee) Ferrum.Cyan else Ferrum.Outline),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    device.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ferrum.Text,
                )
                if (device.isNavee) {
                    Spacer(Modifier.width(8.dp))
                    StatusPill(if (device.isDemo) "SIMULIERT" else "NAVEE", Ferrum.Cyan)
                }
            }
            Text(
                Privacy.maskAddress(device.address),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
                color = Ferrum.TextDim,
            )
        }
        SignalBars(device.rssi)
        Spacer(Modifier.width(8.dp))
        Text(
            "${device.rssi} dBm",
            style = MaterialTheme.typography.labelSmall,
            color = Ferrum.TextDim,
        )
    }
}

@Composable
private fun SignalBars(rssi: Int) {
    val strength = when {
        rssi >= -55 -> 4
        rssi >= -67 -> 3
        rssi >= -78 -> 2
        else -> 1
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..4) {
            Box(
                Modifier
                    .width(3.dp)
                    .height((5 + i * 3).dp)
                    .background(
                        if (i <= strength) Ferrum.Cyan else Ferrum.Outline,
                        RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}
