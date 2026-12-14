package com.sloth.runveal.running

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sloth.runveal.core.map.LiveRoadClassifier
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapDotMarkers
import com.sloth.runveal.core.map.MapLayerSpec
import com.sloth.runveal.core.map.MapLayers
import com.sloth.runveal.core.map.MapPin
import com.sloth.runveal.core.map.RecommendedRoute
import com.sloth.runveal.core.map.buildRecommendedRouteGeoJson
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupEqual
import com.sloth.runveal.designsystem.component.button.RunvealRunPauseButton
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.designsystem.component.map.RunvealNavigationBanner
import com.sloth.runveal.designsystem.component.overlay.RunvealDialog
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.running.R
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.map.MapConfig
import com.sloth.runveal.permission.RequestNotificationPermissionOnce
import com.sloth.runveal.recording.CourseProgressTracker
import com.sloth.runveal.recording.TrackRecorder
import com.sloth.runveal.running.component.CourseProgress
import com.sloth.runveal.running.component.RecordingNewRoadBadge
import com.sloth.runveal.running.component.RecordingOverlay
import com.sloth.runveal.running.contract.RecordingEffect
import com.sloth.runveal.running.contract.RecordingIntent
import com.sloth.runveal.running.contract.RecordingPhase
import com.sloth.runveal.tracking.TrackingService
import com.sloth.runveal.ui.mvi.CollectEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val COURSE_GUIDE_TICKER_INTERVAL_MS = 1000L

/**
 * "기록 시작/종료" 오버레이 — Map Shell(`feature:home`) 위에 얹힌다. `recording-lifecycle.md` §3/§5.
 * 지도 위 꼬리·확정 구간 렌더링(§4)은 실시간 매칭 레이어(이번 범위 밖)가 붙기 전까지는 비워 둔다.
 *
 * 이 화면에 들어오는 경로는 홈 지도의 "러닝 시작" 버튼, 또는 코스 상세의 "이 코스로 러닝 시작"
 * 버튼 — 어느 쪽이든 진입 자체를 "시작" 의도로 본다. 별도의 "시작" 버튼을 다시 보여주지 않고
 * [LaunchedEffect]로 바로 기록을 시작한다.
 */
