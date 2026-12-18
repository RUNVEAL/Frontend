package com.sloth.runveal.guide

import com.sloth.runveal.map.GeoMath
import kotlin.math.abs

/** 길안내 한 건의 종류. */
enum class CourseTurnKind { LEFT, RIGHT, U_TURN, ARRIVAL }

/** 코스 위 회전 한 곳 — [courseMeters]는 코스 시작에서 그 지점까지의 거리다. */
data class CourseTurn(
    val courseMeters: Double,
    val kind: CourseTurnKind,
)

/**
 * 코스 폴리라인에서 **회전 지점을 로컬로 산출**한다.
 *
 * ## 왜 로컬인가 — 서버는 회전을 주지 않는다
 * `/routes` 응답의 `milestones`는 회전이 아니라 **구간 주석**이다(`MilestoneDto(name, kind,
 * startM, endM)`, `kind` = PARK·RIVER·NEW_ROAD·ROAD — `docs/api/API.md` §3.1.2). 코스가 주는
 * 기하 정보는 `path` 폴리라인뿐이라 회전은 여기서 만들어야 한다(2026-12-18 사용자 결정).
 *
 * 그 결과 설계서의 **"기존 저장 코스는 회전 정보가 없으면 안내하지 않는다"가 사실상 해소된다** —
 * 저장 코스도 `coordinates`를 갖고 있어 똑같이 산출된다. 서버가 회전을 준다는 전제에서 쓰인
 * 조항이다.
 *
 * ## `segmentIds`를 쓰지 않는 이유
 * "도로가 바뀌면서 방위각이 크게 변하는 지점"이 회전의 정의에 더 가깝긴 하다. 그런데 로컬
 * `road_segment` 인덱스는 **달려 본 구에만** 들어와 있다(`RoadSegmentIndexImporter`) — 처음 가는
 * 동네에서는 비어 있어서, 쓰면 **"익숙한 동네에서만 길안내가 되는" 기능**이 된다. 폴리라인 단독이
 * 어디서나 같게 동작한다.
 *
 * ## 알고리즘
 * ```
 * 1 리샘플링   코스를 RESAMPLE_STEP_METERS 등간격으로 다시 샘플링
 * 2 창 방위각  들어오는 = (m − 창) → m,  나가는 = m → (m + 창)
 * 3 후보       |꺾임각| >= TURN_THRESHOLD_DEGREES  (유턴은 U_TURN_THRESHOLD_DEGREES)
 * 4 병합       TURN_MERGE_METERS 안의 연속 후보를 하나로, 각이 가장 큰 점이 대표
 * 5 최소 간격  대표끼리 TURN_MIN_GAP_METERS 미만이면 뒤를 버린다
 * ```
 * **2단계가 핵심이다** — 자세한 이유는 [CourseGuideSpec.BEARING_WINDOW_METERS] 주석.
 *
 * 임계값은 **제안값이고 실제 코스로 돌려 보고 조정해야 한다**([CourseGuideSpec]).
 *
 * 코스당 한 번만 돌리면 된다 — 경로가 바뀌지 않는 한 결과도 같다.
 */
object CourseTurnDetector {

    fun detect(polyline: CoursePolyline): List<CourseTurn> {
        if (!polyline.isUsable) return emptyList()
        val window = CourseGuideSpec.BEARING_WINDOW_METERS
        val total = polyline.totalMeters
        // 창이 양쪽으로 들어가야 꺾임을 잴 수 있다 — 코스가 창 두 개보다 짧으면 회전이 없다.
        if (total <= window * 2) return emptyList()

        val candidates = mutableListOf<CourseTurn>()
        val angles = mutableListOf<Double>()
        var meters = window
        while (meters <= total - window) {
            val incoming = GeoMath.bearingDegrees(polyline.pointAtMeters(meters - window), polyline.pointAtMeters(meters))
            val outgoing = GeoMath.bearingDegrees(polyline.pointAtMeters(meters), polyline.pointAtMeters(meters + window))
            val angle = GeoMath.turnAngleDegrees(incoming, outgoing)
            if (abs(angle) >= CourseGuideSpec.TURN_THRESHOLD_DEGREES) {
                candidates += CourseTurn(meters, angle.toKind())
                angles += angle
            }
            meters += CourseGuideSpec.RESAMPLE_STEP_METERS
        }
        return candidates.mergeNeighbours(angles).enforceMinimumGap()
    }

    private fun Double.toKind(): CourseTurnKind = when {
        abs(this) >= CourseGuideSpec.U_TURN_THRESHOLD_DEGREES -> CourseTurnKind.U_TURN
        this > 0 -> CourseTurnKind.RIGHT
        else -> CourseTurnKind.LEFT
    }

    /** 완만한 커브가 여러 샘플에 걸쳐 후보로 뜨는 걸 하나로 합친다 — 각이 가장 큰 샘플이 대표다. */
    private fun List<CourseTurn>.mergeNeighbours(angles: List<Double>): List<CourseTurn> {
        if (isEmpty()) return emptyList()
        val merged = mutableListOf<CourseTurn>()
        var bestIndex = 0
        for (i in 1..size) {
            val isNewGroup = i == size ||
                this[i].courseMeters - this[i - 1].courseMeters > CourseGuideSpec.TURN_MERGE_METERS
            if (isNewGroup) {
                merged += this[bestIndex]
                bestIndex = i
            } else if (i < size && abs(angles[i]) > abs(angles[bestIndex])) {
                bestIndex = i
            }
        }
        return merged
    }

    /** 대표끼리 너무 붙어 있으면 뒤쪽을 버린다 — 안내 배너가 겹쳐 뜨는 걸 막는다. */
    private fun List<CourseTurn>.enforceMinimumGap(): List<CourseTurn> {
        val kept = mutableListOf<CourseTurn>()
        forEach { turn ->
            val previous = kept.lastOrNull()
            if (previous == null || turn.courseMeters - previous.courseMeters >= CourseGuideSpec.TURN_MIN_GAP_METERS) {
                kept += turn
            }
        }
        return kept
    }
}
