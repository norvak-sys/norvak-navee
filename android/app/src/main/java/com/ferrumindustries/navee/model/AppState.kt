package com.ferrumindustries.navee.model

enum class Screen { DASHBOARD, SCAN, DIAGNOSIS, RESULT, HISTORY, SETTINGS }

data class DiagnosisState(
    val running: Boolean = false,
    val stage: String = "Bereit",
    val done: Int = 0,
    val total: Int = 6,
    val error: String? = null,
    val cancelled: Boolean = false,
    val completed: Boolean = false,
    /** True only for the simulated diagnosis. */
    val demo: Boolean = false,
) {
    /** A second start while running is ignored. */
    fun start(): DiagnosisState =
        if (running) this
        else copy(
            running = true,
            stage = "Start",
            done = 0,
            error = null,
            cancelled = false,
            completed = false,
        )

    fun progress(stage: String, done: Int): DiagnosisState =
        copy(stage = stage, done = done.coerceIn(0, total), error = null)

    fun fail(message: String): DiagnosisState =
        copy(running = false, error = message, completed = false)

    fun cancel(): DiagnosisState =
        copy(running = false, cancelled = true, stage = "Abgebrochen")

    fun complete(): DiagnosisState =
        copy(
            running = false,
            done = total,
            stage = "Abgeschlossen",
            error = null,
            completed = true,
        )
}

data class AppUiState(
    val screen: Screen = Screen.DASHBOARD,
    val devices: List<DiscoveredDevice> = emptyList(),
    val scanning: Boolean = false,
    val scanError: String? = null,
    val selected: DiscoveredDevice? = null,
    val diagnosis: DiagnosisState = DiagnosisState(),
    val session: SessionView? = null,
    val sessionFromHistory: Boolean = false,
    val lastSession: SessionView? = null,
    val compare: List<DiffRow>? = null,
    val history: List<StoredSession> = emptyList(),
    val info: EngineInfo? = null,
    val engineError: String? = null,
    val message: String? = null,
)
