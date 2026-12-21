package com.ferrumindustries.navee.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.ferrumindustries.navee.model.AppUiState
import com.ferrumindustries.navee.model.DiagnosisState
import com.ferrumindustries.navee.ui.theme.Ferrum

private val stages = listOf(
    "Verbinden",
    "0x74 · Seriennummer",
    "0x73 · Firmware",
    "0x70 · Parameter",
    "0x72 · Akku",
    "0x90–0x92 · Live-Daten",
)

private val demoStages = listOf(
    "Verbinden (simuliert)",
    "0x74 · Fahrzeug",
    "0x73 · Firmware",
    "0x70 · Parameter",
    "0x72 · Batterie",
    "Auswerten (simuliert)",
)

@Composable
fun DiagnosisScreen(
    ui: AppUiState,
    onCancel: () -> Unit,
    onBack: () -> Unit,
) {
    val d = ui.diagnosis
    FerrumPage(
        title = "Fahrzeugdiagnose",
        subtitle = if (d.demo) "SIMULIERT · keine Verbindung" else "Nur Lesen · Allowlist aktiv",
        onBack = onBack,
    ) {
        if (d.demo) item { DemoBanner() }
        item { ProgressCard(d) }
        if (d.error != null) {
            item { NoteCard(d.error, Ferrum.Red, "Fehler") }
            item { SecondaryAction("Zurück zur Suche", onClick = onBack) }
        }
        if (d.cancelled) {
            item {
                NoteCard(
                    "Die Diagnose wurde abgebrochen. Die Verbindung wurde freigegeben.",
                    Ferrum.Orange,
                    "Abbruch",
                )
            }
            item { SecondaryAction("Zurück zur Suche", onClick = onBack) }
        }
        item { StageList(d, if (d.demo) demoStages else stages) }
        item {
            NoteCard(
                if (d.demo) {
                    "Simulierte Diagnose mit synthetischen Werten. Es wird keine " +
                        "Bluetooth-Verbindung geöffnet und kein Byte gesendet."
                } else {
                    "Alle Anfragen kommen aus der Rust-Allowlist (0x70, 0x72, 0x73, 0x74). " +
                        "Es gibt keinen Schreib-, Flash- oder Steuerbefehl."
                },
                if (d.demo) Ferrum.Orange else Ferrum.Green,
                if (d.demo) "Demo" else "Sicherheit",
            )
        }
        if (d.running) {
            item { SecondaryAction("Diagnose abbrechen", onClick = onCancel) }
        }
        item {
            Text(
                "Die Diagnose stoppt, wenn die App in den Hintergrund geht. " +
                    "Es läuft kein Hintergrunddienst und kein Wake Lock.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
            )
        }
    }
}

@Composable
private fun ProgressCard(d: DiagnosisState) {
    SectionCard(title = "Fortschritt") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                d.stage,
                style = MaterialTheme.typography.bodyMedium,
                color = Ferrum.Text,
            )
            Text(
                "${d.done} / ${d.total}",
                style = MaterialTheme.typography.labelSmall,
                color = Ferrum.Cyan,
            )
        }
        Spacer(Modifier.height(10.dp))
        SegmentedProgress(d.done, d.total)
        if (d.completed) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Sitzung abgeschlossen.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.Green,
            )
        }
    }
}

@Composable
private fun StageList(d: DiagnosisState, labels: List<String>) {
    SectionCard(title = "Ablauf") {
        for ((index, label) in labels.withIndex()) {
            val done = index < d.done
            val active = index == d.done && d.running
            val color = when {
                done -> Ferrum.Green
                active -> Ferrum.Cyan
                else -> Ferrum.Metal
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (done) "●" else if (active) "◐" else "○",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = color,
                )
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = if (done || active) Ferrum.Text else Ferrum.TextDim,
                    modifier = Modifier.padding(start = 10.dp),
                )
                if (done) {
                    Text(
                        "OK",
                        style = MaterialTheme.typography.labelSmall,
                        color = Ferrum.Green,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}
