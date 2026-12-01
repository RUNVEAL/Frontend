package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapDotMarkers
import com.sloth.runveal.core.map.MapLayerSpec
import com.sloth.runveal.core.map.MapLayers
import com.sloth.runveal.core.map.MapPin
import com.sloth.runveal.core.map.RecommendedRoute
import com.sloth.runveal.core.map.RunvealMap
import com.sloth.runveal.core.map.buildRecommendedRouteGeoJson
import com.sloth.runveal.core.map.rememberMapState
import com.sloth.runveal.courserecommend.component.CourseSettingsSummaryRow
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.button.RunvealIconButton
import com.sloth.runveal.designsystem.component.button.RunvealIconButtonSize
import com.sloth.runveal.designsystem.component.list.RunvealCourseCard
import com.sloth.runveal.designsystem.component.list.RunvealCourseCardState
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBar
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBarLeading
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBarStyle
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.map.MapConfig
import com.sloth.runveal.tutorial.TutorialCourse
import kotlin.math.roundToInt

/** "내 위치" 버튼이 차지하는 칸(48)과 보이는 원(44)의 차이 — `MakeCoursePanel`과 같은 보정이다. */
private val MY_LOCATION_TOUCH_INSET = 2.dp

/**
 * 시안이 세 카드에 똑같이 적어 둔 값. 코스마다 다른 건 길이뿐이라(geojson) 나머지는 고정이다 —
 * 튜토리얼은 서버를 안 타니 계산해서 만들 근거가 없고, 여기 있는 게 "시안 값"이라고 읽힌다.
 */
private const val COURSE_TIME_MINUTES = "32"
private const val COURSE_ELEVATION_GAIN = "+45"

/**
 * TU_03 — 추천 코스 결과. 코스 A 카드를 가리키며 "이걸로 달려볼까요?"를 묻는다.
 *
 * **결과 화면(B1)의 부품을 그대로 가져다 쓴다** — 앱바·조건 칩 줄([CourseSettingsSummaryRow])·코스
 * 카드([RunvealCourseCard])·추천 경로 레이어가 전부 앱과 같은 것이다(TU_02가 `MakeCoursePanel`을
 * 쓴 것과 같은 이유). 화면 자체(`CourseRecommendResultScreen`)는 ViewModel과 서버 응답 홀더를 타서
 * 가져올 수 없다.
 *
 * 코스는 번들 `tutorial_course.geojson`의 A·B·C 세 개이고 **A가 선택된 코스**다. 세 개 다 "안 가본
 * 길 우선"으로 받은 전부 새 길짜리라, 카드의 `새 길`은 거리와 같은 값이다(시안 컷2가 그렇고,
 * 말풍선도 "새 길로만 된 5.2km"라고 말한다).
 *
 * **지도 위 경로는 스크림 아래에 남는다.** 시안은 스크림 위에 코스 A 선과 마커를 다시 그리는데,
 * 그 둘은 MapLibre 뷰 안에 있어서 [TutorialSpotlight]의 "다시 그리기"가 닿지 않는다(TU_01·TU_02의
 * 지도가 통째로 어두워지는 것과 같은 한계다). 대신 코스 A만 선택 스타일(금색 코어 + 글로우)이고
 * B·C는 `map/route-alt`(회색)라, 40% 스크림 아래에서도 A가 유일하게 빛나는 선으로 남는다.
 */
