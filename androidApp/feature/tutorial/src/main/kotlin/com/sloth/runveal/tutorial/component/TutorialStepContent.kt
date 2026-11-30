package com.sloth.runveal.tutorial.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sloth.runveal.tutorial.TutorialStep

/**
 * 단계 하나가 보여 줄 그림. 아직 비어 있다 — 단계별 화면은 시안을 하나씩 옮기며 여기에 붙인다.
 *
 * @param playing 그 단계의 자동 재생이 도는 중인지. `false`로 바뀌면 **끝 상태를 바로 보여준다**
 *   (재생 중 탭 = 끝으로 건너뛰기).
 */
@Composable
fun TutorialStepContent(step: TutorialStep, playing: Boolean, modifier: Modifier = Modifier) {
    when (step) {
        TutorialStep.Home,
        TutorialStep.MakeCourse,
        TutorialStep.CourseRecommend,
        TutorialStep.Running,
        TutorialStep.HomeDong,
        TutorialStep.ExploreRate,
        TutorialStep.Finish,
        -> Unit
    }
}
