package com.sloth.runveal.tutorial.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapLayerSpec
import com.sloth.runveal.core.map.MapLayers
import com.sloth.runveal.core.map.RecommendedRoute
import com.sloth.runveal.core.map.buildRecommendedRouteGeoJson
import com.sloth.runveal.core.map.buildVisitedRoadGeoJson
import com.sloth.runveal.designsystem.component.button.RunvealRunPauseButton
import com.sloth.runveal.designsystem.component.map.RunvealMapMarker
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
import com.sloth.runveal.core.map.R as MapR

/**
 * 방향 화살표가 도는 칸 — **앱이 쓰는 그림 그대로**다.
 *
 * `map_location_bearing`은 56dp 캔버스 위쪽에 화살표를 올려 둔 벡터이고, MapLibre는 그걸 위치 점
 * **중심에 놓고 중심을 축으로** 돌린다([CurrentLocationLayer][com.sloth.runveal.core.map]). 그래서
 * 여기서도 56 칸을 통째로 돌리면 러닝 화면과 같은 그림이 나온다 — 크기·띄운 높이·기울기 보정이
 * 전부 그 파일 안에 들어 있어 따로 맞출 값이 없다.
 */
private val RUN_MARKER_BOX = 56.dp

/** 현위치 점의 보이는 지름 — 말풍선 간격의 기준이다(`RunvealMapMarker`의 Current와 같은 값). */
private val RUN_DOT_SIZE = 18.dp

/**
 * 말풍선 꼬리 끝과 **점 위 가장자리** 사이 빈 간격. 다른 단계의 기본값([TutorialStyle.bubbleTailGap],
 * 9)보다 넓다 — 마커가 화면 한가운데라 말풍선이 바로 위에 붙으면 둘이 한 덩어리로 보인다.
 */
