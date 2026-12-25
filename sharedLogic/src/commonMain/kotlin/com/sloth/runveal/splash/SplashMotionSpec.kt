package com.sloth.runveal.splash

/**
 * 스플래시(L0-1) 모션 값 한 곳 — Android `feature:main`의 `SplashScreen`과 iOS `SplashScreen.swift`가
 * **같은 숫자를 여기서만** 읽는다. 한쪽에 적어 두면 두 화면이 조용히 갈린다.
 *
 * **UI 타입을 쓰지 않는다.** 시간은 ms `Int`, 거리는 dp(=pt) `Float`, 색은 ARGB `Long`, 좌표와
 * 베지어 계수는 `Float`다 — `Duration`·`Color`·`Dp` 같은 플랫폼 타입을 넣으면 공용 모듈이 한쪽
 * 프레임워크에 묶인다. Swift에서는 `SplashMotion.swift`가 이 값을 `Double`로 바꿔 받는다
 * (`RunvealMapConfig.swift`가 `MapConfig`를 감싸는 것과 같은 모양이다).
 *
 * 로띠(`runveal_splash.json`)는 **파일에 모션이 내장돼 있어** 여기서 다루지 않는다 — 1회 재생하고
 * 마지막 프레임을 유지하는 것만 각 화면이 보장한다([LOTTIE_DURATION_MS]는 참고값이다).
 *
 * 값의 출처는 사용자가 준 모션 구성 문서다(2026-12-17 확정). **임의로 바꾸지 마라** — 바꿔야 할
 * 이유가 보이면 제안부터 한다.
 */
object SplashMotionSpec {

    // ─────────────────────────── 배경 ───────────────────────────

    /**
     * 스플래시 배경 단색 — **앱 캔버스 토큰(`bg.canvas` #0E0E0E)이 아니다.**
     *
     * OS 스플래시(런처 → 첫 프레임)도 같은 값으로 맞춘다. 그 경계가 눈에 띄는 쪽이라 거기를
     * 없애는 선택이고, 스플래시 → 홈은 페이드아웃으로 넘어가서 2단계 차이가 보이지 않는다.
     * 토큰에 없는 색이라 각 플랫폼에서 로컬 상수로 쓴다 — `bg.canvas`를 고치면 앱 전체가 바뀐다.
     */
    const val BACKGROUND_ARGB: Long = 0xFF0B0B0B

    // ─────────────────────── 그라디언트(번짐) ───────────────────────

    /** 번짐 시작 시각(ms) — 화면이 뜨자마자다. */
    const val GLOW_DELAY_MS: Int = 0

    /** 번짐 길이(ms). */
    const val GLOW_DURATION_MS: Int = 1200

    /** 번짐 동안 그라디언트 레이어 투명도 0 → 1. */
    const val GLOW_ALPHA_FROM: Float = 0f
    const val GLOW_ALPHA_TO: Float = 1f

    /** 번짐 동안 위치 (+24, −24)dp → (0, 0)dp. 우상단에서 흘러들어오는 느낌을 만든다. */
    const val GLOW_OFFSET_X_FROM_DP: Float = 24f
    const val GLOW_OFFSET_Y_FROM_DP: Float = -24f

    /**
     * 번짐 동안 크기 1.08 → 1.0. **기준점은 우상단**([SCALE_ORIGIN_X]/[SCALE_ORIGIN_Y]) —
     * 빛이 들어오는 쪽을 고정해야 번지는 방향이 유지된다.
     */
    const val GLOW_SCALE_FROM: Float = 1.08f
    const val GLOW_SCALE_TO: Float = 1f

    /** 크기 변환 기준점 — (1, 0) = 우상단. */
    const val SCALE_ORIGIN_X: Float = 1f
    const val SCALE_ORIGIN_Y: Float = 0f

    // ─────────────────── 그라디언트(숨쉬기, 대기 중) ───────────────────

    /**
     * 번짐이 끝난 뒤 그라디언트가 숨 쉬는 투명도 배율 1 ↔ 0.8. 준비가 늦어 스플래시에 머무는
     * 동안 화면이 멈춰 보이지 않게 하는 것이라 **번짐이 끝난 뒤에 시작한다**([GLOW_DURATION_MS]).
     *
     * 그라디언트 레이어의 최종 투명도는 `번짐 × 숨쉬기`다.
     *
     * **홈으로 넘어가는 중에도 끄지 마라** — 1로 되돌리면 그 순간 번쩍인다.
     */
    const val BREATH_ALPHA_FROM: Float = 1f
    const val BREATH_ALPHA_TO: Float = 0.8f

    /** 숨쉬기 한 **왕복**(1 → 0.8 → 1) 길이(ms). 편도는 그 절반이다. */
    const val BREATH_ROUND_TRIP_MS: Int = 2400

    // ──────────────────────────── 문구 ────────────────────────────

    /** 문구가 들어오기 시작하는 시각(ms) — 번짐이 끝나는 시점과 같다. */
    const val TEXT_DELAY_MS: Int = 1200

    /** 문구가 들어오는 길이(ms). */
    const val TEXT_DURATION_MS: Int = 600

    /** 문구 투명도 0 → 1. */
    const val TEXT_ALPHA_FROM: Float = 0f
    const val TEXT_ALPHA_TO: Float = 1f

    /** 문구가 아래(+8dp)에서 제자리(0dp)로 올라온다. */
    const val TEXT_OFFSET_Y_FROM_DP: Float = 8f

    // ─────────────────────────── 홈 전환 ───────────────────────────

    /** 홈으로 넘어갈 때 화면 전체 투명도 1 → 0에 걸리는 시간(ms). */
    const val EXIT_DURATION_MS: Int = 350

