package com.sloth.runveal.match

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 로컬 도로 스냅 규칙 — **가짜 도로망**으로 건다. DB를 띄우지 않으려고
 * [LocalRoadSnapper.Roads]를 인터페이스로 둔 것이 여기서 값을 한다.
 *
 * 덮는 것 넷:
 * ```
 *  같은 구간 안       스냅된 점만 이어진다
 *  인접 구간          공유하는 끝점을 지나간다 (커브가 여기서 나온다)
 *  못 닿는 자리        직선으로 잇지 않고 **선을 끊는다**
 *  도로 밖            이상치는 버리고, 이어지면 원본을 쓴다
 * ```
 */
class LocalRoadSnapperTest {

    private val lat0 = 37.5400
    private val lon0 = 127.0500
    private fun north(m: Double) = m / 111_320.0
    private fun east(m: Double) = m / (111_320.0 * cos(lat0 / 180.0 * PI))

    /** 동쪽 [eastM]m, 북쪽 [northM]m 떨어진 좌표. */
    private fun at(eastM: Double, northM: Double) = LatLon(lat = lat0 + north(northM), lon = lon0 + east(eastM))

    /**
     * 격자 한 줄 — 동쪽으로 30m짜리 구간을 [count]개 이어 붙인다. 끝점이 **같은 좌표 객체**로
     * 공유되게 만들어 실제 데이터(94.1% 완전 일치)와 같은 조건을 만든다.
     */
    private fun chain(count: Int, startId: Long = 1L, northM: Double = 0.0): Map<Long, List<List<LatLon>>> =
        (0 until count).associate { i ->
            (startId + i) to listOf(listOf(at(i * 30.0, northM), at((i + 1) * 30.0, northM)))
        }

    private class FakeRoads(
        private val segments: Map<Long, List<List<LatLon>>>,
        private val matchDistanceM: Double = 15.0,
    ) : LocalRoadSnapper.Roads {

        override fun locate(point: LatLon): LocalRoadSnapper.Hit? {
            var best: LocalRoadSnapper.Hit? = null
            var bestDistance = matchDistanceM
            segments.forEach { (id, lines) ->
                lines.forEach { line ->
                    val snapped = nearestOnLine(point, line)
                    val distance = GeoMath.distanceMeters(point, snapped)
                    if (distance <= bestDistance) {
                        bestDistance = distance
                        best = LocalRoadSnapper.Hit(id, snapped)
                    }
                }
            }
            return best
        }

        override fun lines(segmentId: Long): List<List<LatLon>> = segments[segmentId].orEmpty()

        override fun snapOnto(segmentId: Long, point: LatLon): LocalRoadSnapper.Hit? {
            val snapped = segments[segmentId].orEmpty()
                .map { nearestOnLine(point, it) }
                .minByOrNull { GeoMath.distanceMeters(point, it) } ?: return null
            if (GeoMath.distanceMeters(point, snapped) > matchDistanceM) return null
            return LocalRoadSnapper.Hit(segmentId, snapped)
        }

        // 가짜라 전부 돌려준다 — 좌표 완전 일치 판정은 스냅퍼가 한다.
        override fun segmentIdsNear(point: LatLon): List<Long> = segments.keys.toList()

        /** 선분 위 가장 가까운 점 — 평면 근사로 충분하다(수십 m 범위). */
        private fun nearestOnLine(point: LatLon, line: List<LatLon>): LatLon {
            var best = line.first()
            var bestDistance = Double.MAX_VALUE
            for (i in 0 until line.lastIndex) {
                val candidate = nearestOnEdge(point, line[i], line[i + 1])
                val distance = GeoMath.distanceMeters(point, candidate)
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = candidate
                }
            }
            return best
        }

