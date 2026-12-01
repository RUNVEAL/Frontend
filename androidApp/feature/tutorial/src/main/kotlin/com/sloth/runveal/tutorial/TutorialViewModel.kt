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
            TutorialIntent.PlaybackFinished -> setState { copy(playback = TutorialPlayback.Finished) }
            // 입장 연출이 끝나야 탭을 받고, 재생이 있는 단계는 이때 돌기 시작한다 — 디졸브가
            // 도는 동안 경로가 자라면 "기본 화면 먼저"가 무너진다.
            TutorialIntent.IntroFinished -> setState { copy(ready = true, playback = step.initialPlayback) }
            TutorialIntent.Finished -> finish()
        }
    }

    private suspend fun onTap() {
        // 입장 연출이 도는 동안은 아무 일도 하지 않는다.
        if (!currentState.ready) return
        when (currentState.playback) {
            // 기다리던 탭이 왔다 — 이 탭으로는 단계를 넘기지 않고 재생을 시작한다.
            TutorialPlayback.AwaitingTap -> setState { copy(playback = TutorialPlayback.Playing) }
            // 재생 중 탭은 삼킨다. 예전에는 "끝으로 건너뛰기"였는데, 그 탭이 그대로 다음 단계까지
            // 넘겨 버려서 연출을 못 보고 지나치는 일이 생겼다.
            TutorialPlayback.Playing -> Unit
            TutorialPlayback.Idle, TutorialPlayback.Finished -> {
                val next = currentState.step.next()
                // 다음 단계의 재생 상태는 **입장 연출이 끝날 때** 들어간다([TutorialIntent.IntroFinished]).
                if (next == null) finish() else setState { TutorialState(step = next) }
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
 * **입장 연출이 끝난 뒤** 그 단계가 들어갈 재생 상태.
 *
 * TU_06은 바로 돈다(시안이 `시작 대기 0.6초`까지 적어 뒀고, 그 말풍선은 터치를 요구하지 않는다).
 * **TU_04만 탭을 기다린다** — 첫 말풍선이 "화면을 터치해"라고 요구해서다([TutorialPlayback.AwaitingTap]).
 */
private val TutorialStep.initialPlayback: TutorialPlayback
    get() = when (this) {
        TutorialStep.Running -> TutorialPlayback.AwaitingTap
        TutorialStep.ExploreRate -> TutorialPlayback.Playing
        else -> TutorialPlayback.Idle
    }
