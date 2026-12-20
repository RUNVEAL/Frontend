package com.sloth.runveal.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import com.sloth.runveal.core.map.DongAssetRepository
import com.sloth.runveal.core.map.DongOverlayHolder
import com.sloth.runveal.core.map.LiveRoadClassifier
import com.sloth.runveal.core.map.LocalMapOverlayBottomInset
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapLayerSpec
import com.sloth.runveal.core.map.MapLayers
import com.sloth.runveal.core.map.MapOverlayLevel
import com.sloth.runveal.core.map.MapState
import com.sloth.runveal.core.map.RunvealMap
import com.sloth.runveal.core.map.buildVisitedRoadGeoJson
import com.sloth.runveal.core.map.loadDongOverlayBundle
import com.sloth.runveal.core.map.refreshDongOverlayFromServer
import com.sloth.runveal.core.map.rememberMapState
import com.sloth.runveal.courserecommend.navigation.courseDetailOverlay
import com.sloth.runveal.courserecommend.navigation.courseRecommendOverlay
import com.sloth.runveal.courserecommend.navigation.courseRecommendResultOverlay
import com.sloth.runveal.courserecommend.navigation.savedCourseDetailOverlay
import com.sloth.runveal.data.local.FileStore
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.data.local.TrackLocalStore
import com.sloth.runveal.data.local.TrackStoreVersion
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.card.RunvealHomeBottomPanel
import com.sloth.runveal.designsystem.component.card.RunvealLocationOffBanner
import com.sloth.runveal.designsystem.component.navigation.RunvealTabBar
import com.sloth.runveal.designsystem.component.navigation.RunvealTabBarContainer
import com.sloth.runveal.designsystem.component.navigation.RunvealTabItemSpec
import com.sloth.runveal.designsystem.component.overlay.RunvealDialog
import com.sloth.runveal.designsystem.component.overlay.RunvealLocationPermissionSettingsSheet
import com.sloth.runveal.designsystem.component.overlay.RunvealLocationPermissionSheet
import com.sloth.runveal.designsystem.component.overlay.RunvealLocationServicesSheet
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.devicestate.openBatteryOptimizationSettings
import com.sloth.runveal.devicestate.rememberLocationServicesState
import com.sloth.runveal.feature.home.R
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.map.MapConfig
import com.sloth.runveal.navigation.RunVealRoute
import com.sloth.runveal.navigation.RunvealNavTransitions
import com.sloth.runveal.navigation.rememberRunVealNavigator
import com.sloth.runveal.network.dong.CurrentDongHolder
import com.sloth.runveal.permission.LocationPermissionState
import com.sloth.runveal.permission.RequireLocationPermission
import com.sloth.runveal.permission.openAppSettings
import com.sloth.runveal.permission.rememberLocationPermissionState
import com.sloth.runveal.recording.RecordingRecoveryHolder
import com.sloth.runveal.recording.RecordingState
import com.sloth.runveal.recording.TrackRecorder
import com.sloth.runveal.result.LiveMatchHolder
import com.sloth.runveal.result.LiveNewRoadHolder
import com.sloth.runveal.running.navigation.recordingOverlay
import com.sloth.runveal.tracking.TrackingService
import com.sloth.runveal.running.navigation.resultOverlay
import com.sloth.runveal.tabcourse.navigation.courseGraph
import com.sloth.runveal.tabhome.navigation.homeMapOverlay
import com.sloth.runveal.tabmypage.navigation.myGraph
import com.sloth.runveal.tabrecord.navigation.recordGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val HOME_BOTTOM_PANEL_INNER_INSET = 6.dp

/** 토스트가 떠 있는 시간 — 디자인시스템 토스트 주석의 "3초"를 그대로 따른다. */

/**
 * 줌인 오버레이의 하단 액션 줄이 하단 패널 배너(위치 안내·서버 데이터 안내) 때문에 더 높아진 패널과
 * 안 겹치게 추가로 띄워야 하는 높이. 배너(40dp) + 패널 안쪽 top padding(12dp) + 배너·탭바 사이 gap(4dp) - 패널이 대신하는
 * 탭바 단독 바깥 padding(16dp) = 56dp. 매칭되는 토큰이 없어 직접 계산해 하드코딩했다.
 */
private val LOCATION_BANNER_EXTRA_INSET = 56.dp

/** 홈 하단 패널의 좌우 여백 — 화면 여백(16)의 예외. 위 주석 참고. */
private val HOME_PANEL_SIDE_MARGIN = 10.dp

