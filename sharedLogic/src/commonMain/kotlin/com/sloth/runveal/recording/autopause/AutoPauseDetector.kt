package com.sloth.runveal.recording.autopause

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.recording.TrackPoint

/** [AutoPauseDetector]가 점 하나를 보고 내린 결정. */
enum class AutoPauseDecision { None, Pause, Resume }

/**
 * "지금 멈췄나 / 다시 뛰나"만 판정하는 순수 판정기 — 플랫폼도, [com.sloth.runveal.recording.TrackRecorder]도
 * 모른다. 상태를 바꾸는 건 [AutoPauseController]의 일이고, 여기서는 점을 시간순으로 받아
 * [AutoPauseDecision]을 돌려줄 뿐이다(그래서 단위 테스트가 된다).
 *
 * ## 판정 순서 — 위에서부터, 하나라도 걸리면 거기서 끝난다
 * ```
 *  1 정확도        임계 초과(모름 포함)  -> 이 점은 판정에 안 쓴다. 상태 유지
 *  2 신호 공백      쓸 만한 점이 15초 넘게 없었다 -> 지속 횟수를 비우고 이 점부터 다시 센다
 *  3 속도가 있다    멈춤 < 2km/h, 재개 > 3km/h, 각각 연속 2회. **거리는 안 본다**
 *  4 속도를 모른다  멈춰 있을 때만, 멈춘 자리에서 8m 벗어나면 즉시 재개(연속 2회 없음)
 * ```
 *
 * ## 왜 속도가 있으면 거리를 **아예** 안 보나
 * 둘을 같이 보면 "속도는 2km/h인데 GPS가 8m 튀어서 재개"가 생긴다. 정지 중 드리프트가 3~5m라
 * 8m는 멀지 않다 — **속도가 있으면 그쪽이 더 믿을 만하다.** 거리는 속도를 못 잴 때의 대역일 뿐이다.
 *
 * ## 2~3km/h 사이는 **아무것도 안 한다**
 * 문턱이 하나면 그 값 근처에서 멈춤/재개가 번갈아 떨어진다. 사양이 문턱을 둘로 벌려 둔 이유다.
 *
 * **시간은 전부 점의 `timeEpochMs`를 쓴다.** 화면이 꺼진 동안 OS가 점을 모아서 한꺼번에 주면 벽시계
 * `now`와 점의 시각이 몇 초씩 벌어지는데, 그때 벽시계로 공백을 재면 모아 온 점들이 전부 "같은
 * 순간"으로 보인다.
 */
class AutoPauseDetector {
    /** 자동으로 멈춘 자리. null이면 "달리는 중"으로 본다. 거리 폴백의 기준점이기도 하다. */
    private var pausedAnchor: TrackPoint? = null

    /** 지금 조건을 연속으로 몇 점 만족했는지 — 멈춤 중이면 재개 조건, 아니면 멈춤 조건을 센다. */
    private var sustainedPoints = 0

    private var startedAtEpochMs: Long = 0
    private var lastUsableAtEpochMs: Long? = null

    /** 러닝을 시작할 때 — [AutoPauseConfig.START_GRACE_MS]를 세는 기준 시각을 잡는다. */
    fun start(startedAtEpochMs: Long) {
        this.startedAtEpochMs = startedAtEpochMs
        resetWindow()
    }

    /**
     * 자동이 아닌 경로로 상태가 바뀌었을 때(수동 재개·수동 일시정지) 판정을 처음부터 다시 시작한다.
     * 세어 둔 횟수가 남아 있으면 재개 직후 바로 또 멈추는 일이 생긴다.
     */
    fun resetWindow() {
        pausedAnchor = null
        sustainedPoints = 0
        lastUsableAtEpochMs = null
    }

    /** 자동으로 멈춘 상태인지 — [AutoPauseController]가 자기 플래그와 맞춰 보는 데 쓴다. */
    val isPausedByDecision: Boolean get() = pausedAnchor != null

