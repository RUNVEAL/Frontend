package com.sloth.runveal.tutorial.contract

import com.sloth.runveal.tutorial.TutorialStep
import com.sloth.runveal.ui.mvi.UiEffect
import com.sloth.runveal.ui.mvi.UiIntent
import com.sloth.runveal.ui.mvi.UiState

sealed interface TutorialIntent : UiIntent {
    /** 화면 아무 데나 눌렀다. 재생 중이면 끝으로 건너뛰고, 아니면 다음 단계로 간다. */
    data object Tapped : TutorialIntent

    /** 그 단계의 자동 재생이 끝까지 돌았다(TU_04 경로 자라기, TU_06 탐험률 카운팅). */
    data object PlaybackFinished : TutorialIntent

    /** "튜토리얼 건너뛰기"(TU_01~06) 또는 "시작하기"(TU_07) — 둘 다 튜토리얼을 끝낸다. */
    data object Finished : TutorialIntent
}

/**
 * [playing]은 **그 단계 안의 자동 재생이 도는 중인지**다. 단계가 컷을 들고 있지 않은 이유는
 * [TutorialStep] KDoc에 적어 뒀다 — 컷은 각 단계 화면이 자기 안에서 다룬다.
 *
 * 탭 한 번의 뜻이 [playing]에 따라 갈린다: 재생 중이면 **끝으로 건너뛰기**, 끝난 뒤면 **다음 단계**.
 * 두 번째로 보는 사람이 8컷·7컷을 끝까지 봐야만 넘어갈 수 있으면 갇히기 때문이고, TU_04 첫
 * 말풍선이 "화면을 터치해"라고 직접 요구하는데 그 탭이 아무 일도 안 하면 안내와 어긋나기 때문이다.
 */
data class TutorialState(
    val step: TutorialStep = TutorialStep.Home,
    val playing: Boolean = false,
) : UiState

sealed interface TutorialEffect : UiEffect {
    data object NavigateToHome : TutorialEffect
}