        private fun nearestOnEdge(point: LatLon, a: LatLon, b: LatLon): LatLon {
            val dx = b.lon - a.lon
            val dy = b.lat - a.lat
            val lengthSquared = dx * dx + dy * dy
            if (lengthSquared <= 0.0) return a
            val t = (((point.lon - a.lon) * dx + (point.lat - a.lat) * dy) / lengthSquared).coerceIn(0.0, 1.0)
            return LatLon(lat = a.lat + dy * t, lon = a.lon + dx * t)
        }
    }

    private fun snapper(segments: Map<Long, List<List<LatLon>>>) = LocalRoadSnapper(FakeRoads(segments))

    @Test
    fun `같은 구간 안에서는 스냅된 점만 이어진다`() {
        // 30m 구간 하나 위를 10m 간격으로 세 점 지나간다. 사이에 끼울 정점이 없다.
        val paths = snapper(chain(count = 1)).snap(
            listOf(at(5.0, 3.0), at(15.0, -2.0), at(25.0, 4.0)),
        )
        assertEquals(1, paths.size, "조각이 하나여야 한다: $paths")
        assertEquals(3, paths.single().size, "점 수가 GPS 점 수와 같아야 한다: ${paths.single().size}")
        // 전부 도로(북쪽 0m 선) 위로 당겨졌다.
        paths.single().forEach {
            assertTrue(GeoMath.distanceMeters(it, at(0.0, 0.0)) >= 0.0)
            assertTrue(kotlin.math.abs(it.lat - lat0) < north(0.5), "도로에 안 붙었다: $it")
        }
    }

    @Test
    fun `인접 구간으로 넘어가면 공유하는 끝점을 지나간다`() {
        // 구간 1(0~30m)과 구간 2(30~60m)가 30m 지점을 공유한다. 그 노드가 선에 들어와야 커브가 산다.
        val paths = snapper(chain(count = 2)).snap(listOf(at(10.0, 2.0), at(45.0, -2.0)))
        val line = paths.single()
        assertEquals(3, line.size, "스냅점 2개 + 공유 끝점 1개여야 한다: $line")
        val shared = line[1]
        assertTrue(
            GeoMath.distanceMeters(shared, at(30.0, 0.0)) < 0.5,
            "가운데 점이 두 구간이 만나는 자리가 아니다: $shared",
        )
    }

    @Test
    fun `여러 홉 떨어져 있어도 사슬을 따라 걸어간다`() {
        // 30m 구간 넷을 잇고 처음과 끝에만 점을 찍는다 — 두 점 사이 95m라 3홉이다.
        val paths = snapper(chain(count = 4)).snap(listOf(at(10.0, 0.0), at(105.0, 0.0)))
        val line = paths.single()
        // 스냅점 2개 + 공유 끝점 3개(30·60·90m).
        assertEquals(5, line.size, "사슬을 안 걸었다: $line")
        listOf(30.0, 60.0, 90.0).forEachIndexed { index, meters ->
            assertTrue(
                GeoMath.distanceMeters(line[index + 1], at(meters, 0.0)) < 0.5,
                "${meters}m 교차점을 안 지난다: ${line[index + 1]}",
            )
        }
    }

    @Test
    fun `못 닿으면 직선으로 잇지 않고 선을 끊는다`() {
        // 두 구간이 400m 떨어져 서로 닿지 않는다 — 상한(6홉 = 약 170m)을 넘는다.
        val far = mapOf(
            1L to listOf(listOf(at(0.0, 0.0), at(30.0, 0.0))),
            2L to listOf(listOf(at(400.0, 0.0), at(430.0, 0.0))),
        )
        val paths = snapper(far).snap(listOf(at(5.0, 0.0), at(20.0, 0.0), at(405.0, 0.0), at(425.0, 0.0)))
        assertEquals(2, paths.size, "선이 끊기지 않았다: $paths")
        // 끊긴 자리를 가로지르는 점이 없어야 한다 — 직선으로 이으면 여기가 메워진다.
        paths.flatten().forEach {
            val eastMeters = GeoMath.distanceMeters(at(0.0, 0.0), LatLon(lat0, it.lon))
            assertTrue(eastMeters < 50.0 || eastMeters > 380.0, "빈 구간을 가로지른다: $eastMeters m")
        }
    }

    @Test
    fun `도로에서 잠깐 튄 점은 버리고 앞뒤를 잇는다`() {
        // 가운데 한 점만 도로에서 40m 떨어졌다 — 건물 반사 이상치다.
        val paths = snapper(chain(count = 2)).snap(
            listOf(at(10.0, 0.0), at(20.0, 40.0), at(45.0, 0.0)),
        )
        assertEquals(1, paths.size, "이상치 때문에 선이 끊겼다: $paths")
        paths.single().forEach {
            assertTrue(kotlin.math.abs(it.lat - lat0) < north(0.5), "튄 점이 선에 남았다: $it")
        }
    }

    @Test
    fun `계속 도로 밖이면 원본 점을 그대로 그린다`() {
        // 공원을 가로지르는 경우 — 네 점이 연달아 도로에서 멀다. 버리면 러닝이 통째로 사라진다.
        val offRoad = listOf(at(10.0, 60.0), at(20.0, 70.0), at(30.0, 80.0), at(40.0, 90.0))
        val paths = snapper(chain(count = 2)).snap(listOf(at(5.0, 0.0)) + offRoad)
        val drawn = paths.flatten()
        offRoad.forEach { point ->
            assertTrue(
                drawn.any { GeoMath.distanceMeters(it, point) < 0.5 },
                "도로 밖 점이 사라졌다: $point",
            )
        }
    }

    @Test
    fun `도로 밖으로 들어갈 때 두 조각이 경계 점을 공유한다`() {
        // 안 공유하면 전환마다 한 샘플이 비어 **선 굵기만 한 구멍**이 보인다(2026-12-30 QA).
        val offRoad = listOf(at(40.0, 60.0), at(50.0, 70.0), at(60.0, 80.0))
        val paths = snapper(chain(count = 2)).snap(listOf(at(5.0, 0.0), at(15.0, 0.0)) + offRoad)
        assertTrue(paths.size >= 2, "조각이 안 갈렸다: $paths")
        val snapped = paths[0]
        val raw = paths[1]
        assertEquals(snapped.last(), raw.first(), "경계 점을 공유하지 않는다")
    }

    @Test
    fun `도로 밖에서 돌아올 때도 경계 점을 공유한다`() {
        val offRoad = listOf(at(40.0, 60.0), at(50.0, 70.0), at(60.0, 80.0))
        val paths = snapper(chain(count = 3))
            .snap(listOf(at(5.0, 0.0), at(15.0, 0.0)) + offRoad + listOf(at(70.0, 0.0), at(80.0, 0.0)))
        assertTrue(paths.size >= 3, "조각이 셋으로 안 갈렸다: $paths")
        assertEquals(paths[1].last(), paths[2].first(), "복귀 자리에서 경계 점을 공유하지 않는다")
    }

    @Test
    fun `스냅 점이 하나뿐이어도 사라지지 않는다`() {
        // 점 하나짜리 조각은 `size >= 2` 에 걸려 버려진다 — 경계 공유가 그 점을 다음 조각으로 살린다.
        val offRoad = listOf(at(40.0, 60.0), at(50.0, 70.0), at(60.0, 80.0))
        val paths = snapper(chain(count = 2)).snap(listOf(at(5.0, 0.0)) + offRoad)
        val drawn = paths.flatten()
        assertTrue(
            drawn.any { kotlin.math.abs(it.lat - lat0) < north(0.5) },
            "유일한 스냅 점이 사라졌다: $paths",
        )
    }

    @Test
    fun `새 점만 처리해도 한 번에 넣은 것과 같은 선이 나온다`() {
        val points = (0..6).map { at(it * 12.0, if (it % 2 == 0) 2.0 else -2.0) }
        val incremental = snapper(chain(count = 4)).let { snapper ->
            points.indices.forEach { snapper.snap(points.take(it + 1)) }
            snapper.snap(points)
        }
        val atOnce = snapper(chain(count = 4)).snap(points)
        assertEquals(atOnce, incremental, "증분 결과가 한 번에 깐 것과 다르다")
    }

    @Test
    fun `교차로에서 직각 도로가 더 가까워도 달리던 길에 남는다`() {
        // sticky가 없으면 여기서 **달린 적 없는 골목**이 선에 남는다(2026-12-26 실기에서 본 25m 갈고리).
        val crossing = chain(count = 2) + mapOf(
            9L to listOf(listOf(at(30.0, 0.0), at(30.0, 60.0))), // 30m 지점에서 북쪽으로 갈라지는 길
        )
        // 두 번째 점은 북쪽 길에서 1m, 달리던 동서 길에서 8m — 가까운 쪽만 보면 북쪽 길로 꺾인다.
        val paths = snapper(crossing).snap(listOf(at(10.0, 0.0), at(31.0, 8.0), at(50.0, 0.0)))
        val line = paths.single()
        line.forEach {
            val northMeters = GeoMath.distanceMeters(LatLon(lat0, it.lon), it)
            assertTrue(northMeters < 1.0, "북쪽 골목으로 꺾였다: ${northMeters}m")
        }
    }

    @Test
    fun `정말로 꺾으면 sticky가 놓아 준다`() {
        // 북쪽 길로 실제로 올라간다 — 멀어지면 옛 구간 15m 밖이라 sticky가 붙잡지 못한다.
        val crossing = chain(count = 2) + mapOf(
            9L to listOf(listOf(at(30.0, 0.0), at(30.0, 60.0))),
        )
        val paths = snapper(crossing).snap(
            listOf(at(10.0, 0.0), at(30.0, 20.0), at(30.0, 40.0), at(30.0, 55.0)),
        )
        val line = paths.single()
        val lastNorth = GeoMath.distanceMeters(LatLon(lat0, line.last().lon), line.last())
        assertTrue(lastNorth > 40.0, "북쪽 길로 안 올라갔다: ${lastNorth}m")
    }

    @Test
    fun `인덱스가 비어 있으면 전부 원본으로 떨어진다`() {
        // 처음 달리는 구 — 스냅할 대상이 없다. 지금 폴백(GPS 원본)과 같아야 한다.
        val points = (0..5).map { at(it * 15.0, 0.0) }
        val paths = snapper(emptyMap()).snap(points)
        assertEquals(listOf(points), paths)
    }
}
