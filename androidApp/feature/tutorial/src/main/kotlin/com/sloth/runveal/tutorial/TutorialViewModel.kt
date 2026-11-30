package com.sloth.runveal.tutorial

import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.tutorial.contract.TutorialEffect
import com.sloth.runveal.tutorial.contract.TutorialIntent
import com.sloth.runveal.tutorial.contract.TutorialState
import com.sloth.runveal.ui.mvi.MviViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TutorialViewModel : MviViewModel<TutorialIntent, TutorialState, TutorialEffect>(
    initialState = TutorialState(),
) {
    private val tutorialStore = TutorialStore(RunvealDatabaseProvider.database)

    override suspend fun handleIntent(intent: TutorialIntent) {
        when (intent) {
            TutorialIntent.Tapped -> onTap()
            TutorialIntent.PlaybackFinished -> setState { copy(playing = false) }
            TutorialIntent.Finished -> finish()
        }
    }

    private suspend fun onTap() {
        // 재생 중이면 끝 상태로 건너뛴다 — 이 탭으로는 단계를 넘기지 않는다.
        if (currentState.playing) {
            setState { copy(playing = false) }
            return
        }
        val next = currentState.step.next()
        if (next == null) finish() else setState { TutorialState(step = next, playing = next.autoPlays) }
    }

    /** "봤다"를 **먼저 적고** 넘어간다 — 적기 전에 화면을 떠나면 다음 실행에 또 보여주게 된다. */
    private suspend fun finish() {
        withContext(Dispatchers.IO) { tutorialStore.markCompleted() }
        sendEffect(TutorialEffect.NavigateToHome)
    }
}

/** 그 단계에 들어가는 순간 자동 재생이 시작되는지 — 경로가 자라고(TU_04) 탐험률이 오른다(TU_06). */
private val TutorialStep.autoPlays: Boolean
    get() = this == TutorialStep.Running || this == TutorialStep.ExploreRate
