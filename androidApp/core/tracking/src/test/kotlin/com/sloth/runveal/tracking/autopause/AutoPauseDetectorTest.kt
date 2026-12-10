package com.sloth.runveal.tracking.autopause

import com.sloth.runveal.recording.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [AutoPauseDetector]는 안드로이드 의존이 없는 순수 판정기라 JVM 단위 테스트로 기준값을 그대로
 * 확인할 수 있다 — 실기에서 5초에 한 점씩 기다리며 보기 전에 여기서 잡는다.
 *
 * 좌표는 서울 근처 한 점을 기준으로 위도만 밀어 거리를 만든다(위도 1e-5도 ≈ 1.11m).
 */
class AutoPauseDetectorTest {

    private val baseLat = 37.5665
    private val baseLon = 126.9780
    private val startedAt = 1_000_000L

    /** 위도 1e-5도 ≈ 1.11m — [metersNorth]만큼 북쪽으로 민 점. */
    private fun point(
        atMs: Long,
        metersNorth: Double = 0.0,
        speedMps: Float = 0f,
        accuracyMeters: Float = 5f,
    ) = TrackPoint(
        lat = baseLat + metersNorth / 111_320.0,
        lon = baseLon,
        accuracyMeters = accuracyMeters,
        speedMps = speedMps,
        timeEpochMs = startedAt + atMs,
    )

    private fun detector() = AutoPauseDetector().apply { start(startedAt) }

    @Test
    fun pausesWhenStandingStillForTheWholeWindow() {
        val detector = detector()
        // 시작 유예(20초)가 지난 뒤부터 센다. 5초 간격으로 제자리 — 윈도우가 8초를 넘는 순간 멈춤.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 21_000, metersNorth = 0.0)))
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 26_000, metersNorth = 1.0)))
        assertEquals(AutoPauseDecision.Pause, detector.onPoint(point(atMs = 31_000, metersNorth = 2.0)))
    }

    @Test
    fun doesNotPauseWithinStartGrace() {
        val detector = detector()
        // 시작 후 20초 안이라 제자리여도 멈추지 않는다 — 첫 측위 전 오탐 방지.
        detector.onPoint(point(atMs = 1_000))
        detector.onPoint(point(atMs = 6_000))
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 11_000)))
    }

    @Test
    fun doesNotPauseWhileStillMoving() {
        val detector = detector()
        // 5초에 15m씩 — 윈도우 거리가 6m를 훌쩍 넘으므로 계속 달리는 중이다.
        detector.onPoint(point(atMs = 21_000, metersNorth = 0.0))
        detector.onPoint(point(atMs = 26_000, metersNorth = 15.0))
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 31_000, metersNorth = 30.0)))
    }

    @Test
    fun resumesWhenMovingAwayFromThePauseAnchor() {
        val detector = detector()
        pauseAt(detector, atMs = 31_000, metersNorth = 2.0)
        // 기준점에서 5m — 아직 8m 미만이고 속도도 0이라 재개하지 않는다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 36_000, metersNorth = 7.0)))
        // 10m 벗어났다 — 재개.
        assertEquals(AutoPauseDecision.Resume, detector.onPoint(point(atMs = 41_000, metersNorth = 12.0)))
    }

    @Test
    fun resumesOnSpeedAloneEvenWithoutDistance() {
        val detector = detector()
        pauseAt(detector, atMs = 31_000, metersNorth = 2.0)
        // 제자리인데 속도가 1.0 m/s 이상 — 거리와 OR이라 바로 재개한다(재개는 민감하게).
        assertEquals(
            AutoPauseDecision.Resume,
            detector.onPoint(point(atMs = 36_000, metersNorth = 2.0, speedMps = 1.2f)),
        )
    }

    @Test
    fun ignoresInaccuratePoints() {
        val detector = detector()
        // 정확도 20m를 넘는 점은 판정에 아예 안 들어간다 — 제자리로 보여도 멈추지 않는다.
        detector.onPoint(point(atMs = 21_000, accuracyMeters = 50f))
        detector.onPoint(point(atMs = 26_000, accuracyMeters = 50f))
        assertEquals(
            AutoPauseDecision.None,
            detector.onPoint(point(atMs = 31_000, accuracyMeters = 50f)),
        )
    }

    @Test
    fun holdsJudgementAfterSignalGap() {
        val detector = detector()
        detector.onPoint(point(atMs = 21_000, metersNorth = 0.0))
        // 쓸 만한 점이 15초 넘게 없었다 — 그 공백을 "제자리"로 읽으면 안 되므로 윈도우를 버린다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 60_000, metersNorth = 1.0)))
        // 공백 직후의 점부터 다시 8초를 모아야 멈춤이 떨어진다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 65_000, metersNorth = 2.0)))
        assertEquals(AutoPauseDecision.Pause, detector.onPoint(point(atMs = 69_000, metersNorth = 2.5)))
    }

    @Test
    fun doesNotPauseAgainRightAfterResume() {
        val detector = detector()
        pauseAt(detector, atMs = 31_000, metersNorth = 2.0)
        assertEquals(
            AutoPauseDecision.Resume,
            detector.onPoint(point(atMs = 36_000, metersNorth = 2.0, speedMps = 1.2f)),
        )
        // 재개 직후 윈도우는 재개 점부터 — 멈춰 있던 동안의 점으로 곧바로 또 멈추면 안 된다.
        assertEquals(AutoPauseDecision.None, detector.onPoint(point(atMs = 41_000, metersNorth = 3.0)))
    }

    /** 멈춤이 떨어질 때까지 제자리 점을 넣어 주는 헬퍼 — 재개 판정을 보는 테스트의 준비 단계. */
    private fun pauseAt(detector: AutoPauseDetector, atMs: Long, metersNorth: Double) {
        detector.onPoint(point(atMs = atMs - 10_000, metersNorth = metersNorth))
        detector.onPoint(point(atMs = atMs - 5_000, metersNorth = metersNorth))
        assertEquals(AutoPauseDecision.Pause, detector.onPoint(point(atMs = atMs, metersNorth = metersNorth)))
    }
}
