package tv.own.owntv.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import tv.own.owntv.core.network.SpeedPhase
import tv.own.owntv.core.network.SpeedTest
import tv.own.owntv.core.network.SpeedTestResult

/** Settings → App → Network → Speed test: runs [SpeedTest] and holds what it has measured. */
class SpeedTestViewModel(private val speedTest: SpeedTest) : ViewModel() {

    /** [phase] is the stage running (null when none), [live] the speed right now while a transfer stage runs. */
    data class State(
        val running: Boolean = false,
        val phase: SpeedPhase? = null,
        val live: Double? = null,
        val result: SpeedTestResult = SpeedTestResult(),
        val failed: Boolean = false,
        val finished: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    /** Starts a test, or stops the one running. */
    fun toggle() {
        if (job?.isActive == true) { job?.cancel(); return }
        _state.value = State(running = true, phase = SpeedPhase.LATENCY)
        job = viewModelScope.launch {
            speedTest.run()
                .catch { _state.value = _state.value.copy(failed = true) }
                .onCompletion { _state.value = _state.value.copy(running = false, phase = null, live = null) }
                .collect { u ->
                    _state.value = _state.value.copy(
                        phase = u.phase, live = u.liveMbps, result = u.result, finished = u.finished,
                    )
                }
        }
    }
}
