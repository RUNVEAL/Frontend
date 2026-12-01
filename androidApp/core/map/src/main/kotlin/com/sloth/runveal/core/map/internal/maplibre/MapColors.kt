package com.sloth.runveal.core.map.internal.maplibre

/**
 * `RunvealTheme.colors`(Composable 컨텍스트 전용)에서 뽑아낸 색을 MapLibre용 ARGB `Int`로 미리
 * 바꿔 둔 값. Composable 컨텍스트가 없는 SDK 레이어 코드([VisitedRoadLayer], [DongOverlayLayer],
 * [SigunguOverlayLayer], [CurrentLocationLayer], [RecommendedRouteLayer])에 전달해서 쓴다.
 */
internal data class MapColors(
    val visitedRoadGlow: Int,
    val visitedRoadCore: Int,
    val dongLabelPrimary: Int,
    val dongLabelSecondary: Int,
    /** 동 라벨의 "내 동네" 줄 — 이름·퍼센트보다 한 단계 더 연한 `text.tertiary`다(사용자 지정). */
    val dongLabelTertiary: Int,
    val sigunguLabel: Int,
    /** 줌인에서 띄우는 주요 장소(역·터미널) 이름. 동 라벨보다 한 단계 연하게 둬서 주인공을 안 가린다. */
    val poiLabel: Int,
    /** 그 이름 글자 테두리 — 도로 위에 겹쳐도 읽히게 배경색으로 두른다. */
    val poiLabelHalo: Int,
    val recommendedRouteAlt: Int,
    /** 선택된 코스 아래 번짐 — 튜토리얼만 쓴다([RecommendedRouteLayer] 주석). */
    val recommendedRouteSelectedGlow: Int,
    /** 선택된 코스 중 **이미 달려본** 구간. 새 길(금색)과 갈려 2색이 된다. */
    val recommendedRouteSelectedExplored: Int,
    val recommendedRouteSelected: Int,
    val courseGuide: Int,
    /** 러닝 중 실시간 선 — 이미 가본 구간(흰색, glow 없음). */
    val liveRunOld: Int,
    /** 러닝 중 실시간 선 — 처음 가보는 구간(금색 코어 + glow). */
    val liveRunNew: Int,
    val liveRunNewGlow: Int,
    /** "안 가본 길" 보기에서 베이스 지도 도로를 덮는 색. */
)
