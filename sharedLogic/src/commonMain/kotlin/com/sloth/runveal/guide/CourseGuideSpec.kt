package com.sloth.runveal.guide

/**
 * 코스 길안내 배너(C0-1)가 쓰는 수치 한 곳 — Android와 iOS가 **같은 화면을 내야** 해서 공용이다.
 *
 * 여기 있는 건 **판정 기준**이지 표현값이 아니다. 거리 반올림과 "잠시 후" 전환, 이탈 5초 연속
 * 판정까지 [CourseGuideEngine]이 끝내서 양쪽 UI에는 **이미 정해진 결과**([CourseGuidance])만
 * 간다 — 플랫폼마다 따로 계산하면 경계에서 두 화면이 갈린다.
 *
 * **GPS 정확도 기준은 여기 없다.** `TrackFilter.MAX_ACCURACY_METERS`(20m)를 그대로 쓴다 —
 * 그 주석이 경고하듯 기준이 갈라지면 "기록은 버려지는데 안내는 뜨는" 상태가 생긴다.
 */
object CourseGuideSpec {

    // ───────────────────── 회전 산출 (2026-12-18 제안값) ─────────────────────

    /**
     * 아래 여섯 값은 **제안값이고 확정이 아니다 — 실제 코스로 돌려 보고 조정해야 한다.**
     * 설계서가 "살짝 꺾이는 길은 안내하지 않음"만 정했고 숫자는 열어 뒀다.
     */

    /** 회전을 찾기 전에 코스를 이 간격으로 다시 샘플링한다. 서버 경로는 정점 간격이 제각각이라
     * 그대로 보면 간격이 촘촘한 구간에서만 각이 잘게 쪼개진다. */
    const val RESAMPLE_STEP_METERS: Double = 5.0

    /**
     * 꺾임을 재는 **창 반경**(m) — 이게 이 알고리즘의 핵심이다.
     *
     * 정점 하나의 꺾임을 보면 **커브마다 "우회전"이 뜬다.** 서버가 도로망을 따라 경로를 메우면서
     * 곡선도 정점으로 촘촘히 쪼개 놓기 때문이다. 들어오는 방위각을 `i−15m → i`, 나가는 방위각을
     * `i → i+15m`로 재면 반경 큰 커브는 각이 창 전체에 분산돼 임계 아래로 내려가고, 교차로의
     * 급격한 꺾임만 남는다.
     */
    const val BEARING_WINDOW_METERS: Double = 15.0

    /** 이 각(도)을 넘어야 회전으로 본다. 미만은 "살짝 꺾이는 길"이라 안내하지 않는다. */
    const val TURN_THRESHOLD_DEGREES: Double = 40.0

    /** 이 각을 넘으면 유턴이다. **코스 구조(순환 여부)는 보지 않는다** — `selectedCourseIsLoop`가
     * true여도 반환점이 어디인지 알 수 없고, 비순환 코스에도 유턴은 있다. */
    const val U_TURN_THRESHOLD_DEGREES: Double = 150.0

    /** 이 거리 안에 연속으로 뜬 후보는 한 번의 회전으로 합친다(각이 가장 큰 점이 대표). */
    const val TURN_MERGE_METERS: Double = 30.0

    /** 대표끼리 이 거리보다 가까우면 뒤쪽을 버린다 — 안내가 겹쳐 뜨는 걸 막는다. */
    const val TURN_MIN_GAP_METERS: Double = 50.0

    // ───────────────────────── 안내 표시 (설계서 10번) ─────────────────────────

    /** 코스상 남은 거리가 이 값 이하일 때 안내를 띄운다. */
    const val GUIDE_VISIBLE_METERS: Double = 50.0

    /** 이 값 이하면 거리 대신 "잠시 후"다. 초과면 [DISTANCE_ROUNDING_METERS] 단위 반올림. */
    const val IMMINENT_METERS: Double = 15.0

    /** 표시 거리 반올림 단위(m). */
    const val DISTANCE_ROUNDING_METERS: Int = 10

    // ───────────────────────── 이탈·복귀 (설계서 6번) ─────────────────────────

    /** 코스선에서 이 거리 이상 떨어진 상태가 [SUSTAIN_MILLIS] 이상이면 이탈이다. */
    const val OFF_COURSE_METERS: Double = 40.0

    /** 코스선 이 거리 안으로 돌아온 상태가 [SUSTAIN_MILLIS] 이상이면 배너를 내린다. */
    const val BACK_ON_COURSE_METERS: Double = 25.0

    /**
     * 이탈·복귀를 확정하기까지 **연속으로** 유지돼야 하는 시간(ms).
     *
     * **체감은 이보다 느릴 수 있다.** 위치가 5초 간격으로 들어오므로 이 창에 들어오는 표본이
     * **둘뿐**이고, 거리 조건을 벗어나거나 정확도 20m를 못 넘긴 위치가 **하나만 끼어도 다시
     * 측정**한다(설계서 6번). 실제로는 10~15초가 걸릴 수 있다 — "이탈 배너가 느리다"가 올라오면
     * 원인은 여기다.
     */
    const val SUSTAIN_MILLIS: Long = 5_000L

    /**
     * 목적지 도착 배너가 떠 있는 시간(ms) — 완주 시점부터 잰다.
     *
     * "최초 노출부터 5초 후 종료, **가려져 있어도 타이머는 초기화하지 않는다**"(설계서 9번).
     * 그래서 "보이기 시작한 시각"이 아니라 **완주한 시각**이 기준이다 — 더 높은 우선순위 배너에
     * 가려져 있던 시간도 이 5초에 포함된다.
     */
    const val DESTINATION_BANNER_MILLIS: Long = 5_000L

    // ───────────────────────── 투영 창 ─────────────────────────

    /**
     * 현위치를 코스선에 투영할 때 살피는 창 — 확정된 진행 지점에서 뒤로 이만큼, 앞으로
     * [PROJECTION_AHEAD_METERS]만큼.
     *
     * 창이 필요한 이유는 `CourseProgressTracker`의 룩어헤드와 같다 — **왕복이 겹치는 순환 코스**
     * 에서는 창이 없으면 투영이 반대편 선분에 붙어 남은 거리가 튄다.
     */
    const val PROJECTION_BEHIND_METERS: Double = 50.0
    const val PROJECTION_AHEAD_METERS: Double = 300.0
}
