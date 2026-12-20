package com.sloth.runveal.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.map.MapConfig

/**
 * 지도 오버레이를 **무엇 단위로** 보여줄지. 홈의 "길 단위 / 동네 단위" 토글이 정하고, 줌 레벨은
 * 더 이상 이걸 가르지 않는다 — 길 단위면 줌아웃에서도 가본 길이 보이고, 동네 단위면 줌인에서도
 * 행정동 경계가 보인다.
 *
 * [MapState.overlayLevel]이 null이면 예전처럼 줌이 정한다 — 홈이 아닌 화면(러닝·코스 추천)은
 * 이 값을 건드리지 않아 그대로 돈다.
 */
enum class MapOverlayLevel { Road, Dong }

/**
 * 동네 단위에서 지금 보여주는 행정 단계. 읍·면·동과 시·군·구 사이는 **히스테리시스**로 오간다 —
 * 내려갈 때와 올라갈 때 기준 줌이 달라서([MapConfig.SIGUNGU_SHOW_ZOOM] / [MapConfig.DONG_RESTORE_ZOOM])
 * **고정된** min/maxZoom 하나로는 표현할 수 없다. 그래서 지금 단계를 상태로 들고, 그 단계에 따라
 * 레이어의 경계 줌을 옮긴다(`dongLayerMinZoom`·`sigunguLayerMaxZoom`).
 *
 * 시·도 단계는 아직 사양이 비어 있어 [MapConfig.SIDO_SWITCH_ZOOM] 기준의 레이어 줌 범위를 그대로 쓴다 —
 * 그래서 여기에 단계가 없다.
 */
enum class RegionTier { Dong, Sigungu }

/** 지도 위에 떠 있는 마커 하나(출발/도착 등 위치 + 종류). */
data class MapPin(val location: LatLon, val type: RunvealMapMarkerType)

/**
 * 현재 위치 추적 명령 하나 — [MapState.startFollowingCurrentLocation]/
 * [MapState.stopFollowingCurrentLocation] 호출 한 번이 하나를 만들고 [MapLibreMapView]가 적용한다.
 *
 * [id]는 같은 내용으로 다시 불렀을 때도("내 위치" 버튼 재탭) 새 명령으로 보이게 하는 구분자다 —
 * 값이 같으면 LaunchedEffect가 다시 돌지 않아 카메라가 복귀하지 않는다.
 */
internal sealed interface FollowCurrentLocationCommand {
    val id: Int

    data class Start(override val id: Int, val zoom: Double?) : FollowCurrentLocationCommand

    data class Stop(override val id: Int, val resetAnchor: Boolean) : FollowCurrentLocationCommand
}

