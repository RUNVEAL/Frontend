package com.sloth.runveal.tutorial

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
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
import com.sloth.runveal.tutorial.component.LocalTutorialAccentAlpha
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
import kotlinx.coroutines.delay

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
    // 딤·말풍선·링이 함께 떠오르는 정도. 무대와 분리돼 있어 기본 화면을 먼저 보여 줄 수 있다.
    val accent = remember { Animatable(0f) }
    LaunchedEffect(state.step) {
        // 첫 단계는 전환 없이 바로 서고, 그 뒤로는 어둡게 → 교체 → 밝게.
        if (state.step != shownStep) {
            accent.snapTo(0f)
            dim.animateTo(1f, tween(TutorialStyle.STAGE_FADE_MILLIS))
            shownStep = state.step
            // 무대는 이 프레임에 바뀌지만 **지도는 두세 프레임 늦는다** — 바로 밝히면 옛 선이
            // 비친다. 자세한 경로와 다른 선택지를 왜 안 골랐는지는 그 상수 주석에 있다.
            repeat(TutorialStyle.STAGE_SWAP_SETTLE_FRAMES) { withFrameNanos { } }
            dim.animateTo(0f, tween(TutorialStyle.STAGE_FADE_MILLIS))
        }
        // 설명 없이 무대만 보여 주는 구간 — 가르치려는 화면이 어떻게 생겼는지 먼저 본다.
        delay(TutorialStyle.STAGE_BARE_MILLIS.toLong())
        accent.animateTo(1f, tween(TutorialStyle.ACCENT_DISSOLVE_MILLIS))
        // 여기까지가 입장 연출이다. 탭을 받는 것도, 재생이 도는 것도 이 뒤부터 —
        // 그 문은 ViewModel이 쥔다(TutorialState.ready). 화면 쪽 플래그로 막으면 "상태가 바뀐
        // 순간"과 "Compose가 본 순간" 사이로 탭이 샌다.
        viewModel.onIntent(TutorialIntent.IntroFinished)
    }
    val onTap = { viewModel.onIntent(TutorialIntent.Tapped) }

    // 재생이 끝나면 **탭 없이** 다음 단계로 간다(2026-12-04 — TU_04→TU_05, TU_06→TU_07).
    // 재생이 있는 단계만 [TutorialPlayback.Finished]에 닿으므로 단계별 플래그가 따로 필요 없다.
    //
    // 넘기는 건 탭과 **같은 길**을 쓴다 — 단계 진행 규칙이 ViewModel 한 곳에만 있게 두려고
    // [TutorialIntent.Tapped]를 그대로 쏜다. 기다리는 동안 사용자가 먼저 탭하면 `step`이 바뀌어
    // 이 효과가 취소되므로 두 번 넘어가지 않는다.
    LaunchedEffect(state.step, state.playback) {
        if (state.playback != TutorialPlayback.Finished) return@LaunchedEffect
        // 끝난 그림을 마지막으로 보여 주는 한 박자 — 이유는 그 상수 주석에 있다.
        delay(TutorialStyle.PLAYBACK_END_HOLD_MILLIS)
        viewModel.onIntent(TutorialIntent.Tapped)
    }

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
            // TU_03의 강조된 코스는 시안대로 번짐을 깐다 — 추천 코스·코스 상세는 2026-12-02 결정으로
            // 글로우를 걷어냈지만, 같은 레이어를 쓰는 **튜토리얼만 그대로 둔다**.
            recommendedRouteGlow = true,
            // 튜토리얼 컷은 화살표 없이 찍힌 시안이다 — 추천 결과와 같은 소스를 쓰니 여기서 끈다.
            recommendedRouteArrows = false,
        )

        CompositionLocalProvider(
            LocalMapState provides mapState,
            LocalTutorialMapConfig provides mapConfig,
            LocalTutorialAccentAlpha provides accent.value,
        ) {
            TutorialStepContent(
                step = shownStep,
                // 어두워지는 동안 남아 있는 이전 무대는 **끝난 그림 그대로 얼린다.**
                //
                // 예전엔 [TutorialPlayback.Idle]을 줬는데, Idle은 "멈춤"이 아니라 **처음으로 되감기**다
                // ([TutorialPlayback] KDoc — "입장 연출 중인 TU_04는 경로가 아직 하나도 없다"). 그래서
                // TU_04가 사라지기 직전에 금색 경로가 통째로 사라지고 패널이 0.00km·00:00·0%로
                // 돌아갔다(실측: 전환 직전 프레임).
                //
                // 나가는 무대는 **항상 재생을 끝낸 상태**라 Finished가 맞다 — 재생 중 탭은 무시되고
                // (Playing), AwaitingTap에서의 탭은 재생을 시작할 뿐 단계를 넘기지 않는다. 재생이
                // 없는 단계(TU_01·02·03·05·07)는 이 값을 안 본다.
                playback = if (shownStep == state.step) state.playback else TutorialPlayback.Finished,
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

        // 하단 버튼 뒤 띠 — 위는 투명, 아래는 단색. 무대 위 아무거나(러닝 패널·지도·탭바) 비쳐도
        // "튜토리얼 건너뛰기"가 읽히게 한다. **덮개보다 위**라 전환에 같이 흐려지지 않는다(무대 밖이다).
        TutorialBottomScrim(modifier = Modifier.align(Alignment.BottomCenter))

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

/**
 * 하단 버튼 뒤에 까는 띠. 내비게이션 바 위로 [TutorialStyle.bottomScrimHeight]만큼이고, 내비바
 * 영역은 그 아래로 같은 색을 이어 붙인다(시안의 `_Basic/Navigation Bar`도 투명이 아니라
 * `neutral/900`을 쥐고 있다).
 *
 * 페이드 구간은 **띠 높이 기준**으로 잡는다 — 내비바가 제스처 24/3버튼 48로 갈려도 글자가 덮이는
 * 자리가 기기마다 달라지지 않게.
 */
@Composable
private fun TutorialBottomScrim(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val insetPx = WindowInsets.navigationBars.getBottom(density)
    val inset = with(density) { insetPx.toDp() }
    val height = TutorialStyle.bottomScrimHeight + inset
    val fadeEnd = (TutorialStyle.bottomScrimHeight * TutorialStyle.BOTTOM_SCRIM_FADE_RATIO) / height

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to TutorialStyle.bottomScrimColor.copy(alpha = 0f),
                        fadeEnd to TutorialStyle.bottomScrimColor,
                        1f to TutorialStyle.bottomScrimColor,
                    ),
                ),
            ),
    )
}
