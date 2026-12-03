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
    /**
     * 장소 이름 라벨 — 동 라벨보다 연하게 둬서 주인공(동 이름·탐험률)을 안 가린다.
     *
     * **텍스트 토큰이 아니라 팔레트를 직접 참조한다**(`RunvealPalette.neutral500`). 텍스트 토큰은
     * `primary / secondary / tertiary` 셋이 끝이고 `tertiary`(neutral400)가 이미 가장 아래라,
     * 그보다 연한 값은 토큰 체계에 없다. `text/quaternary`를 새로 만들지 않은 건 이게 **지도
     * 위에서 배경에 묻혀야 하는 라벨**이라 본문 텍스트 단계와 쓰임이 다르기 때문이다 — 이 필드도
     * 이미 지도 전용이다.
     *
     * **배경(neutral900 `#0E0E0E`) 대비** — 2026-12-03 사용자가 "한 단계 낮은 걸로, 500으로":
     * ```
     * neutral400  #A79C98   7.22:1   (이전 값)
     * neutral500  #8B837F   5.15:1   ← 지금
     * neutral600  #6F6966   3.57:1
     * ```
     * **neutral600으로 안 간 이유**: 작은 글자 기준(WCAG 4.5:1) 아래인 데다, [poiLabelHalo]가
     * 배경색이라 글자가 배경에 가까워지면 **halo가 글자를 먹어 윤곽만 남을** 수 있다. 9sp로
     * 그리는 라벨이라 그 위험이 실제로 걸린다. "더 어둡게" 요청이 또 오면 이 수치부터 보면 된다.
     *
     * neutral500은 **이 요청 때문에 새로 만든 단계**다 — 시안에 없다(`design/runveal-tokens.json`
     * 의 `$description` 참고).
     */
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
