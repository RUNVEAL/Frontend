package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.tutorial.TutorialExploreRates
import kotlinx.coroutines.delay

/**
 * 시안이 적어 둔 유일한 시간 값 — 첫 그림을 그대로 두고 기다리는 0.6초("TU06 · 시작 대기 0.6초").
 */
private const val START_HOLD_MILLIS = 600L

/**
 * 단계 하나가 머무는 시간. **시안에 없는 값이라 정한 것이다** — 네 단계가 2.4초에 끝나 말풍선을 읽는
 * 동안 지도가 다 밝아진다. 길면 두 번째로 보는 사람이 기다리게 되고, 짧으면 숫자가 튀어 보인다.
 */
private const val STAGE_MILLIS = 800L

/**
 * TU_06 — 탐험률이 오르는 연출. 네 단계([TutorialExploreRates.stages])를 차례로 보여준다.
 *
 * **탭하면 끝으로 건너뛴다**([playing]이 false가 되는 순간 마지막 단계로 간다). 두 번째로 보는
 * 사람이 연출이 끝날 때까지 갇히지 않게 하기 위해서다.
 *
 * 시안은 "지금 밝기 그림 ↔ 다음 밝기 그림" 크로스페이드인데, 여기서는 **단계마다 오버레이를 다시
 * 만들어 갈아 끼운다** — 지도 SDK가 그리는 면이라 두 벌을 겹쳐 투명도를 섞으려면 소스·레이어를
 * 두 세트 들어야 한다. 단계가 넷뿐이고 간격이 0.8초라 끊겨 보이지 않는다.
 */
@Composable
fun TutorialExploreRateStage(
    playing: Boolean,
    onPlaybackFinished: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stages = TutorialExploreRates.stages
    var stageIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(playing) {
        if (!playing) {
            // 탭으로 건너뛰었다 — 끝 그림을 바로 보여준다.
            stageIndex = stages.lastIndex
            return@LaunchedEffect
        }
        stageIndex = 0
        delay(START_HOLD_MILLIS)
        for (index in stages.indices) {
            stageIndex = index
            delay(STAGE_MILLIS)
        }
        onPlaybackFinished()
    }

    val stage = stages[stageIndex]
    val overlay by rememberTutorialDongOverlay(stage)
    val density = LocalDensity.current
    var size by remember { mutableIntStateOf(0) }
    var height by remember { mutableIntStateOf(0) }

    Box(modifier = modifier.fillMaxSize().onSizeChanged { size = it.width; height = it.height }) {
        TutorialHomeStage(
            tagLabel = stringResource(R.string.tutorial_tag_my_dong),
            dongName = stringResource(R.string.tutorial_dong_name),
            ratePercent = stage.myDongPercent,
            exploredKm = stage.cumulativeKm,
            totalKm = TutorialExploreRates.TOTAL_KM,
            toggleIndex = TUTORIAL_TOGGLE_DONG,
            onTap = onTap,
            modifier = Modifier.fillMaxSize(),
            dongOverlay = overlay?.overlay,
            dongGlowPolygonParts = overlay?.polygonPartsByAdmCd2.orEmpty(),
            mainDongCode = TutorialExploreRates.MY_DONG_CODE,
            mapZoom = TUTORIAL_DONG_ZOOM,
        )

        if (size > 0) {
            // 말풍선이 가리키는 건 UI 요소가 아니라 **가운데서 빛나는 내 동네**다. 시안은 말풍선
            // 아래끝을 화면 가운데에서 33 위에 두는데, 꼬리+틈이 18이므로 가운데에서 15 위를
            // 가리키는 점을 대상으로 삼으면 같은 자리가 나온다.
            val anchorY = height / 2f - with(density) { 15.dp.toPx() }
            TutorialAnchoredBubble(
                text = stringResource(R.string.tutorial_bubble_explore_rate),
                target = Rect(size / 2f, anchorY, size / 2f, anchorY),
                containerWidthPx = size,
                tailEdge = TutorialBubbleTailEdge.Bottom,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }
}