@Composable
fun TutorialCourseRecommendStage(onTap: () -> Unit, modifier: Modifier = Modifier) {
    val courses by rememberTutorialCourses()
    val highlighted = courses.firstOrNull()
    val mapState = rememberMapState(TUTORIAL_MAP_CENTER, TUTORIAL_ROAD_ZOOM)

    val density = LocalDensity.current
    val marginScreen = RunvealTheme.layout.marginScreen
    // 카드 줄이 contentPadding으로 두르는 위아래 여백 — 줄의 위 끝과 카드가 보이는 위 끝의 차이다.
    val cardsRowVerticalPadding = RunvealTheme.spacing.space16

    // 카메라를 칩 줄과 카드 줄 사이에 맞추려고 재는 값들(루트 기준 px). 무대가 화면 전체라 지도
    // 뷰포트와 좌표계가 같다 — 결과 화면(B1)이 하는 계산을 그대로 옮긴 것이다.
    var stageHeightPx by remember { mutableIntStateOf(0) }
    var chipsBottomPx by remember { mutableIntStateOf(0) }
    var cardsRowTopPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(highlighted, stageHeightPx, chipsBottomPx, cardsRowTopPx) {
        val points = highlighted?.points ?: return@LaunchedEffect
        // 아직 한 번도 재지 못했으면 기다린다 — 0으로 맞추면 첫 프레임에 엉뚱한 줌이 잡히고,
        // 측정이 들어오면 이 effect가 다시 돈다(값이 key에 있다).
        if (stageHeightPx == 0 || chipsBottomPx == 0 || cardsRowTopPx == 0) return@LaunchedEffect
        mapState.focusOnBounds(
            points = points,
            horizontalPadding = marginScreen,
            topPadding = with(density) { chipsBottomPx.toDp() } + marginScreen,
            bottomPadding = with(density) { (stageHeightPx - cardsRowTopPx).toDp() } -
                cardsRowVerticalPadding + marginScreen,
        )
    }

    // 하위 부품([MapLayers]·[MapDotMarkers])이 지도에 선과 마커를 선언하려면 Map Shell이 하듯
    // 이 무대의 지도 상태를 깔아 줘야 한다.
    CompositionLocalProvider(LocalMapState provides mapState) {
        TutorialSpotlight(
            onTap = onTap,
            modifier = modifier.onSizeChanged { stageHeightPx = it.height },
            scrim = true,
            highlightKeys = listOf(TutorialAnchors.COURSE_CARD),
            ringKey = TutorialAnchors.COURSE_CARD,
            // 카드가 라운드 사각(radius/16)이라 알약을 씌우면 좌우가 부풀어 밖으로 나간다.
            ringShape = RunvealTheme.shapes.radius16,
            bubbleText = stringResource(R.string.tutorial_bubble_course_recommend),
            bubbleKey = TutorialAnchors.COURSE_CARD,
        ) { measure ->
            val anchors = this
            if (measure) {
                // 지도와 그 위 레이어는 **한 번만** 그린다 — 두 번째 copy에 또 띄우면 MapLibre 뷰가
                // 하나 더 생긴다.
                RunvealMap(
                    modifier = Modifier.fillMaxSize(),
                    state = mapState,
                    // 코스 추천 화면의 지도는 줌아웃해도 "줌인 상태" 밝기다 — 동 경계를 안 띄우고,
                    // 어두워지면 길이 안 보여 코스를 가늠할 수 없다(홈 Map Shell과 같은 규칙).
                    keepZoomedInStyle = true,
                )
                MapLayers(
                    MapLayerSpec(
                        MapConfig.SOURCE_RECOMMENDED_ROUTE,
                        buildRecommendedRouteGeoJson(
                            courses.map { RecommendedRoute(id = it.id, points = it.points, selected = it === highlighted) },
                        ),
                    ),
                )
                // 출발점이 곧 현위치다(TU_02에서 출발을 "현위치"로 두고 받은 코스다). 순환 코스라
                // 도착 마커는 띄우지 않는다 — 결과 화면(B1)과 같은 규칙이다.
                MapDotMarkers(
                    listOfNotNull(
                        highlighted?.points?.firstOrNull()?.let { MapPin(it, RunvealMapMarkerType.CurrentStart) },
                    ),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                RunvealTopAppBar(
                    leading = RunvealTopAppBarLeading.Back,
                    onLeadingClick = onTap,
                    style = RunvealTopAppBarStyle.Map,
                    title = stringResource(R.string.tutorial_course_recommend_title),
                    modifier = Modifier.fillMaxWidth(),
                )
                CourseSettingsSummaryRow(
                    // TU_02에서 고른 그대로다 — 5km, 안 가본 길 우선 켬, 필터 없음.
                    distanceLabel = stringResource(R.string.tutorial_make_course_distance),
                    avoidVisitedPreferred = true,
                    selectedFilterCount = 0,
                    onSettingsClick = onTap,
                    // 칩이 보이는 아래 끝을 잰다 — padding **뒤**에 달아야 투명한 여백이 아니라
                    // 칩이 그려지는 영역의 끝이 나온다.
                    modifier = Modifier
                        .padding(horizontal = marginScreen, vertical = RunvealTheme.spacing.space12)
                        .measureBounds(measure) { chipsBottomPx = it.boundsInRoot().bottom.roundToInt() },
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    // "튜토리얼 건너뛰기" 자리를 비운다 — 앱 화면엔 없는 버튼이다.
                    .padding(bottom = TutorialStyle.courseCardsLift),
            ) {
                MyLocationButton(onClick = onTap, endMargin = marginScreen)
                LazyRow(
                    // 튜토리얼에서는 어디를 눌러도 다음으로 가므로 카드를 넘겨 고르지 않는다.
                    userScrollEnabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .measureBounds(measure) { cardsRowTopPx = it.boundsInRoot().top.roundToInt() },
                    contentPadding = PaddingValues(horizontal = marginScreen, vertical = cardsRowVerticalPadding),
                    horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space16),
                ) {
                    itemsIndexed(courses, key = { _, course -> course.id }) { _, course ->
                        TutorialCourseCard(
                            course = course,
                            selected = course === highlighted,
                            onClick = onTap,
                            modifier = if (course === highlighted) {
                                anchors.measure(TutorialAnchors.COURSE_CARD, measure)
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 시안 B1의 코스 카드 하나 — 길이만 코스마다 다르고 나머지는 고정이다. */
@Composable
private fun TutorialCourseCard(
    course: TutorialCourse,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val km = "%.1f".format(course.distanceMeters / 1000.0)
    RunvealCourseCard(
        name = stringResource(R.string.tutorial_course_name, course.id),
        tags = listOf(
            stringResource(R.string.tutorial_course_tag_park),
            stringResource(R.string.tutorial_course_tag_riverside),
        ),
        distanceValue = km,
        distanceUnit = stringResource(R.string.tutorial_course_unit_km),
        timeValue = COURSE_TIME_MINUTES,
        timeUnit = stringResource(R.string.tutorial_course_unit_minute),
        elevationValue = COURSE_ELEVATION_GAIN,
        elevationUnit = stringResource(R.string.tutorial_course_unit_meter),
        // 셋 다 안 가본 길로만 짜인 코스라 "새 길"이 거리와 같다.
        newRoadValue = km,
        newRoadUnit = stringResource(R.string.tutorial_course_unit_km),
        onClick = onClick,
        state = if (selected) RunvealCourseCardState.Selected else RunvealCourseCardState.Default,
        modifier = modifier,
    )
}

/** 카드 줄 바로 위, 화면 오른쪽에서 [endMargin] 떨어진 M(44) 버튼 — 시안 x=300, y=540. */
@Composable
private fun ColumnScope.MyLocationButton(onClick: () -> Unit, endMargin: Dp) {
    RunvealIconButton(
        icon = RunvealIcons.Locate,
        contentDescription = stringResource(R.string.tutorial_my_location_content_description),
        onClick = onClick,
        size = RunvealIconButtonSize.M,
        // 버튼이 차지하는 칸은 터치 영역(48)이라 보이는 원보다 사방 2 크다 — 그만큼 빼야 보이는
        // 간격이 화면 여백(16)이 된다.
        modifier = Modifier.align(Alignment.End).padding(end = endMargin - MY_LOCATION_TOUCH_INSET),
    )
}

/**
 * [measure]일 때만 위치를 재는 수식어 — [TutorialSpotlight]가 같은 내용을 두 번 그리므로, 두 번째
 * copy가 같은 값을 덮어쓰지 않게 첫 copy에서만 잰다([TutorialBoundsScope.measure]와 같은 규칙).
 */
private fun Modifier.measureBounds(
    measure: Boolean,
    onPositioned: (LayoutCoordinates) -> Unit,
): Modifier = if (measure) this.onGloballyPositioned(onPositioned) else this
