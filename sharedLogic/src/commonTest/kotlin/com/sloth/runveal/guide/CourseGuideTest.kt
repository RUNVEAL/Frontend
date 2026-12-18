package com.sloth.runveal.guide

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 길안내 판정. 좌표는 서울 도심 근처의 평평한 자리를 써서 위경도 한 도가 미터로 거의 일정하게
 * 환산되게 한다 — 계산을 손으로 따라갈 수 있다.
 */
class CourseGuideTest {

    private val origin = LatLon(37.5665, 126.9780)

    /** [eastMeters]·[northMeters]만큼 떨어진 좌표. */
    private fun at(eastMeters: Double, northMeters: Double): LatLon {
        val metersPerDegreeLat = 111_320.0
        val metersPerDegreeLon = metersPerDegreeLat * kotlin.math.cos(origin.lat / 180.0 * kotlin.math.PI)
        return LatLon(origin.lat + northMeters / metersPerDegreeLat, origin.lon + eastMeters / metersPerDegreeLon)
    }

    /** [a]에서 [b]까지 [stepMeters] 간격으로 점을 깐다 — 서버 경로처럼 촘촘한 폴리라인을 흉내 낸다. */
    private fun line(a: LatLon, b: LatLon, stepMeters: Double = 5.0): List<LatLon> {
        val total = GeoMath.distanceMeters(a, b)
        val steps = (total / stepMeters).toInt().coerceAtLeast(1)
        return (0..steps).map { i ->
            val t = i.toDouble() / steps
            LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
        }
    }

    // ───────────────────────── 회전 산출 ─────────────────────────

    @Test
    fun straightCourseHasNoTurns() {
        val path = line(at(0.0, 0.0), at(0.0, 400.0))
        assertEquals(emptyList(), CourseTurnDetector.detect(CoursePolyline(path)))
    }

    @Test
    fun rightAngleCornerIsDetectedOnce() {
        // 북으로 200m 간 뒤 동으로 200m — 교차로 하나다.
        val corner = at(0.0, 200.0)
        val path = line(at(0.0, 0.0), corner) + line(corner, at(200.0, 200.0))

        val turns = CourseTurnDetector.detect(CoursePolyline(path))

        assertEquals(1, turns.size)
        assertEquals(CourseTurnKind.RIGHT, turns.first().kind)
        // 코너가 코스 200m 지점이다. 창(15m) 샘플링이라 그 부근이면 맞다.
        assertTrue(abs(turns.first().courseMeters - 200.0) <= 20.0)
    }

    @Test
    fun leftCornerIsDetectedAsLeft() {
        val corner = at(0.0, 200.0)
        val path = line(at(0.0, 0.0), corner) + line(corner, at(-200.0, 200.0))

        val turns = CourseTurnDetector.detect(CoursePolyline(path))

        assertEquals(1, turns.size)
        assertEquals(CourseTurnKind.LEFT, turns.first().kind)
    }

    @Test
    fun gentleCurveIsNotATurn() {
        // 400m에 걸쳐 90도를 도는 완만한 커브 — "살짝 꺾이는 길"이라 안내하지 않는다.
        // 정점 하나의 꺾임만 보면 여기서 회전이 잔뜩 뜬다. 창 방위각이 막는 바로 그 경우다.
        val radius = 255.0
        val path = (0..90).map { degrees ->
            val radians = degrees / 180.0 * kotlin.math.PI
            at(radius - radius * kotlin.math.cos(radians), radius * kotlin.math.sin(radians))
        }

        assertEquals(emptyList(), CourseTurnDetector.detect(CoursePolyline(path)))
    }

    @Test
    fun uTurnIsDetected() {
        // 북으로 갔다가 그대로 되돌아온다 — 방위각이 180도 뒤집힌다.
        val top = at(0.0, 200.0)
        val path = line(at(0.0, 0.0), top) + line(top, at(6.0, 0.0))

        val turns = CourseTurnDetector.detect(CoursePolyline(path))

        assertTrue(turns.any { it.kind == CourseTurnKind.U_TURN }, "유턴이 잡혀야 한다: $turns")
    }

