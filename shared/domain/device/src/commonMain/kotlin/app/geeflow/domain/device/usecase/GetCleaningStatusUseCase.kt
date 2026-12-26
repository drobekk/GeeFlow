package app.geeflow.domain.device.usecase

import app.geeflow.data.device.DeviceControllerProvider
import app.geeflow.data.device.model.DeviceState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import org.koin.core.annotation.Factory
import kotlin.time.TimeSource

data class CleaningStatus(
    val inProgress: Boolean,
    val flush: Progress,
    val rest: Progress,
    val cycle: Progress,
) {
    data class Progress(val current: Int, val target: Int)
}

@Factory
class GetCleaningStatusUseCase(private val provider: DeviceControllerProvider) {
    operator fun invoke(deviceId: Long): Flow<CleaningStatus> =
        observeCleaningStatus(provider.getController(deviceId).deviceState)
}

/** Original Wendougee TaskMonitor uses a local stopwatch, not register 1405. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun observeCleaningStatus(
    states: Flow<DeviceState>,
    timeSource: TimeSource = TimeSource.Monotonic,
): Flow<CleaningStatus> = states
    .map { state ->
        CleaningProgram(
            active = state.brewStatus == DeviceState.BrewStatus.Cleaning,
            flushSeconds = state.config?.cleaningTimeSec?.toInt()?.coerceAtLeast(0) ?: 0,
            restSeconds = state.config?.cleaningStandbySec?.toInt()?.coerceAtLeast(0) ?: 0,
            cycles = state.config?.cleaningCount?.coerceAtLeast(0) ?: 0,
        )
    }
    // Polling updates telemetry continually; only an actual program/status change restarts the monitor.
    .distinctUntilChanged()
    .transformLatest { program ->
        if (!program.runnable) {
            emit(program.progress(0))
            return@transformLatest
        }
        val startedAt = timeSource.markNow()
        do {
            val elapsed = startedAt.elapsedNow().inWholeSeconds.coerceAtMost(program.durationSeconds).toInt()
            emit(program.progress(elapsed))
            if (elapsed.toLong() >= program.durationSeconds) break
            delay(PROGRESS_INTERVAL_MS)
        } while (true)
    }
    .distinctUntilChanged()

private data class CleaningProgram(
    val active: Boolean,
    val flushSeconds: Int,
    val restSeconds: Int,
    val cycles: Int,
) {
    val cycleSeconds: Long get() = flushSeconds.toLong() + restSeconds
    val durationSeconds: Long get() = cycleSeconds * cycles
    val runnable: Boolean get() = active && cycleSeconds > 0 && cycles > 0

    fun progress(elapsedSeconds: Int): CleaningStatus {
        if (!runnable) {
            return CleaningStatus(
                inProgress = false,
                flush = CleaningStatus.Progress(0, flushSeconds),
                rest = CleaningStatus.Progress(0, restSeconds),
                cycle = CleaningStatus.Progress(0, cycles),
            )
        }
        val elapsed = elapsedSeconds.toLong().coerceIn(0, durationSeconds)
        val cycle = ((elapsed - 1).coerceAtLeast(0) / cycleSeconds).coerceAtMost(cycles - 1L)
        val withinCycle = if (elapsed == 0L) 0 else (elapsed - 1) % cycleSeconds + 1
        return CleaningStatus(
            // Completion of this UI estimate never stops or declares the machine idle.
            inProgress = true,
            flush = CleaningStatus.Progress(withinCycle.coerceAtMost(flushSeconds.toLong()).toInt(), flushSeconds),
            rest = CleaningStatus.Progress((withinCycle - flushSeconds).coerceAtLeast(0).toInt(), restSeconds),
            cycle = CleaningStatus.Progress(cycle.toInt() + 1, cycles),
        )
    }
}

private const val PROGRESS_INTERVAL_MS = 250L
