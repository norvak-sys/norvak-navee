package com.ferrumindustries.navee

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ferrumindustries.navee.ble.BleFailure
import com.ferrumindustries.navee.ble.BleScanner
import com.ferrumindustries.navee.ble.DiagnosisEngine
import com.ferrumindustries.navee.ble.GattDiagnosisTransport
import com.ferrumindustries.navee.core.Engine
import com.ferrumindustries.navee.core.EngineFailure
import com.ferrumindustries.navee.data.SessionStore
import com.ferrumindustries.navee.model.AppUiState
import com.ferrumindustries.navee.model.DevicePayload
import com.ferrumindustries.navee.model.DiagnosisState
import com.ferrumindustries.navee.model.DiscoveredDevice
import com.ferrumindustries.navee.model.Screen
import com.ferrumindustries.navee.model.SessionView
import com.ferrumindustries.navee.model.StoredSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/**
 * Owns the only diagnosis job and the only connection. Two diagnoses can never
 * run at the same time: [startDiagnosis] refuses a second start while the state
 * is running, and the job is held here for cancellation.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val scanner = BleScanner(application)

    private val store: SessionStore? by lazy {
        runCatching {
            SessionStore(File(getApplication<Application>().filesDir, "sessions"))
        }.getOrNull()
    }

    private var scanJob: Job? = null
    private var diagnosisJob: Job? = null

    var ui by mutableStateOf(AppUiState())
        private set

    init {
        val info = runCatching { Engine.info() }
        ui = ui.copy(
            info = info.getOrNull(),
            engineError = info.exceptionOrNull()?.let { "Diagnose-Engine nicht verfuegbar: ${friendly(it)}" },
        )
        refreshHistory()
    }

    // --- navigation ---------------------------------------------------------

    fun navigate(screen: Screen) {
        if (ui.diagnosis.running && screen != Screen.DIAGNOSIS) return
        if (screen != Screen.SCAN) stopScan()
        ui = ui.copy(
            screen = screen,
            compare = if (screen == Screen.RESULT) ui.compare else null,
            message = null,
        )
    }

    fun back() {
        if (ui.diagnosis.running) return
        if (ui.screen == Screen.SCAN) stopScan()
        ui = when (ui.screen) {
            Screen.RESULT -> ui.copy(
                screen = if (ui.sessionFromHistory) Screen.HISTORY else Screen.DASHBOARD,
                compare = null,
            )
            Screen.DIAGNOSIS -> ui.copy(screen = Screen.SCAN, compare = null)
            Screen.SCAN, Screen.HISTORY, Screen.SETTINGS -> ui.copy(screen = Screen.DASHBOARD)
            Screen.DASHBOARD -> ui
        }
    }

    // --- scan ---------------------------------------------------------------

    fun startScan() {
        if (ui.scanning) return
        if (!scanner.supported()) {
            ui = ui.copy(scanError = "Dieses Geraet hat kein Bluetooth LE.")
            return
        }
        if (!scanner.enabled()) {
            ui = ui.copy(scanError = "Bluetooth ist aus. Bitte einschalten.")
            return
        }
        ui = ui.copy(scanning = true, scanError = null, devices = emptyList())
        val started = scanner.start(
            onUpdate = { found ->
                viewModelScope.launch { ui = ui.copy(devices = found) }
            },
            onError = { message ->
                viewModelScope.launch { ui = ui.copy(scanning = false, scanError = message) }
            },
        )
        if (!started) {
            ui = ui.copy(scanning = false)
            return
        }
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            // A scan window, then off. No permanent background scan.
            delay(12_000)
            scanner.stop()
            ui = ui.copy(scanning = false)
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        scanner.stop()
        if (ui.scanning) ui = ui.copy(scanning = false)
    }

    fun selectDevice(device: DiscoveredDevice) {
        ui = ui.copy(selected = device, scanError = null)
    }

    fun clearScanError() {
        ui = ui.copy(scanError = null)
    }

    // --- diagnosis ----------------------------------------------------------

    fun startDiagnosis() {
        if (ui.diagnosis.running || diagnosisJob?.isActive == true) {
            ui = ui.copy(message = "Es laeuft bereits eine Diagnose.")
            return
        }
        val selected = ui.selected
        if (selected == null) {
            ui = ui.copy(message = "Bitte zuerst ein Fahrzeug auswaehlen.")
            return
        }
        if (selected.isDemo) {
            startDemoDiagnosis(selected)
            return
        }
        if (!selected.isNavee) {
            ui = ui.copy(message = "Nur als NAVEE erkannte Geräte können diagnostiziert werden.")
            return
        }
        if (!scanner.enabled()) {
            ui = ui.copy(screen = Screen.SCAN, scanError = "Bluetooth ist aus. Bitte einschalten.")
            return
        }
        val device = scanner.remoteDevice(selected.address)
        if (device == null) {
            ui = ui.copy(message = "Fahrzeug ist nicht mehr verfuegbar. Bitte neu suchen.")
            return
        }
        stopScan()
        val name = runCatching { Engine.maskName(selected.name) }.getOrDefault("")
        val payload = DevicePayload(
            name = name.ifEmpty { null },
            addressHash = runCatching { Engine.hashAddress(selected.address) }.getOrNull(),
            rssi = selected.rssi,
        )

        ui = ui.copy(
            screen = Screen.DIAGNOSIS,
            diagnosis = DiagnosisState().start(),
            compare = null,
            sessionFromHistory = false,
            message = null,
        )

        val application = getApplication<Application>()
        diagnosisJob = viewModelScope.launch {
            val transport = GattDiagnosisTransport(application, device, viewModelScope)
            val runner = DiagnosisEngine(
                transport = transport,
                buildSession = { frames, errors, duration ->
                    Engine.buildSession(frames, payload, "live", duration, errors)
                },
                frameFor = { cmd -> Engine.readFrame(cmd) },
            )
            try {
                val json = runner.run { progress ->
                    ui = ui.copy(diagnosis = ui.diagnosis.progress(progress.stage, progress.done))
                }
                val session = SessionView.parse(json)
                    ?: throw EngineFailure("Die Sitzung konnte nicht gelesen werden.")
                val saved = runCatching {
                    val s = store ?: throw IOException("Speicher nicht verfuegbar")
                    s.save(json)
                }
                ui = ui.copy(
                    screen = Screen.RESULT,
                    session = session,
                    lastSession = session,
                    sessionFromHistory = false,
                    diagnosis = ui.diagnosis.complete(),
                    history = store?.list() ?: emptyList(),
                    compare = null,
                    message = saved.exceptionOrNull()?.let { "Sitzung nicht gespeichert: ${friendly(it)}" },
                )
            } catch (e: CancellationException) {
                ui = ui.copy(diagnosis = ui.diagnosis.cancel())
                throw e
            } catch (e: Exception) {
                ui = ui.copy(
                    diagnosis = ui.diagnosis.fail(friendly(e)),
                    screen = Screen.DIAGNOSIS,
                )
            } finally {
                diagnosisJob = null
            }
        }
    }

    fun cancelDiagnosis() {
        if (!ui.diagnosis.running) return
        ui = ui.copy(diagnosis = ui.diagnosis.copy(stage = "Wird abgebrochen…"))
        diagnosisJob?.cancel()
    }

    /** Called from Activity.onStop. Nothing continues in the background. */
    fun onAppBackgrounded() {
        stopScan()
        if (ui.diagnosis.running) cancelDiagnosis()
    }

    override fun onCleared() {
        scanJob?.cancel()
        scanner.stop()
        diagnosisJob?.cancel()
        super.onCleared()
    }

    /**
     * The offline demo starts in the scanner, so Scan, Diagnosis and Result can
     * all be reviewed without a scooter. It never opens a GATT connection.
     */
    fun demo() {
        if (ui.diagnosis.running) {
            ui = ui.copy(message = "Es laeuft bereits eine Diagnose.")
            return
        }
        stopScan()
        val device = DiscoveredDevice(
            name = "NAVEE DEMO (simuliert)",
            address = "DEMO",
            rssi = 0,
            isNavee = true,
            isDemo = true,
        )
        ui = ui.copy(
            screen = Screen.SCAN,
            devices = listOf(device),
            selected = device,
            scanning = false,
            scanError = null,
            message = "Demo-Gerät ausgewählt. Diagnose starten.",
        )
    }

    private fun startDemoDiagnosis(selected: DiscoveredDevice) {
        if (ui.diagnosis.running || diagnosisJob?.isActive == true) {
            ui = ui.copy(message = "Es laeuft bereits eine Diagnose.")
            return
        }
        stopScan()
        val stages = listOf(
            "Verbinden (simuliert)",
            "0x74 · Fahrzeug",
            "0x73 · Firmware",
            "0x70 · Parameter",
            "0x72 · Batterie",
            "Auswerten (simuliert)",
        )
        ui = ui.copy(
            screen = Screen.DIAGNOSIS,
            selected = selected,
            diagnosis = DiagnosisState(total = stages.size, demo = true).start(),
            compare = null,
            sessionFromHistory = false,
            message = null,
        )
        diagnosisJob = viewModelScope.launch {
            try {
                stages.forEachIndexed { index, stage ->
                    delay(320)
                    ui = ui.copy(diagnosis = ui.diagnosis.progress(stage, index + 1))
                }
                delay(240)
                val json = Engine.demoSession()
                val session = SessionView.parse(json)
                    ?: throw EngineFailure("Die Demo-Sitzung konnte nicht gelesen werden.")
                val saved = runCatching {
                    val s = store ?: throw IOException("Speicher nicht verfuegbar")
                    s.save(json)
                }
                ui = ui.copy(
                    screen = Screen.RESULT,
                    session = session,
                    lastSession = session,
                    sessionFromHistory = false,
                    diagnosis = ui.diagnosis.complete(),
                    history = store?.list() ?: emptyList(),
                    compare = null,
                    message = saved.exceptionOrNull()?.let { "Demo nicht gespeichert: ${friendly(it)}" },
                )
            } catch (e: CancellationException) {
                ui = ui.copy(diagnosis = ui.diagnosis.cancel())
                throw e
            } catch (e: Exception) {
                ui = ui.copy(
                    diagnosis = ui.diagnosis.fail(friendly(e)),
                    screen = Screen.DIAGNOSIS,
                )
            } finally {
                diagnosisJob = null
            }
        }
    }

    // --- history ------------------------------------------------------------

    fun refreshHistory() {
        val s = store
        if (s == null) {
            ui = ui.copy(engineError = "Sitzungsordner nicht verfuegbar.")
            return
        }
        val list = runCatching { s.list() }.getOrDefault(emptyList())
        val newest = list.firstOrNull()?.let { s.load(it) }?.let { SessionView.parse(it) }
        ui = ui.copy(history = list, lastSession = newest)
    }

    fun openHistory(item: StoredSession) {
        val s = store ?: return
        val json = s.load(item) ?: run {
            ui = ui.copy(message = "Sitzung konnte nicht gelesen werden.")
            return
        }
        val view = SessionView.parse(json) ?: run {
            ui = ui.copy(message = "Sitzung ist ungueltig.")
            return
        }
        ui = ui.copy(
            screen = Screen.RESULT,
            session = view,
            sessionFromHistory = true,
            compare = null,
        )
    }

    fun deleteHistory(item: StoredSession) {
        val ok = store?.delete(item) ?: false
        refreshHistory()
        ui = ui.copy(message = if (ok) "Sitzung geloescht." else "Sitzung konnte nicht geloescht werden.")
    }

    fun deleteAllHistory() {
        val count = store?.deleteAll() ?: 0
        ui = ui.copy(
            history = emptyList(),
            lastSession = null,
            session = null,
            sessionFromHistory = false,
            compare = null,
            screen = Screen.DASHBOARD,
            message = "$count Sitzung(en) geloescht.",
        )
    }

    fun compareWithPrevious(item: StoredSession) {
        val s = store ?: return
        val index = ui.history.indexOfFirst { it.file.absolutePath == item.file.absolutePath }
        val older = ui.history.getOrNull(index + 1)
        if (older == null) {
            ui = ui.copy(message = "Keine aeltere Sitzung zum Vergleichen.")
            return
        }
        val olderJson = s.load(older)
        val currentJson = s.load(item)
        if (olderJson == null || currentJson == null) {
            ui = ui.copy(message = "Sitzung konnte nicht gelesen werden.")
            return
        }
        val view = SessionView.parse(currentJson) ?: return
        val diffs = runCatching { Engine.compare(olderJson, currentJson) }.getOrElse {
            ui = ui.copy(message = "Vergleich fehlgeschlagen: ${friendly(it)}")
            return
        }
        ui = ui.copy(
            screen = Screen.RESULT,
            session = view,
            sessionFromHistory = true,
            compare = diffs,
        )
    }

    fun clearCompare() {
        ui = ui.copy(compare = null)
    }

    fun consumeMessage() {
        ui = ui.copy(message = null)
    }

    private fun friendly(error: Throwable): String = when (error) {
        is BleFailure -> error.message ?: "Bluetooth-Fehler"
        is SecurityException -> "Bluetooth-Berechtigung fehlt."
        is EngineFailure -> error.message ?: "Engine-Fehler"
        else -> error.message ?: error.javaClass.simpleName
    }
}
