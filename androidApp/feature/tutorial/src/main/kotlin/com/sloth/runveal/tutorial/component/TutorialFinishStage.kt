package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.tutorial.TutorialExploreRates

/** 시안 카드는 좌우 32에 선다 — 화면 여백(16)보다 안쪽이라 토큰을 쓰지 않는다. */
private val CARD_SIDE_MARGIN = 32.dp

/**
 * TU_07 — 마무리. 동네 단위 홈 위에 스크림을 깔고 가운데 카드를 세운다.
 *
 * **지도가 0%로 돌아간다**([TutorialExploreRates.emptyStage]). 바로 앞 단계에서 52%까지 밝아진
 * 그림이 남아 있으면 카드의 "이제 0%에서 시작해요"와 어긋난다 — 튜토리얼 동안 보여 준 진행은
 * 연출이지 사용자의 기록이 아니다.
 *
 * 하단 "시작하기"(금색)는 화면이 그린다([com.sloth.runveal.tutorial.TutorialScreen]) — 건너뛰기와
 * 같은 자리의 같은 버튼 묶음이고 하는 일도 같다.
 */
@Composable
fun TutorialFinishStage(onTap: () -> Unit, modifier: Modifier = Modifier) {
    val stage = TutorialExploreRates.emptyStage
    val overlay by rememberTutorialDongOverlay(stage)

    Box(modifier = modifier.fillMaxSize()) {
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
            highlight = TutorialHomeHighlight.ScrimOnly,
        )

        TutorialFinishCard(
            title = stringResource(R.string.tutorial_finish_title),
            description = stringResource(R.string.tutorial_finish_description),
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = CARD_SIDE_MARGIN),
        )
    }
}
