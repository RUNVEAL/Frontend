package com.sloth.runveal.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 끊긴 러닝 파일 읽기. 파일 자체는 안 쓰고 [RecordingJournal.parse]에 내용을 바로 넣는다 —
 * 여기서 보려는 건 디스크가 아니라 "쓰다 만 파일을 어떻게 읽는지"다.
 */
class RecordingJournalTest {

    private val startedAt = 1_700_000_000_000L

    private fun line(lat: Double, lon: Double, timeOffsetMs: Long, accuracy: Float = 5f, speed: Float = 3f) =
        "L,$lat,$lon,$accuracy,$speed,${startedAt + timeOffsetMs}\n"

    @Test
    fun readsHeaderAndPoints() {
        val text = "H,run-1,$startedAt\n" + line(37.5665, 126.9780, 0) + line(37.5675, 126.9790, 5_000)

        val recovered = RecordingJournal.parse(text)

        assertEquals("run-1", recovered?.id)
        assertEquals(startedAt, recovered?.startedAtEpochMs)
        assertEquals(2, recovered?.rawPoints?.size)
        // 마지막 점의 시각이 러닝이 끝난 시각이다 — 복구를 돌리는 "지금"이 아니다.
        assertEquals(startedAt + 5_000, recovered?.finishedAtEpochMs)
        assertEquals(5_000, recovered?.elapsedMs)
    }

    @Test
    fun readsEmptySpeedFieldAsUnknown() {
        // 속도를 모르는 점은 빈 칸으로 적힌다 — **점이 버려지면 안 된다**. 예전엔 여기서
        // `?: continue` 가 통째로 버려서 복구된 러닝이 조용히 짧아졌다.
        val text = "H,run-1,$startedAt\n" + "L,37.5665,126.9780,5.0,,$startedAt\n"

        val recovered = RecordingJournal.parse(text)

        assertEquals(1, recovered?.rawPoints?.size)
        assertNull(recovered?.rawPoints?.first()?.speedMps)
    }

    @Test
    fun stillReadsOldJournalsWithNumericSpeed() {
        // 앱을 올리기 전에 적힌 저널 — 필드 수가 같아서 같은 파서가 읽는다.
        val text = "H,run-1,$startedAt\n" + line(37.5665, 126.9780, 0, speed = 2.5f)

        val recovered = RecordingJournal.parse(text)

        assertEquals(2.5f, recovered?.rawPoints?.first()?.speedMps)
    }

    @Test
    fun keepsPointWhenSpeedFieldIsCorrupt() {
        // 의도한 거래다 — 손상된 speed 필드는 점 손실이 아니라 **속도 손실**로 처리한다.
        val text = "H,run-1,$startedAt\n" + "L,37.5665,126.9780,5.0,abc,$startedAt\n"

        val recovered = RecordingJournal.parse(text)

        assertEquals(1, recovered?.rawPoints?.size)
        assertNull(recovered?.rawPoints?.first()?.speedMps)
    }

    @Test
    fun dropsTruncatedLastLine() {
        // 프로세스가 쓰는 중에 죽으면 마지막 줄이 잘린 채 남는다 — 이 파일의 정상적인 모습이다.
        val text = "H,run-1,$startedAt\n" + line(37.5665, 126.9780, 0) + "L,37.5675,126.97"

        val recovered = RecordingJournal.parse(text)

        assertEquals(1, recovered?.rawPoints?.size)
        assertEquals(startedAt, recovered?.finishedAtEpochMs)
    }

    @Test
    fun subtractsPausedDurationFromElapsed() {
        val text = "H,run-1,$startedAt\n" +
            line(37.5665, 126.9780, 0) +
            "P,${startedAt + 10_000}\n" +
            "R,${startedAt + 70_000}\n" +
            line(37.5675, 126.9790, 80_000)

        val recovered = RecordingJournal.parse(text)

        // 전체 80초에서 멈춰 있던 60초를 뺀다 — 화면에 찍혔던 숫자와 같은 기준이다.
        assertEquals(60_000, recovered?.pausedDurationMs)
        assertEquals(20_000, recovered?.elapsedMs)
    }

    @Test
    fun endsAtPauseWhenInterruptedWhilePaused() {
        // 일시정지해 둔 채로 앱이 죽은 경우. 멈춘 뒤로 흐른 시간을 러닝에 넣으면
        // "3분 뛰고 두 시간 기록"이 된다.
        val text = "H,run-1,$startedAt\n" +
            line(37.5665, 126.9780, 0) +
            line(37.5675, 126.9790, 30_000) +
            "P,${startedAt + 40_000}\n"

        val recovered = RecordingJournal.parse(text)

        assertEquals(startedAt + 40_000, recovered?.finishedAtEpochMs)
        assertEquals(40_000, recovered?.elapsedMs)
    }

    @Test
    fun returnsNullWhenNoPoints() {
        // 시작 직후 죽어 헤더만 남은 경우 — 복구할 게 없다.
        assertNull(RecordingJournal.parse("H,run-1,$startedAt\n"))
    }

    @Test
    fun returnsNullWhenHeaderMissing() {
        assertNull(RecordingJournal.parse(line(37.5665, 126.9780, 0)))
    }

    @Test
    fun returnsNullOnEmptyFile() {
        assertNull(RecordingJournal.parse(""))
    }

    @Test
    fun toFinishedReplaysTrackFilter() {
        // 두 번째 점은 정확도가 기준(20m)을 넘어 filtered에서 빠지고, 세 번째는 통과한다.
        val text = "H,run-1,$startedAt\n" +
            line(37.5665, 126.9780, 0) +
            line(37.5675, 126.9790, 5_000, accuracy = 30f) +
            line(37.5685, 126.9800, 10_000)

        val finished = RecordingJournal.parse(text)?.toFinished()

        assertEquals(3, finished?.rawPoints?.size)
        assertEquals(2, finished?.filteredPoints?.size)
        assertEquals(1, finished?.dropCounts?.get(DropReason.ACCURACY))
        assertEquals("run-1", finished?.id)
    }

    @Test
    fun keepsPointOrderAsWritten() {
        val text = "H,run-1,$startedAt\n" +
            line(37.5665, 126.9780, 0) +
            line(37.5675, 126.9790, 5_000) +
            line(37.5685, 126.9800, 10_000)

        val points = RecordingJournal.parse(text)?.rawPoints.orEmpty()

        // 순서가 뒤집히면 TrackFilter 재생 결과가 달라진다(직전 유지 점 기준으로 판정하므로).
        assertTrue(points.zipWithNext().all { (a, b) -> a.timeEpochMs < b.timeEpochMs })
    }
}
