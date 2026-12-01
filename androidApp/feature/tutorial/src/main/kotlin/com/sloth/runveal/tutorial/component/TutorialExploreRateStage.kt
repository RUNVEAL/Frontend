package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.tutorial.TutorialExploreRates
import com.sloth.runveal.tutorial.contract.TutorialPlayback
import kotlinx.coroutines.delay

/**
 * 시안이 말풍선 아래끝을 화면 가운데에서 33 위에 두는데, 꼬리+틈이 18이므로 **가운데에서 15 위**를
 * 가리키는 점을 대상으로 삼으면 같은 자리가 나온다.
 */
private val BUBBLE_ANCHOR_ABOVE_CENTER = 15.dp

/**
 * TU_06 — 탐험률이 오르는 연출. 네 단계([TutorialExploreRates.stages])를 차례로 보여준다.
 *
 * **재생 중 탭은 삼킨다** — 예전엔 끝으로 건너뛰었는데, 그 탭이 다음 단계까지 넘겨 버려서 연출을
 * 못 보고 지나치는 일이 생겼다. 연출이 끝난 뒤의 탭이 다음 단계로 간다.
 *
 * 시안은 "지금 밝기 그림 ↔ 다음 밝기 그림" 크로스페이드인데, 여기서는 **단계마다 오버레이를 다시
 * 만들어 갈아 끼운다** — 겹쳐 섞으려면 소스·레이어를 두 세트 들어야 하는데, 단계가 넷이고 간격이
 * 0.8초라 끊겨 보일지는 아직 기기에서 확인되지 않았다. 튀어 보이면 그때 얹는다(데이터는 이미
 * `stages[i]`/`stages[i+1]`로 크로스페이드를 지원한다).
 */
@Composable
fun TutorialExploreRateStage(
    playback: TutorialPlayback,
    onPlaybackFinished: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stages = TutorialExploreRates.stages
    var stageIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(playback) {
        when (playback) {
            // 입장 연출 중 — 아직 아무것도 안 올랐다.
            TutorialPlayback.Idle, TutorialPlayback.AwaitingTap -> stageIndex = 0
            // 다 올랐다 — 끝 그림을 그대로 둔다.
            TutorialPlayback.Finished -> stageIndex = stages.lastIndex
            TutorialPlayback.Playing -> {
                stageIndex = 0
                delay(TutorialStyle.EXPLORE_START_HOLD_MILLIS)
                for (index in stages.indices) {
                    stageIndex = index
                    delay(TutorialStyle.EXPLORE_STAGE_MILLIS)
                }
                onPlaybackFinished()
            }
        }
    }

    val stage = stages[stageIndex]
    val overlay by rememberTutorialDongOverlay(stage)
    val density = LocalDensity.current
    var size by remember { mutableStateOfIntSize() }

    // 말풍선이 가리키는 건 UI 요소가 아니라 **가운데서 빛나는 내 동네**다.
    val anchor = if (size.width > 0) {
        val y = size.height / 2f - with(density) { BUBBLE_ANCHOR_ABOVE_CENTER.toPx() }
        Rect(size.width / 2f, y, size.width / 2f, y)
    } else {
        null
    }

    Box(modifier = modifier.fillMaxSize().onSizeChanged { size = it }) {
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
            bubbleText = AnnotatedString(stringResource(R.string.tutorial_bubble_explore_rate)),
            bubbleTarget = anchor,
        )
    }
}

private fun mutableStateOfIntSize() = androidx.compose.runtime.mutableStateOf(IntSize.Zero)
