package com.sloth.runveal.tracking.autopause

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.recording.TrackPoint

/** [AutoPauseDetector]가 점 하나를 보고 내린 결정. */
enum class AutoPauseDecision { None, Pause, Resume }

/**
 * "지금 멈췄나 / 다시 뛰나"만 판정하는 순수 판정기 — 안드로이드도, [com.sloth.runveal.recording.TrackRecorder]도
 * 모른다. 상태를 바꾸는 건 [AutoPauseController]의 일이고, 여기서는 점을 시간순으로 받아
 * [AutoPauseDecision]을 돌려줄 뿐이다(그래서 단위 테스트가 된다).
 *
 * ## 판정
 * - **멈춤**: [AutoPauseConfig.STOP_WINDOW_MS] 윈도우의 시작점 ↔ 현재 점 직선거리가
 *   [AutoPauseConfig.STOP_DISTANCE_METERS] 미만.
 * - **재개**: 멈춘 기준점에서 [AutoPauseConfig.RESUME_DISTANCE_METERS] 이상 벗어났거나, 점의 속도가
 *   [AutoPauseConfig.RESUME_SPEED_MPS] 이상 — **둘 중 하나**(OR)면 바로.
 *
 * ## 안 쓰는 점
 * 정확도가 [AutoPauseConfig.MAX_ACCURACY_METERS]를 넘는 점은 판정에 넣지 않는다. 그런 점이
 * [AutoPauseConfig.HOLD_AFTER_NO_POINT_MS]를 넘도록 계속 없으면 윈도우를 비우고 보류한다 —
 * 신호가 끊긴 동안을 "제자리"로 읽으면 뛰는 중에 시간이 멈춘다.
 *
 * **시간은 전부 점의 `timeEpochMs`를 쓴다.** 화면이 꺼진 동안 OS가 점을 모아서 한꺼번에 주면 벽시계
 * `now`와 점의 시각이 몇 초씩 벌어지는데, 그때 벽시계로 윈도우를 재면 모아 온 점들이 전부 "같은
 * 순간"으로 보인다.
 */
class AutoPauseDetector {
    /** 멈춤 판정용 윈도우 — 맨 앞이 윈도우 시작점이다. */
    private val window = ArrayDeque<TrackPoint>()

    /** 자동으로 멈춘 자리. null이면 "달리는 중"으로 본다. */
    private var pausedAnchor: TrackPoint? = null

    private var startedAtEpochMs: Long = 0
    private var lastUsableAtEpochMs: Long? = null

    /** 러닝을 시작할 때 — [AutoPauseConfig.START_GRACE_MS]를 세는 기준 시각을 잡는다. */
    fun start(startedAtEpochMs: Long) {
        this.startedAtEpochMs = startedAtEpochMs
        window.clear()
        pausedAnchor = null
        lastUsableAtEpochMs = null
    }

    /**
     * 자동이 아닌 경로로 상태가 바뀌었을 때(수동 재개·수동 일시정지) 판정을 처음부터 다시 시작한다.
     * 윈도우에 남은 옛 점으로 판정하면 재개 직후 바로 또 멈추는 일이 생긴다.
     */
    fun resetWindow() {
        window.clear()
        pausedAnchor = null
        lastUsableAtEpochMs = null
    }

    /** 자동으로 멈춘 상태인지 — [AutoPauseController]가 자기 플래그와 맞춰 보는 데 쓴다. */
    val isPausedByDecision: Boolean get() = pausedAnchor != null

    fun onPoint(point: TrackPoint): AutoPauseDecision {
        if (point.accuracyMeters > AutoPauseConfig.MAX_ACCURACY_METERS) return AutoPauseDecision.None

        // 쓸 만한 점이 한참 없었다 — 그 공백은 판정 근거가 될 수 없으므로 윈도우를 버리고 이 점부터
        // 다시 센다. 멈춰 있던 중이면 기준점은 그대로 두고 재개 판정만 이어서 한다(재개는 점 하나로
        // 판정하므로 윈도우가 필요 없다).
        val lastUsableAt = lastUsableAtEpochMs
        val hasGap = lastUsableAt != null && point.timeEpochMs - lastUsableAt > AutoPauseConfig.HOLD_AFTER_NO_POINT_MS
        if (hasGap) window.clear()
        lastUsableAtEpochMs = point.timeEpochMs

        pausedAnchor?.let { anchor ->
            val movedMeters = GeoMath.distanceMeters(
                LatLon(anchor.lat, anchor.lon),
                LatLon(point.lat, point.lon),
            )
            val isMovingAway = movedMeters >= AutoPauseConfig.RESUME_DISTANCE_METERS
            val isFastEnough = point.speedMps >= AutoPauseConfig.RESUME_SPEED_MPS
            if (!isMovingAway && !isFastEnough) return AutoPauseDecision.None
            // 재개 직후의 윈도우는 이 점부터 — 멈춰 있던 동안의 점이 남아 있으면 곧바로 또 멈춘다.
            resetWindow()
            lastUsableAtEpochMs = point.timeEpochMs
            window.addLast(point)
            return AutoPauseDecision.Resume
        }

        window.addLast(point)
        // 윈도우 시작점은 "컷오프보다 오래된 점 중 가장 최근 것"으로 둔다 — 컷오프를 넘은 점을 전부
        // 버리면 윈도우 길이가 8초보다 짧아져 판정이 너무 이르게 돌아간다.
        val cutoff = point.timeEpochMs - AutoPauseConfig.STOP_WINDOW_MS
        while (window.size >= 2 && window[1].timeEpochMs <= cutoff) window.removeFirst()

        if (hasGap) return AutoPauseDecision.None // 공백 직후라 윈도우에 이 점 하나뿐이다.
        if (point.timeEpochMs - startedAtEpochMs < AutoPauseConfig.START_GRACE_MS) return AutoPauseDecision.None

        val oldest = window.first()
        if (point.timeEpochMs - oldest.timeEpochMs < AutoPauseConfig.STOP_WINDOW_MS) return AutoPauseDecision.None

        val spanMeters = GeoMath.distanceMeters(
            LatLon(oldest.lat, oldest.lon),
            LatLon(point.lat, point.lon),
        )
        if (spanMeters >= AutoPauseConfig.STOP_DISTANCE_METERS) return AutoPauseDecision.None

        pausedAnchor = point
        window.clear()
        return AutoPauseDecision.Pause
    }
}
