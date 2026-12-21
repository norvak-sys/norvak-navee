package com.ferrumindustries.navee.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ferrumindustries.navee.AppViewModel
import com.ferrumindustries.navee.ble.BlePermissions
import com.ferrumindustries.navee.data.ExportManager
import com.ferrumindustries.navee.model.Screen
import com.ferrumindustries.navee.model.StoredSession
import com.ferrumindustries.navee.ui.theme.Ferrum

@Composable
fun AppRoot(vm: AppViewModel) {
    val ui = vm.ui
    val context = LocalContext.current

    var pendingAction by remember { mutableStateOf<String?>(null) }
    var pendingSave by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<String?>(null) }
    var infoDialog by remember { mutableStateOf<String?>(null) }
    var confirmCancel by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<StoredSession?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    LaunchedEffect(ui.message) {
        val message = ui.message
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            vm.consumeMessage()
        }
    }

    val missingPermissions = BlePermissions.missing(Build.VERSION.SDK_INT) { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val denied = result.filterValues { !it }.keys
        val action = pendingAction
        pendingAction = null
        if (denied.isEmpty()) {
            when (action) {
                "scan" -> {
                    vm.navigate(Screen.SCAN)
                    vm.startScan()
                }
                "diagnose" -> vm.startDiagnosis()
            }
        } else {
            val names = denied.joinToString(", ") { BlePermissions.label(it) }
            Toast.makeText(
                context,
                "Berechtigung fehlt: $names. Die Suche braucht Bluetooth-Zugriff.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val requestScan: () -> Unit = {
        if (missingPermissions.isEmpty()) {
            vm.navigate(Screen.SCAN)
            vm.startScan()
        } else {
            pendingAction = "scan"
            permissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    val requestDiagnose: () -> Unit = {
        if (ui.selected?.isDemo == true || missingPermissions.isEmpty()) {
            vm.startDiagnosis()
        } else {
            pendingAction = "diagnose"
            permissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    // System back must not finish the activity while a scan is running. During
    // a diagnosis it asks first, so a connection is never dropped silently.
    BackHandler(enabled = ui.screen != Screen.DASHBOARD) {
        if (ui.diagnosis.running) confirmCancel = true else vm.back()
    }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        // The result can be CANCELED even when Bluetooth is now on.
        vm.startScan()
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val json = pendingSave
        pendingSave = null
        if (uri != null && json != null) {
            val result = runCatching { ExportManager.write(context, uri, json) }
            val message = if (result.isSuccess) {
                "JSON-Datei gespeichert."
            } else {
                "Speichern fehlgeschlagen: ${result.exceptionOrNull()?.message ?: "unbekannt"}"
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    Crossfade(targetState = ui.screen, animationSpec = tween(180), label = "screen") { screen ->
        when (screen) {
            Screen.DASHBOARD -> DashboardScreen(
                ui = ui,
                onScan = requestScan,
                onDemo = vm::demo,
                onOpenLast = vm::openHistory,
                onNavigate = vm::navigate,
            )

            Screen.SCAN -> ScanScreen(
                ui = ui,
                onScan = {
                    if (missingPermissions.isEmpty()) {
                        vm.startScan()
                    } else {
                        pendingAction = "scan"
                        permissionLauncher.launch(missingPermissions.toTypedArray())
                    }
                },
                onStop = vm::stopScan,
                onSelect = vm::selectDevice,
                onDiagnose = requestDiagnose,
                onEnableBluetooth = {
                    runCatching {
                        bluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    }
                },
                onOpenSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    }
                },
                onBack = vm::back,
                onNavigate = vm::navigate,
            )

            Screen.DIAGNOSIS -> DiagnosisScreen(
                ui = ui,
                onCancel = { confirmCancel = true },
                onBack = {
                    if (ui.diagnosis.running) confirmCancel = true else vm.back()
                },
            )

            Screen.RESULT -> ResultScreen(
                ui = ui,
                onBack = vm::back,
                onSave = { session ->
                    runCatching {
                        pendingSave = session.rawJson
                        createDocument.launch(session.fileName)
                    }.onFailure {
                        Toast.makeText(context, "Export nicht moeglich.", Toast.LENGTH_LONG).show()
                    }
                },
                onShare = { session ->
                    runCatching {
                        ExportManager.share(context, session.rawJson, session.fileName)
                    }.onFailure {
                        Toast.makeText(
                            context,
                            "Teilen fehlgeschlagen: ${it.message ?: "unbekannt"}",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
                onPreview = { session -> preview = session.rawJson },
            )

            Screen.HISTORY -> HistoryScreen(
                ui = ui,
                onOpen = vm::openHistory,
                onCompare = vm::compareWithPrevious,
                onDelete = { confirmDelete = it },
                onDeleteAll = { confirmDeleteAll = true },
                onBack = vm::back,
                onNavigate = vm::navigate,
            )

            Screen.SETTINGS -> SettingsScreen(
                ui = ui,
                onBack = vm::back,
                onDeleteAll = { confirmDeleteAll = true },
                onShowPrivacy = { infoDialog = "privacy" },
                onShowSafety = { infoDialog = "safety" },
                onShowLicenses = { infoDialog = "licenses" },
                onClearExports = {
                    runCatching { ExportManager.clearCache(context) }
                    Toast.makeText(context, "Export-Cache geleert.", Toast.LENGTH_SHORT).show()
                },
                onNavigate = vm::navigate,
            )
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            containerColor = Ferrum.Surface,
            title = { Text("Diagnose abbrechen?", color = Ferrum.Text) },
            text = {
                Text(
                    "Die laufende Anfrage wird beendet und die Bluetooth-Verbindung " +
                        "freigegeben. Es wird kein Wert geschrieben.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    vm.cancelDiagnosis()
                }) {
                    Text("ABBRECHEN", color = Ferrum.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) {
                    Text("WEITER", color = Ferrum.Cyan)
                }
            },
        )
    }

    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Ferrum.Surface,
            title = { Text("Sitzung löschen?", color = Ferrum.Text) },
            text = {
                Text(
                    "Die lokale Datei dieser Sitzung wird gelöscht. Das lässt sich nicht rückgängig machen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    vm.deleteHistory(item)
                }) {
                    Text("LÖSCHEN", color = Ferrum.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("ABBRECHEN", color = Ferrum.Cyan)
                }
            },
        )
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            containerColor = Ferrum.Surface,
            title = { Text("Alle Sitzungen löschen?", color = Ferrum.Text) },
            text = {
                Text(
                    "Alle lokal gespeicherten Diagnosen werden gelöscht. " +
                        "Es bleiben keine Sitzungsdaten zurück.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    vm.deleteAllHistory()
                }) {
                    Text("ALLE LÖSCHEN", color = Ferrum.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) {
                    Text("ABBRECHEN", color = Ferrum.Cyan)
                }
            },
        )
    }

    infoDialog?.let { which ->
        val (title, text) = when (which) {
            "privacy" -> "Datenschutz" to InfoTexts.privacy
            "safety" -> "Sicherheitskonzept" to InfoTexts.safety
            else -> "Lizenzen" to InfoTexts.licenses
        }
        LongTextDialog(title = title, text = text, onDismiss = { infoDialog = null })
    }

    preview?.let { json ->
        AlertDialog(
            onDismissRequest = { preview = null },
            containerColor = Ferrum.Surface,
            title = { Text("JSON-Vorschau", color = Ferrum.Text) },
            text = {
                Box(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SelectionContainer {
                        Text(
                            json,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = Ferrum.TextDim,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { preview = null }) {
                    Text("SCHLIESSEN", color = Ferrum.Cyan)
                }
            },
        )
    }
}

@Composable
private fun LongTextDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ferrum.Surface,
        title = { Text(title, color = Ferrum.Text) },
        text = {
            Box(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = Ferrum.TextDim,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("SCHLIESSEN", color = Ferrum.Cyan)
            }
        },
    )
}
