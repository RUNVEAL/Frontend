package com.sloth.runveal.core.map.internal.maplibre

/**
 * 지도에 그리는 **경로선 공통 폭**(dp). 한 곳에서만 정한다.
 *
 * **사용자가 2026-12-21에 "다 동일하게"로 정했다 — 하나만 바꾸면 어긋난다.** 이 값을 쓰는 선은 넷이다.
 * ```
 *  CourseGuideLayer        러닝 중 코스 안내선 (회색 실선)
 *  VisitedRoadLayer        오늘 달린 길 / 새로 탐험한 길 / 홈 지도의 누적 가본 길
 *  RecommendedRouteLayer   추천 결과에서 **선택된** 코스
 * ```
 *
 * ## 왜 화살표 크기에서 파생되나
 * "러닝 트랙 두께가 왜 아이콘 크기에 딸려 있지" 싶겠지만 **그게 실제 유래다.** 선 위에 찍는 진행
 * 방향 화살표가 시안 1:1로 6dp 폭이고, 2026-12-16에 사용자가 **"선이 화살표 끝에 딱 붙어야 한다"**
 * 로 정해서 화살표를 얹는 선들이 거기 맞춰졌다. 2026-12-21에 트랙까지 "같게"가 되면서 넷이 한 값이
 * 됐다. 그러니 **화살표를 키우면 선도 따라와야 한다** — 끊어 두면 다음에 아이콘만 바꿨을 때 날개가
 * 선 밖으로 삐져나온다(실제로 겪었다: 안내선 3dp + 화살표 6dp).
 *
 * ## 여기 묶이지 않는 것 — 일부러 다르다
 * ```
 *  RecommendedRouteLayer.ALT_WIDTH_DP      3dp   추천 결과의 **비선택** 코스.
 *                                                2026-12-16 "비례해서 같이 줄이지 마라"로 확정
 *  SnapshotStyleBuilder.ROUTE_WIDTH_DP     4dp   코스 썸네일·결과 카드. 카드 크기에선 6dp가 과하다
 * ```
 */
internal val MAP_ROUTE_LINE_WIDTH_DP = RouteDirectionArrow.SIZE_DP
