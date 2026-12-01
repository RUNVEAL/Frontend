package com.sloth.runveal.tutorial

import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.tutorial.contract.TutorialEffect
import com.sloth.runveal.tutorial.contract.TutorialIntent
import com.sloth.runveal.tutorial.contract.TutorialPlayback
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
            TutorialIntent.PlaybackFinished -> setState { copy(playback = TutorialPlayback.None) }
            TutorialIntent.TransitionFinished -> setState { copy(transitioning = false) }
            TutorialIntent.Finished -> finish()
        }
    }

    private suspend fun onTap() {
        // 전환이 도는 동안은 아무 일도 하지 않는다.
        if (currentState.transitioning) return
        when (currentState.playback) {
            // 기다리던 탭이 왔다 — 이 탭으로는 단계를 넘기지 않고 재생을 시작한다.
            TutorialPlayback.AwaitingTap -> setState { copy(playback = TutorialPlayback.Playing) }
            // 재생 중이면 끝 상태로 건너뛴다 — 이 탭으로도 단계를 넘기지 않는다.
            TutorialPlayback.Playing -> setState { copy(playback = TutorialPlayback.None) }
            TutorialPlayback.None -> {
                val next = currentState.step.next()
                if (next == null) {
                    finish()
                } else {
                    setState { TutorialState(step = next, playback = next.initialPlayback, transitioning = true) }
                }
            }
        }
    }

    /** "봤다"를 **먼저 적고** 넘어간다 — 적기 전에 화면을 떠나면 다음 실행에 또 보여주게 된다. */
    private suspend fun finish() {
        withContext(Dispatchers.IO) { tutorialStore.markCompleted() }
        sendEffect(TutorialEffect.NavigateToHome)
    }
}

/**
 * 그 단계에 들어가는 순간의 재생 상태.
 *
 * TU_06은 바로 돈다(시안이 `시작 대기 0.6초`까지 적어 뒀고, 그 말풍선은 터치를 요구하지 않는다).
 * **TU_04만 탭을 기다린다** — 첫 말풍선이 "화면을 터치해"라고 요구해서다([TutorialPlayback.AwaitingTap]).
 */
private val TutorialStep.initialPlayback: TutorialPlayback
    get() = when (this) {
        TutorialStep.Running -> TutorialPlayback.AwaitingTap
        TutorialStep.ExploreRate -> TutorialPlayback.Playing
        else -> TutorialPlayback.None
    }
