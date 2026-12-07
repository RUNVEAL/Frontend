package com.sloth.runveal.tutorial.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.tutorial.TutorialExploreRates
import com.sloth.runveal.tutorial.TutorialStep
import com.sloth.runveal.tutorial.contract.TutorialPlayback

/** 홈 토글 인덱스 — 0 길 단위, 1 동네 단위(`ZoomedInMapOverlay`와 같은 순서). */
const val TUTORIAL_TOGGLE_ROAD: Int = 0
const val TUTORIAL_TOGGLE_DONG: Int = 1

/**
 * 단계 하나가 보여 줄 그림.
 *
 * @param playback 그 단계 재생이 어디에 있는지. 입장 연출이 끝나야 [TutorialPlayback.Idle]을
 *   벗어난다 — 그 전에는 재생이 안 돈다.
 */
@Composable
fun TutorialStepContent(
    step: TutorialStep,
    playback: TutorialPlayback,
    onTap: () -> Unit,
    onPlaybackFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstStage = TutorialExploreRates.stages.first()

    /*
     * 코스 에셋을 **여기서** 읽는다 — 쓰는 단계(TU_05) 안이 아니라.
     *
     * [rememberTutorialCourses]는 파일을 비동기로 읽어서 처음엔 빈 목록을 낸다. 단계 안에서
     * 부르면 그 단계가 **처음 그려지는 순간** 읽기가 시작되므로, 값이 올 때까지 빈 목록으로 한
     * 번 그려진다. TU_05에서는 그 한 프레임이 **깨진 홈 화면**으로 보였다 — 달린 길이 없으니
     * 카메라가 코스가 아니라 기본 위치로 가고, 금색 경로도 안 깔린다(2026-12-07 실측: 러닝 직후
     * 홈에 러닝 중 지도가 얹힌 화면이 한 박자 보인다는 제보).
     *
     * 이 자리는 TU_01부터 composition에 남아 있어서, 읽기가 첫 단계에 시작되고 TU_05에 닿을
     * 때는 이미 채워져 있다. **단계 전환 타이밍을 건드려 가리는 쪽이 아니다** — 그건 지도가
     * 늦는 다른 문제를 덮을 뿐 이 문제는 못 고친다(프레임 수를 3 → 8 → 20으로 올려 봤지만
     * 증상 모양만 바뀌고 남았다).
     */
    val courses by rememberTutorialCourses()

    when (step) {
        // TU_01 — 홈(길 단위). 아직 아무것도 안 달린 상태(0%)에서 "코스 만들기"를 가리킨다.
        // 버튼과 그 아래 라벨이 함께 밝아지지만(시안이 `MapAction`을 통째로 다시 그린다) **링은
        // 아이콘 원(52x52)에만** 두른다 — 시안이 그 둘을 따로 그려 뒀다.
        TutorialStep.Home -> TutorialHomeStage(
            tagLabel = stringResource(R.string.tutorial_tag_current_location),
            dongName = stringResource(R.string.tutorial_dong_name),
            ratePercent = 0,
            exploredKm = 0.0,
            totalKm = TutorialExploreRates.TOTAL_KM,
            toggleIndex = TUTORIAL_TOGGLE_ROAD,
            onTap = onTap,
            modifier = modifier,
            scrim = true,
            highlightKeys = listOf(TutorialAnchors.CREATE_COURSE),
            ringKey = TutorialAnchors.CREATE_COURSE_ICON,
            bubbleText = AnnotatedString(stringResource(R.string.tutorial_bubble_home)),
            bubbleKey = TutorialAnchors.CREATE_COURSE,
        )

        // TU_05 — 러닝을 마치고 돌아온 홈. **아직 길 단위**이고, "동네 단위"로 넘어가 보라고 가리킨다
        // (동 지도가 실제로 나오는 건 다음 단계다). 요약 줄과 세그먼트가 **둘 다** 밝아지고, 링은
        // 세그먼트에만 붙는다. 말풍선은 토글 **아래**에 서고 꼬리가 위를 본다.
        TutorialStep.HomeDong -> {
            // 러닝을 끝내고 돌아온 자리다 — 요약 줄이 `누적 5.2km`인 것과 맞춰, 코스 A를 **다
            // 달린 것으로** 보고 전체 좌표를 깐다(TU_04가 4초 안에 보여 주려고 앞 500m만 쓴 건
            // 연출이지 "거기까지만 달렸다"가 아니다).
            TutorialHomeStage(
                tagLabel = stringResource(R.string.tutorial_tag_my_dong),
                dongName = stringResource(R.string.tutorial_dong_name),
                ratePercent = firstStage.myDongPercent,
                exploredKm = firstStage.cumulativeKm,
                totalKm = TutorialExploreRates.TOTAL_KM,
                toggleIndex = TUTORIAL_TOGGLE_ROAD,
                onTap = onTap,
                modifier = modifier,
                scrim = true,
                highlightKeys = listOf(TutorialAnchors.SUMMARY, TutorialAnchors.DONG_SEGMENT),
                ringKey = TutorialAnchors.DONG_SEGMENT,
                bubbleText = AnnotatedString(stringResource(R.string.tutorial_bubble_dong_toggle, firstStage.myDongPercent)),
                bubbleKey = TutorialAnchors.DONG_SEGMENT,
                bubbleTailEdge = TutorialBubbleTailEdge.Top,
                runPath = courses.firstOrNull()?.points.orEmpty(),
            )
        }

        // TU_06 — 동네 단위로 넘어와 탐험률이 네 단계에 걸쳐 오른다.
        TutorialStep.ExploreRate -> TutorialExploreRateStage(
            playback = playback,
            onPlaybackFinished = onPlaybackFinished,
            onTap = onTap,
            modifier = modifier,
        )

        // TU_07 — 마무리. 지도는 0%로 돌아가고 가운데 카드가 선다.
        TutorialStep.Finish -> TutorialFinishStage(onTap = onTap, modifier = modifier)

        // TU_02 — 코스 만들기 패널에서 "경로 추천 받기"를 가리킨다.
        TutorialStep.MakeCourse -> TutorialMakeCourseStage(onTap = onTap, modifier = modifier)

        // TU_03 — 추천 결과 세 장 중 "코스 A" 카드를 가리킨다.
        TutorialStep.CourseRecommend -> TutorialCourseRecommendStage(onTap = onTap, modifier = modifier)

        // TU_04 — 코스를 따라 달리는 중. 지나온 길이 금색으로 칠해진다.
        TutorialStep.Running -> TutorialRunningStage(
            playback = playback,
            onPlaybackFinished = onPlaybackFinished,
            onTap = onTap,
            modifier = modifier,
        )
    }
}
