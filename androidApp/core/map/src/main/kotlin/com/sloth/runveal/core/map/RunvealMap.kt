package com.sloth.runveal.core.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sloth.runveal.core.map.internal.maplibre.MapLibreMapView
import com.sloth.runveal.dong.DongPolygonPart

/**
 * feature가 아는 것은 이것뿐 — MapLibre SDK 타입은 전부 internal에 숨긴다. Map Shell에서 단 하나만 그리고,
 * 하위 화면은 [LocalMapState]로 상태를 읽거나 [MapLayers]로 레이어를 선언한다.
 */
@Composable
fun RunvealMap(
    modifier: Modifier = Modifier,
    state: MapState = rememberMapState(),
    dongOverlay: DongOverlayGeoJson? = null,
    /** 동 빛 이미지 생성([com.sloth.runveal.dong.glow.DongGlowRenderer])에 쓰는, 구멍을 보존한 전국 동 폴리곤. */
    dongGlowPolygonParts: Map<String, List<DongPolygonPart>> = emptyMap(),
    /** [dongGlowPolygonParts]가 어느 경계 데이터에서 나왔는지(`"asset"` / `"server:<지도 버전>"`).
     * 빛 이미지 캐시 키에 들어가, 서버가 경계를 고쳐 배포하면 옛 이미지를 쓰지 않는다. */
    dongBoundarySourceKey: String = "",
    sigunguOverlay: SigunguOverlayGeoJson? = null,
    sidoOverlay: SidoOverlayGeoJson? = null,
    /** 위치 권한이 허용돼 있는지. 지도는 권한을 받기 전에 떠 있고(`RequireLocationPermission`이 지도
     * 위에 안내 시트를 띄운다) 허용은 그 뒤에 일어나므로, 이 값이 true로 바뀌는 순간을 보고 현재
     * 위치 점을 켠다. 기본값이 false라 안 넘기면 내 위치가 안 뜬다. */
    locationPermissionGranted: Boolean = false,
    /** 줌과 무관하게 지도 밝기를 "줌인 상태"로 고정할지 — 홈이 아닌 지도 화면(코스 추천·러닝 중)에서
     * true로 준다. 홈은 줌아웃하면 동 경계가 주인공이라 베이스 지도를 흐리게 깔지만, 그 화면들은
     * 동 오버레이를 안 띄우므로 줌아웃해도 도로·건물이 또렷해야 한다. */
    keepZoomedInStyle: Boolean = false,
    /** 선택된 추천 코스 아래 번짐을 깔지 — **튜토리얼만 켠다**
     * ([com.sloth.runveal.core.map.internal.maplibre.RecommendedRouteLayer] 주석). */
    recommendedRouteGlow: Boolean = false,
    /**
     * 선택된 추천 코스 선 위에 진행 방향 화살표를 찍을지. 기본이 **켜짐**이고 튜토리얼만 끈다 —
     * 그 무대는 같은 `SOURCE_RECOMMENDED_ROUTE`를 쓰는데 화살표까지 뜨면 시안 컷이 달라진다.
     * 코스 상세(`SOURCE_COURSE_DETAIL_ROUTE`)는 소스가 달라 이 값과 무관하게 안 찍힌다.
     */
    recommendedRouteArrows: Boolean = true,
) {
    MapLibreMapView(
        modifier = modifier,
        state = state,
        dongOverlay = dongOverlay,
        dongGlowPolygonParts = dongGlowPolygonParts,
        dongBoundarySourceKey = dongBoundarySourceKey,
        sigunguOverlay = sigunguOverlay,
        sidoOverlay = sidoOverlay,
        locationPermissionGranted = locationPermissionGranted,
        keepZoomedInStyle = keepZoomedInStyle,
        recommendedRouteGlow = recommendedRouteGlow,
        recommendedRouteArrows = recommendedRouteArrows,
    )
}
