package com.sloth.runveal.guide

import com.sloth.runveal.map.LatLon
import com.sloth.runveal.recording.TrackFilter
import kotlin.math.roundToInt

/**
 * 화면에 띄울 길안내 한 건 — **표시에 필요한 판정이 전부 끝난 값**이다.
 *
 * UI는 이걸 문구로 바꾸기만 한다. 거리 반올림과 "잠시 후" 전환(히스테리시스 포함)을 여기서 끝내는
 * 이유는, 그게 표현이 아니라 **판정**이기 때문이다 — 플랫폼마다 구현하면 경계에서 두 화면이 갈린다.
 */
data class CourseGuidance(
    val kind: CourseTurnKind,
    /** 표시할 거리(m). **`null`이면 "잠시 후"다.** 값이 있으면 이미 10m 단위로 반올림돼 있다. */
    val distanceMeters: Int?,
    /**
     * "{도로명} 방면"에 쓸 이름 — **1차에서는 항상 `null`이다**(2026-12-18 사용자 확정).
     *
     * 도로명은 `/routes`의 `milestones`(구간 주석)에서 오는데, 그게 `RecordingState`까지 오지
     * 않는다 — 추천 결과·저장 코스에서 러닝 화면으로 **새로 배선**해야 한다. 길안내 판정과 독립된
     * 데이터 전달 작업이라 1차에서 뺐다. 2차에 배선이 붙으면 **이 자리만 채우면 된다.**
     */
    val roadName: String? = null,
)

/**
 * 코스 길안내 판정기(C0-1 설계서 6·10·11번) — **양쪽 플랫폼이 같은 결과를 써야 해서 공용이다.**
 *
 * 입력은 위치와 시각, 출력은 셋이다:
 * ```
 *  isOffCourse            코스 이탈 배너를 띄울지
 *  hasReachedDestination  목적지 도착 배너를 띄울지
 *  guidance               방향 안내 · 도착 예정 (없으면 null)
 * ```
 *
 * ## 여기서 맡지 않는 것
 * **GPS 약함과 일시정지는 엔진이 판정하지 않는다.** 둘 다 이미 바깥에 신호가 있고
 * (`RecordingState.isGpsWeak`, `RecordingPhase`), 여기서 또 재면 기준이 갈라진다 —
 * `TrackFilter` 주석이 경고하는 바로 그 문제다. 배너 우선순위를 정할 때 **입력으로** 쓸 뿐이다.
 *
 * **정확도 기준도 새로 정하지 않는다** — [TrackFilter.MAX_ACCURACY_METERS](20m)를 그대로 쓴다.
 *
 * ## 상태를 들고 있다
 * 순수 함수가 아니다. 이탈·복귀의 "5초 연속", "잠시 후" 히스테리시스, 통과한 회전은 전부 **이전
 * 입력을 기억해야** 나오는 판정이다. 코스 하나당 인스턴스 하나를 만들어 쓴다.
 */