    /**
     * 들어오는 모션이 **전부 끝나는** 시각(ms) — 스플래시 최소 노출이다.
     *
     * **상수로 박지 않는다.** 번짐·문구 길이에서 계산되는 값이라, 그 숫자를 고치면 여기도 따라와야
     * 한다. 뒤에 붙는 [TEXT_SETTLE_MS]는 문구가 다 뜬 뒤 눈이 머무는 시간이다.
     *
     * 2200은 임의의 하한이 아니다 — 줄이자는 건 **"애니메이션을 중간에 자르자"** 와 같은 말이다
     * (2026-12-17 사용자: "최소 노출은 항상 애니메이션이 1차로 다 보여져야 한다").
     */
    val minimumVisibleMs: Int get() = TEXT_DELAY_MS + TEXT_DURATION_MS + TEXT_SETTLE_MS

    /**
     * 문구가 다 뜬 뒤 눈이 머무는 시간(ms) — [minimumVisibleMs]의 마지막 항이다.
     *
     * **600이 아니라 400이다.** 원래 구성 문서에는 "문구 끝 + 600"으로 적혀 있었는데 그러면
     * 1200 + 600 + 600 = **2400**이 되어, 같은 문서가 여러 번 못박은 **2200**과 어긋났다.
     * 2026-12-17에 사용자가 **2200 / 여백 400**으로 확정했다. 2200은 로띠가 끝나는
     * [LOTTIE_DURATION_MS](2050)의 150ms 뒤라 "애니메이션 1차가 다 보인 시점"과도 맞는다.
     *
     * 600으로 되돌리지 마라 — `SplashMotionSpecTest`가 막는다.
     */
    const val TEXT_SETTLE_MS: Int = 400

    /**
     * 로띠 1회 길이(ms) — 123프레임 @60fps. **참고값이다.**
     *
     * 화면은 이 숫자로 기다리지 않는다. 로띠 완료 콜백을 쓴다 — 에셋이 바뀌면 길이가 달라지고,
     * 로드가 느리면 실제 완료는 더 뒤다. [minimumVisibleMs](2200)가 지금은 이 값보다 커서 묻히지만,
     * **콜백 대기를 지우면 안 된다**(그 이유는 각 화면의 전환 조건 주석에 있다).
     */
    const val LOTTIE_DURATION_MS: Int = 2050

    // ─────────────────────── 그라디언트 색·좌표 ───────────────────────

    /**
     * 그라디언트 시작색 `#FBEFBC` 30%.
     *
     * 알파가 `0x4D`(77/255 = 0.30196)라 예전 코드의 `copy(alpha = 0.3f)`와 **1/255 미만** 다르다.
     * 눈에 안 보이는 차이이고 시안이 `0x4D`로 명시해서 그대로 간다 — "왜 0.3이 아니지"로 되돌리지
     * 마라.
     */
    const val GRADIENT_START_ARGB: Long = 0x4DFBEFBC

    /**
     * 그라디언트 끝색 `#958E70` 0%.
     *
     * **알파가 0이어도 RGB를 버리면 안 된다.** 그라디언트는 두 끝점을 비premultiplied RGBA로
     * 보간하므로 끝점의 RGB가 **중간 색에 섞인다** — `Color.Transparent`(투명한 **검정**)로 줄이면
     * 중간이 검정으로 끌려가 탁해진다. 시안이 굳이 `#958E70`을 적어 둔 이유다.
     */
    const val GRADIENT_END_ARGB: Long = 0x00958E70

    /**
     * 그라디언트 시작·끝 좌표 — **화면 크기 대비 비율**이다(0,0 = 좌상단 / 1,1 = 우하단).
     *
     * `x = 1.10`이 1을 넘는 건 오타가 아니라 **화면 밖에서 시작한다**는 뜻이다. 우상단 바깥에서
     * 좌하단으로 흐른다(대략 215°). 고정 각도가 아니라 비율이라 **화면비에 따라 각도가 조금씩
     * 달라진다** — 9:20에서 약 214.0°, 1080x2340에서 약 214.7°다. 시안이 비율로 준 값이라 그대로
     * 쓴다.
     */
    const val GRADIENT_START_X: Float = 1.10f
    const val GRADIENT_START_Y: Float = 0.10f
    const val GRADIENT_END_X: Float = 0.35f
    const val GRADIENT_END_Y: Float = 0.60f

    // ──────────────────────────── 이징 ────────────────────────────

    /** **들어오는** 모션 전부 — `cubic-bezier(0.33, 1, 0.68, 1)`. */
    const val EASE_OUT_CUBIC_X1: Float = 0.33f
    const val EASE_OUT_CUBIC_Y1: Float = 1f
    const val EASE_OUT_CUBIC_X2: Float = 0.68f
    const val EASE_OUT_CUBIC_Y2: Float = 1f

    /** **나가는** 모션과 숨쉬기 — `cubic-bezier(0.65, 0, 0.35, 1)`. */
    const val EASE_IN_OUT_X1: Float = 0.65f
    const val EASE_IN_OUT_Y1: Float = 0f
    const val EASE_IN_OUT_X2: Float = 0.35f
    const val EASE_IN_OUT_Y2: Float = 1f

    // ───────────────────────── 모션 줄이기 ─────────────────────────

    /**
     * 모션 줄이기가 켜졌을 때 쓰는 길이(ms) — **이동·확대·숨쉬기는 아예 없고 투명도만** 이 시간에
     * 걸린다.
     *
     * OS의 애니메이션 배율 0에 기대지 않는다. 배율이 0이면 tween이 **즉시** 끝나 버려서 "투명도만
     * 200ms"가 되지 않는다 — 각 플랫폼이 설정을 직접 읽어 분기한다.
     */
    const val REDUCED_MOTION_DURATION_MS: Int = 200
}
