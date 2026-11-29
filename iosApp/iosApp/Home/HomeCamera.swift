import SharedLogic
import SwiftUI

/**
 홈 지도의 **진입 위치**(A3-1) — "내 동네" 중심, 줌 [RunvealMapConfig.roadScaleEntryZoom].

 앱 실행, 하단 GNB "홈" 탭, 그리고 [길 단위] 토글(복원할 자리가 없을 때)이 **모두 같은 자리**로
 간다. 세 경로가 같은 계산을 베껴 쓰지 않도록 여기 한 곳에 둔다.

 "내 동네"는 **탐험률이 가장 높은 동**이다 — 기록이 하나도 없으면 고를 동이 없어서, 그때는
 현재 위치로 떨어진다([moveToEntry]).
 */
enum HomeCamera {
    /// "내 동네" 중심. 탐험 기록이 없거나 오버레이를 아직 못 받았으면 nil.
    @MainActor
    static var entryCenter: LatLon? {
        guard let query = RunvealDongOverlayHolder.shared.bundle?.query,
              let topCode = query.topDongCode()
        else { return nil }
        return query.centerOf(admCd2: topCode)
    }

    /// 진입 위치로 카메라를 옮긴다 — 내 동네가 없으면 현재 위치로 같은 줌만큼 당긴다.
    @MainActor
    static func moveToEntry(_ mapState: RunvealMapState) {
        let zoom = RunvealMapConfig.roadScaleEntryZoom
        if let center = entryCenter {
            mapState.moveTo(center: center, zoom: zoom)
        } else {
            mapState.recenterToCurrentLocation(zoom: zoom)
        }
    }
}