class CourseGuideEngine(
    coursePath: List<LatLon>,
) {
    private val polyline = CoursePolyline(coursePath)
    private val turns: List<CourseTurn> = CourseTurnDetector.detect(polyline)

    /** 아직 안내하지 않은 첫 회전. 통과한 지점은 다시 안내하지 않는다(설계서 10번). */
    private var nextTurnIndex: Int = 0

    /**
     * 지금 안내 중인 지점에 대해 이미 "잠시 후"를 띄웠는지.
     *
     * **한 번 "잠시 후"가 되면 거리 표기로 되돌리지 않는다**(설계서 10번) — GPS가 튀어 거리가
     * 다시 늘어도 그 지점을 통과할 때까지 유지한다. 숫자가 오르내리며 깜빡이는 걸 막는 장치다.
     */
    private var imminentLatched: Boolean = false

    private var offCourseSinceMs: Long? = null
    private var backOnCourseSinceMs: Long? = null
    private var destinationReachedAtMs: Long? = null

    var isOffCourse: Boolean = false
        private set

    var guidance: CourseGuidance? = null
        private set

    /**
     * 목적지 도착 배너를 띄울 시간인지 — 완주 시점부터
     * [CourseGuideSpec.DESTINATION_BANNER_MILLIS] 동안만 true다.
     *
     * **가려져 있어도 타이머는 초기화하지 않는다**(설계서 9번). 그래서 "처음 보인 시각"이 아니라
     * **완주한 시각**부터 잰다 — 더 높은 배너에 가려져 있던 시간도 그 5초에 포함된다.
     */
    var hasReachedDestination: Boolean = false
        private set

    /**
     * 유효한 위치가 들어올 때마다 부른다.
     *
     * [passedMeters]는 `CourseProgressTracker.passedMeters`다 — 투영 창의 중심으로만 쓴다
     * ([CoursePolyline.project]). [isCourseComplete]는 같은 트래커의 `isComplete`다.
     */
    fun onLocation(
        point: LatLon,
        accuracyMeters: Float,
        nowMs: Long,
        passedMeters: Double,
        isCourseComplete: Boolean,
    ) {
        if (!polyline.isUsable) return

        // 정확도가 떨어지는 점은 **없던 것으로 친다** — 거리 갱신·이탈·복귀 판정 어디에도 쓰지
        // 않는다(설계서 10·6번). 연속 판정 중이었다면 끊긴 것으로 보고 다시 잰다.
        if (accuracyMeters > TrackFilter.MAX_ACCURACY_METERS) {
            offCourseSinceMs = null
            backOnCourseSinceMs = null
            return
        }

        if (isCourseComplete && destinationReachedAtMs == null) destinationReachedAtMs = nowMs
        updateDestination(nowMs)
        if (destinationReachedAtMs != null) {
            // 도착 후에는 길안내·이탈 안내를 끝낸다(설계서 9번).
            isOffCourse = false
            guidance = null
            return
        }

        val projection = polyline.project(point, passedMeters) ?: return
        updateOffCourse(projection.lateralMeters, nowMs)
        guidance = if (isOffCourse) {
            // 이탈 중에는 방향 안내를 멈춘다. 복귀하면 현재 위치부터 다시 안내한다(설계서 6번) —
            // nextTurnIndex를 되돌리지 않으므로 지나친 회전이 되살아나지는 않는다.
            null
        } else {
            resolveGuidance(projection.courseMeters, passedMeters)
        }
    }

    /**
     * 위치와 무관하게 시간만 흘러도 바뀌는 값을 갱신한다 — 지금은 목적지 도착 배너의 5초 종료뿐이다.
     * 화면의 1초 티커에서 부르면 된다.
     */
    fun onTick(nowMs: Long) {
        updateDestination(nowMs)
    }

    /**
     * 일시정지 상태가 바뀌었을 때 부른다. 멈춰 있는 동안은 판정을 전부 중단하고, 재개하면 **유효
     * 위치가 들어온 시점부터 다시** 잰다(설계서 8번) — 멈춰 있던 시간이 5초 연속에 섞이면 안 된다.
     */
    fun onPausedChanged(paused: Boolean) {
        if (!paused) return
        offCourseSinceMs = null
        backOnCourseSinceMs = null
    }

    private fun updateDestination(nowMs: Long) {
        val reachedAt = destinationReachedAtMs ?: return
        hasReachedDestination = nowMs - reachedAt < CourseGuideSpec.DESTINATION_BANNER_MILLIS
    }

    /**
     * 40m 밖에서 5초, 25m 안에서 5초 — **측정 시각 기준 연속**이다. 조건을 벗어나면 시작 시각을
     * 지워 다시 잰다(설계서 6번).
     */
    private fun updateOffCourse(lateralMeters: Double, nowMs: Long) {
        if (isOffCourse) {
            offCourseSinceMs = null
            if (lateralMeters <= CourseGuideSpec.BACK_ON_COURSE_METERS) {
                val since = backOnCourseSinceMs ?: nowMs.also { backOnCourseSinceMs = it }
                if (nowMs - since >= CourseGuideSpec.SUSTAIN_MILLIS) {
                    isOffCourse = false
                    backOnCourseSinceMs = null
                }
            } else {
                backOnCourseSinceMs = null
            }
        } else {
            backOnCourseSinceMs = null
            if (lateralMeters >= CourseGuideSpec.OFF_COURSE_METERS) {
                val since = offCourseSinceMs ?: nowMs.also { offCourseSinceMs = it }
                if (nowMs - since >= CourseGuideSpec.SUSTAIN_MILLIS) {
                    isOffCourse = true
                    offCourseSinceMs = null
                }
            } else {
                offCourseSinceMs = null
            }
        }
    }

    private fun resolveGuidance(courseMeters: Double, passedMeters: Double): CourseGuidance? {
        // 지나친 회전은 건너뛴다. 15m 이하 위치를 한 번도 못 받고 지나쳤으면 근접 안내는 그냥
        // 생략된다(설계서 10번) — 되돌아가서 띄우지 않는다.
        while (nextTurnIndex < turns.size && turns[nextTurnIndex].courseMeters <= courseMeters) {
            nextTurnIndex++
            imminentLatched = false
        }
        val turn = turns.getOrNull(nextTurnIndex)
        if (turn != null) {
            val remaining = turn.courseMeters - courseMeters
            if (remaining > CourseGuideSpec.GUIDE_VISIBLE_METERS) return null
            return CourseGuidance(kind = turn.kind, distanceMeters = displayDistance(remaining))
        }
        return arrivalGuidance(courseMeters, passedMeters)
    }

    /**
     * 도착 예정(설계서 5번) — **코스 마지막 구간에서만** 띄운다.
     *
     * "출발지와 도착지가 같아도 출발 시에는 표시하지 않는다"를 지키려고 **트래커의
     * [passedMeters]로 거른다.** 그 값은 실제로 지나간 만큼만 올라가는 보수적인 값이라, 순환
     * 코스에서 출발점에 서 있는 동안에는 절대 끝 근처가 되지 않는다. 투영값으로만 판단하면
     * 출발점과 도착점이 같은 자리라 출발하자마자 "도착 예정"이 뜬다.
     */
    private fun arrivalGuidance(courseMeters: Double, passedMeters: Double): CourseGuidance? {
        val total = polyline.totalMeters
        if (total - passedMeters > CourseGuideSpec.PROJECTION_AHEAD_METERS) return null
        val remaining = total - courseMeters
        if (remaining > CourseGuideSpec.GUIDE_VISIBLE_METERS) return null
        return CourseGuidance(kind = CourseTurnKind.ARRIVAL, distanceMeters = displayDistance(remaining))
    }

    /** 15m 초과는 10m 단위 반올림, 이하는 `null`("잠시 후"). 한 번 `null`이 되면 유지한다. */
    private fun displayDistance(remainingMeters: Double): Int? {
        if (imminentLatched || remainingMeters <= CourseGuideSpec.IMMINENT_METERS) {
            imminentLatched = true
            return null
        }
        val unit = CourseGuideSpec.DISTANCE_ROUNDING_METERS
        return ((remainingMeters / unit).roundToInt() * unit).coerceAtLeast(unit)
    }
}
