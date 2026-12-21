package com.ferrumindustries.navee.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ferrumindustries.navee.model.AppUiState
import com.ferrumindustries.navee.model.Screen
import com.ferrumindustries.navee.ui.theme.Ferrum

@Composable
fun SettingsScreen(
    ui: AppUiState,
    onBack: () -> Unit,
    onDeleteAll: () -> Unit,
    onShowPrivacy: () -> Unit,
    onShowSafety: () -> Unit,
    onShowLicenses: () -> Unit,
    onClearExports: () -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    val info = ui.info
    FerrumPage(
        title = "Informationen",
        subtitle = "FERRUM NAVEE · Mobile Diagnostics",
        onBack = onBack,
        bottomBar = { FerrumBottomBar(Screen.SETTINGS, onNavigate) },
    ) {
        item {
            SectionCard(title = "Anwendung") {
                DataRow("Produkt", "FERRUM NAVEE", Origin.DERIVED)
                DataRow("Version", info?.appVersion ?: "Unbekannt")
                DataRow("Engine", info?.engineVersion)
                DataRow("Schema", info?.schema)
                DataRow("Paket", "com.ferrumindustries.navee", Origin.DERIVED)
                DataRow("Plattform", "Android", Origin.DERIVED)
                DataRow("Sitzungen", "${ui.history.size} lokal")
            }
        }
        item {
            SectionCard(title = "Sicherheit") {
                StatusPill("NUR LESEN", Ferrum.Green)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Die Engine kann ausschließlich die Leseanfragen 0x70, 0x72, 0x73 " +
                        "und 0x74 bauen. Jeder ausgehende Rahmen läuft vor dem Senden durch " +
                        "diese Prüfung. Flash, Firmwarepatch, Geschwindigkeit, Fahrmodus, " +
                        "Motor, Bremse, BMS und Region sind nicht implementiert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryAction("Sicherheitskonzept anzeigen", onClick = onShowSafety)
            }
        }
        item {
            SectionCard(title = "Datenschutz") {
                Text(
                    "Keine Cloud, keine Telemetrie, keine Werbung, keine Analytics, " +
                        "keine Benutzerkonten und keine Internetberechtigung. " +
                        "Seriennummern und unbekannte Rahmendaten werden maskiert. " +
                        "Bluetooth-Adressen werden nur als gesalzener Hash gespeichert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryAction("Datenschutz anzeigen", onClick = onShowPrivacy)
                Spacer(Modifier.height(8.dp))
                SecondaryAction("Alle gespeicherten Sitzungen löschen", onClick = onDeleteAll)
            }
        }
        item {
            SectionCard(title = "Export") {
                Text(
                    "Format: JSON nach Schema ${info?.schema ?: "ferrum-navee/1"}. " +
                        "Dateiname: FERRUM_NAVEE_DIAGNOSTICS_<Datum>_<Zeit>.json. " +
                        "Export und Teilen starten nur auf deine Aktion über den " +
                        "Android-Dokumentwähler oder das Share Sheet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryAction("Export-Cache leeren", onClick = onClearExports)
                Text(
                    "Der Cache enthält nur die zuletzt geteilte Datei. " +
                        "Gespeicherte Sitzungen bleiben erhalten.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        item {
            SectionCard(title = "Open Source") {
                Text(
                    "Rust-Engine, Kotlin-Oberfläche und Jetpack Compose. " +
                        "Die Lizenzübersicht nennt jede Komponente und ihre Lizenz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryAction("Lizenzen und Drittkomponenten", onClick = onShowLicenses)
            }
        }
        item {
            SectionCard(title = "Unabhängige Entwicklung") {
                Text(
                    "FERRUM NAVEE ist ein unabhängiges Diagnosewerkzeug und kein " +
                        "offizielles Produkt von NAVEE. Es verwendet keine offiziellen " +
                        "NAVEE-Logos oder geschützten Designbestandteile. " +
                        "Firmwareabbilder werden nicht mitgeliefert oder weitergegeben.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "FERRUM INDUSTRIES · ENGINEERED FOR CONTROL. BUILT FOR TRUST.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Ferrum.Metal,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        item {
            Text(
                "Keine Leistungsversprechen ohne Messung. Ein Live-Test am Fahrzeug " +
                    "ist in dieser Version nicht durchgeführt.",
                style = MaterialTheme.typography.bodySmall,
                color = Ferrum.TextDim,
            )
        }
    }
}

object InfoTexts {
    val privacy = """
        Datenschutz by Design

        • Seriennummern werden vor dem Speichern maskiert. PID und Region bleiben sichtbar, damit das Modell zugeordnet werden kann.
        • Bluetooth-Adressen werden nicht im Klartext gespeichert. Die App bildet einen SHA-256-Hash mit einem zufälligen Salz. Das Salz wird nicht gespeichert.
        • Der Bluetooth-Name wird vor dem Speichern von Ziffern befreit.
        • Unbekannte oder nicht vollständig interpretierte Antwortrahmen behalten nur Kopf und Länge. Die Nutzdaten werden auf Null gesetzt, weil sie Schlüssel, Tokens oder Bindungsdaten enthalten könnten.
        • Es werden keine Zugangsdaten, Account-Tokens oder Standortdaten erfasst.
        • Es gibt keine Cloud-Anbindung, keine Telemetrie, keine Analytics und keine Werbung.
        • Sitzungen liegen im privaten App-Speicher. Backup und Geräteübertragung sind deaktiviert.
        • Löschen entfernt die Dateien sofort. "Alle löschen" entfernt jede gespeicherte Sitzung.
        • Ein Export oder Teilen startet nur durch eine ausdrückliche Benutzeraktion.
    """.trimIndent()

    val safety = """
        Sicherheitskonzept

        Erlaubte Anfragen: 0x70 (Parameter), 0x72 (Akku), 0x73 (Firmware), 0x74 (Seriennummer).

        • Die Rust-Allowlist ist die einzige Stelle, die Sendebytes erzeugt. Die Android-Schicht kann keinen eigenen Rahmen bauen.
        • Der einzige GATT-Write trägt einen dieser vier Leserrahmen. Das Einschalten der Benachrichtigungen schreibt nur den BLE-Deskriptor, keinen Fahrzeugwert.
        • Nicht erlaubt und nicht implementiert: Firmware-Flash, Firmwarepatch, Geschwindigkeitsänderung, Fahrmodusänderung, Motorsteuerung, Bremsparameter, BMS-Konfiguration, Regionsänderung, Accountbindung, Authentifizierungsumgehung, freie Hex-Befehle.
        • Ungültige Rahmen werden verworfen. Unbekannte Antworten werden maskiert. Ein ungültiger TX-Rahmen bricht den Sitzungsaufbau ab.
        • Es läuft höchstens eine Diagnose und eine Verbindung. Jede Operation hat ein Timeout. Jeder Fehlerpfad trennt die Verbindung.
        • Die App hat keine Internetberechtigung.
    """.trimIndent()

    val licenses = """
        Lizenzübersicht

        FERRUM NAVEE (dieses Projekt)
        Lizenz: MIT. Der Quellcode ist im Projekt enthalten.

        Rust-Engine
        Abhängigkeiten: anyhow (MIT/Apache-2.0), chrono (MIT/Apache-2.0), getrandom (MIT/Apache-2.0), jni (MIT/Apache-2.0), serde/serde_json (MIT/Apache-2.0), sha2 (MIT/Apache-2.0), thiserror (MIT/Apache-2.0), clap (MIT/Apache-2.0), btleplug (MIT), tokio (MIT), futures (MIT/Apache-2.0).
        Keine dieser Bibliotheken wird verändert weitergegeben.

        Android
        Kotlin (Apache-2.0), AndroidX/Compose (Apache-2.0), Gradle (Apache-2.0), Android NDK (Apache-2.0).

        Nicht enthalten
        Keine NAVEE-Firmware, keine proprietären NAVEE-Dateien, keine fremden Quellcodes und keine geschützten Grafiken. Das App-Icon ist eine eigene geometrische Arbeit von FERRUM INDUSTRIES.

        Die vollständige Liste steht in THIRD_PARTY_NOTICES.md im Projekt.
    """.trimIndent()
}
