package com.sloth.runveal.guide

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 화살표가 **한 줄 위에서 고른 간격**으로 깔리는지 — 사용자가 고쳐 달라고 한 그것이다
 * ("`< > < >` 이런 느낌으로, 일정한 간격으로").
 *
 * 간격은 코스 길이가 아니라 **공간상 한 축에 모은 좌표**로 잰다. 왕복 구간은 두 가닥이 같은 길
 * 위에 포개지므로, 코스 길이로 재면 각 가닥이 200m로 고르게 보여도 **화면에서는** 둘이 합쳐진
 * 간격이 보인다 — 그게 사용자가 보는 것이고 그걸 재야 한다.
 *
 * 고치기 전 같은 코스의 실측은 [RouteArrowPoints] 주석에 남겨 뒀다(48/52 교대, 반환점 2m 뭉침,
 * 조각 경계 170m 빈 구간).
 */
class RouteArrowSpacingTest {

    private val lat0 = 36.7800
    private val lon0 = 127.0040
    private fun north(m: Double) = m / 111_320.0
    private fun east(m: Double) = m / (111_320.0 * cos(lat0 / 180.0 * PI))
    private fun at(eastM: Double, northM: Double) = LatLon(lat = lat0 + north(northM), lon = lon0 + east(eastM))

    /** 동쪽으로 1000m 갔다가 4m 옆으로 되돌아오는 왕복. 10m 간격 점. */
    private fun outAndBack(): List<LatLon> {
        val out = (0..100).map { at(it * 10.0, 0.0) }
        val back = (0..100).map { at(1000.0 - it * 10.0, 4.0) }
        return out + back
    }

    /** 화살표를 한 축에 모아 이웃 간격을 낸다 — 이게 화면에서 보이는 간격이다. */
    private fun gaps(name: String, arrows: List<RouteArrowPoints.Arrow>, northward: Boolean = false): List<Double> {
        val xs = arrows.map { arrow ->
            if (northward) {
                GeoMath.distanceMeters(LatLon(lat0, lon0), LatLon(arrow.point.lat, lon0))
            } else {
                GeoMath.distanceMeters(LatLon(lat0, lon0), LatLon(lat0, arrow.point.lon))
            }
        }.sorted()
        val gaps = xs.zipWithNext { a, b -> b - a }
        println("[$name] n=${arrows.size} gap=" + gaps.joinToString(" ") { it.roundToInt().toString() })
        return gaps
    }

    /** 가장 좁은 간격과 가장 넓은 간격이 [tolerance]배 안이면 "고르다"고 본다. */
    private fun assertEven(name: String, gaps: List<Double>, tolerance: Double = 1.1) {
        assertTrue(gaps.size >= 4, "$name: 화살표가 너무 적다 (${gaps.size + 1}개)")
        val min = gaps.min()
        val max = gaps.max()
        assertTrue(
            max <= min * tolerance,
            "$name: 간격이 고르지 않다 — 최소 ${min.roundToInt()}, 최대 ${max.roundToInt()}",
        )
    }

    @Test
    fun `직선 코스는 간격이 정확히 일정하다`() {
        val arrows = RouteArrowPoints.build((0..300).map { at(it * 10.0, 0.0) })
        assertEven("직선 3km", gaps("직선 3km", arrows), tolerance = 1.01)
    }

    @Test
    fun `왕복 구간도 합쳐서 같은 간격이다`() {
        // 가는 쪽과 오는 쪽이 각각 200m, 서로 100m 엇갈려 합치면 100m가 된다 — 사용자가 그린 `< > < >`.
        assertEven("왕복", gaps("왕복", RouteArrowPoints.build(outAndBack())))
    }

    @Test
    fun `왕복 구간에서 방향이 번갈아 나온다`() {
        val arrows = RouteArrowPoints.build(outAndBack()).sortedBy { it.point.lon }
        // 동쪽(90도)과 서쪽(270도)이 번갈아야 한다.
        val eastward = arrows.map { it.bearingDegrees < 180.0 }
        assertTrue(eastward.zipWithNext().all { (a, b) -> a != b }, "방향이 번갈아 나오지 않는다: $eastward")
    }

    @Test
    fun `적립 조각이 아무리 잘게 쪼개져도 간격이 안 바뀐다`() {
        // LiveRoadClassifier는 점 단위로 색이 바뀔 때마다 쪼갠다. 예전엔 조각마다 화살표를 깔아서
        // 조각 경계마다 위상이 초기화됐다 — 이제 코스 전체로 한 번 깔므로 조각과 무관해야 한다.
        val path = outAndBack()
        val arrows = RouteArrowPoints.build(path)
        assertEven("왕복(조각 무관)", gaps("왕복(조각 무관)", arrows))

        // 색만 조각을 본다. 왕복 두 가닥이 12m 안에 겹쳐 있어도 방위각으로 갈라야 한다.
        val exploredChunks = path.chunked(14).filter { it.size >= 2 }.filterIndexed { i, _ -> i % 2 == 0 }
        val explored = arrows.count { RouteArrowPoints.isOnPaths(it, exploredChunks) }
        assertTrue(explored > 0, "달려본 조각 위 화살표가 하나도 없다")
        assertTrue(explored < arrows.size, "전부 달려본 걸로 칠해졌다")
    }

    /** 온양 "코스 C"처럼 가운데만 왕복인 코스 — 겹치는 구간과 안 겹치는 구간이 섞인다. */
    @Test
    fun `겹치는 구간과 안 겹치는 구간이 섞여도 간격이 같다`() {
        val up = (0..60).map { at(0.0, it * 10.0) }              // 북으로 600m
        val outEast = (1..80).map { at(it * 10.0, 600.0) }       // 동으로 800m
        val backEast = (0..80).map { at(800.0 - it * 10.0, 604.0) }
        val down = (1..60).map { at(0.0, 600.0 - it * 10.0) }    // 남으로 600m
        val arrows = RouteArrowPoints.build(up + outEast + backEast + down)
        // 세로 구간과 가로 구간이 서로 다른 축 위에 있어 따로 봐야 한다.
        val vertical = arrows.filter { it.point.lon - lon0 < east(5.0) }
        val horizontal = arrows.filter { it.point.lon - lon0 >= east(5.0) }
        assertEven("세로", gaps("가운데 왕복: 세로", vertical, northward = true), tolerance = 1.01)
        assertEven("가로", gaps("가운데 왕복: 가로", horizontal))
    }

    @Test
    fun `점이 모자라면 아무것도 안 깐다`() {
        assertEquals(emptyList(), RouteArrowPoints.build(emptyList()))
        assertEquals(emptyList(), RouteArrowPoints.build(listOf(at(0.0, 0.0))))
        assertEquals(emptyList(), RouteArrowPoints.build(listOf(at(0.0, 0.0), at(0.0, 0.0))))
    }
}