    // ───────────────────────── 투영 ─────────────────────────

    @Test
    fun projectionGivesCourseDistanceAndLateralOffset() {
        val polyline = CoursePolyline(line(at(0.0, 0.0), at(0.0, 300.0)))

        // 코스 100m 지점에서 동쪽으로 10m 떨어진 자리.
        val projection = polyline.project(at(10.0, 100.0), aroundMeters = 100.0)

        assertNotNull(projection)
        assertTrue(abs(projection.courseMeters - 100.0) <= 2.0, "코스상 거리: ${projection.courseMeters}")
        assertTrue(abs(projection.lateralMeters - 10.0) <= 2.0, "수선 거리: ${projection.lateralMeters}")
    }

    // ───────────────────────── 안내 표시 ─────────────────────────

    private fun engineOnStraightCourseWithCorner(): CourseGuideEngine {
        val corner = at(0.0, 200.0)
        return CourseGuideEngine(line(at(0.0, 0.0), corner) + line(corner, at(200.0, 200.0)))
    }

    @Test
    fun farFromTurnShowsNothing() {
        val engine = engineOnStraightCourseWithCorner()
        engine.onLocation(at(0.0, 100.0), accuracyMeters = 5f, nowMs = 0L, passedMeters = 100.0, isCourseComplete = false)
        assertNull(engine.guidance)
    }

    @Test
    fun distanceIsRoundedToTenMeters() {
        val engine = engineOnStraightCourseWithCorner()
        // 코너(200m)에서 34m 앞 — 30으로 반올림된다.
        engine.onLocation(at(0.0, 166.0), accuracyMeters = 5f, nowMs = 0L, passedMeters = 166.0, isCourseComplete = false)
        assertEquals(30, engine.guidance?.distanceMeters)
    }

    @Test
    fun imminentIsLatchedAndDoesNotFallBackToDistance() {
        val engine = engineOnStraightCourseWithCorner()
        // 15m 이하 -> "잠시 후"
        engine.onLocation(at(0.0, 190.0), accuracyMeters = 5f, nowMs = 0L, passedMeters = 190.0, isCourseComplete = false)
        assertNull(engine.guidance?.distanceMeters, "15m 이하면 잠시 후다")

        // GPS가 튀어 거리가 다시 늘어도 거리 표기로 되돌리지 않는다.
        engine.onLocation(at(0.0, 175.0), accuracyMeters = 5f, nowMs = 1_000L, passedMeters = 190.0, isCourseComplete = false)
        assertNotNull(engine.guidance)
        assertNull(engine.guidance?.distanceMeters, "되돌아가면 안 된다")
    }

    @Test
    fun inaccurateLocationIsIgnored() {
        val engine = engineOnStraightCourseWithCorner()
        engine.onLocation(at(0.0, 166.0), accuracyMeters = 5f, nowMs = 0L, passedMeters = 166.0, isCourseComplete = false)
        val before = engine.guidance

        // 정확도 20m를 넘는 점은 없던 것으로 친다 — 안내가 안 바뀐다.
        engine.onLocation(at(0.0, 195.0), accuracyMeters = 50f, nowMs = 1_000L, passedMeters = 166.0, isCourseComplete = false)

        assertEquals(before, engine.guidance)
    }

    // ───────────────────────── 이탈·복귀 ─────────────────────────

    @Test
    fun offCourseNeedsFiveSecondsOfContinuousDistance() {
        val engine = CourseGuideEngine(line(at(0.0, 0.0), at(0.0, 400.0)))
        val away = at(60.0, 100.0)

        engine.onLocation(away, 5f, nowMs = 0L, passedMeters = 100.0, isCourseComplete = false)
        assertTrue(!engine.isOffCourse, "한 번으로는 이탈이 아니다")

        engine.onLocation(away, 5f, nowMs = 4_000L, passedMeters = 100.0, isCourseComplete = false)
        assertTrue(!engine.isOffCourse, "5초를 안 채웠다")

        engine.onLocation(away, 5f, nowMs = 5_000L, passedMeters = 100.0, isCourseComplete = false)
        assertTrue(engine.isOffCourse, "5초 연속이면 이탈이다")
    }

