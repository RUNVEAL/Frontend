package com.sloth.runveal.recording

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 일시정지한 러닝의 경과 시간. **화면에 찍히던 숫자와 저장되는 숫자가 같아야 한다** — 예전에는
 * 저장 쪽이 `finished - started`라 멈춰 있던 시간까지 들어갔고(실측 화면 02:07 / 기록 03:00)
 * 페이스도 그만큼 느리게 찍혔다.
 *
 * [TrackRecorder]가 싱글톤이라 테스트마다 비워 준다.
 */
class TrackRecorderPauseTest {

    private val startedAt = 1_700_000_000_000L

    @BeforeTest
    fun setUp() = TrackRecorder.reset()

    @AfterTest
    fun tearDown() = TrackRecorder.reset()

    @Test
    fun finishCarriesNoPauseWhenNeverPaused() {
        TrackRecorder.start(id = "run-1", startedAtEpochMs = startedAt)

        val finished = TrackRecorder.finish(finishedAtEpochMs = startedAt + 180_000)

        assertEquals(0, finished?.pausedDurationMs)
        assertEquals(180_000, finished?.elapsedMs)
    }

    @Test
    fun finishSubtractsPausedTime() {
        TrackRecorder.start(id = "run-1", startedAtEpochMs = startedAt)
        TrackRecorder.pause(nowEpochMs = startedAt + 60_000)
        TrackRecorder.resume(nowEpochMs = startedAt + 90_000)

        val finished = TrackRecorder.finish(finishedAtEpochMs = startedAt + 180_000)

        // 벽시계 180초 중 30초는 멈춰 있었다.
        assertEquals(30_000, finished?.pausedDurationMs)
        assertEquals(150_000, finished?.elapsedMs)
    }

    @Test
    fun finishAddsUpRepeatedPauses() {
        TrackRecorder.start(id = "run-1", startedAtEpochMs = startedAt)
        TrackRecorder.pause(nowEpochMs = startedAt + 30_000)
        TrackRecorder.resume(nowEpochMs = startedAt + 50_000)
        TrackRecorder.pause(nowEpochMs = startedAt + 80_000)
        TrackRecorder.resume(nowEpochMs = startedAt + 95_000)

        val finished = TrackRecorder.finish(finishedAtEpochMs = startedAt + 180_000)

        assertEquals(35_000, finished?.pausedDurationMs)
        assertEquals(145_000, finished?.elapsedMs)
    }

    @Test
    fun finishWhilePausedCountsThatPauseToo() {
        // 디자인상 "종료하기"는 일시정지 화면에만 있어서 **이 경로가 보통의 종료다.**
        // 멈춘 뒤 확인 다이얼로그를 보는 동안 흐른 시간이 러닝에 들어가면 안 된다.
        TrackRecorder.start(id = "run-1", startedAtEpochMs = startedAt)
        TrackRecorder.pause(nowEpochMs = startedAt + 120_000)

        val finished = TrackRecorder.finish(finishedAtEpochMs = startedAt + 150_000)

        assertEquals(30_000, finished?.pausedDurationMs)
        assertEquals(120_000, finished?.elapsedMs)
    }

    @Test
    fun finishedElapsedMatchesWhatTheScreenShowed() {
        TrackRecorder.start(id = "run-1", startedAtEpochMs = startedAt)
        TrackRecorder.pause(nowEpochMs = startedAt + 60_000)
        TrackRecorder.resume(nowEpochMs = startedAt + 90_000)
        val onScreen = TrackRecorder.elapsedMs(nowEpochMs = startedAt + 180_000)

        val finished = TrackRecorder.finish(finishedAtEpochMs = startedAt + 180_000)

        // 같은 시각을 넣었으면 화면과 저장이 한 숫자여야 한다 — 이게 이 수정의 전부다.
        assertEquals(onScreen, finished?.elapsedMs)
    }

    @Test
    fun recoveredRunCarriesPauseIntoFinished() {
        // 끊긴 러닝을 복구할 때도 같은 기준이어야 한다(RecordingSnapshot의 P/R 표식).
        val text = "H,run-1,$startedAt\n" +
            "L,37.5665,126.9780,5.0,3.0,$startedAt\n" +
            "P,${startedAt + 60_000}\n" +
            "R,${startedAt + 90_000}\n" +
            "L,37.5675,126.9790,5.0,3.0,${startedAt + 180_000}\n"

        val finished = RecordingSnapshot.parse(text)?.toFinished()

        assertEquals(30_000, finished?.pausedDurationMs)
        assertEquals(150_000, finished?.elapsedMs)
    }
}
