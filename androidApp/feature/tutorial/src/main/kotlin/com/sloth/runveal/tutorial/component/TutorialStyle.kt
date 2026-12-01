package com.sloth.runveal.tutorial.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 튜토리얼에서만 쓰는 수치. **디자인 토큰에 없는 값들**이라 한자리에 모은다(iOS `TutorialStyle.swift`와
 * 같은 자리). 토큰에 있는 값은 여기 두지 않는다 — 색·간격·글자는 `RunvealTheme`에서 가져온다.
 */
object TutorialStyle {

    /**
     * 화면을 어둡게 덮는 농도.
     *
     * **`bg/scrim` 토큰(60%)을 쓰면 안 된다 — 40%다.** 시안의 레이어 이름이 `bg/scrim`이라 헷갈리기
     * 쉬운데 값은 `rgba(14,14,14,0.4)`이고(`3072:34470`·`3072:34275`·`3072:33671`에서 모두 확인),
     * 아래 화면이 "지금 쓰는 앱"으로 읽혀야 해서 다이얼로그만큼 어둡게 덮지 않는다.
     */
    val scrim: Color = Color(0xFF0E0E0E).copy(alpha = 0.4f)

    /** 강조 링 선 두께. 모양은 `radius/full`이라 대상 크기에 따라 원도 되고 알약도 된다. */
    val ringStroke = 2.dp

    /** 말풍선 모서리 — 토큰에 없는 값이다(8·16·24·32·full뿐). */
    val bubbleRadius = 20.dp

    /** 말풍선 꼬리. 레이아웃 크기에는 안 들어가고 본체 밖으로 나간다. */
    val bubbleTailWidth = 16.dp
    val bubbleTailHeight = 9.dp

    /** 꼬리 끝과 가리키는 대상 사이 틈(시안 7~11, 가운데값). */
    val bubbleTailGap = 9.dp

    /** TU_07 마무리 카드의 좌우 여백 — 화면 여백(16)보다 안쪽이라 토큰을 쓰지 않는다. */
    val finishCardSideMargin = 32.dp

    /**
     * 화면 아래 UI를 들어올리는 높이 — **"튜토리얼 건너뛰기" 자리를 비우려고** 시안이 올려 둔 값이다.
     * 앱 화면에는 그 버튼이 없어서 바닥에 붙어 있는데, 튜토리얼에서는 그대로 두면 건너뛰기 글자가
     * 탭바·패널 위에 겹친다.
     *
     * 시안 값(360x800 기준, 내비게이션 바 24): 탭바 아래끝 728 → 앱의 768에서 **40** 위,
     * 코스 만들기 패널 아래끝 714 → **54** 위. 두 값이 다른 건 시안이 손으로 놓아서다 — 각 화면의
     * 시안을 그대로 따른다.
     */
    val homeBottomLift = 40.dp

    /**
     * 코스 만들기 패널(TU_02)·추천 코스 카드 줄(TU_03)이 함께 쓰는 값. 시안 수치는 두 화면이 조금
     * 다른데(패널 714, 카드 707) 손으로 놓은 차이라, **양 플랫폼이 54 하나로 맞추기로 했다.**
     */
    val makeCoursePanelLift = 54.dp


    /**
     * 단계 → 단계 전환(무대 통째 크로스페이드).
     *
     * 시안에 없는 값이고 **양 플랫폼이 길이와 순서만 맞추기로 한 수치**다. 전환이 없으면 지도가
     * 통째로 갈려 화면이 뚝뚝 끊겨 보인다.
     */
    const val STAGE_FADE_MILLIS = 250

    /**
     * 말풍선·강조 링이 들어오는 시간과, 무대보다 **늦게** 시작하는 간격.
     *
     * 전부 같은 순간에 바뀌면 250ms라도 산만하다 — 무대가 먼저 자리 잡고 설명이 붙는 순서를 만든다.
     */
    const val ACCENT_FADE_MILLIS = 150
    const val ACCENT_FADE_DELAY_MILLIS = 100

    /** 한 무대 안에서 말풍선 문구가 갈릴 때(TU_04 ①→②) 크로스페이드. */
    const val BUBBLE_SWAP_MILLIS = 150

    /** TU_06 — 첫 그림을 그대로 두고 기다리는 시간. 시안이 적어 둔 유일한 시간 값이다. */
    const val EXPLORE_START_HOLD_MILLIS = 600L

    /**
     * TU_06 — 단계 하나가 머무는 시간. **시안에 없는 값이라 정한 것이다.** 네 단계가 3.2초에 끝나
     * 말풍선을 읽는 동안 지도가 다 밝아진다. 길면 두 번째로 보는 사람이 기다리고, 짧으면 숫자가
     * 튄다.
     */
    const val EXPLORE_STAGE_MILLIS = 800L

    /**
     * TU_04 — 경로가 자라는 총 시간과 분할.
     *
     * **시안 8컷을 그대로 8단계로 쓰지 않는다** — 그건 키프레임이지 재생 단위가 아니고, 선이 자라는
     * 건 연속 동작이라 8번에 나눠 그리면 끊겨 보인다. 100ms(초당 10번)면 경로 GeoJSON을 다시 먹여도
     * 부담이 없고 눈에는 이어진다.
     */
    const val RUN_GROW_TOTAL_MILLIS = 4_000L
    const val RUN_GROW_STEPS = 40


    /**
     * TU_04 — 말풍선이 ①("화면을 터치해...")에서 ②("새로운 길은 노란색...")로 바뀌는 단계.
     *
     * ①은 재생이 시작되기 **전**에 탭을 기다리며 서 있으므로, 이 값이 가르는 건 **성장 구간
     * 앞머리의 말풍선 없는 한 컷**(시안 컷2)이다. 8컷 중 한 컷이라 `runSteps / 8`이고, iOS
     * `TutorialStyle.swift`도 같은 식을 쓴다.
     */
    const val RUN_BUBBLE_SWITCH_STEP = RUN_GROW_STEPS / 8

    /**
     * TU_04 — 화면에 담는 코스 구간.
     *
     * **5.2km 전체를 4초에 지나가지 않는다.** 시안 8컷이 움직이는 거리는 한 화면 남짓이고, 하단
     * 패널 수치도 `0.00km / 0%`로 내내 멈춰 있다 — 러닝 전체가 아니라 "달린 만큼 금색으로 칠해진다"를
     * 보여 주는 한 토막이다. 500m면 길 단위 줌(`RECORDING_ZOOM` 언저리)에서 지도에 꽉 차고, 4초
     * 동안 선이 자라는 게 눈으로 따라갈 만한 속도가 된다.
     */
    const val RUN_PREVIEW_METERS = 500.0
}
