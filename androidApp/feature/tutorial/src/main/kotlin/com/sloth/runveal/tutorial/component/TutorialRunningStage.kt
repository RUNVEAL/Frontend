package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapDotMarkers
import com.sloth.runveal.core.map.MapLayerSpec
import com.sloth.runveal.core.map.MapLayers
import com.sloth.runveal.core.map.MapPin
import com.sloth.runveal.core.map.RecommendedRoute
import com.sloth.runveal.core.map.RunvealMap
import com.sloth.runveal.core.map.buildRecommendedRouteGeoJson
import com.sloth.runveal.core.map.buildVisitedRoadGeoJson
import com.sloth.runveal.core.map.rememberMapState
import com.sloth.runveal.designsystem.component.button.RunvealRunPauseButton
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.map.MapConfig
import com.sloth.runveal.running.component.CourseProgress
import com.sloth.runveal.running.component.RecordingNewRoadBadge
import com.sloth.runveal.running.component.RecordingOverlay
import com.sloth.runveal.running.contract.RecordingPhase
import com.sloth.runveal.running.contract.RecordingState
import com.sloth.runveal.tutorial.TutorialCourse
import com.sloth.runveal.tutorial.contract.TutorialPlayback
import kotlinx.coroutines.delay

/** 시안의 현위치 마커 크기 — 말풍선이 이 사각형의 위/아래에 선다. */
private val RUN_MARKER_SIZE = 30.dp

/**
 * TU_04 — 러닝 중. 지나온 길이 금색으로 칠해지는 걸 보여 준다.
 *
 * **러닝 화면의 오버레이를 그대로 가져다 쓴다**([RecordingOverlay]·[RecordingNewRoadBadge]) — 배지,
 * 범례 세 줄, "내 위치", 하단 패널이 전부 앱과 같은 것이다(TU_02가 `MakeCoursePanel`을 쓴 것과 같은
 * 이유). 화면 자체(`RecordingScreen`)는 ViewModel·추적 서비스·GPS를 타서 가져올 수 없다.
 *
 * **하단 패널 수치는 내내 멈춰 있다** — `0.00km` / `남은 거리 5.2km` / `00:00` / `0'00″` / `0%`,
 * 배지도 `+0.0km`. 시안 8컷이 그렇고, 움직이는 건 지도 위 금색 선뿐이다. 러닝 전체를 흉내 내는 게
 * 아니라 "달린 만큼 칠해진다" 한 가지만 가르치는 자리라, 코스 5.2km 중 앞
 * [TutorialStyle.RUN_PREVIEW_METERS]만 달린다.
 *
 * **카메라가 선 머리를 따라간다** — 지도가 흐르고 마커는 화면 가운데 머문다. 지도를 **돌리지는
 * 않고**(북쪽 고정) 방향 삼각형도 없다 — 그건 나침반 표시인데 튜토리얼은 위치 권한 전이라 넣을
 * 값이 없다(iOS와 맞춘 결정).
 *
 * **이 단계만 탭을 기다렸다가 재생한다**([TutorialPlayback.AwaitingTap]) — 말풍선 ①이 "화면을
 * 터치해"라고 직접 요구하는데 안 눌러도 흘러가면 안내와 어긋나서다. 탭하면 40단계 성장이 시작되고,
 * 성장 앞 한 컷은 말풍선 없이 지나간다([TutorialStyle.RUN_BUBBLE_SWITCH_STEP], 시안 컷2).
 * **재생 중 탭하면 끝으로 건너뛴다**(TU_06과 같은 규칙).
 *
 * 말풍선은 ①·② 모두 **마커 위**에 선다 — 시안은 ①만 아래였지만 그건 시안 쪽 마커가 더 위에
 * 있어서였다(아래 `bubbleTailEdge` 주석).
 */
