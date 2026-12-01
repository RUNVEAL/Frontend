package com.sloth.runveal.tutorial

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sloth.runveal.designsystem.component.button.RunvealButton
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroup
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupSingle
import com.sloth.runveal.designsystem.component.button.RunvealButtonStyle
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.tutorial.component.TutorialStepContent
import com.sloth.runveal.tutorial.component.TutorialStyle
import com.sloth.runveal.tutorial.contract.TutorialEffect
import com.sloth.runveal.tutorial.contract.TutorialIntent
import com.sloth.runveal.tutorial.contract.TutorialPlayback
import com.sloth.runveal.ui.mvi.CollectEffect

/**
 * 온보딩 직후 한 번 보는 7단계 안내([TutorialStep]).
 *
 * **기존 화면에 "튜토리얼 모드"를 심지 않는다** — 홈·코스 추천·러닝 화면과 그 ViewModel은 건드리지
 * 않고, 여기서 같은 그림을 따로 그린다. 그 화면들은 서버·GPS·DB를 타기 때문에, 설치 직후 아무
 * 데이터도 없는 상태에서 "달린 것처럼" 보이게 하려면 분기가 사방으로 번진다.
 *
 * **화면 어디를 눌러도 넘어간다**(단계 안에서 재생 중이면 그 재생을 끝으로 건너뛴다 —
 * [com.sloth.runveal.tutorial.contract.TutorialState] 참고). 하단 버튼은 TU_01~06이
 * "튜토리얼 건너뛰기"(Text), TU_07이 금색 "시작하기"인데 **하는 일은 같다** — "봤다"로 적고 홈으로
 * 간다. 두 경우를 가르지 않는 이유는 [TutorialStore] 주석에 있다.
 */
@Composable
fun TutorialScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TutorialViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            TutorialEffect.NavigateToHome -> onFinished()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RunvealTheme.colors.bg.canvas)
            // 버튼이 아닌 곳 어디든 — 버튼이 먼저 받고 남은 탭만 여기로 온다.
            .pointerInput(Unit) {
                detectTapGestures { viewModel.onIntent(TutorialIntent.Tapped) }
            },
    ) {
        // 단계가 갈릴 때 무대를 통째로 크로스페이드한다 — 지도까지 한 번에 갈리면 화면이 뚝뚝
        // 끊겨 보인다. 전환 동안 지도 뷰가 둘 살아 있지만 250ms라 실기에서 버벅이지 않는다.
        Crossfade(
            targetState = state.step,
            animationSpec = tween(TutorialStyle.STAGE_FADE_MILLIS),
            label = "tutorialStage",
        ) { step ->
            TutorialStepContent(
                step = step,
                // 재생 상태는 지금 단계의 것만 뜻이 있다 — 빠져나가는 무대는 그림만 남기고 멈춘다.
                playback = if (step == state.step) state.playback else TutorialPlayback.None,
                onTap = { viewModel.onIntent(TutorialIntent.Tapped) },
                onPlaybackFinished = { viewModel.onIntent(TutorialIntent.PlaybackFinished) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        TutorialBottomButton(
            step = state.step,
            onClick = { viewModel.onIntent(TutorialIntent.Finished) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
        )
    }
}

@Composable
private fun TutorialBottomButton(step: TutorialStep, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RunvealButtonGroup(modifier = modifier) {
        if (step.isLast) {
            RunvealButtonGroupSingle(label = stringResource(R.string.tutorial_start), onClick = onClick)
        } else {
            RunvealButton(
                label = stringResource(R.string.tutorial_skip),
                onClick = onClick,
                style = RunvealButtonStyle.Text,
                fillWidth = true,
            )
        }
    }
}
