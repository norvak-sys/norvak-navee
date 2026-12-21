package com.ferrumindustries.navee.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.ferrumindustries.navee.data.Privacy
import com.ferrumindustries.navee.model.AppUiState
import com.ferrumindustries.navee.model.DiffRow
import com.ferrumindustries.navee.model.FrameRecordView
import com.ferrumindustries.navee.model.SessionView
import com.ferrumindustries.navee.ui.theme.Ferrum

@Composable
fun ResultScreen(
    ui: AppUiState,
    onBack: () -> Unit,
    onSave: (SessionView) -> Unit,
    onShare: (SessionView) -> Unit,
    onPreview: (SessionView) -> Unit,
) {
    val s = ui.session ?: return
    FerrumPage(
        title = "Ergebnis",
        subtitle = if (ui.sessionFromHistory) "Gespeicherte Sitzung" else "Neue Diagnose",
        onBack = onBack,
    ) {
        if (s.demo) item { DemoBanner() }
        item { SummaryCard(s) }
        item { IdentityCard(s) }
        item { FirmwareCard(s) }
        item { StatusCard(s) }
        item { BatteryCard(s) }
        if (s.timeline.isNotEmpty()) item { TimelineCard(s) }
        item { FramesCard(s) }
        if (s.commErrors.isNotEmpty()) {
            item {
                NoteCard(
                    s.commErrors.joinToString("\n") { "• $it" },
                    Ferrum.Orange,
                    "Kommunikationsfehler",
                )
            }
        }
        if (s.notes.isNotEmpty()) {
            item {
                NoteCard(
                    s.notes.joinToString("\n") { "• $it" },
                    Ferrum.Metal,
                    "Hinweise",
                )
            }
        }
        ui.compare?.let { diffs -> item { CompareCard(diffs) } }
        item {
            SectionCard(title = "Export") {
                PrimaryAction("JSON speichern", onClick = { onSave(s) })
                Spacer(Modifier.height(8.dp))
                SecondaryAction("Über Android teilen", onClick = { onShare(s) })
                TextButton(onClick = { onPreview(s) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Vorschau der JSON-Datei", style = MaterialTheme.typography.labelMedium, color = Ferrum.Metal)
                }
                Text(
                    "Dateiname: ${s.fileName}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = Ferrum.TextDim,
                )
                Text(
                    "Keine automatische Übertragung. Nur Speichern oder Teilen auf deine Aktion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        item {
            Text(
                "Unabhängiges Diagnosewerkzeug, kein offizielles NAVEE-Produkt. " +
                    "Werte ohne Kennzeichnung sind gemessen oder direkt empfangen; " +
                    "abgeleitete Werte sind markiert. Unbekannte Werte bleiben unbekannt.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
            )
        }
    }
}

@Composable
private fun SummaryCard(s: SessionView) {
    SectionCard(title = "Sitzung", trailing = {
        if (s.demo) StatusPill("DEMO", Ferrum.Orange)
    }) {
        DataRow("Zeitpunkt", Privacy.formatDate(s.startedAt), Origin.DERIVED, s.demo)
        DataRow("Dauer", s.durationText, Origin.DERIVED, s.demo)
        DataRow("Quelle", s.source, Origin.DERIVED, s.demo)
        DataRow("Gerät", s.deviceName, demo = s.demo)
        s.addressHash?.let {
            DataRow("Adress-Hash", Privacy.shortHash(it), Origin.DERIVED, s.demo)
        }
        DataRow("Sitzungs-ID", s.sessionId, Origin.DERIVED, s.demo)
        Text(
            "App ${s.appVersion} · Engine ${s.engineVersion}",
            style = MaterialTheme.typography.bodySmall,
            color = Ferrum.TextDim,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun IdentityCard(s: SessionView) {
    SectionCard(title = "Fahrzeugidentifikation") {
        DataRow("Modell", s.model, Origin.DERIVED, s.demo)
        DataRow("PID", s.pid, demo = s.demo)
        DataRow("Region", s.region, demo = s.demo)
        DataRow("Seriennummer", s.serialMasked, demo = s.demo)
        if (s.serialMasked != null) {
            Text(
                "Seriennummer ist maskiert. PID und Region bleiben für die Zuordnung sichtbar.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        s.rssi?.let { DataRow("Signal bei Verbindung", "$it dBm", demo = s.demo) }
    }
}

@Composable
private fun FirmwareCard(s: SessionView) {
    SectionCard(title = "Firmware") {
        DataRow("Meter", s.meter, demo = s.demo)
        DataRow("Controller", s.bldc, demo = s.demo)
        DataRow("BMS", s.bms, demo = s.demo)
        DataRow("Display", s.screen, demo = s.demo)
        DataRow("UWB", s.uwb, demo = s.demo)
        if (s.bldc == "0013") {
            NoteCard(
                "Controller 0.0.1.3: In der Grenzwahl fehlt der Modus-4-Zweig. " +
                    "Gang 4 fällt deshalb auf rund 10 km/h zurück (Berichte 04 und 09).",
                Ferrum.Orange,
                "Bekannter Firmware-Befund",
            )
        }
    }
}

@Composable
private fun StatusCard(s: SessionView) {
    SectionCard(title = "Controller-Status") {
        DataRow("Fahrmodus (0x70)", s.driveMode70?.toString(), demo = s.demo)
        DataRow("Fahrmodus (0x90)", s.driveMode90?.toString(), demo = s.demo)
        val fault = s.faultCode
        DataRow(
            "Fehlercode",
            fault?.let { if (it == 0) "0x00 · kein Fehler" else "0x%02x".format(it) },
            demo = s.demo,
        )
        if (fault != null && fault != 0) {
            NoteCard("Der Controller meldet einen Fehlercode. Bedeutung im Handbuch prüfen.", Ferrum.Red)
        }
        DataRow("Sperre", s.lock?.toString(), demo = s.demo)
        DataRow("maxSpeed-Parameter", s.maxSpeedParam?.toString(), demo = s.demo)
        DataRow(
            "Eigene Grenze",
            s.customLimit?.let { limit ->
                if (s.customLimitOn == true) "$limit km/h · aktiv" else "$limit km/h · aus"
            },
            Origin.DERIVED,
            s.demo,
        )
        DataRow("Anfahrschwelle", s.startSpeed?.toString(), demo = s.demo)
    }
}

@Composable
private fun BatteryCard(s: SessionView) {
    SectionCard(title = "Akku") {
        DataRow("Ladestand", s.soc?.let { "$it %" }, demo = s.demo)
        DataRow("Spannung", s.packVolts, demo = s.demo)
        DataRow("Strom", s.currentAmps, demo = s.demo)
        DataRow("SOH", s.soh?.let { "$it %" }, demo = s.demo)
        DataRow("Temperatur", s.tempC?.let { "$it °C" }, demo = s.demo)
        DataRow("Zyklen", s.cycles?.toString(), demo = s.demo)
        DataRow(
            "Geschwindigkeit",
            s.speedKmh?.let { "%.1f km/h".format(java.util.Locale.US, it) },
            Origin.DERIVED,
            s.demo,
        )
        DataRow("Reichweite", s.rangeKm?.let { "$it km" }, demo = s.demo)
    }
}

@Composable
private fun TimelineCard(s: SessionView) {
   SectionCard(title = "Ablauf") {
        Text(
            "Chronologischer Ablauf der Sitzung. Fehler stehen am Ende.",
            style = MaterialTheme.typography.bodySmall,
            color = Ferrum.TextDim,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        for (line in s.timeline.take(40)) {
            Text(
                line,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = if (line.startsWith("Fehler:")) Ferrum.Orange else Ferrum.TextDim,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        if (s.timeline.size > 40) {
            Text(
                "… ${s.timeline.size - 40} weitere Einträge in der JSON-Datei.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
            )
        }
    }
}

@Composable
private fun FramesCard(s: SessionView) {
    var expanded by remember(s.sessionId) { mutableStateOf(false) }
    val tx = s.frames.count { it.dir == "tx" }
    val rx = s.frames.count { it.dir == "rx" }
    val redacted = s.frames.count { it.redacted }
    SectionCard(title = "Protokollrahmen") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "$tx TX · $rx RX",
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = Ferrum.Text,
            )
            if (redacted > 0) StatusPill("$redacted MASKIERT", Ferrum.Metal)
        }
        Text(
            "Nur diese Rahmen wurden empfangen oder als Leseanfrage gesendet.",
            style = MaterialTheme.typography.bodySmall,
            color = Ferrum.TextDim,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        val shown = if (expanded) s.frames else s.frames.take(8)
        for (frame in shown) {
            FrameRow(frame)
        }
        if (s.frames.size > 8) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (expanded) "Weniger anzeigen" else "Alle ${s.frames.size} Rahmen anzeigen",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ferrum.Cyan,
                )
            }
        }
    }
}

@Composable
private fun FrameRow(frame: FrameRecordView) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            "%6d".format(frame.tMs),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = Ferrum.TextDim,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            frame.dir.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = when (frame.dir) {
                "tx" -> Ferrum.Cyan
                "rx" -> Ferrum.Green
                else -> Ferrum.Metal
            },
            modifier = Modifier.padding(end = 8.dp, top = 2.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                frame.cmd?.let { "0x%02x".format(it) } ?: "—",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = Ferrum.Text,
            )
            Text(
                if (frame.hex.length > 70) frame.hex.take(70) + "…" else frame.hex,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = Ferrum.TextDim,
            )
        }
        if (frame.redacted) {
            StatusPill("MASKIERT", Ferrum.Metal)
        }
    }
}

@Composable
private fun CompareCard(diffs: List<DiffRow>) {
    SectionCard(title = "Vergleich mit vorheriger Sitzung") {
        if (diffs.isEmpty()) {
            Text(
                "Keine Unterschiede in den verglichenen Feldern.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ferrum.Green,
            )
            return@SectionCard
        }
        for (diff in diffs) {
            Column(modifier = Modifier.padding(vertical = 5.dp)) {
                Text(diff.field, style = MaterialTheme.typography.labelSmall, color = Ferrum.Metal)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        diff.a,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = Ferrum.TextDim,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        diff.b,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = Ferrum.Cyan,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Text(
            "Links: ältere Sitzung. Rechts: diese Sitzung.",
            style = MaterialTheme.typography.bodySmall,
            color = Ferrum.TextDim,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