@Composable
fun TutorialRunningStage(
    playback: TutorialPlayback,
    onPlaybackFinished: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val courses by rememberTutorialCourses()
    // TU_03에서 고른 "코스 A"로 달린다.
    val course = courses.firstOrNull()
    val mapState = rememberMapState(TUTORIAL_MAP_CENTER, MapConfig.RECORDING_ZOOM)

    // 탭을 기다리는 동안은 출발점에 서 있고(0), 건너뛰면 끝 그림(마지막 단계)으로 간다.
    val waiting = playback == TutorialPlayback.AwaitingTap
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(playback, course) {
        if (course == null) return@LaunchedEffect
        when (playback) {
            TutorialPlayback.AwaitingTap -> step = 0
            // 탭으로 건너뛰었거나 재생이 끝났다 — 끝 그림을 바로 보여준다.
            TutorialPlayback.None -> step = TutorialStyle.RUN_GROW_STEPS
            TutorialPlayback.Playing -> {
                for (index in 0..TutorialStyle.RUN_GROW_STEPS) {
                    step = index
                    delay(TutorialStyle.RUN_GROW_TOTAL_MILLIS / TutorialStyle.RUN_GROW_STEPS)
                }
                onPlaybackFinished()
            }
        }
    }

    // 지금까지 달린 선. 끝점을 두 점 사이에서 비례로 끊어 속도가 일정하다([TutorialCourse.prefix]).
    val runPath = remember(course, step) {
        course?.prefix(TutorialStyle.RUN_PREVIEW_METERS * step / TutorialStyle.RUN_GROW_STEPS).orEmpty()
    }
    val head = runPath.lastOrNull()

    // 카메라는 선 머리를 쫓는다. 줌은 처음 값 그대로 둔다(moveTo에 줌을 안 준다) — 매 걸음 줌까지
    // 다시 맞추면 지도가 숨을 쉰다.
    LaunchedEffect(head) { head?.let { mapState.moveTo(it) } }

    val density = LocalDensity.current
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var panelHeight by remember { mutableStateOf(0.dp) }

    // 말풍선이 가리키는 건 UI 요소가 아니라 **화면 가운데 머무는 마커**다 — 카메라가 그 점을
    // 가운데로 가져오므로 좌표를 직접 만든다(TU_06이 지도 위 한 점을 가리키는 것과 같은 방식).
    val anchor = if (stageSize.width > 0) {
        with(density) {
            val half = RUN_MARKER_SIZE.toPx() / 2f
            val cx = stageSize.width / 2f
            val cy = stageSize.height / 2f
            Rect(cx - half, cy - half, cx + half, cy + half)
        }
    } else {
        null
    }

    // 탭을 기다리는 동안 ①, 자라기 시작하고 한 컷은 말풍선 없이(시안 컷2), 그 뒤로 ②.
    val bubble = when {
        waiting -> AnnotatedString(stringResource(R.string.tutorial_bubble_running_start))
        step < TutorialStyle.RUN_BUBBLE_SWITCH_STEP -> null
        else -> tutorialBoldedText(
            text = stringResource(R.string.tutorial_bubble_running_done),
            boldPart = stringResource(R.string.tutorial_bubble_running_done_bold),
        )
    }

    CompositionLocalProvider(LocalMapState provides mapState) {
        TutorialSpotlight(
            onTap = onTap,
            modifier = modifier.onSizeChanged { stageSize = it },
            // 시안의 전면 스크림은 꺼져 있다 — 지도가 주인공이라 어둡게 덮지 않는다. 대신 하단
            // 패널만 따로 덮는다(아래 [TutorialPanelScrim]).
            scrim = false,
            bubbleText = bubble,
            // **①·② 둘 다 마커 위**에 선다. 시안은 ①만 마커 아래였는데, 그건 시안 구도에서
            // 마커가 화면 위쪽(y=267)에 있어 나온 결과다 — 우리는 카메라가 선 머리를 화면 정가운데로
            // 가져오므로 아래에 세우면 좌하단 범례를 덮는다. 같은 자리에 서면 2초 뒤 전환이 글자만
            // 바뀌는 모양이 돼 말풍선이 튀지도 않는다.
            bubbleTailEdge = TutorialBubbleTailEdge.Bottom,
            bubbleTarget = anchor,
        ) { measure ->
            if (measure) {
                RunvealMap(
                    modifier = Modifier.fillMaxSize(),
                    state = mapState,
                    // 러닝 중 지도는 동 경계를 안 띄우고 "줌인 상태" 밝기로 고정이다(홈 Map Shell과 같은 규칙).
                    keepZoomedInStyle = true,
                )
                MapLayers(
                    // 추천 코스는 흰 점선 안내선으로 **전체**를 그린다 — 화면 밖까지 이어져 "아직 남았다"가 읽힌다.
                    MapLayerSpec(
                        MapConfig.SOURCE_RECORDING_COURSE_GUIDE,
                        buildRecommendedRouteGeoJson(
                            listOfNotNull(
                                course?.let { RecommendedRoute(id = it.id, points = it.points, selected = true) },
                            ),
                        ),
                    ),
                    // 지나온 길은 전부 "처음 가보는 길"이다 — 코스 A가 새 길로만 짜여 있다(TU_03 말풍선).
                    MapLayerSpec(MapConfig.SOURCE_LIVE_RUN_NEW, buildVisitedRoadGeoJson(listOf(runPath))),
                )
                MapDotMarkers(listOfNotNull(head?.let { MapPin(it, RunvealMapMarkerType.Current) }))
            }

            RecordingNewRoadBadge(
                distanceLabel = stringResource(R.string.tutorial_run_new_road_value),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = RunvealTheme.layout.marginScreen, vertical = RunvealTheme.spacing.space16),
            )

            RecordingOverlay(
                state = tutorialRecordingState(course),
                onPanelHeightChange = { panelHeight = it },
                onLocateClick = onTap,
                courseProgress = tutorialCourseProgress(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                RunvealRunPauseButton(onClick = onTap)
            }

            // 시안이 하단 패널만 40%로 덮는다 — 지금 가르치는 건 지도라, 숫자가 멈춰 있는 패널은
            // 한 걸음 뒤로 물린다(전면 스크림은 꺼져 있다).
            TutorialPanelScrim(height = panelHeight, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * 시안 8컷 내내 고정인 러닝 수치 — 기록 화면과 같은 모델이라 패널이 앱 그대로 그려진다.
 *
 * [course]를 넣는 건 범례 때문이다 — 오버레이가 `selectedCoursePath`가 있을 때만 "추천 코스"(흰
 * 점선) 줄을 더 보여 주는데, 시안 TU_04의 범례는 세 줄짜리다.
 */
@Composable
private fun tutorialRecordingState(course: TutorialCourse?): RecordingState = RecordingState(
    phase = RecordingPhase.RECORDING,
    selectedCoursePath = course?.points,
    selectedCourseIsLoop = true,
    elapsedLabel = stringResource(R.string.tutorial_run_elapsed),
    distanceLabel = stringResource(R.string.tutorial_run_distance),
    paceLabel = stringResource(R.string.tutorial_run_pace),
    newRoadLabel = stringResource(R.string.tutorial_run_new_road_value),
)

@Composable
private fun tutorialCourseProgress(): CourseProgress = CourseProgress(
    remainingDistanceLabel = stringResource(R.string.tutorial_run_remaining_distance),
    progressPercent = 0,
)

/** 하단 패널을 덮는 스크림 — 패널과 같은 모양(위 모서리 24)이라 지도가 비치는 어깨가 남지 않는다. */
@Composable
private fun TutorialPanelScrim(height: Dp, modifier: Modifier = Modifier) {
    if (height <= 0.dp) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                TutorialStyle.scrim,
                RoundedCornerShape(topStart = RunvealTheme.radius.radius24, topEnd = RunvealTheme.radius.radius24),
            ),
    )
}
