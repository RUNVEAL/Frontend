package com.sloth.runveal.ios

import com.sloth.runveal.recording.TrackPoint
import com.sloth.runveal.recording.TrackRecorder
import com.sloth.runveal.recording.autopause.AutoPauseController

/**
 * iOS로 들어오는 측위 점이 **반드시 지나는 한 자리** — 값 변환과 "어디에 먹일지"를 여기서만 정한다.
 *
 * `iosMain`에 `TrackPoint`를 만드는 입구가 둘이었다([IosRunSession.addLocation],
 * [IosRecording.addRawPoint]). 변환을 양쪽에 적으면 갈라지고, 실제로 **한쪽은 자동 일시정지 판정기를
 * 부르지 않고 있었다.** 그래서 두 입구가 "값을 넘기는 일"만 하게 바꿨다 — **판정기를 빼먹을 방법
 * 자체를 없앤 것**이고, 규칙을 주석으로 적어 두는 것보다 확실하다.
 *
 * `internal`이라 Swift로 내보내지지 않는다(공개 API가 안 는다).
 */
internal object IosTrackPointIntake {

    /** 정확도를 모르는 점이 몇 개였는지 — 러닝 끝에 **0이 아닐 때만** 한 줄 찍는다([logSummary]). */
    private var invalidAccuracyPoints = 0
    private var totalReceivedPoints = 0

    /** 러닝을 시작할 때 — 지난 세션 숫자가 섞이지 않게. */
    fun reset() {
        invalidAccuracyPoints = 0
        totalReceivedPoints = 0
    }

    /**
     * 원시 값을 [TrackPoint]로 바꿔 **기록과 판정기에 나란히** 먹인다.
     *
     * ## "모른다"를 "0이다"로 적지 않는다
     * `CLLocation`은 값을 못 잴 때 **음수**를 준다(`horizontalAccuracy` < 0이면 좌표 자체가 무효,
     * `speed`는 -1). 예전엔 `max(_, 0)`으로 뭉개서 **"속도 0 = 멈춤", "정확도 0m = 완벽한 점"**이
     * 됐다 — 하필 속도를 못 재는 때가 GPS가 나쁠 때라, 측위가 나빠질 때마다 멈추고 그 나쁜 점이
     * 필터도 통과했다(2026-12-28).
     *
     * 속도는 `null`(타입으로 구분), 정확도는 임계보다 큰 값([TrackPoint.ACCURACY_UNKNOWN])으로
     * 넣는다 — 왜 다르게 다루는지는 [TrackPoint.speedMps]/[TrackPoint.accuracyMeters] KDoc에 있다.
     * **Android도 같은 값이 나오게 맞춰 뒀다**(그쪽은 `hasSpeed()`/`hasAccuracy()`로 가른다).
     *
     * ## ⚠ 순서를 뒤집지 마라 — 기록이 먼저, 판정이 나중이다
     * 판정이 먼저 돌면 `AutoPauseController`가 `TrackRecorder.pause()`를 불러 상태가 `Paused`가 되고,
     * 그 뒤의 [TrackRecorder.addRawPoint]는 첫 줄이 "녹화 중이 아니면 return"이라 **그 점을 버린다.**
     * 즉 **멈춤을 유발한 점이 궤적에서 사라진다.** Android는 그 점을 남기므로, 순서를 뒤집으면
     * 같은 GPS 열로 양쪽 궤적이 달라진다 — "점 하나 차이"라 한참 못 찾는 종류다.
     *
     * @return 필터에 걸려 버려졌으면 그 이유 이름(`DropReason`), 통과했거나 녹화 중이 아니면 null.
     */
    fun intake(
        lat: Double,
        lon: Double,
        rawAccuracyMeters: Float,
        rawSpeedMps: Float,
        timeEpochMs: Long,
    ): String? {
        totalReceivedPoints++
        if (rawAccuracyMeters < 0f) invalidAccuracyPoints++

        val point = TrackPoint(
            lat = lat,
            lon = lon,
            accuracyMeters = rawAccuracyMeters.takeIf { it >= 0f } ?: TrackPoint.ACCURACY_UNKNOWN,
            speedMps = rawSpeedMps.takeIf { it >= 0f },
            timeEpochMs = timeEpochMs,
        )
        val dropReason = TrackRecorder.addRawPoint(point)?.name
        AutoPauseController.onRawPoint(point)
        return dropReason
    }

    /**
     * 러닝 끝에 한 줄 — **무효 좌표가 있었을 때만** 찍는다. 매번 `0/360`을 찍으면 금방 무시하게 된다.
     *
     * 이 경로가 실제로 얼마나 밟히는지 아무도 모른다. 흔하면 점이 대량으로 버려지는 거라 보여야 한다.
     * Android도 세션 종료에서 같은 줄을 찍는다 — 한쪽에만 있으면 "iOS에서만 생기는 문제"로 읽힌다.
     */
    fun logSummary() {
        if (invalidAccuracyPoints > 0) {
            println("[Recording] 무효 좌표 $invalidAccuracyPoints/$totalReceivedPoints")
        }
    }
}
