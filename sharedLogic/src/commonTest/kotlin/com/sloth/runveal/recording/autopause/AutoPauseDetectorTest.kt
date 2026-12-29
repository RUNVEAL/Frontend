package com.sloth.runveal.recording.autopause

import com.sloth.runveal.recording.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [AutoPauseDetector]는 플랫폼 의존이 없는 순수 판정기라 공용 단위 테스트로 기준값을 그대로
 * 확인할 수 있다 — 실기에서 5초에 한 점씩 기다리며 보기 전에 여기서 잡는다.
 *
 * 좌표는 서울 근처 한 점을 기준으로 위도만 밀어 거리를 만든다(위도 1e-5도 ≈ 1.11m).
 * 속도는 사양이 km/h로 쓰여 있어 [kmh]로 넣는다.
 */
class AutoPauseDetectorTest {

    private val baseLat = 37.5665
    private val baseLon = 126.9780
    private val startedAt = 1_000_000L

    /** 사양이 km/h로 적혀 있으니 테스트도 그 단위로 읽히게 둔다. */
    private fun kmh(value: Float): Float = value * 1000f / 3600f

    /**
     * 위도 1e-5도 ≈ 1.11m — [metersNorth]만큼 북쪽으로 민 점.
     * [speedKmh]가 null이면 **속도를 모르는 점**이다.
     */
    private fun point(
        atMs: Long,
        metersNorth: Double = 0.0,
        speedKmh: Float? = 0f,
        accuracyMeters: Float = 5f,
    ) = TrackPoint(
        lat = baseLat + metersNorth / 111_320.0,
        lon = baseLon,
        accuracyMeters = accuracyMeters,
        speedMps = speedKmh?.let { kmh(it) },
        timeEpochMs = startedAt + atMs,
    )

    /** 유예 시간을 지나 멈춤이 떨어진 판정기 — 재개 쪽 검사의 출발점이다. */
    private fun pausedDetector(): AutoPauseDetector {
        val detector = AutoPauseDetector()
        detector.start(startedAt)
        detector.onPoint(point(atMs = 21_000, speedKmh = 1f))
        assertEquals(AutoPauseDecision.Pause, detector.onPoint(point(atMs = 26_000, speedKmh = 1f)))
        return detector
    }

    // ── 멈춤 ────────────────────────────────────────────────────────────────