/** 지도의 초기 카메라(중심 좌표 + 줌), 현재 줌, 하위 화면이 선언한 레이어([MapLayers])를 들고 있다. */
@Stable
class MapState(
    val initialCenter: LatLon,
    val initialZoom: Double,
) {
    var currentZoom: Double by mutableDoubleStateOf(initialZoom)
        internal set

    /**
     * 카메라가 **멈춘** 자리의 중심 좌표(`OnCameraIdle`). 움직이는 동안에는 갱신하지 않는다 —
     * 매 프레임 바뀌면 이 값을 보고 서버를 부르는 쪽(홈의 지도 중심 행정동)이 요청을 쏟아낸다.
     *
     * 첫 값은 [initialCenter]다 — 아직 아무도 지도를 움직이지 않은 상태.
     */
    var currentCenter: LatLon by mutableStateOf(initialCenter)
        internal set

    /**
     * 지금 지도 가운데 보이는 "메인" 행정동 코드([currentCenter]로 조회한 결과) — 그 동 라벨만
     * 크고 굵게 그린다. null이면 모든 동이 같은 크기다(아직 못 받았거나 서비스 지역 밖).
     *
     * 조회는 홈이 하고(`HomeMapOverlayViewModel`) 여기에 올려 둔다 — 지도 레이어가 홈 화면을
     * 직접 알지 않게.
     */
    var mainDongCode: String? by mutableStateOf(null)

    /**
     * 메인 동 라벨에 붙일 꼬리표 — null이면 안 붙는다.
     *
     * **문구를 지도가 고르지 않는다.** 기준이 "그 동이 탐험률 1위인가"인데 지도는 탐험률 순위를
     * 모르기 때문이다 — 1위면 "내 동네", 아니면 "현위치"다. 홈 패널이 쓰는 것과 **같은 string
     * resource**를 그대로 넘겨, 같은 동을 두 곳이 같은 이름으로 부르게 한다(패널도 "1위인지"를
     * 먼저 본다).
     */
    var mainDongTag: String? by mutableStateOf(null)

    /** 지도 위에 그릴 핀. 하위 화면(예: 출발/도착 선택)이 쓰고 지운다. */
    var pin: MapPin? by mutableStateOf(null)

    /** 지도 위에 늘 떠 있는 점 마커들(추천 코스의 출발·도착 등) — 선택 중 임시 핀([pin])과 별개로,
     * 설정한 화면이 떠 있는 동안 계속 보인다. 직접 쓰지 말고 [MapDotMarkers]를 쓴다. */
    var dotMarkers: List<MapPin> by mutableStateOf(emptyList())

    /** [dotMarkers]를 지금 띄워 둔 화면을 가리키는 표식 — [MapDotMarkers]가 "내가 올린 것만 치우기"를
     * 판단하는 데 쓴다. Compose 상태가 아니라 일반 필드다: 화면이 사라질 때(onDispose) 읽는 값이
     * 스냅샷 격리 때문에 옛 값으로 보이면 다음 화면이 올린 마커를 지워 버린다. */
    internal var dotMarkersOwner: Any? = null

    /** 지도 위에 늘 떠 있는 핀 마커들(코스 만들기에서 확정한 출발·도착 등) — [dotMarkers]와 같은
     * 용도지만 Pin 스타일로 그린다. [pin](선택 중 임시 핀)과도 별개. */
    var pinMarkers: List<MapPin> by mutableStateOf(emptyList())

    /**
     * 오버레이 보기 단위([MapOverlayLevel]) — 홈 토글이 넣고, 홈을 벗어나면 null로 되돌린다.
     *
     * null이면 각 레이어가 예전처럼 [MapConfig.ZOOM_IN_THRESHOLD]를 기준으로 스스로 보이거나
     * 숨는다. 값이 있으면 줌과 무관하게 이 단위가 가시성을 정한다.
     */
    var overlayLevel: MapOverlayLevel? by mutableStateOf(null)

    /**
     * 동네 단위에서 지금 보여주는 행정 단계([RegionTier]). 카메라가 **움직이는 동안에도**
     * [updateRegionTier]로 갱신한다 — 멈출 때만 보면 핀치하는 내내 단계가 그대로여서 어색하다.
     */
    var regionTier: RegionTier by mutableStateOf(RegionTier.Dong)

    /**
     * 현재 줌으로 [regionTier]를 다시 정한다. 히스테리시스라 **지금 단계가 무엇인지에 따라 기준이
     * 다르다** — 읍·면·동일 때는 [MapConfig.SIGUNGU_SHOW_ZOOM] 이하로 축소해야 시·군·구로 내려가고,
     * 시·군·구일 때는 [MapConfig.DONG_RESTORE_ZOOM] 이상으로 확대해야 읍·면·동으로 돌아온다.
     * 그 사이 구간에서는 아무 일도 하지 않는다(값이 그대로라 recomposition도 없다).
     */
    fun updateRegionTier(zoom: Double) {
        regionTier = when (regionTier) {
            RegionTier.Dong -> if (zoom <= MapConfig.SIGUNGU_SHOW_ZOOM) RegionTier.Sigungu else RegionTier.Dong
            RegionTier.Sigungu -> if (zoom >= MapConfig.DONG_RESTORE_ZOOM) RegionTier.Dong else RegionTier.Sigungu
        }
    }

    /**
     * 동네 단위로 들어올 때 단계를 읍·면·동으로 되돌린다 — **카메라를 옮기기 전에** 부른다.
     *
     * 직전에 동네 단위에서 시·군·구까지 축소해 뒀다면 [regionTier]가 그 단계로 남아 있을 수 있고,
     * 그러면 진입 직후 시·군·구 경계가 비친다. 들어오기 전에 못 박아 두면 그 깜빡임이 없다.
     *
     * 길 단위를 거쳐 들어오는 경로에서는 지금 당장 문제가 안 된다 — 길 단위 하한
     * ([MapConfig.ROAD_SCALE_MIN_ZOOM])이 [MapConfig.SIGUNGU_SHOW_ZOOM]보다 위라 거기서는 단계가
     * 내려가지 않는다. 다만 그 두 값의 관계가 바뀌면 다시 문제가 되는 자리라 방어로 남긴다.
     */
    fun resetRegionTierToDong() {
        regionTier = RegionTier.Dong
    }

    /**
     * 현재 위치 마커에 "지금 바라보는 방향" 화살표를 띄울지(러닝 중). 기기 나침반(지자기 센서)을
     * 따라 도는 삼각형이 마커 둘레에 붙는다 — 달리는 방향(GPS 진행 방향)이 아니라 **기기가 향한
     * 쪽**이다. 홈 지도처럼 둘러보기만 하는 화면에서는 꺼 둔다(가만히 서 있어도 계속 떨린다).
     */
    var showsHeadingIndicator: Boolean by mutableStateOf(false)

    /** 지도를 탭한 마지막 좌표 — [MapLibreMapView]가 탭마다 채우고, 소비한 화면이 바로 null로 되돌려
     * 한 번만 처리되는 이벤트처럼 쓴다. */
    var lastMapClick: LatLon? by mutableStateOf(null)

    /** 0부터 시작 — [MapLibreMapView]가 이 값이 바뀔 때마다(첫 조립 제외) 현재 위치로 카메라를 다시
     * 옮긴다. 값 자체는 의미가 없고 변경 이벤트만 쓴다(일종의 one-shot 커맨드). */
    var recenterRequestId: Int by mutableIntStateOf(0)
        internal set

    /** [recenterToCurrentLocation]이 같이 맞출 줌 — null이면 지금 줌을 그대로 둔다. */
    var recenterZoom: Double? by mutableStateOf(null)
        internal set

    /** [focusOnBounds]가 마지막으로 넘긴 좌표 — [MapLibreMapView]가 이 좌표가 전부 보이게 카메라를
     * 맞춘다. */
    var boundsFocusPoints: List<LatLon>? by mutableStateOf(null)
        internal set

    /**
     * [focusOnBounds]가 쓸 네 방향 여백. 경로가 가장자리에 딱 붙지 않게 하는 기본 여백에 더해,
     * **화면 위아래를 덮는 UI(앱바·칩 줄·하단 카드)만큼 더 비워 두는** 데 쓴다 — 안 비우면 경로가
     * 그 UI 뒤로 숨어서 일부만 보인다.
     */
    var boundsFocusHorizontalPadding: Dp by mutableStateOf(BOUNDS_FOCUS_PADDING)
        internal set

    var boundsFocusTopPadding: Dp by mutableStateOf(BOUNDS_FOCUS_PADDING)
        internal set

    var boundsFocusBottomPadding: Dp by mutableStateOf(BOUNDS_FOCUS_PADDING)
        internal set

    /** 0부터 시작 — [recenterRequestId]와 같은 one-shot 커맨드 패턴. */
    var boundsFocusRequestId: Int by mutableIntStateOf(0)
        internal set

    /** [focusOnBounds]를 애니메이션으로 옮길지 — [moveToAnimated]와 같은 뜻이다. */
    var boundsFocusAnimated: Boolean by mutableStateOf(true)
        internal set

    /** [moveTo]가 마지막으로 넘긴 목표 자리와 줌. */
    var moveToCenter: LatLon? by mutableStateOf(null)
        internal set
    var moveToZoom: Double? by mutableStateOf(null)
        internal set

    /** [moveTo]를 애니메이션으로 옮길지 — false면 그 자리에 바로 꽂는다. */
    var moveToAnimated: Boolean by mutableStateOf(true)
        internal set

    /** 0부터 시작 — [recenterRequestId]와 같은 one-shot 커맨드 패턴. */
    var moveToRequestId: Int by mutableIntStateOf(0)
        internal set

    /**
     * 러닝 중 코스를 **실제로 지나간 거리**(m) — `CourseProgressTracker.passedMeters`를 화면이
     * 매초 밀어 넣는다. 안내선 화살표가 이보다 뒤에 있으면 안 그린다(`CourseGuideLayer`).
     *
     * 레이어 GeoJSON과 따로 두는 이유: 코스는 러닝 내내 안 바뀌는데 이 값만 매초 바뀐다. 같이
     * 묶으면 **매초 GeoJSON을 다시 만들어 넘기게 되고**, 긴 코스에서 파싱 비용만 든다.
     */
    var coursePassedMeters: Double by mutableDoubleStateOf(0.0)

    private val _layers = mutableStateMapOf<String, String>()
    internal val layers: Map<String, String> get() = _layers

    internal fun setLayer(id: String, geoJson: String) {
        _layers[id] = geoJson
    }

    internal fun clearLayer(id: String) {
        _layers.remove(id)
    }

    /** 마지막 현재 위치 추적 명령 — null이면 아직 아무도 추적을 요청하지 않았다. */
    internal var followCommand: FollowCurrentLocationCommand? by mutableStateOf(null)
        private set

    private var followCommandCount = 0

    /**
     * 추적 중 지도 아래쪽이 가려지는 높이(러닝 패널 등) — 그만큼 카메라 여백을 줘서 현재 위치가
     * **가려지지 않고 보이는 영역의 가운데**에 오게 한다([focusOnBounds]의 `extraBottomPadding`과 같은 뜻).
     *
     * 추적 on/off와 별개인 상태다 — 패널 높이가 바뀌면 추적 중일 때만 다시 반영되고, 지도를 드래그해
     * 추적이 풀린 동안에는 이 값이 바뀌어도 추적이 다시 켜지지 않는다.
     */
    var followBottomInset: Dp by mutableStateOf(0.dp)

    /** "내 위치" 버튼 등에서 호출 — 위치 권한/서비스가 꺼져 있으면 [CurrentLocationLayer]가 조용히
     * 무시한다. 현재 위치로 한 번 옮기기만 하고 계속 따라가지는 않는다 —
     * 러닝 중처럼 따라가야 할 땐 [startFollowingCurrentLocation]을 쓴다.
     *
     * @param zoom 옮기면서 맞출 줌. null이면 지금 줌을 그대로 둔다("내 위치" 버튼). 다른 탭에서
     *  홈 줌인 뷰로 보낼 때처럼 줌까지 바꿔야 하면 [MapConfig.HOME_ZOOM_IN]을 준다. */
    fun recenterToCurrentLocation(zoom: Double? = null) {
        recenterZoom = zoom
        recenterRequestId++
    }

    /**
     * 현재 위치로 옮기되 **위치를 못 받으면 [fallbackCenter]로** 간다(줌은 둘 다 [zoom]).
     *
     * 홈 진입(A3-1)처럼 "일단 어딘가는 보여줘야" 하는 자리에서 쓴다 — [recenterToCurrentLocation]은
     * 위치가 없으면 조용히 아무 일도 하지 않아서 줌도 그대로 남는다.
     */
    fun recenterToCurrentLocationOrFallback(zoom: Double, fallbackCenter: LatLon) {
        recenterZoom = zoom
        recenterFallbackCenter = fallbackCenter
        recenterRequestId++
    }

    /**
     * [recenterToCurrentLocationOrFallback]이 쓸 폴백 좌표 — null이면 폴백 없이 조용히 넘어간다
     * ([recenterToCurrentLocation]의 기존 동작).
     */
    var recenterFallbackCenter: LatLon? by mutableStateOf(null)

    /**
     * 보기 단위를 **길 단위로 되돌려 달라**는 요청 번호 — 하단 GNB "홈"을 누르면 올라간다.
     *
     * 토글 상태는 `feature:tab-home`이 들고 있어서 여기서 직접 바꿀 수 없다. 이 번호가 바뀌면
     * 그쪽이 토글을 길 단위로 맞추고, 그 결과 [overlayLevel]이 Road가 된다.
     */
    var roadScaleResetRequestId: Int by mutableIntStateOf(0)
        private set

    /** 하단 GNB "홈"에서 호출 — 자세한 이유는 [roadScaleResetRequestId] 참고. */
    fun requestRoadScaleReset() {
        roadScaleResetRequestId++
    }

    /**
     * 현재 위치를 계속 따라가는 카메라 추적을 켠다(러닝 중 지도). 방위는 북쪽으로 고정이다 —
     * 달리는 방향으로 지도가 돌면 길을 알아보기 어렵다.
     *
     * 지도를 드래그·핀치하면 추적이 자동으로 꺼진다([MapLibreMapView]) — 그 뒤엔 "내 위치"
     * 버튼에서 이 함수를 다시 불러 복귀한다. 지도는 화면보다 오래 살아 있으니, 켠 화면은 나갈 때
     * [stopFollowingCurrentLocation]으로 꼭 꺼 준다.
     *
     * 현재 위치를 둘 자리는 [followBottomInset]이 정한다.
     *
     * @param zoom 켜면서 맞출 줌. null이면 지금 줌을 그대로 둔다("내 위치" 버튼·러닝 재개).
     */
    fun startFollowingCurrentLocation(zoom: Double? = null) {
        followCommandCount++
        followCommand = FollowCurrentLocationCommand.Start(id = followCommandCount, zoom = zoom)
    }

    /**
     * 추적을 끈다. 카메라는 지금 보이는 자리에 그대로 둔다 — 러닝 일시정지나 지도 드래그처럼
     * "따라가기만 멈추는" 경우다. 특히 드래그로 풀 때 [resetAnchor]까지 하면 손가락을 대는 순간
     * 지도가 여백만큼 튀어 오른다.
     *
     * @param resetAnchor [followBottomInset]으로 준 카메라 여백까지 되돌릴지 — 러닝 화면을 나갈 때처럼
     *  이 지도를 다른 화면에 돌려줄 때만 true로 둔다(그대로 두면 다음 화면에서도 지도가 계속 치우쳐 보인다).
     */
    fun stopFollowingCurrentLocation(resetAnchor: Boolean = false) {
        followCommandCount++
        followCommand = FollowCurrentLocationCommand.Stop(id = followCommandCount, resetAnchor = resetAnchor)
    }

    /**
     * 지정한 자리로 카메라를 옮긴다. [focusOnBounds]와 달리 **줌을 그대로 두거나 직접 정한다** —
     * 범위를 꽉 채우지 않아서 "그 동이 가운데 오되 줌아웃 상태 유지"가 된다(앱 시작 포커싱).
     *
     * @param zoom null이면 지금 줌을 유지한다.
     * @param animated false면 **애니메이션 없이 바로 꽂는다**. 화면이 어두워진 동안 카메라를
     *  옮겨 두는 자리(튜토리얼 단계 전환)에서 쓴다 — 기본값으로 옮기면 300ms짜리 이동이 밝아진
     *  뒤까지 이어져 지도가 혼자 날아가는 게 보인다.
     */
    fun moveTo(center: LatLon, zoom: Double? = null, animated: Boolean = true) {
        moveToCenter = center
        moveToZoom = zoom
        moveToAnimated = animated
        moveToRequestId++
    }

    /**
     * [points]가 전부 화면에 보이게 카메라를 옮긴다(추천 코스 전체가 보이게 포커싱 등). 2개 미만이면
     * 무시한다.
     *
     * 여백은 **화면 가장자리에서 얼마나 떨어뜨릴지**다. 지도 위에 앱바·칩 줄·하단 카드가 얹히는
     * 화면은 그 높이를 더해서 넘겨야 경로가 가려지지 않는다 — 기본값([BOUNDS_FOCUS_PADDING])은
     * 아무것도 안 덮을 때 가장자리에 딱 붙지 않을 만큼이다.
     */
    fun focusOnBounds(
        points: List<LatLon>,
        horizontalPadding: Dp = BOUNDS_FOCUS_PADDING,
        topPadding: Dp = BOUNDS_FOCUS_PADDING,
        bottomPadding: Dp = BOUNDS_FOCUS_PADDING,
        animated: Boolean = true,
    ) {
        if (points.size < 2) return
        boundsFocusAnimated = animated
        boundsFocusPoints = points
        boundsFocusHorizontalPadding = horizontalPadding
        boundsFocusTopPadding = topPadding
        boundsFocusBottomPadding = bottomPadding
        boundsFocusRequestId++
    }
}

@Composable
fun rememberMapState(
    initialCenter: LatLon = MapConfig.SEOUL_CITY_HALL,
    initialZoom: Double = MapConfig.INITIAL_ZOOM,
): MapState = remember(initialCenter, initialZoom) { MapState(initialCenter, initialZoom) }

/** Map Shell(지도를 그리는 화면) 안에서만 제공된다. 지도 상태를 읽거나 [MapLayers]로 레이어를 선언할 때 쓴다. */
val LocalMapState = staticCompositionLocalOf<MapState> {
    error("MapState가 제공되지 않았다. Map Shell 안에서만 사용할 수 있다.")
}

/**
 * Map Shell이 지도 위에 떠 있는 하단 패널(탭바 등)에 얹은 높이 — 줌인 오버레이의 하단 액션 줄처럼
 * NavHost 안 화면이 그 패널과 겹치지 않게 띄워야 할 때 쓴다. Map Shell 밖에서는 항상 0.dp.
 */
val LocalMapOverlayBottomInset = compositionLocalOf { 0.dp }

/** [MapState.focusOnBounds]의 기본 여백 — 경로가 화면 가장자리에 딱 붙지 않을 만큼. */
val BOUNDS_FOCUS_PADDING = 48.dp
