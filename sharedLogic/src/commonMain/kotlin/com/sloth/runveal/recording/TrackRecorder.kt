package com.sloth.runveal.recording

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface RecordingState {
    data object Idle : RecordingState
    data class Recording(val id: String, val startedAtEpochMs: Long) : RecordingState
    data class Paused(val id: String, val startedAtEpochMs: Long) : RecordingState
    data class Finished(
        val id: String,
        val startedAtEpochMs: Long,
        val finishedAtEpochMs: Long,
        /** 일시정지로 멈춰 있던 시간의 합. 경과 시간을 낼 때 **빼야 한다** — 화면이 보여 준 숫자가
         * 그 기준이다([TrackRecorder.elapsedMs]). */
        val pausedDurationMs: Long,
        val filteredPoints: List<TrackPoint>,
        val rawPoints: List<TrackPoint>,
        val dropCounts: Map<DropReason, Int>,
    ) : RecordingState {
        /** 화면에 찍히던 것과 같은 기준의 경과 시간. 저장·결과 화면이 전부 이걸 쓴다. */
        val elapsedMs: Long
            get() = (finishedAtEpochMs - startedAtEpochMs - pausedDurationMs).coerceAtLeast(0)
    }
}

/**
 * 기록 상태 싱글톤(StateFlow) — `docs/running/recording-lifecycle.md` §2/§3/§4.1. 위치 수신 서비스와
 * UI(진행 표시)가 같이 구독한다. raw/filtered 점을 메모리에 전부 들고 있다가 종료 시 GPX 본문을 한
 * 번에 만든다 — "기록 중 append"(문서 원안) 대신 "종료 시 한 번에 쓰기"로 단순화했다. 어차피 `track`
 * row 자체가 녹화가 끝난 뒤에만 DB에 올라가므로(local-db §5 결정), GPX도 끝나야 쓰이는 건 새로운
 * 손실 지점이 아니다.
 *
 * **이 메모리가 유일한 사본은 아니다.** 녹화 중 프로세스가 죽으면 여기 있던 점은 같이 사라지므로,
 * 위치 수신 서비스가 같은 점을 [RecordingSnapshot]에도 적어 둔다 — 다음 실행이 그 파일로 끊긴
 * 지점까지 복구한다. 이 클래스는 그 사실을 몰라도 되게 두었다(파일 쓰기는 서비스 쪽 일이다).
 *
 * 일시정지는 문서 원안엔 없던 UI 요구사항으로 추가됐다 — `Paused` 동안은 [addRawPoint]가 무시되고
 * (서비스가 위치 수신 자체를 멈추는 게 정상 흐름), [elapsedMs]도 멈춘 시점에 고정된다.
 */
object TrackRecorder {
    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val filteredPoints = mutableListOf<TrackPoint>()
    private val rawPoints = mutableListOf<TrackPoint>()
    private val dropCounts = mutableMapOf<DropReason, Int>()

    /** 지금까지 일시정지로 빠진 누적 시간. [elapsedMs]가 이만큼을 경과 시간에서 뺀다. */
    private var pausedDurationMs: Long = 0
    private var pausedAtEpochMs: Long? = null

    /** 이미 `Recording`이면 무시한다 — 진행 중인 기록이 빈 기록으로 리셋되면 안 된다(§3 "중복 시작 금지"). */
    fun start(id: String, startedAtEpochMs: Long) {
        if (_state.value is RecordingState.Recording) return
        filteredPoints.clear()
        rawPoints.clear()
        dropCounts.clear()
        pausedDurationMs = 0
        pausedAtEpochMs = null
        // 첫 측위를 기다리는 동안 안내가 뜨지 않게 시작 시각을 기준으로 잡아 둔다.
        GpsSignalHolder.start(startedAtEpochMs)
        _state.value = RecordingState.Recording(id, startedAtEpochMs)
    }

    /** `Recording`이 아니면 무시. */
    fun pause(nowEpochMs: Long) {
        val current = _state.value as? RecordingState.Recording ?: return
        pausedAtEpochMs = nowEpochMs
        _state.value = RecordingState.Paused(current.id, current.startedAtEpochMs)
    }

    /** `Paused`가 아니면 무시. */
    fun resume(nowEpochMs: Long) {
        val current = _state.value as? RecordingState.Paused ?: return
        pausedAtEpochMs?.let { pausedDurationMs += nowEpochMs - it }
        pausedAtEpochMs = null
        _state.value = RecordingState.Recording(current.id, current.startedAtEpochMs)
    }

    /** raw 점 수신 — 필터를 돌려 통과하면 filtered 목록에도 추가한다. 녹화 중이 아니면 무시(null). */
    fun addRawPoint(point: TrackPoint): DropReason? {
        if (_state.value !is RecordingState.Recording) return null
        rawPoints.add(point)
        GpsSignalHolder.onRawPoint(point)
        val reason = TrackFilter.evaluate(point, filteredPoints.lastOrNull())
        if (reason == null) {
            filteredPoints.add(point)
        } else {
            dropCounts[reason] = (dropCounts[reason] ?: 0) + 1
        }
        return reason
    }

    fun currentFilteredPoints(): List<TrackPoint> = filteredPoints.toList()

    fun totalDistanceMeters(): Double =
        GeoMath.totalDistanceMeters(filteredPoints.map { LatLon(lat = it.lat, lon = it.lon) })

    /** `Recording`/`Paused` 둘 다에서 호출 가능 — 일시정지 중 종료도 지원해야 한다(디자인 "종료하기"). */
    fun elapsedMs(nowEpochMs: Long): Long {
        val startedAt = when (val current = _state.value) {
            is RecordingState.Recording -> current.startedAtEpochMs
            is RecordingState.Paused -> current.startedAtEpochMs
            else -> return 0
        }
        val pausedSoFar = pausedDurationMs + (pausedAtEpochMs?.let { nowEpochMs - it } ?: 0)
        return (nowEpochMs - startedAt - pausedSoFar).coerceAtLeast(0)
    }

    /** `Recording`/`Paused` → `Finished`로 바꾸고 그 스냅샷을 돌려준다. 그 외 상태면 null. */
    fun finish(finishedAtEpochMs: Long): RecordingState.Finished? {
        val (id, startedAtEpochMs) = when (val current = _state.value) {
            is RecordingState.Recording -> current.id to current.startedAtEpochMs
            is RecordingState.Paused -> current.id to current.startedAtEpochMs
            else -> return null
        }
        // 일시정지한 채로 종료하는 경우(디자인 "종료하기"가 그 자리에 있다) 멈춰 있던 만큼도
        // 더해야 한다 — elapsedMs()가 같은 계산을 한다.
        val pausedSoFar = pausedDurationMs + (pausedAtEpochMs?.let { finishedAtEpochMs - it } ?: 0)
        val finished = RecordingState.Finished(
            id = id,
            startedAtEpochMs = startedAtEpochMs,
            finishedAtEpochMs = finishedAtEpochMs,
            pausedDurationMs = pausedSoFar.coerceAtLeast(0),
            filteredPoints = filteredPoints.toList(),
            rawPoints = rawPoints.toList(),
            dropCounts = dropCounts.toMap(),
        )
        _state.value = finished
        return finished
    }

    fun reset() {
        // 러닝이 끝나면 안내도 같이 내린다 — 안 내리면 다음 화면까지 따라간다.
        GpsSignalHolder.clear()
        _state.value = RecordingState.Idle
    }
}
