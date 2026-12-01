import SwiftUI
import UIKit

/// `RunvealTheme.colors`에서 뽑아낸 색을 MapLibre 스타일 레이어용 `UIColor`로 미리 바꿔 둔 값 —
/// Android `MapColors`에 해당한다(Android는 Composable 컨텍스트 밖에서 쓰려고 ARGB `Int`로 바꿔 둔다).
struct RunvealMapColors {
    let visitedRoadGlow: UIColor
    let visitedRoadCore: UIColor
    let currentLocation: UIColor
    let dongLabelPrimary: UIColor
    /// 줌인에서 띄우는 주요 장소(역·터미널) 이름. 동 라벨보다 한 단계 연하게 둔다.
    let poiLabel: UIColor
    /// 그 이름 글자 테두리 — 도로 위에 겹쳐도 읽히게 배경색으로 두른다.
    let poiLabelHalo: UIColor
    let dongLabelSecondary: UIColor
    /// 동 라벨 세 번째 줄("내 동네"). 이름·퍼센트보다 두 단계 연하다.
    ///
    /// 값은 `poiLabel`과 같은 `text/tertiary`지만 **이름을 따로 둔다** — 장소 이름 색을 조정할 때
    /// 꼬리표가 따라 움직이면 안 된다. Android도 같은 이름(`dongLabelTertiary`)으로 넣었다.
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
        poiLabel = UIColor(colors.text.tertiary)
        poiLabelHalo = UIColor(colors.bg.map)
        dongLabelSecondary = UIColor(colors.text.secondary)
        dongLabelTertiary = UIColor(colors.text.tertiary)
        sigunguLabel = UIColor(colors.text.secondary)
        recommendedRouteAlt = UIColor(colors.map.routeAlt)
        recommendedRouteSelectedGlow = UIColor(colors.map.roadNewHalo)
        recommendedRouteSelected = UIColor(colors.map.roadNew)
        recommendedRouteExplored = UIColor(colors.map.roadToday)
        courseGuide = UIColor(colors.text.primary)
        liveRunOld = UIColor(colors.map.roadToday)
        liveRunNew = UIColor(colors.map.roadNew)
        liveRunNewGlow = UIColor(colors.map.roadNewHalo)
        roadUnexploredFocus = UIColor(colors.map.roadUnexploredFocus)
    }
}