@Composable
fun RecordingScreen(
    onClose: () -> Unit,
    onDiscarded: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecordingViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val mapState = LocalMapState.current

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            RecordingEffect.StartTrackingService -> TrackingService.start(context)
            RecordingEffect.PauseTrackingService -> TrackingService.pause(context)
            RecordingEffect.ResumeTrackingService -> TrackingService.resume(context)
            // 결과 화면으로 넘어가는 건 서비스를 실제로 멈춘 **뒤**에 한다. 종료 버튼에서 바로
            // onClose()를 부르면 이 화면이 pop되면서 effect 수집기가 취소돼, Channel에 들어간
            // StopTrackingService가 전달되지 못한다 — 서비스가 계속 돌아 기록이 저장되지도,
            // TrackResultHolder가 publish되지도 않아서 결과 화면이 무한 로딩에 빠졌다.
            is RecordingEffect.StopTrackingService -> {
                TrackingService.stop(context, saveRecord = effect.saveRecord)
                // 100m/1분을 못 채운 러닝은 저장하지 않으니 보여줄 결과도 없다 — 결과 화면을 건너뛰고
                // 홈으로 돌려보낸다.
                if (effect.saveRecord) onClose() else onDiscarded()
            }
        }
    }

    // 이 화면에 들어온 것 자체가 "러닝 시작"이라, 알림 권한을 묻기에 맥락이 가장 분명한 자리다
    // (앱 첫 실행에 몰아서 묻지 않는다). 러닝을 막지 않으므로 결과를 기다리지도, 보지도 않는다 —
    // 거부되면 지속 알림이 안 보일 뿐 TrackingService는 그대로 돈다.
    RequestNotificationPermissionOnce()

    LaunchedEffect(Unit) {
        if (state.phase == RecordingPhase.IDLE) viewModel.onIntent(RecordingIntent.StartClicked)
    }

    // 뒤로가기로 화면을 못 벗어나게 한다 — 종료는 반드시 "종료하기" 버튼으로. 확인 다이얼로그가
    // 떠 있을 때만 뒤로가기가 그걸 닫는다(Dialog가 자기 뒤로가기를 먼저 먹지만, 그 전에 이 화면이
    // 가로채는 경우에도 같이 닫히게 둔다).
    BackHandler(enabled = true) {
        if (state.finishDialog != null) viewModel.onIntent(RecordingIntent.StopDismissed)
    }

    // 러닝 중 지도 카메라 — 달리는 동안엔 현재 위치를 계속 따라가고(북쪽 고정), 일시정지하면 멈춘다.
    // 줌은 **시작할 때 한 번만** 맞춘다: 재개할 때 다시 맞추면 그 사이 사용자가 보려고 조절해 둔
    // 배율이 멋대로 되돌아간다("내 위치" 버튼도 같은 이유로 줌을 안 건드린다).
    var isFirstStart by remember { mutableStateOf(true) }
    LaunchedEffect(state.phase) {
        when (state.phase) {
            RecordingPhase.RECORDING -> {
                mapState.startFollowingCurrentLocation(zoom = if (isFirstStart) MapConfig.RECORDING_ZOOM else null)
                isFirstStart = false
            }
            RecordingPhase.PAUSED -> mapState.stopFollowingCurrentLocation()
            RecordingPhase.IDLE -> Unit
        }
    }
    // 하단 패널이 지도를 가리는 높이를 지도에 알려준다 — 현재 위치가 화면 가운데가 아니라 **패널 위
    // 보이는 영역의 가운데**에 오게 한다. 패널 높이는 기록/일시정지·코스 진행 표시 유무로 달라져서
    // 실제로 재서(onSizeChanged) 넘긴다.
    var panelHeight by remember { mutableStateOf(0.dp) }
    LaunchedEffect(panelHeight) { mapState.followBottomInset = panelHeight }
    // 지도(Map Shell)는 이 화면보다 오래 살아 있다 — 나갈 때 끄지 않으면 홈 지도가 계속 현재 위치를
    // 따라다닌다. 패널만큼 아래를 비워 두던 카메라 여백도 이때 같이 되돌린다(러닝 중에는 그대로 둬야
    // 일시정지·드래그 때 지도가 튀지 않는다 — stopFollowingCurrentLocation KDoc).
    DisposableEffect(Unit) {
        // 러닝 중에는 내 위치 마커에 지금 바라보는 방향을 화살표로 띄운다.
        mapState.showsHeadingIndicator = true
        onDispose {
            mapState.showsHeadingIndicator = false
            mapState.stopFollowingCurrentLocation(resetAnchor = true)
            mapState.followBottomInset = 0.dp
        }
    }

    // "이 코스로 러닝 시작"으로 들어왔으면(selectedCoursePath) 그 코스를 흰 점선 안내선으로 그린다.
    // 안내선은 현위치와 무관하게 추천 코스 **전체**를 그대로 유지한다 — MVP 1차에서는 현위치에 따라
    // 코스를 바꾸지 않는다. 매초 남은 거리·진행률([CourseProgress])만 따로 계산해서 패널에 넘긴다.
    val selectedCoursePath = state.selectedCoursePath
    var courseProgress by remember { mutableStateOf<CourseProgress?>(null) }
    if (selectedCoursePath != null && selectedCoursePath.size >= 2) {
        // 코스 전체가 보이게 카메라를 맞추지는 않는다 — 러닝 중 카메라는 현재 위치를 따라가는 게
        // 우선이라(위 추적 블록) 코스에 맞춰 봐도 곧 현재 위치로 끌려간다. 코스는 안내선으로만
        // 보여주고, 전체 모양을 보고 싶으면 지도를 직접 줌아웃하면 된다(그때 추적도 풀린다).

        // 출발·도착 핀 — 코스 상세/추천 결과 화면과 같은 규칙으로, 순환 코스는 도착이 곧 출발이라
        // 같은 자리에 마커가 겹치지 않게 출발만 띄운다.
        val courseMarkers = remember(selectedCoursePath, state.selectedCourseIsLoop) {
            listOfNotNull(
                selectedCoursePath.firstOrNull()?.let { MapPin(it, RunvealMapMarkerType.Start) },
                selectedCoursePath.lastOrNull()?.takeIf { !state.selectedCourseIsLoop }
                    ?.let { MapPin(it, RunvealMapMarkerType.End) },
            )
        }
        MapDotMarkers(courseMarkers)

        // 안내선 위 진행 방향 화살표를 2색으로 가르려고 코스를 "이미 가본 구간 / 아직 안 가본
        // 구간"으로 나눈다([CourseGuideLayer]) — 추천 결과 화면의 2색 선과 **같은 근거**
        // ([LiveRoadClassifier])라, 같은 코스가 추천 화면과 러닝 화면에서 다르게 갈릴 수 없다.
        // 러닝 진행률([CourseProgressTracker])과는 다른 축이다 — 섞지 마라.
        //
        // DB를 읽어서 IO에서 코스당 한 번만 돌린다. 끝나기 전 몇 프레임은 분할이 비어 있어 화살표가
        // 전부 "새 길" 색으로 보이는데, 적립이 없는 사용자의 정상 표시와 같은 상태라 튀지 않는다.
        var courseSplit by remember(selectedCoursePath) { mutableStateOf<LiveRoadClassifier.Result?>(null) }
        LaunchedEffect(selectedCoursePath) {
            courseSplit = withContext(Dispatchers.IO) {
                LiveRoadClassifier(RunvealDatabaseProvider.database)
                    .also { it.refreshExploredSegments() }
                    .classify(selectedCoursePath)
            }
        }

        // 코스가 바뀌지 않는 한 안내선도 그대로다 — 매초 다시 만들 이유가 없다.
        val courseGuideGeoJson = remember(selectedCoursePath, courseSplit) {
            buildRecommendedRouteGeoJson(
                listOf(
                    RecommendedRoute(
                        id = "selected-course",
                        points = selectedCoursePath,
                        selected = true,
                        exploredPaths = courseSplit?.oldRuns.orEmpty(),
                        newPaths = courseSplit?.newRuns.orEmpty(),
                    ),
                ),
            )
        }
        // 진행률은 "달린 거리"가 아니라 **코스를 실제로 지나간 만큼**으로 센다([CourseProgressTracker]).
        // 달린 거리로 세면 코스와 상관없는 곳을 달려도 진행률이 오르고, 코스를 다 안 돌았는데 거리만
        // 채워도 100%가 됐다. 순환 코스는 출발점과 도착점이 같은 자리라 "현위치에서 가장 가까운 점"
        // 방식도 못 쓴다 — 출발하자마자 도착점이 잡혀서 100%로 튄다.
        val progressTracker = remember(selectedCoursePath) { CourseProgressTracker(selectedCoursePath) }
        LaunchedEffect(selectedCoursePath) {
            var consumedPointCount = 0
            while (true) {
                // 매초 "마지막 위치"만 보면 그 사이 지나친 코스 구간을 놓칠 수 있어, 아직 안 본 점을 전부 넘긴다.
                val filteredPoints = TrackRecorder.currentFilteredPoints()
                if (filteredPoints.size > consumedPointCount) {
                    progressTracker.advance(
                        filteredPoints.drop(consumedPointCount).map { LatLon(lat = it.lat, lon = it.lon) },
                    )
                    consumedPointCount = filteredPoints.size
                }
                courseProgress = CourseProgress(
                    remainingDistanceLabel = "%.2f".format(progressTracker.remainingMeters / 1000.0),
                    progressPercent = progressTracker.progressPercent,
                )
                delay(COURSE_GUIDE_TICKER_INTERVAL_MS)
            }
        }
        MapLayers(MapLayerSpec(MapConfig.SOURCE_RECORDING_COURSE_GUIDE, courseGuideGeoJson))
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (state.phase != RecordingPhase.IDLE) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = RunvealTheme.layout.marginScreen, vertical = RunvealTheme.spacing.space16),
                verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space12),
            ) {
                // 일시정지 중에는 기록이 멈췄다는 걸 지도 위에서도 알린다(시안 C0-1) — 하단 패널의
                // 숫자가 멈춘 것만으로는 멈췄는지 느린지 알기 어렵다.
                if (state.phase == RecordingPhase.PAUSED) {
                    RunvealNavigationBanner(
                        icon = RunvealIcons.Pause,
                        instruction = stringResource(R.string.recording_paused_banner_title),
                        description = stringResource(R.string.recording_paused_banner_description),
                    )
                }
                // 신호가 약하면 기록이 끊길 수 있다는 걸 알린다 — 나중에 결과에서 거리가 짧게 나왔을 때
                // 이유를 알 수 있어야 한다. 일시정지 중에는 어차피 기록을 안 하므로 띄우지 않는다.
                if (state.isGpsWeak && state.phase == RecordingPhase.RECORDING) {
                    RunvealNavigationBanner(
                        icon = RunvealIcons.Alert,
                        instruction = stringResource(R.string.recording_weak_gps_banner_title),
                        description = stringResource(R.string.recording_weak_gps_banner_description),
                    )
                }
                RecordingNewRoadBadge(distanceLabel = state.newRoadLabel)
            }
        }
        when (state.phase) {
            // 시작 직후 TrackRecorder.state가 아직 안 바뀐 찰나 — 그릴 게 없다.
            RecordingPhase.IDLE -> Unit
            RecordingPhase.RECORDING -> RecordingOverlay(
                state = state,
                onPanelHeightChange = { panelHeight = it },
                // 현재 줌은 그대로 두고 위치로 복귀하면서 추적을 다시 켠다(드래그·핀치로 풀린 뒤 복귀하는 길).
                onLocateClick = { mapState.startFollowingCurrentLocation() },
                courseProgress = courseProgress,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                RunvealRunPauseButton(onClick = { viewModel.onIntent(RecordingIntent.PauseClicked) })
            }
            RecordingPhase.PAUSED -> RecordingOverlay(
                state = state,
                onPanelHeightChange = { panelHeight = it },
                onLocateClick = { mapState.startFollowingCurrentLocation() },
                courseProgress = courseProgress,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                RunvealButtonGroupEqual(
                    firstLabel = stringResource(R.string.recording_stop_button),
                    // 바로 끝내지 않고 한 번 더 묻는다 — 실제 종료는 다이얼로그의 "끝내기"에서.
                    onFirstClick = { viewModel.onIntent(RecordingIntent.StopRequested) },
                    secondLabel = stringResource(R.string.recording_resume_button),
                    onSecondClick = { viewModel.onIntent(RecordingIntent.ResumeClicked) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // RunvealDialog는 내용만 그리는 컴포넌트라(그 KDoc 참고) Compose의 Dialog로 감싼다 —
        // 바깥을 누르거나 뒤로가기로 닫히는 동작을 거기서 얻는다(기록 상세의 삭제 다이얼로그와 같다).
        state.finishDialog?.let { finishDialog ->
            // 100m·1분을 못 채운 러닝은 저장되지 않으니, 끝내면 기록이 남는다는 안내를 그대로 쓸 수
            // 없다 — 문구와 버튼을 "저장 없이 종료"로 바꿔 끝내기 전에 알린다.
            val willSave = finishDialog.willSaveRecord
            Dialog(onDismissRequest = { viewModel.onIntent(RecordingIntent.StopDismissed) }) {
                RunvealDialog(
                    title = stringResource(
                        if (willSave) {
                            R.string.recording_finish_dialog_title
                        } else {
                            R.string.recording_finish_dialog_unsaved_title
                        },
                    ),
                    description = stringResource(
                        if (willSave) {
                            R.string.recording_finish_dialog_description
                        } else {
                            R.string.recording_finish_dialog_unsaved_description
                        },
                    ),
                    confirmLabel = stringResource(
                        if (willSave) {
                            R.string.recording_finish_dialog_confirm
                        } else {
                            R.string.recording_finish_dialog_unsaved_confirm
                        },
                    ),
                    cancelLabel = stringResource(
                        if (willSave) {
                            R.string.recording_finish_dialog_cancel
                        } else {
                            R.string.recording_finish_dialog_unsaved_cancel
                        },
                    ),
                    // 화면 이동은 StopTrackingService effect를 처리한 뒤에 한다(위 CollectEffect).
                    onConfirm = { viewModel.onIntent(RecordingIntent.StopClicked) },
                    onCancel = { viewModel.onIntent(RecordingIntent.StopDismissed) },
                )
            }
        }
    }
}
