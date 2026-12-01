package com.sloth.runveal.tutorial

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.RunvealMap
import com.sloth.runveal.core.map.rememberMapState
import com.sloth.runveal.designsystem.component.button.RunvealButton
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroup
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupSingle
import com.sloth.runveal.designsystem.component.button.RunvealButtonStyle
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.tutorial.component.LocalTutorialMapConfig
import com.sloth.runveal.tutorial.component.TUTORIAL_BOUNDARY_SOURCE_KEY
import com.sloth.runveal.tutorial.component.TUTORIAL_MAP_CENTER
import com.sloth.runveal.tutorial.component.TUTORIAL_ROAD_ZOOM
import com.sloth.runveal.tutorial.component.TutorialMapConfig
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

    // **지도는 하나뿐이다.** 무대마다 만들면 단계가 갈릴 때마다 MapView·GL·스타일이 다시 서서
    // 첫 렌더까지 480~940ms가 걸리고(실측), 그동안 화면은 이미 밝아져 있어 지도만 뒤늦게 들어온다.
    // 자세한 근거는 [TutorialMapConfig] KDoc에 적어 뒀다.
    val mapState = rememberMapState(TUTORIAL_MAP_CENTER, TUTORIAL_ROAD_ZOOM)
    val mapConfig = remember { TutorialMapConfig() }

    // 단계 전환 — **어둡게 → 교체 → 밝게**. 가장 어두운 지점에서 무대를 갈아 끼우므로 지도 뷰가
    // 한 번에 하나만 산다(크로스페이드였다면 둘이 겹친다). 덮는 농도가 곧 스크림이라, 무대를
    // 60%로 내린 것과 픽셀마다 결과가 같다([TutorialStyle.stageDimPeak]).
    var shownStep by remember { mutableStateOf(state.step) }
    val dim = remember { Animatable(0f) }
    LaunchedEffect(state.step) {
        if (state.step == shownStep) return@LaunchedEffect
        dim.animateTo(1f, tween(TutorialStyle.STAGE_FADE_MILLIS))
        shownStep = state.step
        dim.animateTo(0f, tween(TutorialStyle.STAGE_FADE_MILLIS))
        // 전환이 도는 동안 탭을 삼키는 건 ViewModel이 맡는다(TutorialState.transitioning) —
        // 여기서 플래그를 들면 "상태가 바뀐 순간"과 "Compose가 본 순간" 사이로 탭이 샌다.
        viewModel.onIntent(TutorialIntent.TransitionFinished)
    }
    val onTap = { viewModel.onIntent(TutorialIntent.Tapped) }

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
            .pointerInput(Unit) { detectTapGestures { onTap() } },
    ) {
        RunvealMap(
            modifier = Modifier.fillMaxSize(),
            state = mapState,
            dongOverlay = mapConfig.dongOverlay,
            dongGlowPolygonParts = mapConfig.dongGlowPolygonParts,
            dongBoundarySourceKey = TUTORIAL_BOUNDARY_SOURCE_KEY,
            keepZoomedInStyle = mapConfig.keepZoomedInStyle,
        )

        CompositionLocalProvider(
            LocalMapState provides mapState,
            LocalTutorialMapConfig provides mapConfig,
        ) {
            TutorialStepContent(
                step = shownStep,
                // 재생 상태는 지금 단계의 것만 뜻이 있다 — 어두워지는 동안 남아 있는 이전 무대는 멈춘다.
                playback = if (shownStep == state.step) state.playback else TutorialPlayback.None,
                onTap = onTap,
                onPlaybackFinished = { viewModel.onIntent(TutorialIntent.PlaybackFinished) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 전환용 덮개. 탭을 먹지 않는다(pointerInput이 없으면 Compose가 히트 테스트를 안 한다) —
        // 막는 건 위 [onTap]이 맡는다. 하단 버튼보다 **아래**라 "건너뛰기"는 흐려지지 않는다.
        if (dim.value > 0f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(TutorialStyle.stageDimPeak.copy(alpha = TutorialStyle.stageDimPeak.alpha * dim.value)),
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
