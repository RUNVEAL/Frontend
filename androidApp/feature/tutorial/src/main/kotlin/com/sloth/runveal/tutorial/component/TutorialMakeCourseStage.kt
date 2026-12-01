package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.courserecommend.component.MakeCoursePanel
import com.sloth.runveal.designsystem.component.map.RunvealMapMarker
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBar
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBarLeading
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBarStyle
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tutorial.R

/** 패널은 화면 좌우 여백(16)의 예외다 — 시안은 10이고, 패널이 안쪽으로 6을 더 줘서 버튼이 16에 선다
 * (코스 만들기 화면의 `MAKE_COURSE_PANEL_SIDE_MARGIN`과 같은 값). */
private val PANEL_SIDE_MARGIN = 10.dp

/** 시안에서 현위치 점이 화면 한가운데보다 조금 아래에 있다. */
private val CURRENT_LOCATION_OFFSET_Y = 19.dp

/**
 * TU_02 — 코스 만들기 패널. "경로 추천 받기"를 가리킨다.
 *
 * **코스 만들기 화면을 베끼지 않고 [MakeCoursePanel]을 그대로 가져다 쓴다** — 홈 오버레이와 같은
 * 이유다(튜토리얼에서 본 모양이 앱에 그대로 있어야 한다).
 *
 * 값은 시안 그대로 고정이다: 출발 "현위치", 도착 "출발지로 돌아오기", 5km, "안 가본 길 우선" 켜짐,
 * 필터 없음. 누르는 곳은 전부 [onTap]이라 어디를 눌러도 다음 단계로 간다.
 *
 * **링을 두른다 — 시안에는 없다.** 시안 스크림 뒤에 TU_02만 링 노드가 없는데, 나머지 셋(TU_01
 * 아이콘 원·TU_03 코스 카드·TU_05 세그먼트)은 전부 있다. "말풍선이 누르라고 가리키는 것에는 금색
 * 테두리 + 글로우"라는 규칙을 한 단계만 비켜 가면 그게 더 어긋나 보여서, 같은
 * [TutorialHighlightRing]을 두른다.
 */
@Composable
fun TutorialMakeCourseStage(onTap: () -> Unit, modifier: Modifier = Modifier) {
    val mapState = LocalMapState.current
    // 코스 만들기도 코스 추천 화면이라 지도는 "줌인 상태" 밝기로 고정이다.
    TutorialMapSetup(keepZoomedInStyle = true)
    LaunchedEffect(Unit) { mapState.moveTo(TUTORIAL_MAP_CENTER, TUTORIAL_ROAD_ZOOM, animated = false) }

    TutorialSpotlight(
        onTap = onTap,
        modifier = modifier,
        scrim = true,
        highlightKeys = listOf(TutorialAnchors.RECOMMEND),
        // 버튼 모양 그대로 알약이다(`RunvealButton`이 `shapes.full`을 쓴다) — 기본값이라 따로 안 준다.
        ringKey = TutorialAnchors.RECOMMEND,
        bubbleText = AnnotatedString(stringResource(R.string.tutorial_bubble_make_course)),
        bubbleKey = TutorialAnchors.RECOMMEND,
    ) { measure ->
        val anchors = this
        if (measure) {
            RunvealMapMarker(
                type = RunvealMapMarkerType.Current,
                modifier = Modifier.align(Alignment.Center).offset(y = CURRENT_LOCATION_OFFSET_Y),
            )
        }

        RunvealTopAppBar(
            leading = RunvealTopAppBarLeading.Back,
            onLeadingClick = onTap,
            style = RunvealTopAppBarStyle.Map,
            title = stringResource(R.string.tutorial_make_course_title),
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars),
        )

        MakeCoursePanel(
            startLocation = stringResource(R.string.tutorial_tag_current_location),
            endLocation = stringResource(R.string.tutorial_make_course_end),
            distanceLabel = stringResource(R.string.tutorial_make_course_distance),
            avoidVisitedPreferred = true,
            onStartLocationClick = onTap,
            onEndLocationClick = onTap,
            onDistanceClick = onTap,
            onAvoidVisitedPreferredChange = { onTap() },
            onFilterClick = onTap,
            onRecommendClick = onTap,
            onMyLocationClick = onTap,
            recommendModifier = anchors.measure(TutorialAnchors.RECOMMEND, measure),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(horizontal = PANEL_SIDE_MARGIN, vertical = RunvealTheme.spacing.space8)
                // "튜토리얼 건너뛰기" 자리를 비운다 — 앱 화면엔 없는 버튼이다.
                .padding(bottom = TutorialStyle.makeCoursePanelLift),
        )
    }
}