    @Test
    fun pausesAfterTwoSlowPointsInARow() {
        val detector = AutoPauseDetector()
        detector.start(startedAt)
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 21_000, speedKmh = 1.5f)))
        assertEquals(AutoPauseDecision.Pause, detector.onPoint(point(atMs = 26_000, speedKmh = 1.5f)))
    }

    @Test
    fun doesNotPauseOnASingleSlowPoint() {
        val detector = AutoPauseDetector()
        detector.start(startedAt)
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 21_000, speedKmh = 1f)))
        // 한 점이라도 빠르면 연속이 끊긴다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 26_000, speedKmh = 6f)))
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 31_000, speedKmh = 1f)))
    }

    @Test
    fun doesNotPauseWithinStartGrace() {
        val detector = AutoPauseDetector()
        detector.start(startedAt)
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 6_000, speedKmh = 0f)))
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 11_000, speedKmh = 0f)))
    }

    @Test
    fun doesNotPauseWhenSpeedIsUnknown() {
        // **이 작업의 출발점이었던 버그다** — "모름"을 0으로 적던 시절엔 여기서 멈췄다.
        val detector = AutoPauseDetector()
        detector.start(startedAt)
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 21_000, speedKmh = null)))
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 26_000, speedKmh = null)))
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 31_000, speedKmh = null)))
    }

    @Test
    fun ignoresInaccuratePoints() {
        val detector = AutoPauseDetector()
        detector.start(startedAt)
        // 정확도가 임계를 넘으면 판정에 안 쓴다 — "정확도 모름"도 이 값으로 들어온다.
        assertEquals(
            AutoPauseDecision.None,
            detector.onPoint(point(atMs = 21_000, speedKmh = 0f, accuracyMeters = TrackPoint.ACCURACY_UNKNOWN)),
        )
        assertEquals(
            AutoPauseDecision.None,
            detector.onPoint(point(atMs = 26_000, speedKmh = 0f, accuracyMeters = TrackPoint.ACCURACY_UNKNOWN)),
        )
        // 쓸 만한 점 둘이 와야 비로소 멈춘다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 31_000, speedKmh = 0f)))
        assertEquals(AutoPauseDecision.Pause, detector.onPoint(point(atMs = 36_000, speedKmh = 0f)))
    }

    @Test
    fun holdsJudgementAfterSignalGap() {
        val detector = AutoPauseDetector()
        detector.start(startedAt)
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 21_000, speedKmh = 0f)))
        // 15초를 넘는 공백 — 세던 횟수를 버리고 이 점부터 다시 센다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 60_000, speedKmh = 0f)))
        assertEquals(AutoPauseDecision.Pause, detector.onPoint(point(atMs = 65_000, speedKmh = 0f)))
    }

    // ── 재개 ────────────────────────────────────────────────────────────────

    @Test
    fun resumesAfterTwoFastPointsInARow() {
        val detector = pausedDetector()
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 31_000, speedKmh = 5f)))
        assertEquals(AutoPauseDecision.Resume, detector.onPoint(point(atMs = 36_000, speedKmh = 5f)))
    }

    @Test
    fun staysPausedBetweenTheTwoThresholds() {
        // 2~3km/h 사이는 어느 쪽으로도 안 바꾼다 — 문턱이 하나면 그 근처에서 번갈아 떨어진다.
        val detector = pausedDetector()
        repeat(4) { index ->
            assertEquals(
                AutoPauseDecision.None,
                detector.onPoint(point(atMs = 31_000 + index * 5_000L, speedKmh = 2.5f)),
            )
        }
    }

    @Test
    fun speedWinsOverDistanceWhenSpeedIsKnown() {
        // **속도가 유효하면 거리는 아예 안 본다.** 2.5km/h 로 10m 를 움직여도 재개하지 않는다 —
        // 같이 보면 "속도는 느린데 GPS 가 튀어서 재개"가 생긴다.
        val detector = pausedDetector()
        assertEquals(
            AutoPauseDecision.None,
            detector.onPoint(point(atMs = 31_000, metersNorth = 10.0, speedKmh = 2.5f)),
        )
        assertEquals(
            AutoPauseDecision.None,
            detector.onPoint(point(atMs = 36_000, metersNorth = 20.0, speedKmh = 2.5f)),
        )
    }

    @Test
    fun resumesOnDistanceOnlyWhenSpeedIsUnknown() {
        // 속도를 모를 때의 대역 — 8m 를 벗어나면 **점 하나로 즉시** 재개한다(연속 2회 없음).
        val detector = pausedDetector()
        assertEquals(
            AutoPauseDecision.Resume,
            detector.onPoint(point(atMs = 31_000, metersNorth = 9.0, speedKmh = null)),
        )
    }

    @Test
    fun staysPausedWhenUnknownSpeedAndSmallMove() {
        val detector = pausedDetector()
        assertEquals(
            AutoPauseDecision.None,
            detector.onPoint(point(atMs = 31_000, metersNorth = 4.0, speedKmh = null)),
        )
    }

    @Test
    fun unknownSpeedPointDoesNotBreakTheResumeStreak() {
        // 모름 점이 중간에 끼어도 재개 연속 횟수가 끊기지 않는다 — **일부러 그렇게 뒀다**
        // (판정기 주석 참고). 끊으면 속도가 들쭉날쭉할 때 재개가 영영 안 걸린다.
        val detector = pausedDetector()
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 31_000, speedKmh = 3.5f)))
        // 속도를 모르고 많이 움직이지도 않은 점 — 거리 폴백에도 안 걸린다.
        assertEquals(
            AutoPauseDecision.None,
            detector.onPoint(point(atMs = 36_000, metersNorth = 2.0, speedKmh = null)),
        )
        assertEquals(AutoPauseDecision.Resume, detector.onPoint(point(atMs = 41_000, speedKmh = 3.5f)))
    }

    @Test
    fun doesNotPauseAgainRightAfterResume() {
        val detector = pausedDetector()
        detector.onPoint(point(atMs = 31_000, speedKmh = 5f))
        assertEquals(AutoPauseDecision.Resume, detector.onPoint(point(atMs = 36_000, speedKmh = 5f)))
        // 재개 직후 한 점이 느려도 바로 멈추지 않는다 — 연속 2회를 다시 채워야 한다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 41_000, speedKmh = 1f)))
    }
}
