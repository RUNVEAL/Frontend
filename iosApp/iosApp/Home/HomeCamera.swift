import SharedLogic
import SwiftUI

/**
 홈 지도의 **진입 위치** — **현재 위치** 중심, 줌 [RunvealMapConfig.roadScaleEntryZoom].

 앱 실행과 하단 GNB "홈" 탭이 **같은 자리**로 간다. 둘이 같은 계산을 베껴 쓰지 않도록 여기 한 곳에
 둔다.

 **사양서(A3-1)의 "내 동네 중심"을 사용자 결정으로 덮었다** — 앱 실행도 GNB 홈도 현재 위치 기준이다.
 위치를 못 받으면(권한 없음·위치 꺼짐·시간 초과) **지도 기본 좌표**(`MapConfig.SEOUL_CITY_HALL`)로
 간다 — 내 동네로 떨어지지 않는다. 줌은 폴백에서도 그대로 16이다(자리만 바뀐다).

 **토글 [길 단위]는 여기 안 온다** — 그쪽은 보던 중심을 그대로 두고 줌만 바꾼다
 (`HomeMapOverlayScreen.moveToRoadScaleEntry`). **줌은 같아도 중심이 다르다**: GNB 홈만 현위치로
 되돌린다.
 */
enum HomeCamera {
    /**
     진입 위치로 카메라를 옮긴다 — 현재 위치, 못 받으면 지도 기본 좌표.

     위치를 **직접 받아서** 옮긴다(`RunvealCurrentLocation.fetch`, 기본 상한 5초). 지도 추적
     (`recenterToCurrentLocation`)에 맡기지 않는 이유는 폴백 때문이다 — 추적은 좌표가 끝내 안 오면
     그냥 가만히 있어서, "못 받으면 기본 좌표로"를 지킬 수가 없다.

     받아 오는 동안(최대 5초) 카메라는 그대로 있다가 한 번에 옮겨 간다.
     */
    @MainActor
    static func moveToEntry(_ mapState: RunvealMapState) {
        Task { @MainActor in
            let center = await RunvealCurrentLocation().fetch() ?? RunvealMapConfig.seoulCityHall
            mapState.moveTo(center: center, zoom: RunvealMapConfig.roadScaleEntryZoom)
        }
    }
}
