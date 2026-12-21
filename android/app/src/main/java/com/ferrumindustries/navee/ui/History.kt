package com.ferrumindustries.navee.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.ferrumindustries.navee.model.Screen
import com.ferrumindustries.navee.model.StoredSession
import com.ferrumindustries.navee.ui.theme.Ferrum

@Composable
fun HistoryScreen(
    ui: AppUiState,
    onOpen: (StoredSession) -> Unit,
    onCompare: (StoredSession) -> Unit,
    onDelete: (StoredSession) -> Unit,
    onDeleteAll: () -> Unit,
    onBack: () -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    FerrumPage(
        title = "Sitzungsverlauf",
        subtitle = "${ui.history.size} lokal gespeichert",
        onBack = onBack,
        bottomBar = { FerrumBottomBar(Screen.HISTORY, onNavigate) },
    ) {
        if (ui.history.isEmpty()) {
            item {
                EmptyState(
                    "Keine Sitzungen gespeichert. Eine Diagnose oder die Demo legt " +
                        "eine lokale JSON-Datei an.",
                )
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "ALLE SITZUNGEN",
                        style = MaterialTheme.typography.labelSmall,
                        color = Ferrum.Metal,
                    )
                    TextButton(onClick = onDeleteAll) {
                        Text(
                            "ALLE LÖSCHEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = Ferrum.Red,
                        )
                    }
                }
            }
            for ((index, item) in ui.history.withIndex()) {
                item(key = item.file.absolutePath) {
                    HistoryRow(
                        item = item,
                        canCompare = index < ui.history.size - 1,
                        onOpen = { onOpen(item) },
                        onCompare = { onCompare(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
            item {
                NoteCard(
                    "Sitzungen liegen ausschließlich im privaten App-Speicher. " +
                        "Backup und Geräteübertragung sind deaktiviert. Löschen entfernt die Datei sofort.",
                    Ferrum.Metal,
                    "Speicher",
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(
    item: StoredSession,
    canCompare: Boolean,
    onOpen: () -> Unit,
    onCompare: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Ferrum.Surface)
            .border(1.dp, Ferrum.Outline, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    Privacy.formatDate(item.startedAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ferrum.Text,
                )
                Text(
                    "${item.model ?: "Unbekannt"} · PID ${item.pid ?: "—"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
            }
            if (item.demo) StatusPill("DEMO", Ferrum.Orange)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "${item.sizeBytes / 1024} KB · ${item.source.ifEmpty { "unbekannt" }}",
            style = MaterialTheme.typography.labelSmall,
            color = Ferrum.TextDim,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onOpen) { Text("ÖFFNEN", style = MaterialTheme.typography.labelSmall, color = Ferrum.Cyan) }
            if (canCompare) {
                TextButton(onClick = onCompare) {
                    Text("VERGLEICHEN", style = MaterialTheme.typography.labelSmall, color = Ferrum.Cyan)
                }
            }
            TextButton(onClick = onDelete) {
                Text("LÖSCHEN", style = MaterialTheme.typography.labelSmall, color = Ferrum.Red)
            }
        }
    }
}
