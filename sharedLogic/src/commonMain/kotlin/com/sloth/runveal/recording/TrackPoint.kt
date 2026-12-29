package com.sloth.runveal.recording

/** GPS에서 받은 위치 점 하나 — `docs/running/recording-lifecycle.md` §4.1. */
data class TrackPoint(
    val lat: Double,
    val lon: Double,

    /**
     * 수평 정확도(m). **"모름"을 `null`로 두지 않고 임계값보다 큰 값으로 받는다** — 플랫폼 진입에서
     * 그렇게 바꿔 넣는다(Android `hasAccuracy()` false, iOS `horizontalAccuracy` 음수).
     *
     * 속도와 달리 타입을 안 가른 건 **"모름"과 "나쁨"의 처방이 같기 때문**이다: 둘 다
     * [TrackFilter]가 버리고 판정기가 제외한다. 큰 값으로 넣으면 **새 분기 없이** 기존 장치가
     * 그대로 받는다.
     */
    val accuracyMeters: Float,

    /**
     * 순간 속도(m/s). **`null`은 "이 점의 속도를 모른다"**는 뜻이고 **"0이었다"와 다르다.**
     *
     * 양쪽 플랫폼이 "모름"을 줄 수 있다 — Android는 `Location.hasSpeed()`가 false일 때,
     * iOS는 `CLLocation.speed`가 음수일 때다. 예전에는 둘 다 **0으로 기록했는데**, 그러면
     * "속도가 2km/h 미만이면 멈춤" 같은 판정이 **속도를 못 재는 모든 순간을 멈춤으로** 읽는다.
     * 하필 그게 GPS가 나쁠 때라, 측위가 나빠질 때마다 멈추는 기능이 된다(2026-12-28).
     *
     * 타입으로 가른 이유: 새 자동 일시정지 사양에 **"속도를 모르면 거리로 판정"** 분기가 있다.
     * 한 군데라도 빠뜨리면 조용히 어긋나므로 컴파일러가 전 사이트를 짚게 했다.
     * (정확도는 반대로 타입을 안 바꿨다 — "모름"과 "나쁨"의 처방이 같아서다. [accuracyMeters] 참고.)
     */
    val speedMps: Float?,
    val timeEpochMs: Long,
) {
    companion object {
        /**
         * 정확도를 모르거나 **좌표 자체가 무효**일 때 [accuracyMeters]에 넣는 값.
         *
         * `null`을 쓰지 않는 이유는 [accuracyMeters] KDoc에 있다 — "모름"과 "나쁨"의 처방이 같다.
         * 임계([TrackFilter.MAX_ACCURACY_METERS], 20m)를 넘기기만 하면 되는데 `Float.MAX_VALUE`
         * 대신 **9999**를 쓴다: 저널은 사람이 읽는 텍스트라, 크래시 복구를 들여다볼 때 `9999`는
         * 한눈에 "모름"이고 `3.4028235E38`은 "뭐가 오버플로했나"로 읽힌다.
         *
         * **소비처는 비교뿐이고 산술이 없다**(`TrackFilter`·`AutoPauseDetector`·`GpsSignalHolder`) —
         * 큰 값을 넣어도 터질 자리가 없다는 걸 확인하고 고른 값이다.
         *
         * **양쪽 플랫폼이 이 상수를 참조한다.** 생값을 각자 박으면 한쪽만 바꿨을 때 조용히 갈라진다.
         */
        const val ACCURACY_UNKNOWN = 9999f
    }
}
