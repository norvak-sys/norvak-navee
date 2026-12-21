package com.ferrumindustries.navee.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ferrumindustries.navee.model.AppUiState
import com.ferrumindustries.navee.model.Screen
import com.ferrumindustries.navee.model.SessionView
import com.ferrumindustries.navee.model.StoredSession
import com.ferrumindustries.navee.ui.theme.Ferrum

@Composable
fun DashboardScreen(
    ui: AppUiState,
    onScan: () -> Unit,
    onDemo: () -> Unit,
    onOpenLast: (StoredSession) -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    FerrumPage(
        title = "Diagnose",
        subtitle = "Mobile Diagnostics · ${ui.info?.appVersion ?: "0.1.0-alpha"}",
        bottomBar = { FerrumBottomBar(Screen.DASHBOARD, onNavigate) },
    ) {
        item { ConnectionCard(ui) }
        item { EngineCard(ui) }
        item {
            LastDiagnosisCard(
                session = ui.lastSession,
                stored = ui.history.firstOrNull(),
                onOpen = onOpenLast,
            )
        }
        item { ActionsCard(ui, onScan, onDemo) }
        item {
            Text(
                "FERRUM NAVEE ist ein unabhängiges Diagnosewerkzeug und kein offizielles " +
                    "Produkt von NAVEE. Es liest nur. Es schreibt keine Firmware und " +
                    "ändert keine Geschwindigkeit oder Fahrmodus.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ConnectionCard(ui: AppUiState) {
    val connection = when {
        ui.diagnosis.running -> "Diagnose aktiv" to Ferrum.Cyan
        ui.scanning -> "Suche aktiv" to Ferrum.Cyan
        ui.selected != null -> "Fahrzeug ausgewählt" to Ferrum.Green
        else -> "Keine Verbindung" to Ferrum.Metal
    }
    val bluetooth = when {
        ui.scanning || ui.diagnosis.running -> "Aktiv" to Ferrum.Cyan
        ui.scanError?.contains("aus", ignoreCase = true) == true -> "Aus" to Ferrum.Orange
        else -> "Nicht geprüft" to Ferrum.Metal
    }
    SectionCard(title = "Verbindung") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Bluetooth", style = MaterialTheme.typography.bodyMedium, color = Ferrum.TextDim)
            StatusPill(bluetooth.first, bluetooth.second)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Status", style = MaterialTheme.typography.bodyMedium, color = Ferrum.TextDim)
            StatusPill(connection.first, connection.second)
        }
    }
}

@Composable
private fun EngineCard(ui: AppUiState) {
    val info = ui.info
    SectionCard(title = "Diagnose-Engine") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (info != null) "Nur Lesen" else "Unbekannt",
                style = MaterialTheme.typography.bodyMedium,
                color = Ferrum.Text,
            )
            StatusPill(
                if (info != null) "ALLOWLIST AKTIV" else "NICHT GEPRÜFT",
                if (info != null) Ferrum.Green else Ferrum.Metal,
            )
        }
        if (info != null) {
            Text(
                info.allowlist.joinToString(" · ") { "0x%02x".format(it) },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
                color = Ferrum.Cyan,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "Engine ${info.engineVersion} · Schema ${info.schema}",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else if (ui.engineError != null) {
            Text(
                ui.engineError,
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.Orange,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun LastDiagnosisCard(
    session: SessionView?,
    stored: StoredSession?,
    onOpen: (StoredSession) -> Unit,
) {
    SectionCard(
        title = "Letzte Diagnose",
        trailing = {
            if (session?.demo == true) {
                StatusPill("DEMO", Ferrum.Orange)
            }
        },
    ) {
        if (session == null || stored == null) {
            Text(
                "Noch keine Diagnose gespeichert.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ferrum.TextDim,
            )
            return@SectionCard
        }
        DataRow("Modell", session.model, Origin.DERIVED, session.demo)
        DataRow("PID", session.pid, demo = session.demo)
        DataRow("Region", session.region, demo = session.demo)
        DataRow("Controller", session.bldc, demo = session.demo)
        DataRow("BMS", session.bms, demo = session.demo)
        DataRow("Display", session.screen, demo = session.demo)
        DataRow("Meter", session.meter, demo = session.demo)
        DataRow(
            "Zeitpunkt",
            com.ferrumindustries.navee.data.Privacy.formatDate(session.startedAt),
            Origin.DERIVED,
            session.demo,
        )
        SecondaryAction(
            text = "Sitzung öffnen",
            onClick = { onOpen(stored) },
        )
    }
}

@Composable
private fun ActionsCard(ui: AppUiState, onScan: () -> Unit, onDemo: () -> Unit) {
    SectionCard(title = "Aktionen") {
        PrimaryAction(
            text = if (ui.diagnosis.running) "Diagnose läuft" else "Fahrzeug suchen",
            enabled = !ui.diagnosis.running,
            onClick = onScan,
        )
        SecondaryAction(
            text = "Demo ohne Roller",
            enabled = !ui.diagnosis.running,
            onClick = onDemo,
        )
        Text(
            "Die Demo startet im Scanner, durchläuft die Diagnose und nutzt synthetische " +
                "Daten. Sie ist überall als simuliert markiert und öffnet keine Bluetooth-Verbindung.",
            style = MaterialTheme.typography.bodySmall,
            color = Ferrum.TextDim,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