private val RUN_BUBBLE_GAP = 28.dp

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
 * **재생은 값 하나(0~1)가 흐르는 것**이고 마커·카메라·선이 매 프레임 그 값을 함께 읽는다 —
 * 그래서 셋이 어긋날 수가 없다.
 *
 * **카메라가 선 머리를 따라간다** — 지도가 흐르고 마커는 화면 가운데 머문다. 지도를 **돌리지는
 * 않고**(북쪽 고정) 방향 삼각형도 없다 — 그건 나침반 표시인데 튜토리얼은 위치 권한 전이라 넣을
 * 값이 없다(iOS와 맞춘 결정).
 *
 * **이 단계만 탭을 기다렸다가 재생한다**([TutorialPlayback.AwaitingTap]) — 말풍선 ①이 "화면을
 * 터치해"라고 직접 요구하는데 안 눌러도 흘러가면 안내와 어긋나서다. 탭하면 40단계 성장이 시작되고,
 * 성장 앞 한 컷은 말풍선 없이 지나간다([TutorialStyle.RUN_BUBBLE_SWITCH_STEP], 시안 컷2).
 * **재생 중 탭은 삼킨다** — 건너뛰기로 쓰면 그 탭이 다음 단계까지 넘겨 버린다.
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
    // TU_03에서 고른 "코스 A"로 달린다. **좌표를 뒤집어서** 달린다 — 에셋 순서대로 가면 앞 500m가
    // 방위 153°(남동)라 남북으로 360m 내려가, 화면에서는 마커가 계속 **아래로** 흘러간다. 역순은
    // 같은 자리에서 307°(북서)로 258m 올라간다. 코스가 폐곡선이라 어느 쪽으로 돌든 길이도 모양도
    // 같고, **에셋은 그대로 둔다**(디자이너가 준 순서다) — 뒤집는 건 이 재생 자리에서만이다.
    val course = remember(courses) { courses.firstOrNull()?.let { it.copy(points = it.points.reversed()) } }
    val mapState = LocalMapState.current
    // 러닝 중 지도도 동 경계를 안 띄우고 "줌인 상태" 밝기로 고정이다(홈 Map Shell과 같은 규칙).
    TutorialMapSetup(keepZoomedInStyle = true)

    // 입장 연출 중이거나(Idle) 탭을 기다리는 동안(AwaitingTap)은 출발점에 서 있고, 다 자란 뒤
    // (Finished)에는 끝 그림이다. 말풍선 ①은 아직 안 달린 두 구간에 선다.
    val waiting = playback == TutorialPlayback.Idle || playback == TutorialPlayback.AwaitingTap
    // 재생은 **0에서 1까지 흐르는 값 하나**다. 마커·카메라·말풍선이 전부 이 값을 읽으므로 서로
    // 어긋날 수가 없다(예전에는 40단계로 쪼개 마커가 초당 10번 순간이동했다).
    val progress = remember { Animatable(0f) }
    LaunchedEffect(playback, course) {
        if (course == null) return@LaunchedEffect
        when (playback) {
            TutorialPlayback.Idle, TutorialPlayback.AwaitingTap -> progress.snapTo(0f)
            TutorialPlayback.Finished -> progress.snapTo(1f)
            TutorialPlayback.Playing -> {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    // 달리는 속도는 일정하다 — 가속·감속이 붙으면 "따라 달리는" 느낌이 깨진다.
                    animationSpec = tween(TutorialStyle.RUN_GROW_TOTAL_MILLIS, easing = LinearEasing),
                )
                onPlaybackFinished()
            }
        }
    }

    val ranMeters = TutorialStyle.RUN_PREVIEW_METERS * progress.value
    // 선 머리 — 점과 점 **사이까지** 집어서 매 프레임 조금씩 움직인다.
    val head = course?.pointAt(ranMeters)

    // 카메라는 머리를 쫓는다. **애니메이션 없이 매 프레임 꽂는다** — 위치 자체가 이미 부드러워서
    // 여기에 또 애니메이션을 걸면(기본 300ms) 매 프레임 새 애니메이션이 시작돼 오히려 뒤처진다.
    // 줌은 첫 프레임에만 맞춘다(지도를 앞 단계와 같이 쓰므로 들어올 때 다른 줌에 있다).
    var cameraPlaced by remember { mutableStateOf(false) }
    LaunchedEffect(head) {
        val point = head ?: return@LaunchedEffect
        if (cameraPlaced) {
            mapState.moveTo(point, animated = false)
        } else {
            cameraPlaced = true
            mapState.moveTo(point, MapConfig.RECORDING_ZOOM, animated = false)
        }
    }

    // 지금까지 달린 선. **마커와 같은 값에서, 같은 프레임에** 만든다 — 끝점도 보간되므로 선 끝이
    // 마커와 정확히 붙는다. GeoJSON을 매 프레임 다시 먹이는 비용은 재 봤더니 주기를 낮춰도
    // 차이가 없었다([TutorialStyle.RUN_GROW_TOTAL_MILLIS] 주석).
    val runPath = course?.prefix(ranMeters).orEmpty()

    val density = LocalDensity.current
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var panelHeight by remember { mutableStateOf(0.dp) }

    // 말풍선이 가리키는 건 UI 요소가 아니라 **화면 가운데 머무는 마커**다 — 카메라가 머리를
    // 가운데로 꽂으므로 좌표를 직접 만든다(TU_06이 지도 위 한 점을 가리키는 것과 같은 방식).
    //
    // 기준은 **보이는 점의 위 가장자리**다(화살표가 아니라) — 중앙으로 재면 반지름만큼 어긋난다.
    // 사각형 위쪽을 [RUN_BUBBLE_GAP]만큼 끌어올려 두면, 말풍선이 늘 쓰는 간격
    // ([TutorialStyle.bubbleTailGap])과 합쳐져 꼬리 끝이 점에서 그만큼 떨어진다.
    val anchor = if (stageSize.width > 0) {
        with(density) {
            val cx = stageSize.width / 2f
            val cy = stageSize.height / 2f
            val dotTop = cy - RUN_DOT_SIZE.toPx() / 2f
            Rect(cx, dotTop - (RUN_BUBBLE_GAP - TutorialStyle.bubbleTailGap).toPx(), cx, cy)
        }
    } else {
        null
    }

    // 탭을 기다리는 동안 ①, 자라기 시작하고 한 컷은 말풍선 없이(시안 컷2), 그 뒤로 ②.
    val bubble = when {
        waiting -> AnnotatedString(stringResource(R.string.tutorial_bubble_running_start))
        progress.value < TutorialStyle.RUN_BUBBLE_SWITCH_PROGRESS -> null
        else -> tutorialBoldedText(
            text = stringResource(R.string.tutorial_bubble_running_done),
            boldPart = stringResource(R.string.tutorial_bubble_running_done_bold),
        )
    }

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
        }

        // 마커는 **지도가 아니라 화면 가운데**에 그린다. 카메라가 매 프레임 머리를 가운데로 꽂으니
        // 그 자리가 곧 머리이고, 지도 마커에 방위를 흘릴 필요도 없다(그건 프로덕션 지도와
        // 디자인시스템까지 번지는 일이다). 선 갱신이 느려도 마커가 어긋나지 않는 것도 이 덕이다.
        RunHeadMarker(bearingDegrees = course?.bearingAt(ranMeters) ?: 0f, modifier = Modifier.align(Alignment.Center))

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

/**
 * 진행 방향 화살표 + 현위치 점.
 *
 * 각도는 **경로의 접선**이다([TutorialCourse.bearingAt]) — 나침반이 아니라 좌표에서 나오므로 위치와
 * 같은 값에서 나오고 따로 튀지 않는다. 튜토리얼은 위치 권한 전이라 나침반 값도 없다.
 */
@Composable
private fun RunHeadMarker(bearingDegrees: Float, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(RUN_MARKER_BOX), contentAlignment = Alignment.Center) {
        Image(
            // 러닝 화면이 쓰는 그 벡터다 — 직접 조립하지 않는다. 색을 품은 벡터라 tint도 주지 않는다.
            painter = painterResource(MapR.drawable.map_location_bearing),
            contentDescription = null,
            modifier = Modifier.matchParentSize().rotate(bearingDegrees),
        )
        RunvealMapMarker(type = RunvealMapMarkerType.Current)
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
