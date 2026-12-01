package com.sloth.runveal.tutorial.contract

import com.sloth.runveal.tutorial.TutorialStep
import com.sloth.runveal.ui.mvi.UiEffect
import com.sloth.runveal.ui.mvi.UiIntent
import com.sloth.runveal.ui.mvi.UiState

sealed interface TutorialIntent : UiIntent {
    /** 받아 줄 자리를 눌렀다 — 강조 대상이 있는 단계는 **그 대상 안**을 누른 것만 여기로 온다. */
    data object Tapped : TutorialIntent

    /** 그 단계의 자동 재생이 끝까지 돌았다(TU_04 경로 자라기, TU_06 탐험률 카운팅). */
    data object PlaybackFinished : TutorialIntent

    /** 입장 연출(전환 → 기본 화면 → 딤·말풍선·링 디졸브)이 끝났다 — 그동안 막아 둔 탭을 받기
     * 시작하고, 재생이 있는 단계는 이때 돌기 시작한다. */
    data object IntroFinished : TutorialIntent

    /** "튜토리얼 건너뛰기"(TU_01~06) 또는 "시작하기"(TU_07) — 둘 다 튜토리얼을 끝낸다. */
    data object Finished : TutorialIntent
}

/**
 * 그 단계 안 재생이 지금 어디에 있는지. 단계가 컷을 들고 있지 않은 이유는 [TutorialStep] KDoc에
 * 적어 뒀다 — 컷은 각 단계 화면이 자기 안에서 다룬다.
 *
 * **[Idle]과 [Finished]를 가르는 이유**: 둘 다 "재생 중이 아니다"지만 그림이 다르다. 입장 연출
 * 중인 TU_04는 경로가 **아직 하나도 없고**, 끝난 TU_04는 **끝까지 자란** 상태다. 하나로 합치면
 * 입장하자마자 다 자란 경로가 비친다.
 */
enum class TutorialPlayback {
    /** 아직 시작 전 — 재생이 없는 단계(TU_01·02·03·05·07)이거나, 입장 연출이 안 끝났다. */
    Idle,

    /**
     * 탭을 기다린다 — TU_04뿐이다. 그 단계의 첫 말풍선이 "화면을 터치해"라고 **직접 요구**하는데
     * 안 눌러도 흘러가면 안내와 어긋난다. 나머지 단계는 사람이 컷에 갇히지 않게 자동으로 돈다.
     */
    AwaitingTap,

    /** 도는 중. **이때 누른 탭은 무시한다** — 건너뛰기로 쓰면 다음 단계까지 넘어가 버린다. */
    Playing,

    /** 끝까지 돌았다. 탭하면 다음 단계로 간다. */
    Finished,
}

/**
 * [ready]는 **입장 연출이 끝나 탭을 받을 수 있는지**다(전환 300 → 기본 화면 800 → 디졸브 300).
 * 그동안 탭을 삼킨다 — 안 막으면 연출이 도는 사이에 단계가 둘씩 넘어간다. 화면이 아니라 **여기서**
 * 막는 이유는, 화면 쪽 플래그는 "상태가 바뀐 순간"과 "그 변화를 Compose가 본 순간" 사이가 비어
 * 그 틈으로 다음 탭이 새기 때문이다. 하단 "튜토리얼 건너뛰기"만 이 문을 안 거친다.
 */
data class TutorialState(
    val step: TutorialStep = TutorialStep.Home,
    val playback: TutorialPlayback = TutorialPlayback.Idle,
    val ready: Boolean = false,
) : UiState

sealed interface TutorialEffect : UiEffect {
    data object NavigateToHome : TutorialEffect
}
