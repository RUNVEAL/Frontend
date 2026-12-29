package com.sloth.runveal.recording.autopause

import com.sloth.runveal.recording.GpsSignalHolder
import com.sloth.runveal.recording.RecordingJournal
import com.sloth.runveal.recording.RecordingState
import com.sloth.runveal.recording.TrackPoint
import com.sloth.runveal.recording.TrackRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [AutoPauseDetector]의 결정을 실제 기록 상태에 반영하는 자리 — 프로토타입(`v2/and-feat/auto-pause`).
 *
 * ## 왜 `TrackingService`(androidMain)의 `pauseTracking()`을 쓰지 않는가
 * 그쪽은 `removeLocationUpdates` + wakelock 해제까지 한다. 자동 재개는 "다시 뛴다"를 GPS로 알아야
 * 하니 멈춘 동안에도 점을 계속 받아야 한다. 그래서 자동 쪽은 [TrackRecorder.pause]만 직접 부르고
 * 위치 수신·wakelock은 그대로 둔다.
 *
 * 궤적이 오염될 걱정은 없다 — `Paused`에서는 [TrackRecorder.addRawPoint]가 점을 그냥 무시한다.
 * 서비스도 멈춘 동안에는 [RecordingJournal]에 점을 적지 않으므로, 프로세스가 죽어 복구될 때도
 * 같은 점이 빠진 상태로 재생된다(복구는 raw 점을 필터에 다시 통과시키는 방식이다).
 *
 * ## 저널을 같이 적는 이유
 * 자동 일시정지/재개도 `P,`/`R,` 줄을 남긴다. 안 남기면 프로세스가 죽었다 복구될 때 멈춰 있던
 * 시간이 경과 시간에 그대로 들어가서, 화면에 찍혔던 숫자와 저장된 기록이 달라진다.
 *
 * ## 수동 일시정지에는 개입하지 않는다
 * 자동으로 멈춘 것인지 [isAutoPaused]로 기억한다. 수동으로 멈춘 러닝은 애초에 점이 안 와서 판정이
 * 돌지 않지만, 그 사실에 기대지 않고 플래그로 명시한다. 수동 일시정지/재개 때는 서비스가
 * [onManualPause]/[onManualResume]로 알려 줘서 판정 윈도우를 버린다 — 멈추기 전의 점이 남아 있으면
 * 재개 직후 그 점들로 또 멈춘다.
 */
object AutoPauseController {
    /**
     * 설정을 어디서 읽을지 — **플랫폼이 넣어 준다**([AutoPauseSettingsSource]). Android는
     * `TrackingService.onCreate`에서, iOS는 세션을 만들 때 넣는다.
     *
     * 안 넣으면 공용 기본값(`DEFAULT_ENABLED`)으로 돈다 — 그 선택의 이유는 [AutoPauseSettingsSource] KDoc에 있다.
     */
    var settings: AutoPauseSettingsSource = AutoPauseSettingsSource.PlatformDefault

    private val detector = AutoPauseDetector()

    private val _isAutoPaused = MutableStateFlow(false)

    /** 지금 **자동으로** 멈춰 있는지 — 러닝 화면이 이 값으로 배너를 바꿔 띄운다. */
    val isAutoPaused: StateFlow<Boolean> = _isAutoPaused.asStateFlow()

    /** 러닝 시작. [AutoPauseConfig.START_GRACE_MS]를 세는 기준이 이 시각이다. */
    fun start(startedAtEpochMs: Long) {
        detector.start(startedAtEpochMs)
        _isAutoPaused.value = false
    }

    /** 러닝이 끝났을 때 — 다음 러닝/다음 화면까지 상태가 따라가지 않게 비운다. */
    fun clear() {
        detector.resetWindow()
        _isAutoPaused.value = false
    }

    fun onManualPause() {
        detector.resetWindow()
        _isAutoPaused.value = false
    }

    fun onManualResume() {
        detector.resetWindow()
        _isAutoPaused.value = false
    }

    /**
     * 위치 콜백이 받은 점을 그대로 넘겨 준다 — 기록에 들어갔는지와 무관하게 **판정에만** 쓴다.
     * 호출부는 녹화 중이거나 자동으로 멈춘 동안에만 부른다.
     */
    fun onRawPoint(point: TrackPoint) {
        // 자동으로 멈춘 동안에는 기록이 점을 받지 않아 GpsSignalHolder가 갱신되지 않는다 — 그대로
        // 두면 15초 뒤 "GPS 신호가 약해요"가 혼자 켜진다. 멈춘 동안에는 여기서 대신 알려 준다.
        if (_isAutoPaused.value) GpsSignalHolder.onRawPoint(point)

        val state = TrackRecorder.state.value
        // 자동으로 멈춰 뒀는데 상태가 `Paused`가 아니다 — 사용자가 직접 재개했거나 끝냈다.
        if (_isAutoPaused.value && state !is RecordingState.Paused) {
            _isAutoPaused.value = false
            detector.resetWindow()
            return
        }
        if (!settings.isEnabled()) {
            // 러닝 중에 설정을 끈 경우 — 자동으로 멈춰 둔 것만 되돌리고 더는 개입하지 않는다.
            // 안 되돌리면 끈 채로 영원히 멈춰 있는다.
            if (_isAutoPaused.value) applyResume(point.timeEpochMs)
            // 러닝 중에 다시 켜면 그 시점부터 새로 판정한다 — 끄고 뛴 구간이 윈도우에 남아 있으면
            // 켜자마자 그 점들로 멈춤이 떨어진다.
            detector.resetWindow()
            return
        }
        // 수동 일시정지 중이거나 녹화 상태가 아니면 아무것도 하지 않는다.
        if (!_isAutoPaused.value && state !is RecordingState.Recording) return

        when (detector.onPoint(point)) {
            AutoPauseDecision.Pause -> applyPause(point.timeEpochMs)
            AutoPauseDecision.Resume -> applyResume(point.timeEpochMs)
            AutoPauseDecision.None -> Unit
        }
    }

    /**
     * 시각은 **벽시계 `now`가 아니라 판정에 쓴 점의 시각**이다. 화면이 꺼진 동안 OS가 점을 모아서
     * 주면 둘이 몇 초씩 벌어지는데, 그때 벽시계로 적으면 저널의 `P,`/`R,`가 실제로 멈춰 있던
     * 구간과 어긋난다. 저널 먼저·상태 나중 순서는 `TrackingService.pauseTracking()`과 같게 뒀다.
     */
    private fun applyPause(atEpochMs: Long) {
        RecordingJournal.markPaused(atEpochMs)
        TrackRecorder.pause(nowEpochMs = atEpochMs)
        _isAutoPaused.value = true
    }

    private fun applyResume(atEpochMs: Long) {
        RecordingJournal.markResumed(atEpochMs)
        TrackRecorder.resume(nowEpochMs = atEpochMs)
        _isAutoPaused.value = false
    }
}
