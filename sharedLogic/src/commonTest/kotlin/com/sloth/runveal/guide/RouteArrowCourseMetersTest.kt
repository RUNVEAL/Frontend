package com.sloth.runveal.guide

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [RouteArrowPoints.Arrow.courseMeters] — 러닝 중 **아직 안 지난 구간에만** 화살표를 그리려고
 * `CourseProgressTracker.passedMeters`와 비교하는 값이다.
 *
 * 마지막 테스트가 **이 필드가 왜 있어야 하는지**를 박아 둔다: 왕복 코스에서는 같은 좌표에 화살표가
 * 둘 서고, 둘은 코스 거리가 완전히 다르다. 좌표를 되투영해서 거리를 구하면 둘을 못 가른다 —
 * 하필 이 기능이 필요한 바로 그 자리에서 틀린다.
 */
class RouteArrowCourseMetersTest {

    private val lat0 = 36.7800
    private val lon0 = 127.0040
    private fun north(m: Double) = m / 111_320.0
    private fun east(m: Double) = m / (111_320.0 * cos(lat0 / 180.0 * PI))
    private fun at(eastM: Double, northM: Double) = LatLon(lat = lat0 + north(northM), lon = lon0 + east(eastM))

    /** 동쪽으로 1000m 갔다가 4m 옆으로 되돌아오는 왕복. */
    private fun outAndBack(): List<LatLon> =
        (0..100).map { at(it * 10.0, 0.0) } + (0..100).map { at(1000.0 - it * 10.0, 4.0) }

    private fun straight() = (0..300).map { at(it * 10.0, 0.0) }

    @Test
    fun `코스 거리가 순서대로 늘어나고 코스 길이 안에 있다`() {
        for (path in listOf(straight(), outAndBack())) {
            val total = GeoMath.totalDistanceMeters(path)
            val arrows = RouteArrowPoints.build(path)
            assertTrue(arrows.size >= 5, "화살표가 너무 적어 검사가 의미 없다 (${arrows.size}개)")
            arrows.forEach {
                assertTrue(it.courseMeters >= 0.0, "코스 거리가 음수다: ${it.courseMeters}")
                assertTrue(it.courseMeters <= total, "코스 거리가 코스 길이를 넘는다: ${it.courseMeters} > $total")
            }
            assertTrue(
                arrows.zipWithNext().all { (a, b) -> b.courseMeters > a.courseMeters },
                "코스 거리가 순서대로 늘어나지 않는다: " + arrows.map { it.courseMeters.toInt() },
            )
        }
    }

    @Test
    fun `코스 거리 지점의 좌표가 화살표 좌표와 같다`() {
        // 이게 어긋나면 필터는 도는데 **엉뚱한 화살표가 사라진다** — 눈으로는 "가끔 빠진다"로만 보인다.
        val path = outAndBack()
        RouteArrowPoints.build(path).forEach { arrow ->
            val expected = pointAt(path, arrow.courseMeters)
            val off = GeoMath.distanceMeters(expected, arrow.point)
            assertTrue(off < 1.0, "코스 ${arrow.courseMeters.toInt()}m 지점이 화살표에서 ${off}m 떨어져 있다")
        }
    }

    @Test
    fun `지나간 만큼을 넘는 화살표만 남는다`() {
        val path = outAndBack()
        val total = GeoMath.totalDistanceMeters(path)
        val arrows = RouteArrowPoints.build(path)

        // 레이어 필터가 하는 일과 같다 — `distanceM > passedMeters`.
        fun ahead(passed: Double) = arrows.filter { it.courseMeters > passed }

        assertEquals(arrows.size, ahead(0.0).size, "출발 전에는 전부 남아야 한다")
        assertEquals(0, ahead(total).size, "완주하면 하나도 안 남아야 한다")

        var previous = arrows.size
        var passed = 0.0
        while (passed <= total) {
            val remaining = ahead(passed).size
            assertTrue(remaining <= previous, "진행했는데 화살표가 늘었다 (${passed.toInt()}m)")
            assertTrue(ahead(passed).all { it.courseMeters > passed }, "지나친 화살표가 남았다 (${passed.toInt()}m)")
            previous = remaining
            passed += 50.0
        }
    }

    @Test
    fun `왕복 구간에서는 화살표 좌표만으로 코스 거리를 되찾을 수 없다`() {
        // **[RouteArrowPoints.Arrow.courseMeters]가 필드인 이유다 — 지우려거든 이 테스트부터 보라.**
        //
        // 화살표끼리는 30m 넘게 떨어져 있다(중복 제거). 모호한 건 화살표가 아니라 **코스**다:
        // 왕복 구간의 한 점은 코스상 두 자리에 해당해서, 좌표를 되투영하면 둘 중 어느 쪽인지 못
        // 고른다. 거리로 고르면 **가는 쪽 화살표가 오는 쪽 거리로 읽혀** 이미 지난 것으로 걸러진다.
        val path = outAndBack()
        val arrows = RouteArrowPoints.build(path)

        // 코스를 5m마다 훑어 "이 화살표에서 12m 안"인 코스 거리를 전부 모은다.
        val ambiguous = arrows.filter { arrow ->
            var meters = 0.0
            val near = ArrayList<Double>()
            while (meters <= GeoMath.totalDistanceMeters(path)) {
                if (GeoMath.distanceMeters(pointAt(path, meters), arrow.point) <= 12.0) near += meters
                meters += 5.0
            }
            // 서로 150m 넘게 떨어진 후보가 둘 이상이면 되투영으로는 못 가른다.
            near.any { a -> near.any { b -> abs(a - b) > 150.0 } }
        }
        assertTrue(
            ambiguous.size >= arrows.size / 2,
            "왕복 구간인데 되투영이 모호한 화살표가 ${ambiguous.size}/${arrows.size}뿐이다 — 코스가 잘못됐다",
        )
    }

    /** 코스 시작에서 [meters] 지점의 좌표 — 테스트가 독립적으로 다시 센다. */
    private fun pointAt(path: List<LatLon>, meters: Double): LatLon {
        var walked = 0.0
        for (i in 0 until path.lastIndex) {
            val length = GeoMath.distanceMeters(path[i], path[i + 1])
            if (walked + length >= meters || i == path.lastIndex - 1) {
                val t = if (length <= 0.0) 0.0 else ((meters - walked) / length).coerceIn(0.0, 1.0)
                return LatLon(
                    lat = path[i].lat + (path[i + 1].lat - path[i].lat) * t,
                    lon = path[i].lon + (path[i + 1].lon - path[i].lon) * t,
                )
            }
            walked += length
        }
        return path.last()
    }
}
