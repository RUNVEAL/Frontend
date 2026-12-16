import SwiftUI
import UIKit

/// `RunvealTheme.colors`에서 뽑아낸 색을 MapLibre 스타일 레이어용 `UIColor`로 미리 바꿔 둔 값 —
/// Android `MapColors`에 해당한다(Android는 Composable 컨텍스트 밖에서 쓰려고 ARGB `Int`로 바꿔 둔다).
struct RunvealMapColors {
    let visitedRoadGlow: UIColor
    let visitedRoadCore: UIColor
    let currentLocation: UIColor
    let dongLabelPrimary: UIColor
    /**
     장소 이름(POI) 글자 — **`neutral600`이다. 텍스트 토큰에 없는 단계라 팔레트를 직접 쓴다**
     (텍스트 토큰은 `tertiary`(neutral400)가 가장 연한 단계다). Android도 같은 이유로 팔레트를
     직접 참조한다(`MapLibreMapView.poiLabel`).

     2026-12-03에 `text/tertiary`(neutral400)에서 **두 단계 내렸다** — 사용자가 "색 네추럴 600으로".
     그 사이 `neutral500`을 신설했다 지운 적이 있는데(사용자가 처음 "500으로"라고 했고 팔레트에
     그 단계가 없었다), 600으로 바뀌어 쓰는 데가 없어져 **토큰까지 되돌렸다** — Android 쪽
     `MapColors.poiLabel` KDoc에 그 값(`#8B837F`)과 유도가 남아 있다.

     ⚠ **대비가 3.57:1로 작은 글자 권장 기준(4.5:1) 아래다.** 9~10pt로 그리는 라벨이라 위험이
     실재하는데, **사용자가 대비 수치를 보고 고른 값**이고 "일단 보고 정한다"가 지금 상태다.
     읽기 어렵다는 보고가 오면 **되돌리는 첫 수단은 `neutral400`**이고, 색 말고 [poiLabelHalo]
     두께([PlaceLabelLayers] `haloWidth` 1.2)를 줄이는 길도 있다 — 9pt 글자 획보다 테두리가
     두꺼워서 글자를 잠식할 수 있다.
     */
    let poiLabel: UIColor
    /// 그 이름 글자 테두리 — 도로 위에 겹쳐도 읽히게 배경색으로 두른다.
    let poiLabelHalo: UIColor
    let dongLabelSecondary: UIColor
    /// 동 라벨 세 번째 줄("내 동네"). 이름·퍼센트보다 두 단계 연하다.
    ///
    /// `text/tertiary`(neutral400)다 — 한때 `poiLabel`과 같은 값이었는데 **2026-12-03에 갈렸다**
    /// (장소 이름만 neutral600으로 내렸다). 이름을 따로 둔 덕에 꼬리표가 따라 움직이지 않았다.
    /// Android도 같은 이름(`dongLabelTertiary`)으로 넣었다.
    let dongLabelTertiary: UIColor
    let sigunguLabel: UIColor
    let recommendedRouteAlt: UIColor
    let recommendedRouteSelectedGlow: UIColor
    let recommendedRouteSelected: UIColor
    /// 선택된 코스 중 **이미 달려본 구간**(흰색). 값은 `liveRunOld`와 같은 `map/road-today`지만
    /// **이름을 따로 둔다** — 러닝 중 화면 색을 조정할 때 코스 화면이 따라 움직이면 안 된다
    /// (`dongLabelTertiary`와 같은 이유).
    let recommendedRouteExplored: UIColor
    let courseGuide: UIColor
    /**
     진행 방향 화살표 — **처음 가는 구간은 `gold500`, 이미 달려본 구간은 `neutral400`**이다
     (2026-12-14 사용자 지시). 추천 코스 경로 위에 찍히는 화살표 전용이다 — 경로선 2색(`recommendedRouteSelected`/`recommendedRouteExplored`)과 **다른 값**이다.

     **팔레트를 직접 쓴다.** 둘 다 경로용 맵 토큰에 없는 단계다 — `map/road-new`는 gold100,
     `map/road-explored`는 gold200으로 **더 밝고**, neutral400은 `map/road-unexplored-focus`와
     `text/tertiary`에만 있어 뜻이 안 맞는다. [poiLabel]과 같은 처방이다. 이름을 따로 둔 이유는
     [dongLabelTertiary]와 같다 — 다른 화면 색을 조정할 때 화살표가 따라 움직이면 안 된다.

     시안 파일(`design/icons/direction_arrow.svg`)의 fill `#AD9F64`가 곧 gold500이라, 그 값이
     "처음 가는 길" 쪽 색으로 확인된다.
     */
    let routeArrowNew: UIColor
    /// 진행 방향 화살표 — 이미 달려본 구간(neutral400). 근거는 [routeArrowNew].
    let routeArrowExplored: UIColor
    /// 러닝 중 실시간 선 — 이미 가본 구간(흰색, glow 없음).
    let liveRunOld: UIColor
    /// 러닝 중 실시간 선 — 처음 가보는 구간(금색 코어 + glow).
    let liveRunNew: UIColor
    let liveRunNewGlow: UIColor
    /// "안 가본 길" 보기에서 베이스 지도 도로를 덮는 색.
    let roadUnexploredFocus: UIColor

    static let `default` = RunvealMapColors(colors: RunvealTheme.colors)

    init(colors: RunvealColors) {
        visitedRoadGlow = UIColor(colors.accent.glow)
        visitedRoadCore = UIColor(colors.map.roadExplored)
        currentLocation = UIColor(colors.map.location)
        dongLabelPrimary = UIColor(colors.text.primary)
        poiLabel = UIColor(RunvealPalette.neutral600)
        poiLabelHalo = UIColor(colors.bg.map)
        dongLabelSecondary = UIColor(colors.text.secondary)
        dongLabelTertiary = UIColor(colors.text.tertiary)
        sigunguLabel = UIColor(colors.text.secondary)
        recommendedRouteAlt = UIColor(colors.map.routeAlt)
        recommendedRouteSelectedGlow = UIColor(colors.map.roadNewHalo)
        recommendedRouteSelected = UIColor(colors.map.roadNew)
        recommendedRouteExplored = UIColor(colors.map.roadToday)
        courseGuide = UIColor(colors.text.primary)
        routeArrowNew = UIColor(RunvealPalette.gold500)
        routeArrowExplored = UIColor(RunvealPalette.neutral400)
        liveRunOld = UIColor(colors.map.roadToday)
        liveRunNew = UIColor(colors.map.roadNew)
        liveRunNewGlow = UIColor(colors.map.roadNewHalo)
        roadUnexploredFocus = UIColor(colors.map.roadUnexploredFocus)
    }
}
