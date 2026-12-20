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
     * **텍스트 토큰이 아니라 팔레트를 직접 참조한다**(`RunvealPalette.neutral600`). 텍스트 토큰은
     * `primary / secondary / tertiary` 셋이 끝이고 `tertiary`(neutral400)가 이미 가장 아래라,
     * 그보다 연한 값은 토큰 체계에 없다. `text/quaternary`를 새로 만들지 않은 건 이게 **지도
     * 위에서 배경에 묻혀야 하는 라벨**이라 본문 텍스트 단계와 쓰임이 다르기 때문이다 — 이 필드도
     * 이미 지도 전용이다.
     *
     * ## ⚠ 지금 값은 가독성 기준 아래다 — 알고 고른 값이다
     * 배경은 `bg.map`(neutral900 `#0E0E0E`)이다.
     * ```
     * neutral400  #A79C98   7.22:1
     * neutral600  #6F6966   3.57:1   ← 지금. WCAG 작은 글자 기준(4.5:1) 아래다
     * ```
     * 2026-12-03 사용자가 "한 단계 낮은 걸로" → "500으로" → **"네추럴 600으로"** 로 내려온 값이고,
     * **기준 아래라는 것과 아래 halo 위험을 전한 뒤에 고른 선택**이다. 수치가 나쁘다고 조용히
     * 되돌리지 말 것.
     *
     * **읽기 어렵다는 말이 나오면 첫 수단은 `neutral400`(7.22:1)으로 되돌리는 것**이다. 그 사이
     * 단계는 팔레트에 없다 — `400` 다음이 바로 `600`이다.
     *
     * ### 되돌릴 때 쓸 실측 — 글자가 도로선보다 어두워진다
     * `neutral400`일 때 강남 도심 스크린샷을 픽셀로 재 보면 이렇다(JPEG 감쇠 0.93 보정 전 값).
     * ```
     * 장소 이름 "도산대로"   144
     * 베이스 도로선          145   ← 거의 같다. 글자가 길에 섞여 보인다
     * 동 라벨 "논현2동"      222
     * ```
     * 같은 감쇠율로 환산하면 `neutral500`은 123, **`neutral600`은 97**이다 — 도로선(145)보다
     * **한참 어둡다.** 사용자가 "POI가 길 밑으로 보인다"고 한 게 `neutral400` 상태였으니, 600은
     * 그 느낌을 키운다. 그래도 **보고 정하겠다는 판단으로 600을 넣었다.**
     *
     * 색을 되돌리는 것 말고 **도로선을 어둡게 하거나 halo 폭을 줄이는 길**도 있다 —
     * `LABEL_HALO_WIDTH_DP`가 1.2dp(density 2.63에서 3.2px)인데 9sp 글자 획이 2px 남짓이라
     * **테두리가 획보다 두껍다.**
     *
     * **halo가 글자를 먹을 수 있다.** [poiLabelHalo]가 배경색이라 글자가 배경에 가까워질수록
     * 테두리가 글자를 잠식해 **윤곽만 남는** 모양이 된다. 9sp로 그리는 라벨이라 위험이 실재한다 —
     * 안 읽히면 색보다 `PlaceLabelLayers.LABEL_HALO_WIDTH_DP`를 먼저 의심해 볼 만하다.
     *
     * ## neutral500을 만들었다 지운 적이 있다
     * 사용자가 "500으로"라고 했을 때 **팔레트에 그 단계가 없어서 새로 만들었다**(`#8B837F`,
     * 400↔600 채널 산술 중간값, 대비 5.15:1). 그 다음 "600으로"가 와서 쓰는 데가 없어졌고,
     * **시안에 없는 데다 아무도 안 쓰는 토큰이 남는 게 더 나빠서 토큰까지 되돌렸다.**
     * 다시 그 중간값이 필요해지면 신설 커밋(`5726cbb`)에 값과 유도 과정이 그대로 있다.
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
    /**
     * 코스 선 위 진행 방향 화살표 두 색([RouteDirectionArrow]) — 아직 안 가본 구간은 gold500,
     * 이미 가본 구간은 neutral400이다. 선 자체는 그대로고 화살표만 갈린다.
     *
     * **지도 시맨틱 토큰에 이 두 단계가 없어 팔레트를 직접 쓴다**([poiLabel]과 같은 사정).
     * `map.roadNew`는 gold100이라 시안(`direction_arrow.svg`의 `fill="#AD9F64"` = gold500)보다
     * 밝고, neutral400을 가진 지도 토큰은 `map.roadUnexploredFocus`뿐인데 그건 뜻이 다르다 —
     * 그 이름을 빌려 쓰면 나중에 한쪽을 고칠 때 다른 쪽이 같이 끌려간다.
     */
    val routeArrowNew: Int,
    val routeArrowExplored: Int,

    /**
     * 러닝 중 안내선 위 화살표 — **단색이다**(neutral50). 추천 결과가 2색인 것과 다른 이유는
     * [RouteDirectionArrow.Tint] 주석에 있다(사용자가 준 에셋이 하나다).
     *
     * `text.primary`·`map.roadToday`가 같은 neutral50이지만 **팔레트를 직접 쓴다** — 위 두
     * 화살표 색과 같은 사정이다. `map.roadToday`를 빌려 쓰면 "오늘 달린 길" 색을 고칠 때 화살표가
     * 같이 끌려온다.
     */
    val routeArrowRunning: Int,
    /** 러닝 중 실시간 선 — 이미 가본 구간(흰색, glow 없음). */
    val liveRunOld: Int,
    /** 러닝 중 실시간 선 — 처음 가보는 구간(금색 코어 + glow). */
    val liveRunNew: Int,
    val liveRunNewGlow: Int,
    /** "안 가본 길" 보기에서 베이스 지도 도로를 덮는 색. */
)
