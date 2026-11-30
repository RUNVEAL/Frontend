package com.sloth.runveal.tutorial.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.tutorial.TutorialStep

/**
 * 단계 하나가 보여 줄 그림.
 *
 * @param playing 그 단계의 자동 재생이 도는 중인지. `false`로 바뀌면 **끝 상태를 바로 보여준다**
 *   (재생 중 탭 = 끝으로 건너뛰기).
 */
@Composable
fun TutorialStepContent(
    step: TutorialStep,
    playing: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (step) {
        // TU_01 — 홈(길 단위). 아직 아무것도 안 달린 상태(0%)에서 "코스 만들기"를 가리킨다.
        TutorialStep.Home -> TutorialHomeStage(
            tagLabel = stringResource(R.string.tutorial_tag_current_location),
            dongName = stringResource(R.string.tutorial_dong_name),
            ratePercent = 0,
            exploredKm = 0.0,
            totalKm = TUTORIAL_TOTAL_KM,
            toggleIndex = TUTORIAL_TOGGLE_ROAD,
            onTap = onTap,
            modifier = modifier,
            highlightCreateCourse = true,
            bubbleText = stringResource(R.string.tutorial_bubble_home),
        )

        TutorialStep.MakeCourse,
        TutorialStep.CourseRecommend,
        TutorialStep.Running,
        TutorialStep.HomeDong,
        TutorialStep.ExploreRate,
        TutorialStep.Finish,
        -> Unit
    }
}

/** 시안이 모든 단계에서 같은 값을 쓴다(`전체 94.4km`). */
const val TUTORIAL_TOTAL_KM: Double = com.sloth.runveal.tutorial.TutorialExploreRates.TOTAL_KM

/** 홈 토글 인덱스 — 0 길 단위, 1 동네 단위(`ZoomedInMapOverlay`와 같은 순서). */
const val TUTORIAL_TOGGLE_ROAD: Int = 0
const val TUTORIAL_TOGGLE_DONG: Int = 1