    fun onPoint(point: TrackPoint): AutoPauseDecision {
        // 1) 정확도 — 모든 판정의 앞단이다. "모름"은 진입에서 임계 초과로 들어오므로 여기 걸린다.
        if (point.accuracyMeters > AutoPauseConfig.MAX_ACCURACY_METERS) return AutoPauseDecision.None

        // 2) 신호 공백 — 그 공백은 판정 근거가 될 수 없으므로 세던 횟수를 버리고 이 점부터 다시 센다.
        //    멈춰 있던 중이면 기준점은 그대로 둔다(재개 판정은 이어서 해야 한다).
        val lastUsableAt = lastUsableAtEpochMs
        val hasGap = lastUsableAt != null &&
            point.timeEpochMs - lastUsableAt > AutoPauseConfig.HOLD_AFTER_NO_POINT_MS
        if (hasGap) sustainedPoints = 0
        lastUsableAtEpochMs = point.timeEpochMs

        val anchor = pausedAnchor
        return if (anchor == null) judgeStop(point) else judgeResume(point, anchor)
    }

    private fun judgeStop(point: TrackPoint): AutoPauseDecision {
        // 시작 직후는 첫 측위가 안 잡혀 제자리처럼 보인다 — 세지도 않는다.
        if (point.timeEpochMs - startedAtEpochMs < AutoPauseConfig.START_GRACE_MS) {
            sustainedPoints = 0
            return AutoPauseDecision.None
        }
        // **속도를 모르면 멈추지 않는다.** 거리 폴백은 재개 쪽에만 있다 — 모름을 멈춤으로 읽는 게
        // 이번 작업의 출발점이었던 바로 그 버그다(측위가 나빠질 때마다 멈추는 기능이 된다).
        val speed = point.speedMps ?: run {
            sustainedPoints = 0
            return AutoPauseDecision.None
        }
        if (speed >= AutoPauseConfig.STOP_SPEED_MPS) {
            sustainedPoints = 0
            return AutoPauseDecision.None
        }
        sustainedPoints++
        if (sustainedPoints < AutoPauseConfig.SUSTAIN_POINTS) return AutoPauseDecision.None
        pausedAnchor = point
        sustainedPoints = 0
        return AutoPauseDecision.Pause
    }

    private fun judgeResume(point: TrackPoint, anchor: TrackPoint): AutoPauseDecision {
        val speed = point.speedMps
        if (speed == null) {
            // 4) 거리 폴백 — **속도를 모를 때만** 온다. 연속 횟수 없이 점 하나로 바로 판정한다.
            //
            // ⚠ [sustainedPoints]를 여기서 **일부러 안 건드린다** — 모름 점이 중간에 끼어도 재개
            // 연속 횟수를 끊지 않는다. 멈춤 쪽([judgeStop])은 반대로 끊는다.
            //
            // **빠뜨린 게 아니라 둘 다 안전한 쪽을 향한 것이다**: 멈춤을 놓치면 시간만 멈추고,
            // 재개를 놓치면 그동안 뛴 거리가 날아간다. "일관성"을 맞추겠다고 여기에 리셋을 넣으면
            // **속도가 들쭉날쭉한 상황에서 재개가 영영 안 걸린다** — 그게 거리 폴백을 남긴 이유다.
            val movedMeters = GeoMath.distanceMeters(
                LatLon(anchor.lat, anchor.lon),
                LatLon(point.lat, point.lon),
            )
            if (movedMeters < AutoPauseConfig.RESUME_FALLBACK_DISTANCE_METERS) return AutoPauseDecision.None
            return resume(point)
        }
        if (speed <= AutoPauseConfig.RESUME_SPEED_MPS) {
            sustainedPoints = 0
            return AutoPauseDecision.None
        }
        sustainedPoints++
        if (sustainedPoints < AutoPauseConfig.SUSTAIN_POINTS) return AutoPauseDecision.None
        return resume(point)
    }

    private fun resume(point: TrackPoint): AutoPauseDecision {
        pausedAnchor = null
        sustainedPoints = 0
        lastUsableAtEpochMs = point.timeEpochMs
        return AutoPauseDecision.Resume
    }
}
