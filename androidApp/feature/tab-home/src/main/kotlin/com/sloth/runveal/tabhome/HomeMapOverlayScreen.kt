package com.sloth.runveal.tabhome

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sloth.runveal.core.map.DongOverlayHolder
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapOverlayLevel
import com.sloth.runveal.dong.DongExploreRate
import com.sloth.runveal.network.dong.CurrentDongHolder
import com.sloth.runveal.feature.tabhome.R
import com.sloth.runveal.tabhome.component.TOGGLE_INDEX_ROAD
import com.sloth.runveal.tabhome.component.ZoomedInMapOverlay

/**
 * 홈 지도 오버레이. 지도 자체(`RunvealMap`)와 위치 권한 요청은 Map Shell(`feature:home`)이 맡고,
 * 여기서는 줌 레벨을 [LocalMapState]에서 읽어 그 위에 얹는 UI만 그린다.
 */
@Composable
internal fun HomeMapOverlayScreen(
    modifier: Modifier = Modifier,
    onCreateCourseClick: () -> Unit = {},
    onRunStartClick: () -> Unit = {},
    viewModel: HomeMapOverlayViewModel = viewModel(),
) {
    val mapState = LocalMapState.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 화면에 들어올 때 한 번만 조회한다 — 걸어 다니며 동이 바뀌는 것까지 따라가려면 위치 구독이
    // 필요한데, 홈 라벨은 그만한 정확도가 필요 없다. 홈 배너의 "다시 시도"를 누르면 그 횟수가
    // 바뀌면서 여기로 돌아온다(배너는 다른 모듈이라 이 ViewModel을 직접 못 부른다).
    val retryRequests by CurrentDongHolder.retryRequests.collectAsStateWithLifecycle()
    LaunchedEffect(retryRequests) { viewModel.loadCurrentDong(context) }
    // 패널은 줌과 무관하게 한 가지(줌인 모양)다 — 줌으로 갈리던 분기를 없앴다.
    //
    // 기본은 **길 단위**다 — 사양서 제목이 "A3-1 홈 · 길 단위 (기본)"이고 진입 경로(내 동네 중심
    // 줌 16)도 길 단위 기준이다. 그래서 앱을 열면 바로 길 단위 줌 범위(12~19)가 걸린다.
    var selectedToggleIndex by remember { mutableIntStateOf(TOGGLE_INDEX_ROAD) }

    // 하단 GNB "홈"을 누르면 보기 단위도 길 단위로 되돌린다 — 요청은 Map Shell(feature:home)이
    // mapState로 올리고(토글 상태는 이 화면이 들고 있어서 직접 못 바꾼다), 여기서 받아 맞춘다.
    LaunchedEffect(mapState.roadScaleResetRequestId) {
        if (mapState.roadScaleResetRequestId == 0) return@LaunchedEffect
        selectedToggleIndex = TOGGLE_INDEX_ROAD
    }

    // 카메라가 멈출 때마다 지도 가운데 동을 다시 묻는다 — mapState.currentCenter는 멈출 때만
    // 바뀌므로(OnCameraIdle) 끌고 있는 동안에는 요청이 나가지 않는다.
    LaunchedEffect(mapState.currentCenter) {
        viewModel.loadCenterDong(mapState.currentCenter)
    }

    // 탐험률·거리는 지도 빛을 정하는 값과 **같은 출처**를 쓴다 — 따로 세면 헤더엔 8%인데 지도는
    // 다른 단계로 빛나는 식으로 어긋난다. 오버레이가 아직 안 만들어졌거나 0%면 0이다.
    val overlayBundle by DongOverlayHolder.state.collectAsStateWithLifecycle()
    // 홈 요약 카드와 같은 함수를 써서 두 패널이 같은 동을 "내 동네"로 본다.
    val topExploredDongCode = overlayBundle?.dongPercents?.let(DongExploreRate::topDongCode)

    // 지도에서 크게 그리는 "메인" 동 — **지도를 끌어도 따라오지 않는다.**
    //
    // 2026-12-02 사용자 결정: "행정동 크게는 지도 끄는 거랑 별개로 현위치 또는 내 동네만 적용되게."
    // 예전엔 [HomeMapOverlayState.centerDongCode](지도 가운데 동)를 넣어서, 지도를 둘러보는 내내
    // 큰 라벨이 따라다녔다. 패널 헤더는 지금도 가운데 동을 보여 주지만(둘러보는 게 그 패널의 목적이다)
    // **지도에서 도드라지는 동은 내 동네 하나로 고정**한다.
    //
    // 현위치를 못 받으면(권한 없음·서비스 지역 밖·조회 실패) 탐험률 1위 동으로 떨어지고, 그것도
    // 없으면(기록 0) null이라 메인 라벨이 아예 없다.
    //
    // 길 단위로 보는 동안은 동 라벨 자체가 안 보여서 쓰이지 않는다.
    val mainDongCode = state.dongCode ?: topExploredDongCode
    // 꼬리표 글자는 **그 동이 탐험률 1위인지**가 정한다 — "어떻게 뽑혔는지"가 아니다
    // (2026-12-03 사용자: "현위치의 행정동이 탐험률 1위면 그것도 그냥 내 동네로 표기").
    //
    // 뽑힌 기준으로 가르면 현위치 동이 마침 1위일 때 "현위치"라고 불러서, 같은 동을 패널은
    // "내 동네"라 부르고 지도는 "현위치"라 부르는 일이 생긴다. **패널이 이미 "1위인지"를 먼저
    // 보므로**, 지도가 같은 기준을 쓰면 양쪽이 저절로 같은 말을 한다. 문구도 **패널이 쓰는 그
    // string resource를 그대로** 쓴다.
    //
    // 기록이 없으면 `topExploredDongCode`가 null이라(0%인 동은 `DongExploreRate.percents`가
    // 아예 담지 않는다) 어느 동도 1위가 아니고, 현위치 동에 "현위치"가 붙는다.
    val mainDongTag = when {
        mainDongCode == null -> null
        mainDongCode == topExploredDongCode -> stringResource(R.string.home_zoomed_in_tag_my_dong)
        else -> stringResource(R.string.home_zoomed_in_tag_current_location)
    }
    DisposableEffect(mainDongCode, mainDongTag) {
        mapState.mainDongCode = mainDongCode
        mapState.mainDongTag = mainDongTag
        onDispose {
            mapState.mainDongCode = null
            mapState.mainDongTag = null
        }
    }

    // 토글이 지도 보기 단위를 정한다 — 줌은 더 이상 관여하지 않는다. 이 화면을 벗어나면 null로
    // 되돌려서 다른 지도 화면(러닝·코스 추천)이 예전처럼 줌으로 판단하게 둔다.
    val overlayLevel = if (selectedToggleIndex == TOGGLE_INDEX_ROAD) MapOverlayLevel.Road else MapOverlayLevel.Dong
    DisposableEffect(overlayLevel) {
        mapState.overlayLevel = overlayLevel
        onDispose { mapState.overlayLevel = null }
    }

    // 시군구 없이 행정동만 — 지도 위 한 줄짜리 자리라 짧은 쪽이 읽기 좋다.
    // 아직 못 받았으면(위치 권한 없음·서비스 지역 밖·일시 오류) 대체 문구를 쓴다.
    //
    // 보기 단위와 무관하게 **지도 가운데 보이는 동**([HomeMapOverlayState.centerDongName])을 쓴다 —
    // 지도를 끌어 다른 동네를 둘러보는 게 목적이라, 어느 줌에서든 화면에 보이는 곳의 이름이 맞다.
    // 내가 서 있는 동은 이제 꼬리표가 "현위치"인지 가리는 데만 쓴다([HomeMapOverlayState.dongCode]).
    val centerLocationName = state.centerDongName ?: stringResource(R.string.home_map_current_location)

    // 이름과 같은 동을 가리켜야 한다 — 이름은 지도 가운데 동인데 퍼센트가 내가 선 동이면 둘이 어긋난다.
    val dongCode = state.centerDongCode
    val ratePercent = dongCode?.let { overlayBundle?.dongPercents?.get(it) } ?: 0
    val exploredKm = dongCode?.let { overlayBundle?.walkedLengthsByDong?.get(it) }?.div(1000.0) ?: 0.0
    val totalKm = dongCode?.let { overlayBundle?.totalLengthsByDong?.get(it) }?.div(1000.0) ?: 0.0

    // 줌아웃 전용 패널(HomeMapOverlay)은 더 쓰지 않는다 — 패널을 줌인 모양 하나로 통일했다.
    // 그 컴포저블은 지우지 않고 남겨 뒀다(호출만 끊었다).
    //
    // TODO: 동 상세 진입(onDongClick) 추가 예정.
    ZoomedInMapOverlay(
        dongName = centerLocationName,
        // 줌아웃 요약 카드와 같은 기준 — 지도 가운데 동이 탐험률 최고면 "내 동네", 지금 서 있는
        // 동이면 "현위치", 그 밖(끌어서 둘러보는 동네)이면 안 붙인다.
        tagLabel = when (state.centerDongCode) {
            null -> null
            topExploredDongCode -> stringResource(R.string.home_zoomed_in_tag_my_dong)
            state.dongCode -> stringResource(R.string.home_zoomed_in_tag_current_location)
            else -> null
        },
        ratePercent = ratePercent,
        exploredKm = exploredKm,
        totalKm = totalKm,
        selectedToggleIndex = selectedToggleIndex,
        onToggleSelect = { selectedToggleIndex = it },
        onDongClick = {},
        onCreateCourseClick = onCreateCourseClick,
        onRunStartClick = onRunStartClick,
        onMyLocationClick = mapState::recenterToCurrentLocation,
        modifier = modifier.fillMaxSize(),
    )
}
