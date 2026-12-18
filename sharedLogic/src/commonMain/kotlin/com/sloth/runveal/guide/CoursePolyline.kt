package com.sloth.runveal.guide

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon

/**
 * 코스 폴리라인을 **코스상 거리(m)로 다룰 수 있게** 감싼 것 — 임의 지점의 좌표를 꺼내거나
 * ([pointAtMeters]), 현위치를 선에 투영해 "지금 코스상 몇 m 지점인지"를 구한다([project]).
 *
 * ## `CourseProgressTracker`와 역할이 다르다 — 겹치는 게 아니다
 * ```
 *  CourseProgressTracker.advance()   "어디까지 확실히 지났나"   보수적. 진행률·완주 판정
 *  CoursePolyline.project()          "지금 정확히 어디쯤인가"   정밀. 안내 거리
 * ```
 * 트래커는 코스 점에서 30m 안에 들어와야 그 점을 통과로 치는 **점-근접** 방식이다. 순환 코스에서
 * 출발하자마자 도착점이 "가깝다"고 잡혀 진행률이 100%로 튀던 걸 막는 규칙이라 **건드리지 않는다.**
 * 다만 그 방식은 해상도가 코스 점 간격만큼 거칠어서, 설계서의 50m/15m 경계를 그 위에서 판정하면
 * 점이 성긴 구간에서 숫자가 튄다. 그래서 안내 거리만 여기서 투영으로 따로 낸다.
 *
 * 트래커의 `passedMeters`가 이미 public이라 **트래커를 고칠 필요가 없었다** — 그 값을 창의 중심으로
 * 받기만 하면 된다([project]).
 */
class CoursePolyline(val points: List<LatLon>) {

    /** 시작점부터 각 점까지의 누적 거리(m). */
    private val cumulative: DoubleArray = DoubleArray(points.size).also { acc ->
        for (i in 1..points.lastIndex) {
            acc[i] = acc[i - 1] + GeoMath.distanceMeters(points[i - 1], points[i])
        }
    }

    val totalMeters: Double get() = cumulative.lastOrNull() ?: 0.0

    val isUsable: Boolean get() = points.size >= 2 && totalMeters > 0.0

    /** 코스 시작에서 [meters]만큼 간 지점의 좌표. 범위를 벗어나면 양 끝으로 잘린다. */
    fun pointAtMeters(meters: Double): LatLon {
        if (points.isEmpty()) return LatLon(0.0, 0.0)
        if (points.size == 1 || meters <= 0.0) return points.first()
        if (meters >= totalMeters) return points.last()
        val index = segmentIndexAt(meters)
        val segmentStart = cumulative[index]
        val segmentLength = cumulative[index + 1] - segmentStart
        if (segmentLength <= 0.0) return points[index]
        return interpolate(points[index], points[index + 1], (meters - segmentStart) / segmentLength)
    }

    /**
     * [point]를 코스선에 수직 투영한다 — **[aroundMeters] 주변 창 안의 선분만** 살핀다.
     *
     * 창을 쓰는 이유는 `CourseProgressTracker`의 룩어헤드와 같다: 같은 길을 두 번 지나는 순환
     * 코스에서는 창이 없으면 돌아오는 쪽 선분이 더 가까워서 투영이 그쪽에 붙고, 남은 거리가
     * 갑자기 줄었다 늘었다 한다.
     *
     * 창 안에 선분이 하나도 없으면(코스가 너무 짧거나 비었으면) `null`.
     */
    fun project(point: LatLon, aroundMeters: Double): CourseProjection? {
        if (!isUsable) return null
        val from = aroundMeters - CourseGuideSpec.PROJECTION_BEHIND_METERS
        val to = aroundMeters + CourseGuideSpec.PROJECTION_AHEAD_METERS
        var best: CourseProjection? = null
        for (i in 0 until points.lastIndex) {
            // 선분이 창과 조금이라도 겹치면 본다.
            if (cumulative[i + 1] < from || cumulative[i] > to) continue
            val projected = projectOnSegment(point, i)
            if (best == null || projected.lateralMeters < best.lateralMeters) best = projected
        }
        return best
    }

    private fun projectOnSegment(point: LatLon, index: Int): CourseProjection {
        val a = points[index]
        val b = points[index + 1]
        val segmentLength = cumulative[index + 1] - cumulative[index]
        if (segmentLength <= 0.0) {
            return CourseProjection(cumulative[index], GeoMath.distanceMeters(point, a))
        }
        // 짧은 선분이라 위경도를 평면처럼 다뤄도 오차가 무시할 수준이다 — 경도는 위도에 따라
        // 좁아지므로 cos(lat)로 보정한다(`SegmentCoverageMatcher`가 쓰는 것과 같은 근사).
        val latScale = 1.0
        val lonScale = kotlin.math.cos(a.lat / 180.0 * kotlin.math.PI)
        val ax = (a.lon) * lonScale
        val ay = (a.lat) * latScale
        val bx = (b.lon) * lonScale
        val by = (b.lat) * latScale
        val px = (point.lon) * lonScale
        val py = (point.lat) * latScale
        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        val t = if (lengthSquared <= 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        val foot = interpolate(a, b, t)
        return CourseProjection(
            courseMeters = cumulative[index] + segmentLength * t,
            lateralMeters = GeoMath.distanceMeters(point, foot),
        )
    }

    private fun segmentIndexAt(meters: Double): Int {
        var low = 0
        var high = points.lastIndex
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (cumulative[mid] <= meters) low = mid else high = mid - 1
        }
        return low.coerceAtMost(points.lastIndex - 1)
    }

    private fun interpolate(a: LatLon, b: LatLon, t: Double): LatLon =
        LatLon(lat = a.lat + (b.lat - a.lat) * t, lon = a.lon + (b.lon - a.lon) * t)
}

/** [CoursePolyline.project] 결과 — 코스상 위치와 코스선에서 떨어진 거리. */
data class CourseProjection(
    /** 코스 시작에서 투영된 발까지의 거리(m). */
    val courseMeters: Double,
    /** 현위치에서 코스선까지의 수선 거리(m) — 이탈 판정이 쓴다. */
    val lateralMeters: Double,
)
