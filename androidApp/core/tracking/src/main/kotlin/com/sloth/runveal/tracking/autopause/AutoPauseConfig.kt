package com.sloth.runveal.tracking.autopause

import com.sloth.runveal.recording.TrackFilter

/**
 * 자동 일시정지/재개 판정 기준값 — **실측하며 바꿀 값이라 한자리에 모아 둔다**.
 *
 * 전부 [com.sloth.runveal.tracking.TrackingService]의 측위 간격 **5초**를 전제로 잡혀 있다. 간격을
 * 바꾸면 윈도우/보류 시간도 같이 다시 재야 한다.
 *
 * 원칙은 **멈춤은 둔감하게, 재개는 민감하게**다. 오탐으로 멈추면 달리는 중 시간이 멈추고, 재개를
 * 놓치면 그동안 뛴 거리가 아예 날아간다 — 뒤쪽이 더 치명적이라 재개 조건은 OR로 두 개를 둔다.
 */
object AutoPauseConfig {
    /** 멈춤 판정 윈도우. 이 길이만큼의 점이 모여야 판정을 시작한다(5초 간격이라 보통 점 두세 개). */
    const val STOP_WINDOW_MS = 8_000L

    /**
     * 윈도우 시작점 ↔ 현재 점 직선거리가 이보다 작으면 멈춘 것으로 본다.
     *
     * 정지 중 GPS 드리프트 반경이 보통 3~5m다. [TrackFilter]가 점을 버리는 거리 기준(3m)보다 넉넉히
     * 커야 노이즈에 걸리지 않는다.
     */
    const val STOP_DISTANCE_METERS = 6.0

    /** 멈춘 기준점에서 이만큼 벗어나면 재개. 멈춤 기준(6m)보다 크게 둬서 드리프트로 재개되지 않게 한다. */
    const val RESUME_DISTANCE_METERS = 8.0

    /** 점의 속도가 이 이상이면 거리와 무관하게 바로 재개(걷기 시작 정도의 속도). */
    const val RESUME_SPEED_MPS = 1.0f

    /**
     * 이 정확도를 넘는 점은 판정에 **아예 쓰지 않는다**. 기록에서 버리는 기준과 같은 값을 쓴다 —
     * 기준이 갈라지면 "기록은 안 되는데 판정은 되는" 점이 생긴다.
     */
    const val MAX_ACCURACY_METERS = TrackFilter.MAX_ACCURACY_METERS

    /**
     * 쓸 만한 점이 이 시간을 넘도록 없으면 판정을 **보류**하고 윈도우를 비운다 — 신호가 끊긴 걸
     * 멈춤으로 오판하면 안 된다.
     *
     * `GpsSignalHolder`가 "신호 약함"으로 보는 기준과 같은 15초다(그쪽 상수는 비공개라 값만 맞췄다).
     */
    const val HOLD_AFTER_NO_POINT_MS = 15_000L

    /** 러닝 시작 후 이 시간 동안은 자동 일시정지하지 않는다 — 첫 측위가 잡히기 전 오탐 방지. */
    const val START_GRACE_MS = 20_000L
}