/**
 * 홈 탭 화면 — Map Shell. 지도(`RunvealMap`)는 여기서 하나만 그리고, 탭 화면과 지도 위 흐름(홈 지도,
 * 코스 추천)은 전부 이 아래 단일 NavHost로 조립한다. 탭바 노출 규칙도 여기 한 곳에만 둔다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    onLoggedOut: () -> Unit,
    onReplayTutorialClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabNavigator = rememberRunVealNavigator()
    val mapState = rememberMapState()
    val locationPermissionState = rememberLocationPermissionState()
    // 권한(앱)과 위치 서비스(기기)는 서로 다른 상태라 따로 본다 — 둘 중 하나만 꺼져 있어도 위치를 못 받는다.
    val locationServicesState = rememberLocationServicesState()
    val isLocationBannerNeeded = !locationPermissionState.isGranted || !locationServicesState.isEnabled
    val context = LocalContext.current

    /**
     * 지난 실행에서 끊긴 러닝이 남아 있으면 여기서 저장을 돌린다 — 보통은 남은 게 없어 아무 일도
     * 일어나지 않는다.
     *
     * **홈에서 부르는 이유**: 포그라운드 서비스를 시작하므로 앱이 화면에 보이는 동안이어야 하고,
     * 저장됐다는 알림을 띄울 자리도 여기다(아래 recoveredRun 다이얼로그). 스플래시에서 부르면
     * 알림을 보여 줄 화면이 아직 없다.
     *
     * 파일을 들여다보므로 IO로 넘긴다.
     */
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { TrackingService.recoverIfNeeded(context) }
    }
    // 복구해서 저장한 러닝 — 있으면 한 번 알리고 비운다(RecordingRecoveryHolder).
    val recoveredRun by RecordingRecoveryHolder.notice.collectAsStateWithLifecycle()

    /**
     * **러닝을 시작하기 전에** 위치가 준비됐는지 보고, 안 됐으면 그 자리에서 안내 바텀시트를 띄운다.
     *
     * 그냥 보내면 앱이 죽는다 — 러닝 기록은 위치 권한이 있어야 시작할 수 있는 Foreground Service를
     * 띄우는데, 권한이 없으면 그 자리에서 SecurityException이 난다. 지도 위 안내 시트는 닫을 수
     * 있어서 "닫고 러닝 시작"이 그대로 가능했다.
     *
     * 권한과 위치 서비스는 서로 다른 상태라 순서대로 본다 — 둘 중 하나만 꺼져 있어도 위치를 못 받는다.
     *
     * **코스 탐색에는 걸지 않는다.** 코스를 찾아보는 데까지는 위치가 없어도 되고, 실제로 뛰기
     * 시작할 때만 필요하다.
     */
    var pendingRunStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    val requireLocationForRun: (() -> Unit) -> Unit = { proceed ->
        if (locationPermissionState.isGranted && locationServicesState.isEnabled) {
            proceed()
        } else {
            // 시트에서 허용·켜기를 마치면 이어서 실행한다(아래 LaunchedEffect).
            pendingRunStart = proceed
        }
    }

    // 시트를 띄운 뒤 사용자가 권한을 허용하거나 위치 서비스를 켜면, 다시 누르게 하지 않고 바로 잇는다.
    LaunchedEffect(locationPermissionState.isGranted, locationServicesState.isEnabled, pendingRunStart) {
        val proceed = pendingRunStart ?: return@LaunchedEffect
        if (locationPermissionState.isGranted && locationServicesState.isEnabled) {
            pendingRunStart = null
            proceed()
        }
    }
    val currentDestination by tabNavigator.navController.currentBackStackEntryAsState()
    val tabItems = listOf(
        RunvealTabItemSpec(RunvealIcons.Home, "홈"),
        RunvealTabItemSpec(RunvealIcons.Course, "내 코스"),
        RunvealTabItemSpec(RunvealIcons.Record, "기록"),
        RunvealTabItemSpec(RunvealIcons.My, "MY"),
    )

    val selectedIndex = when {
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.HomeMap>() == true -> 0
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.CourseRecommend>() == true -> 0
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.Course>() == true -> 1
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.SavedCourseDetail>() == true -> 1
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.Record>() == true -> 2
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.RecordDetail>() == true -> 2
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.My>() == true -> 3
        else -> 0
    }
    // 지도를 깔고 그 위에 올라가는 코스 흐름 — 추천(만들기·결과·상세)과 "내 코스"에서 들어가는
    // 코스 상세. 어느 쪽이든 탭바를 숨기고 동 경계·라벨을 걷어 코스에만 집중하게 한다.
    val isCourseFlowOverMap = currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.CourseRecommend>() == true ||
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.CourseRecommendResult>() == true ||
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.CourseDetail>() == true ||
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.SavedCourseDetail>() == true
    // 약관 및 정책은 탭 안에서 들어가지만 그 자체로 전체 화면이라 탭바를 숨긴다 — 뒤로가기로
    // 목록·MY 탭으로 돌아온다.
    val isTermsFlow = currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.Terms>() == true ||
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.TermsDetail>() == true ||
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.ImportRecords>() == true ||
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.ImportRecordsProgress>() == true ||
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.ImportRecordsResult>() == true
    // 기록 상세는 기록 탭 안에서 들어가지만 그 자체로 전체 화면이다 — 탭바까지 덮는다.
    val isRecordDetail = currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.RecordDetail>() == true
    // 지도 위 흐름(코스 추천, 코스 추천 결과, 코스 상세, 러닝 기록, 러닝 결과)과 약관 흐름,
    // 기록 상세에 들어가 있을 때만 탭바를 완전히 숨긴다.
    val showTabBar = !isCourseFlowOverMap &&
        !isTermsFlow &&
        !isRecordDetail &&
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.Recording>() != true &&
        currentDestination?.destination?.hasRoute<RunVealRoute.HomeTab.Result>() != true
    /**
     * 지도가 보여야 하는 목적지인지. 지도는 항상 그려 두고(끄면 MapLibre가 매번 스타일을 다시
     * 로드한다) 지도를 쓰지 않는 화면에서만 위를 덮는다 — 그래야 화면 전환 중 양쪽이 반투명해지는
     * 구간에 뒤의 지도가 비치지 않는다.
     *
     * 기준이 `currentBackStackEntry`가 **아니라** `visibleEntries`다. 앞의 것은 뒤로가기를 누른
     * 즉시 바뀌어서, 그걸로 덮개를 걷으면 **아직 사라지는 중인 화면** 뒤로 지도가 비친다 — MY에서
     * 홈으로 돌아올 때 MY 본문과 홈 지도가 한 화면에 겹쳐 보이던 원인이다. `visibleEntries`는
     * 전환이 끝날 때까지 나가는 화면도 들고 있어서, 그 화면이 다 사라진 뒤에야 덮개가 걷힌다.
     *
     * 비어 있는 첫 프레임은 시작 목적지가 HomeMap이라 덮지 않는다.
     */
    val visibleEntries by tabNavigator.navController.visibleEntries.collectAsStateWithLifecycle()
    val isMapDestination = visibleEntries.isEmpty() ||
        visibleEntries.all { it.destination.isMapDestination() }

    // 지금 서 있는 동 — 조회는 홈 지도 오버레이가 하고(tab-home), 여기선 그 결과만 본다.

    /**
     * 위치 권한·위치 서비스를 **막 켠 경우** 동 조회를 다시 시킨다.
     *
     * 홈 지도 오버레이는 화면에 들어올 때 한 번만 조회하는데, 첫 실행에서는 권한 창이 아직 떠 있는
     * 동안에 그 한 번을 써 버린다 — 현재 위치를 못 받아 조회를 건너뛰고, 그 화면은 권한 상태를
     * 모르니 허용한 뒤에도 다시 받지 않는다. 그래서 라벨이 "현재 위치"에 그대로 멈춰 있었다.
     *
     * 꺼짐 → 켜짐으로 **바뀔 때만** 보낸다. 처음부터 허용된 상태면 오버레이가 제대로 조회하므로
     * 같은 요청을 두 번 할 이유가 없다.
     */
    var wasLocationReady by remember {
        mutableStateOf(locationPermissionState.isGranted && locationServicesState.isEnabled)
    }
    LaunchedEffect(locationPermissionState.isGranted, locationServicesState.isEnabled) {
        val isLocationReady = locationPermissionState.isGranted && locationServicesState.isEnabled
        if (isLocationReady && !wasLocationReady) CurrentDongHolder.requestRetry()
        wasLocationReady = isLocationReady
    }
    val isDongLoadFailed by CurrentDongHolder.loadFailed.collectAsStateWithLifecycle()
    // 동 경계·탐험률 묶음 — 지도 레이어와 홈 오버레이가 같은 출처를 쓴다.
    val overlayBundle by DongOverlayHolder.state.collectAsStateWithLifecycle()

    /**
     * 홈 진입 — **내 위치 중심에 줌 16**([MapConfig.ROAD_SCALE_ENTRY_ZOOM]). 앱 실행과 하단 GNB
     * "홈"이 같은 동작이라 한 곳에 모아 둔다.
     *
     * 위치를 못 받으면(첫 실행에서 권한 창이 떠 있는 동안이 그렇다) 지도 기본 좌표
     * ([MapConfig.SEOUL_CITY_HALL])로 간다 — **줌은 폴백에서도 16이다.** 위치만 달라지고 줌은 안 바뀐다.
     *
     * 사양서 A3-1은 "내 동네 중심"이었는데 사용자가 "내 위치"로 바꿨다. 그래서 폴백 순서가
     * 뒤집혔다 — 전에는 `내 동네 → 현위치`였고 지금은 `현위치 → 지도 기본 좌표`다.
     */
    fun focusHomeEntry() {
        mapState.recenterToCurrentLocationOrFallback(
            zoom = MapConfig.ROAD_SCALE_ENTRY_ZOOM,
            fallbackCenter = MapConfig.SEOUL_CITY_HALL,
        )
    }

    /**
     * 동네 단위 진입 — **보던 자리를 그대로 두고 줌만** [MapConfig.DONG_SCALE_ENTRY_ZOOM]으로
     * 바꾼다. 사용자 결정으로 사양서 A3-2의 "동 전체 + 주변 동 일부에 맞추기"를 덮었다.
     *
     * 그래서 동 경계를 찾을 필요도, 중심을 옮길 필요도 없다 — `mapState.mainDongCode` 조회에
     * 기대지 않으므로 그 값이 아직 안 와 있어도 진입이 어긋나지 않는다. 보던 동이 계속 "메인 동"으로
     * 강조되는 것도 중심이 안 움직인 덕이다.
     *
     * 줌 변경은 **애니메이션**이다(`moveTo` → `animateCamera`). 중심이 그대로라 화면이 제자리에서
     * 당겨지는 모양이 되는데, 즉시 바꾸면 축척이 툭 끊겨 같은 자리인지 알아보기 어렵다.
     */
    fun focusDongScaleEntry() {
        mapState.moveTo(mapState.currentCenter, MapConfig.DONG_SCALE_ENTRY_ZOOM)
    }

    /**
     * 길 단위 진입(토글 [길 단위]) — **보던 자리를 그대로 두고 줌만** [MapConfig.ROAD_SCALE_ENTRY_ZOOM]
     * 으로 바꾼다. [focusDongScaleEntry]와 **대칭**이라 토글을 왕복해도 중심이 떠돌지 않는다.
     *
     * 하단 GNB "홈"은 이와 다르다 — 그쪽은 **내 위치**로 간다([focusHomeEntry]). 토글은 지금 보는
     * 자리의 축척만 바꾸고, GNB는 "처음 화면으로"라는 뜻이라서다.
     */
    fun focusRoadScaleEntry() {
        mapState.moveTo(mapState.currentCenter, MapConfig.ROAD_SCALE_ENTRY_ZOOM)
    }

    /**
     * 앱을 열고 **한 번만** 지도를 맞춘다. 오버레이 묶음을 기다리는 이유는 탐험률과 동 경계가 거기
     * 들어 있어서다 — 스플래시가 미리 만들어 두므로 보통 홈에 들어오는 순간 이미 있다.
     */
    var didInitialFocus by remember { mutableStateOf(false) }
    LaunchedEffect(overlayBundle, didInitialFocus) {
        if (didInitialFocus) return@LaunchedEffect
        overlayBundle ?: return@LaunchedEffect
        focusHomeEntry()
        didInitialFocus = true
    }

    /**
     * 하단 GNB "홈"이 누른 진입을 기다리는 중인지 — 보기 단위가 길 단위로 바뀐 **뒤에** 카메라를
     * 옮겨야 해서 한 박자 미룬다(이유는 [onSelectTabFromGnb] 주석).
     */
    var pendingHomeEntryFocus by remember { mutableStateOf(false) }
    var previousOverlayLevel by remember { mutableStateOf<MapOverlayLevel?>(null) }
    LaunchedEffect(mapState.overlayLevel) {
        val previous = previousOverlayLevel
        val current = mapState.overlayLevel
        previousOverlayLevel = current
        when {
            // 동네 단위로 간다 — 보던 자리에서 축척만 바꾼다.
            previous == MapOverlayLevel.Road && current == MapOverlayLevel.Dong -> {
                // 카메라를 옮기기 **전에** 단계를 읍·면·동으로 되돌린다 — 이유는
                // [MapState.resetRegionTierToDong] 주석 참고.
                mapState.resetRegionTierToDong()
                focusDongScaleEntry()
            }
            // 길 단위로 돌아온다 — 반대 방향도 같은 방식이다(보던 자리 + 줌만).
            previous == MapOverlayLevel.Dong && current == MapOverlayLevel.Road -> {
                // GNB "홈"이 되돌린 경우는 내 위치로 가야 하므로 여기서 움직이지 않는다 — 아래
                // pendingHomeEntryFocus effect가 맡는다. 토글 [길 단위]를 직접 누른 경우만 여기다.
                //
                // **이 effect가 아래 진입 effect보다 먼저 선언돼 있어야 한다.** 동네 단위로 보던 중
                // GNB "홈"을 누르면 두 effect의 키가 같은 프레임에 바뀌는데, Compose는 선언 순서로
                // effect를 띄운다. 아래가 먼저 돌면 플래그를 지우고 내 위치로 옮기고, 그 다음 여기가
                // 돌면서 "보던 자리"로 **덮어써** 카메라가 두 번 움직인다(최종 위치도 틀린다).
                if (!pendingHomeEntryFocus) focusRoadScaleEntry()
            }
            else -> Unit
        }
    }




    /**
     * 서버에서 지도 데이터를 못 받은 상태. 둘 중 하나라도 실패면 참이다 — 동 이름(`/dong`)과 동
     * 경계·탐험률(`/meta` + 지도 파일). 후자가 비면 동 테두리·라벨·빛이 통째로 안 보이고 탐험률이
     * 전부 0%가 되는데, 지금까지는 그게 아무 설명 없이 "원래 그런 화면"처럼 보였다.
     *
     * 오버레이 묶음이 아직 null인 건 **만들고 있는 중**이라 실패로 보지 않는다.
     */
    val isServerDataMissing = isDongLoadFailed || overlayBundle?.isServerDataMissing == true
    var isRetryingServerData by remember { mutableStateOf(false) }
    val retryScope = rememberCoroutineScope()
    val onRetryServerData: () -> Unit = {
        if (!isRetryingServerData) {
            isRetryingServerData = true
            // 동 조회는 다른 모듈(tab-home)이 하므로 홀더로 부탁한다.
            CurrentDongHolder.requestRetry()
            retryScope.launch {
                // 지금 묶음이 반영하고 있던 기록을 그대로 유지한다 — 다른 값을 넣으면 지도 레이어가
                // 묶음을 "낡은 것"으로 보고 또 한 번 다시 만든다.
                refreshDongOverlayFromServer(context, builtForDataVersion = overlayBundle?.builtForDataVersion ?: 0L)
                isRetryingServerData = false
            }
        }
    }

    val onSelectTab: (Int) -> Unit = { index ->
        val route: RunVealRoute.HomeTab = when (index) {
            0 -> RunVealRoute.HomeTab.Home
            1 -> RunVealRoute.HomeTab.Course
            2 -> RunVealRoute.HomeTab.Record
            else -> RunVealRoute.HomeTab.My
        }
        tabNavigator.navController.navigate(route) {
            popUpTo(tabNavigator.navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    /**
     * 하단 GNB에서 탭을 누를 때 쓰는 람다 — 홈이면 앱 실행과 같은 자리로 카메라를 되돌린다(A3-1).
     *
     * [onSelectTab]에 직접 넣지 않는 이유: 그걸 코드에서 부르는 다른 흐름(러닝 시작, 코스 만들기)은
     * 각자 원하는 자리로 이미 카메라를 움직인다 — 거기에 끼어들면 두 번 움직여 튄다.
     */
    val onSelectTabFromGnb: (Int) -> Unit = { index ->
        onSelectTab(index)
        if (index == 0) {
            // 보기 단위를 **먼저** 길 단위로 되돌린다 — 동네 단위 상한(15.9)이 걸린 상태로 카메라를
            // 옮기면 진입 줌 16이 그 상한에 잘려 어중간한 자리(15.9 + 동네 단위 토글)가 된다.
            // 토글은 feature:tab-home이 들고 있어 요청만 올리고, 길 단위가 된 뒤에 카메라를
            // 옮긴다(아래 pendingHomeEntryFocus).
            mapState.requestRoadScaleReset()
            pendingHomeEntryFocus = true
        }
    }

    // 길 단위가 된 다음에 홈 진입 카메라를 적용한다 — 이미 길 단위였다면 그 자리에서 바로 돈다.
    //
    // **위 전환 effect보다 뒤에 선언돼 있어야 한다** — 이유는 그쪽 `Dong -> Road` 분기 주석 참고.
    // 순서를 바꾸면 GNB "홈"에서 카메라가 두 번 움직인다.
    LaunchedEffect(mapState.overlayLevel, pendingHomeEntryFocus) {
        if (!pendingHomeEntryFocus) return@LaunchedEffect
        if (mapState.overlayLevel != MapOverlayLevel.Road) return@LaunchedEffect
        pendingHomeEntryFocus = false
        focusHomeEntry()
    }

    CompositionLocalProvider(
        LocalMapState provides mapState,
        LocalMapOverlayBottomInset provides
            if (isLocationBannerNeeded || isServerDataMissing) LOCATION_BANNER_EXTRA_INSET else 0.dp,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            HomeMapLayer(
                mapState = mapState,
                locationPermissionState = locationPermissionState,
                courseFlowOverMap = isCourseFlowOverMap,
                modifier = Modifier.fillMaxSize(),
            )

            if (!isMapDestination) {
                Box(modifier = Modifier.fillMaxSize().background(RunvealTheme.colors.bg.canvas))
            }

            NavHost(
                navController = tabNavigator.navController,
                startDestination = RunVealRoute.HomeTab.Home,
                modifier = Modifier.fillMaxSize(),
                // 앱 최상위 NavHost와 같은 전환을 쓴다 — 이유는 [RunvealNavTransitions] 참고.
                enterTransition = { RunvealNavTransitions.enter },
                exitTransition = { RunvealNavTransitions.exit },
                popEnterTransition = { RunvealNavTransitions.enter },
                popExitTransition = { RunvealNavTransitions.exit },
                predictivePopEnterTransition = { RunvealNavTransitions.enter },
                predictivePopExitTransition = { RunvealNavTransitions.exit },
            ) {
                navigation<RunVealRoute.HomeTab.Home>(startDestination = RunVealRoute.HomeTab.HomeMap) {
                    homeMapOverlay(
                        // 코스 탐색은 위치 없이도 들어갈 수 있다 — 실제로 뛸 때만 위치가 필요하다.
                        onCreateCourseClick = { tabNavigator.navigate(RunVealRoute.HomeTab.CourseRecommend) },
                        onRunStartClick = {
                            requireLocationForRun { tabNavigator.navigate(RunVealRoute.HomeTab.Recording) }
                        },
                    )
                    courseRecommendOverlay(
                        onBack = tabNavigator::popBackStack,
                        onNavigateToResult = { tabNavigator.navigate(RunVealRoute.HomeTab.CourseRecommendResult) },
                    )
                    courseRecommendResultOverlay(
                        onClose = tabNavigator::popBackStack,
                        onCourseClick = { routeId -> tabNavigator.navigate(RunVealRoute.HomeTab.CourseDetail(routeId)) },
                    )
                    courseDetailOverlay(
                        onBack = tabNavigator::popBackStack,
                        // 코스 추천 흐름(CourseRecommend~CourseDetail) 스택을 전부 지우고 들어간다 —
                        // 안 지우면 러닝 종료 후 뒤로가기/닫기로 홈이 아니라 코스 추천 화면으로 돌아간다.
                        // 코스 상세에서 "이 코스로 러닝 시작" — 여기서부터 위치가 필요하다.
                        onStartRunning = {
                            requireLocationForRun {
                                tabNavigator.navController.navigate(RunVealRoute.HomeTab.Recording) {
                                    popUpTo(RunVealRoute.HomeTab.HomeMap) { inclusive = false }
                                }
                            }
                        },
                    )
                    recordingOverlay(
                        onFinished = {
                            tabNavigator.navController.navigate(RunVealRoute.HomeTab.Result) {
                                popUpTo(RunVealRoute.HomeTab.Recording) { inclusive = true }
                            }
                        },
                        // 저장하지 않은 러닝은 결과 화면이 없으니 홈 지도로 되돌리기만 한다. 왜
                        // 안 남았는지는 바로 앞의 종료 다이얼로그("러닝 기록이 너무 짧아요")가 이미
                        // 알려 줘서, 돌아온 뒤에 토스트로 한 번 더 말하지 않는다.
                        onDiscarded = {
                            tabNavigator.navController.navigate(RunVealRoute.HomeTab.HomeMap) {
                                popUpTo(RunVealRoute.HomeTab.Recording) { inclusive = true }
                            }
                        },
                    )
                    resultOverlay(
                        onClose = tabNavigator::popBackStack,
                        // 기록 탭의 상세 화면을 그대로 재사용한다 — 결과 화면 위로 쌓이므로 뒤로가기로
                        // 결과 화면("이미지 저장"이 여기에만 있다)으로 돌아온다.
                        onRecordDetailClick = { trackId ->
                            tabNavigator.navigate(RunVealRoute.HomeTab.RecordDetail(trackId))
                        },
                    )
                }
                courseGraph(tabNavigator)
                savedCourseDetailOverlay(
                    onBack = tabNavigator::popBackStack,
                    onStartRunning = {
                        requireLocationForRun {
                            // 상세를 먼저 떼어낸다 — 러닝이 끝나고 돌아올 자리는 "내 코스" 목록이다.
                            tabNavigator.popBackStack()
                            tabNavigator.navigate(RunVealRoute.HomeTab.Recording)
                        }
                    },
                )
                recordGraph(
                    tabNavigator,
                    // 기록이 없을 때의 "러닝 시작하기" — 홈 탭으로 옮기고 지도를 줌인 뷰까지
                    // 확대한다. 줌인이라야 러닝 시작 버튼이 있는 오버레이가 뜬다
                    // (ZoomedInMapOverlay는 currentZoom >= ZOOM_IN_THRESHOLD에서만 그려진다).
                    //
                    // 기록 탭은 빈 상태가 스택 루트라, MY 탭에서 나올 때처럼 화면을 먼저 떼어낼
                    // 필요가 없다 — 탭만 바꾸면 된다.
                    onStartRunningClick = {
                        onSelectTab(0)
                        mapState.recenterToCurrentLocation(zoom = MapConfig.HOME_ZOOM_IN)
                    },
                )
                myGraph(
                    tabNavigator,
                    onLoggedOut = onLoggedOut,
                    onReplayTutorialClick = onReplayTutorialClick,
                    // 기록 불러오기 결과에서 나가는 두 길 — 둘 다 홈 탭으로 넘긴다.
                    //
                    // 탭을 바꾸기 전에 결과 화면을 **MY 탭 스택에서 먼저 떼어낸다.** onSelectTab은
                    // saveState로 떠나는 탭의 스택을 통째로 저장해 뒀다가 돌아올 때 복원하므로,
                    // 그냥 나가면 나중에 MY 탭에 들어올 때 결과 화면이 다시 떠 있다.
                    onCreateCourseClick = {
                        tabNavigator.navController.popBackStack(RunVealRoute.HomeTab.My, inclusive = false)
                        onSelectTab(0)
                        tabNavigator.navigate(RunVealRoute.HomeTab.CourseRecommend)
                    },
                    onGoHomeClick = {
                        tabNavigator.navController.popBackStack(RunVealRoute.HomeTab.My, inclusive = false)
                        onSelectTab(0)
                    },
                )
            }

            if (showTabBar) {
                val locationOffBanner: (@Composable () -> Unit)? = when {
                    !locationPermissionState.isGranted -> {
                        {
                            RunvealLocationOffBanner(
                                message = stringResource(R.string.home_location_permission_off_banner_message),
                                actionLabel = stringResource(R.string.home_location_permission_off_banner_action),
                                // 2회 이상 거부하면 시스템이 권한 다이얼로그를 더 띄워 주지 않는다 —
                                // 그대로 request()를 부르면 아무 일도 안 일어난 것처럼 보인다.
                                // 그때는 앱 설정으로 보낸다(마이페이지의 위치 권한 줄과 같은 처리).
                                onActionClick = {
                                    if (locationPermissionState.isPermanentlyDenied) {
                                        context.openAppSettings()
                                    } else {
                                        locationPermissionState.request()
                                    }
                                },
                            )
                        }
                    }
                    !locationServicesState.isEnabled -> {
                        {
                            RunvealLocationOffBanner(
                                message = stringResource(R.string.home_location_services_off_banner_message),
                                actionLabel = stringResource(R.string.home_location_services_off_banner_action),
                                onActionClick = locationServicesState::requestEnable,
                            )
                        }
                    }
                    // 위치 안내를 먼저 띄운다 — 위치를 못 받으면 동 조회를 아예 건너뛰므로, 위치가
                    // 꺼진 상태에서 "데이터를 받지 못했어요"를 먼저 보여 주면 엉뚱한 안내가 된다.
                    isServerDataMissing -> {
                        {
                            RunvealLocationOffBanner(
                                // 둘 중 뭘 못 받았는지에 따라 문구가 다르다 — 동 이름만 실패했으면
                                // 지도는 제대로 보이는데 "지도 데이터를 못 받았다"는 틀린 안내가 된다.
                                message = stringResource(
                                    when {
                                        isRetryingServerData ->
                                            R.string.home_server_data_error_banner_message_retrying
                                        overlayBundle?.isServerDataMissing == true ->
                                            R.string.home_server_data_error_banner_message_map
                                        else -> R.string.home_server_data_error_banner_message_dong
                                    },
                                ),
                                actionLabel = stringResource(R.string.home_server_data_error_banner_action),
                                onActionClick = onRetryServerData,
                                icon = RunvealIcons.Alert,
                                iconTint = RunvealTheme.colors.status.error,
                            )
                        }
                    }
                    else -> null
                }
                val panelModifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(
                        // 패널만 화면 좌우 여백(16)의 예외다 — 시안은 10이다. 패널이 탭바를 좌우 6씩
                        // 감싸는 구조라, 10이어야 탭바가 다른 탭(좌우 16, 너비 328)과 같은 자리에 선다.
                        start = HOME_PANEL_SIDE_MARGIN,
                        end = HOME_PANEL_SIDE_MARGIN,
                        top = RunvealTheme.spacing.space8,
                        bottom = RunvealTheme.spacing.space8 - HOME_BOTTOM_PANEL_INNER_INSET,
                    )

                when {
                    // 홈 탭 · 위치 꺼짐: 배너만 탭바 위에 얹는다. 패널은 줌과 무관하게 이 모양 하나다 —
                    // 줌아웃에서 보여 주던 요약 카드 패널은 더 쓰지 않는다.
                    selectedIndex == 0 && locationOffBanner != null -> {
                        RunvealHomeBottomPanel(
                            banner = locationOffBanner,
                            tabBar = {
                                RunvealTabBar(
                                    items = tabItems,
                                    selectedIndex = selectedIndex,
                                    onSelect = onSelectTabFromGnb,
                                    container = RunvealTabBarContainer.Embedded,
                                )
                            },
                            modifier = panelModifier,
                        )
                    }
                    // 그 외(위치 정상, 다른 탭): 탭바만 홀로 띄운다.
                    else -> {
                        RunvealTabBar(
                            items = tabItems,
                            selectedIndex = selectedIndex,
                            onSelect = onSelectTabFromGnb,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                                // 좌우는 화면 여백 16 그대로 — 패널에 들어갈 때와 **같은 자리**다
                                // (패널은 좌우 10에 서고 그 안에서 6을 더해 탭바가 16에 선다).
                                //
                                // 예전엔 여기에 INNER_INSET(6)을 더해 22였다. 줌아웃 요약 카드 패널이
                                // 기본이던 시절엔 단독 탭바가 예외여서 눈에 안 띄었지만, 패널을 줌인
                                // 모양으로 통일한 뒤로는 이쪽이 기본이다 — 더하면 위치 안내 배너가
                                // 떴다 사라질 때 탭바가 좌우로 6씩 움직인다.
                                .padding(
                                    horizontal = RunvealTheme.layout.marginScreen,
                                    vertical = RunvealTheme.spacing.space8,
                                ),
                        )
                    }
                }
            }

            // 러닝 시작을 눌렀는데 위치가 준비 안 된 경우 — 무엇이 모자란지에 맞는 시트를 띄운다.
            // 권한을 먼저 보고, 권한이 있으면 위치 서비스를 본다(둘 중 하나만 꺼져도 위치를 못 받는다).
            if (pendingRunStart != null) {
                ModalBottomSheet(
                    onDismissRequest = { pendingRunStart = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = Color.Transparent,
                    dragHandle = null,
                    // 시트 배경이 OS 내비게이션 바 뒤까지 그대로 채우게 한다(RequireLocationPermission과 같은 이유).
                    contentWindowInsets = { WindowInsets(0) },
                ) {
                    when {
                        locationPermissionState.isPermanentlyDenied ->
                            RunvealLocationPermissionSettingsSheet(
                                onSettingsClick = { context.openAppSettings() },
                                onCloseClick = { pendingRunStart = null },
                            )

                        !locationPermissionState.isGranted ->
                            RunvealLocationPermissionSheet(
                                onAllowClick = locationPermissionState::request,
                                onLaterClick = { pendingRunStart = null },
                            )

                        else ->
                            RunvealLocationServicesSheet(
                                onSettingsClick = locationServicesState::requestEnable,
                                onCloseClick = { pendingRunStart = null },
                            )
                    }
                }
            }

            // 끊긴 러닝을 복구해 저장했을 때 — 묻지 않고 저장해 두고 여기서 알린다. 사용자가
            // 끝내지 않은 러닝이 기록 목록에 소리 없이 생기면 그게 더 이상하고, 원인(절전으로 앱이
            // 종료된 것)을 짚어 설정으로 보낼 자리도 여기뿐이다.
            recoveredRun?.let { notice ->
                Dialog(onDismissRequest = { RecordingRecoveryHolder.consume() }) {
                    RunvealDialog(
                        title = stringResource(R.string.home_run_recovered_dialog_title),
                        description = stringResource(
                            R.string.home_run_recovered_dialog_description,
                            "%.2f".format(notice.distanceMeters / 1000.0),
                        ),
                        confirmLabel = stringResource(R.string.home_run_recovered_dialog_settings),
                        cancelLabel = stringResource(R.string.home_run_recovered_dialog_close),
                        onConfirm = {
                            RecordingRecoveryHolder.consume()
                            context.openBatteryOptimizationSettings()
                        },
                        onCancel = { RecordingRecoveryHolder.consume() },
                    )
                }
            }
        }
    }
}

/**
 * Map Shell이 그리는 지도 자체. 위치 권한 요청도 여기서 끝낸다(지도는 항상 표시, 미승인 시 안내
 * 바텀시트를 위에 띄움).
 *
 * [courseFlowOverMap]은 이 지도 위에 코스 흐름(만들기·결과·상세)이 올라가 있는지만 알려준다 —
 * 무엇을 걷을지는 여기서 정한다(`hideHomeOnlyLayers`).
 */
@Composable
private fun HomeMapLayer(
    mapState: MapState,
    locationPermissionState: LocationPermissionState,
    courseFlowOverMap: Boolean,
    modifier: Modifier = Modifier,
) {
    RequireLocationPermission(modifier = modifier, state = locationPermissionState) {
        val context = LocalContext.current
        val repository = remember { DongAssetRepository(context) }
        val trackLocalStore = remember { TrackLocalStore(RunvealDatabaseProvider.database, FileStore()) }
        // **기록이 바뀌면 다시 읽는다** — 신호는 [TrackStoreVersion]이다. 예전엔 TrackResultHolder를
        // 썼는데 그건 앱에서 직접 뛴 러닝에만 올라와서, Health Connect로 가져온 기록은 DB에 들어가고도
        // 홈이 그대로였다(2026-12-07 제보). 가져오기·워치 동기화처럼 기록을 쓰는 다른 경로도 같은
        // 번호를 올리므로 여기는 더 손댈 게 없다.
        val trackDataVersion by TrackStoreVersion.version.collectAsStateWithLifecycle()

        val emptyVisitedRoadGeoJson = remember { repository.buildVisitedRoadGeoJson(emptyList()) }
        var visitedRoadGeoJson by remember { mutableStateOf(emptyVisitedRoadGeoJson) }
        LaunchedEffect(trackDataVersion) {
            withContext(Dispatchers.IO) {
                visitedRoadGeoJson = repository.buildVisitedRoadGeoJson(trackLocalStore.visitedRoadEdges())
            }
        }

        // 기록 중엔 지금까지 쌓인 "가본 길" 대신 지금 달리고 있는 실시간 경로를 보여준다 — 이미 가본
        // 구간(흰색)과 처음 가보는 구간(금색)을 [LiveRoadClassifier]로 나눠서 각각 따로 그린다
        // (전부 로컬 판정, docs/api/API.md §3.5). TrackingService가 10초마다 publish하는 도로 매칭
        // 선([LiveMatchHolder])이 있으면 그걸 쓰고, 아직 없으면(러닝 시작 직후 등) TrackRecorder가
        // 들고 있는 원본 GPS 점으로 대신 분류한다. TrackRecorder.state는 점이 추가될 때마다 새로
        // emit되지 않아서(§3 설계) 1초마다 직접 읽어 다시 그린다 — RecordingViewModel의 경과시간
        // 틱과 같은 패턴.
        val recordingState by TrackRecorder.state.collectAsStateWithLifecycle()
        val isRecordingOrPaused = recordingState is RecordingState.Recording || recordingState is RecordingState.Paused
        val liveRoadClassifier = remember { LiveRoadClassifier(trackLocalStore.database) }
        var liveRunOldGeoJson by remember { mutableStateOf(emptyVisitedRoadGeoJson) }
        var liveRunNewGeoJson by remember { mutableStateOf(emptyVisitedRoadGeoJson) }
        LaunchedEffect(isRecordingOrPaused) {
            if (!isRecordingOrPaused) return@LaunchedEffect
            // 직전 러닝에서 적립된 구간까지 반영해 "이미 가본 길"을 다시 읽는다 — 안 그러면 앱을 켠 채
            // 두 번째로 달릴 때 방금 달린 길이 또 처음 가는 길(금색)로 보인다.
            withContext(Dispatchers.IO) { liveRoadClassifier.refreshExploredSegments() }
            while (true) {
                withContext(Dispatchers.IO) {
                    // 매칭 경로는 GPS와 동떨어진 부분을 잘라낸 **조각 목록**이라(MatchedPathFilter),
                    // 조각마다 따로 분류하고 따로 그린다 — 이어 붙이면 잘라낸 구간이 직선으로 되살아난다.
                    val livePaths = LiveMatchHolder.state.value
                        ?: listOf(TrackRecorder.currentFilteredPoints().map { LatLon(lat = it.lat, lon = it.lon) })
                    val classified = livePaths.map { liveRoadClassifier.classify(it) }
                    liveRunOldGeoJson = buildVisitedRoadGeoJson(classified.flatMap { it.oldRuns })
                    liveRunNewGeoJson = buildVisitedRoadGeoJson(classified.flatMap { it.newRuns })
                    // 기록 화면의 "새로 탐험한 길" 배지가 같은 분류 결과를 쓰게 넘긴다 — 분류는 전국
                    // 구간 인덱스를 훑어서, 화면마다 따로 돌리면 매초 같은 계산을 두 번 하게 된다.
                    LiveNewRoadHolder.publish(classified.sumOf { it.newRoadMeters })
                }
                delay(1000)
            }
        }
        // **홈에만 있는 것**을 한 번에 걷는 조건 — 동/시군구/시도 오버레이와 "가본 길"이다.
        //
        // 러닝 중에는 "오늘 달린 길"이, 코스 흐름에서는 코스 선이 주인공인데 셋 다 금색 계열이라
        // 같이 깔리면 무엇이 무엇인지 읽히지 않는다. **가본 길은 홈에서만 보인다**(2026-12-02
        // 사용자 결정). 지도 위에 올라가는 화면이 나중에 늘어도 `isCourseFlowOverMap` 한 곳에만
        // 더하면 여기까지 따라온다.
        //
        // 가본 길은 레이어를 내리지 않고 **소스를 비운다** — 레이어 추가/삭제를 오가면 그려지는
        // 순서가 흔들려 다른 선 아래로 들어가기도 한다.
        val hideHomeOnlyLayers = isRecordingOrPaused || courseFlowOverMap
        MapLayers(
            MapLayerSpec(MapConfig.SOURCE_VISITED_ROAD, if (hideHomeOnlyLayers) emptyVisitedRoadGeoJson else visitedRoadGeoJson),
            MapLayerSpec(MapConfig.SOURCE_LIVE_RUN_OLD, if (isRecordingOrPaused) liveRunOldGeoJson else emptyVisitedRoadGeoJson),
            MapLayerSpec(MapConfig.SOURCE_LIVE_RUN_NEW, if (isRecordingOrPaused) liveRunNewGeoJson else emptyVisitedRoadGeoJson),
        )

        // 동/시군구/시도 오버레이는 스플래시가 미리 만들어 [DongOverlayHolder]에 담아 둔다 — 전국 경계
        // geoJSON 파싱이 몇 초 걸려서 홈에 들어온 뒤에 시작하면 지도가 한참 비어 있다가 뒤늦게 동이
        // 떠오른다. 여기선 담긴 걸 그대로 쓰고, 러닝을 끝냈을 때만(= 담긴 묶음이 그 기록을 아직 반영
        // 못 했을 때만) 다시 만들어 홀더를 갈아 끼운다.
        val overlayBundle by DongOverlayHolder.state.collectAsStateWithLifecycle()
        LaunchedEffect(trackDataVersion) {
            if (overlayBundle != null && overlayBundle?.builtForDataVersion == trackDataVersion) return@LaunchedEffect
            DongOverlayHolder.publish(loadDongOverlayBundle(context, builtForDataVersion = trackDataVersion))
        }

        // 기록 중이거나 코스 추천(만들기/결과) 중엔 줌아웃해도 동/시군구/시도 테두리·라벨·빛을 안
        // 보여준다 — 지금 뛰고 있는 길, 또는 지금 고르고 있는 코스에만 집중하게 한다. 같은 이유로
        // 베이스 지도도 줌아웃해도 "줌인 상태" 밝기로 고정한다(keepZoomedInStyle) — 동 경계를 안
        // 띄우니 흐리게 할 이유가 없고, 어두워지면 길이 안 보여 코스를 가늠할 수 없다.
        RunvealMap(
            modifier = Modifier.fillMaxSize(),
            state = mapState,
            dongOverlay = if (hideHomeOnlyLayers) null else overlayBundle?.dongOverlay,
            dongGlowPolygonParts = if (hideHomeOnlyLayers) emptyMap() else overlayBundle?.glowPolygonParts.orEmpty(),
            dongBoundarySourceKey = overlayBundle?.boundarySourceKey.orEmpty(),
            sigunguOverlay = if (hideHomeOnlyLayers) null else overlayBundle?.sigunguOverlay,
            sidoOverlay = if (hideHomeOnlyLayers) null else overlayBundle?.sidoOverlay,
            locationPermissionGranted = locationPermissionState.isGranted,
            // 길 단위로 보는 동안도 줌아웃해도 "줌인 상태" 밝기로 둔다 — 동 경계를 안 띄우니 흐리게
            // 할 이유가 없고, 어두워지면 길이 안 보인다(hideHomeOnlyLayers와 같은 이유).
            keepZoomedInStyle = hideHomeOnlyLayers || mapState.overlayLevel == MapOverlayLevel.Road,
        )
    }
}


/**
 * 이 목적지가 지도를 깔고 보여주는 화면인지 — 홈 지도, 지도 위에 올라가는 코스 흐름, 러닝 기록.
 * 나머지(탭 목록, 약관, 기록 상세, 러닝 결과)는 지도를 쓰지 않으므로 그 위를 덮는다.
 */
private fun NavDestination.isMapDestination(): Boolean =
    hasRoute<RunVealRoute.HomeTab.HomeMap>() ||
        hasRoute<RunVealRoute.HomeTab.CourseRecommend>() ||
        hasRoute<RunVealRoute.HomeTab.CourseRecommendResult>() ||
        hasRoute<RunVealRoute.HomeTab.CourseDetail>() ||
        hasRoute<RunVealRoute.HomeTab.SavedCourseDetail>() ||
        hasRoute<RunVealRoute.HomeTab.Recording>()