    @Test
    fun offCourseTimerRestartsWhenConditionBreaks() {
        val engine = CourseGuideEngine(line(at(0.0, 0.0), at(0.0, 400.0)))

        engine.onLocation(at(60.0, 100.0), 5f, nowMs = 0L, passedMeters = 100.0, isCourseComplete = false)
        // 중간에 코스 가까이 돌아오면 다시 잰다.
        engine.onLocation(at(5.0, 100.0), 5f, nowMs = 3_000L, passedMeters = 100.0, isCourseComplete = false)
        engine.onLocation(at(60.0, 100.0), 5f, nowMs = 6_000L, passedMeters = 100.0, isCourseComplete = false)

        assertTrue(!engine.isOffCourse, "끊겼으니 처음부터 다시 5초를 재야 한다")
    }

    @Test
    fun guidanceStopsWhileOffCourse() {
        val engine = engineOnStraightCourseWithCorner()
        // **서쪽**으로 뺀다. 동쪽 60m는 다음 구간(동서 방향 선)에서 34m라 이탈이 아니다 —
        // 투영이 창 안의 모든 선분을 보기 때문이고, 그게 맞는 동작이다.
        val away = at(-60.0, 166.0)
        engine.onLocation(away, 5f, nowMs = 0L, passedMeters = 166.0, isCourseComplete = false)
        engine.onLocation(away, 5f, nowMs = 5_000L, passedMeters = 166.0, isCourseComplete = false)

        assertTrue(engine.isOffCourse)
        assertNull(engine.guidance, "이탈 중에는 방향 안내를 멈춘다")
    }

    @Test
    fun returningToCourseNeedsFiveSecondsToo() {
        val engine = CourseGuideEngine(line(at(0.0, 0.0), at(0.0, 400.0)))
        val away = at(60.0, 100.0)
        engine.onLocation(away, 5f, 0L, 100.0, false)
        engine.onLocation(away, 5f, 5_000L, 100.0, false)
        assertTrue(engine.isOffCourse)

        val back = at(5.0, 100.0)
        engine.onLocation(back, 5f, 6_000L, 100.0, false)
        assertTrue(engine.isOffCourse, "돌아온 직후에는 아직 내리지 않는다")

        engine.onLocation(back, 5f, 11_000L, 100.0, false)
        assertTrue(!engine.isOffCourse, "25m 안에서 5초면 내린다")
    }

    // ───────────────────────── 도착 ─────────────────────────

    @Test
    fun arrivalIsNotShownAtTheStartOfALoop() {
        // 출발지와 도착지가 같은 순환 코스 — 출발 시에는 "도착 예정"이 뜨면 안 된다.
        val loop = line(at(0.0, 0.0), at(0.0, 300.0)) +
            line(at(0.0, 300.0), at(300.0, 300.0)) +
            line(at(300.0, 300.0), at(300.0, 0.0)) +
            line(at(300.0, 0.0), at(0.0, 0.0))
        val engine = CourseGuideEngine(loop)

        engine.onLocation(at(0.0, 0.0), 5f, nowMs = 0L, passedMeters = 0.0, isCourseComplete = false)

        assertTrue(
            engine.guidance?.kind != CourseTurnKind.ARRIVAL,
            "출발점에서 도착 예정이 뜨면 안 된다: ${engine.guidance}",
        )
    }

    @Test
    fun destinationBannerExpiresAfterFiveSeconds() {
        val engine = CourseGuideEngine(line(at(0.0, 0.0), at(0.0, 400.0)))

        engine.onLocation(at(0.0, 400.0), 5f, nowMs = 1_000L, passedMeters = 400.0, isCourseComplete = true)
        assertTrue(engine.hasReachedDestination)
        assertNull(engine.guidance, "도착 후에는 길안내를 끝낸다")

        engine.onTick(5_500L)
        assertTrue(engine.hasReachedDestination, "아직 5초가 안 지났다")

        engine.onTick(6_500L)
        assertTrue(!engine.hasReachedDestination, "완주 시각부터 5초가 지나면 내린다")
    }
}
