import SharedLogic
import SwiftUI

/// 현재 위치 추적 명령 하나 — Android `FollowCurrentLocationCommand`.
///
/// [id]는 같은 내용으로 다시 불렀을 때도("내 위치" 버튼 재탭) 새 명령으로 보이게 하는 구분자다 —
/// 값이 같으면 이미 반영한 명령으로 보고 넘어가 카메라가 복귀하지 않는다.
struct FollowCurrentLocationCommand: Equatable {
    let id: Int
    let isFollowing: Bool
    /// 켜면서 맞출 줌. nil이면 지금 줌을 그대로 둔다.
    let zoom: Double?
    /// 끌 때 카메라 여백까지 되돌릴지.
    let resetAnchor: Bool
}

/// 지도 위에 떠 있는 마커 하나(출발/도착 등 위치 + 종류) — Android `MapPin`.
struct MapPin: Identifiable, Equatable {
    let location: LatLon
    let type: RunvealMapMarkerType

    /// 같은 자리·같은 종류면 **같은 마커**다.
    ///
    /// 만들 때마다 달라지는 값(UUID 등)을 쓰면 안 된다 — 마커 목록은 화면이 다시 그려질 때마다
    /// 새로 만들어지는데, 그걸 `onChange`가 "바뀌었다"로 보고 지도 상태를 또 갱신한다. 그 갱신이
    /// 다시 화면을 그리게 해서 끝없이 돌고, 그동안 그 화면은 탭도 스와이프도 받지 못한다.
    var id: String { "\(type)-\(location.lat)-\(location.lon)" }

    static func == (lhs: MapPin, rhs: MapPin) -> Bool {
        lhs.type == rhs.type
            && lhs.location.lat == rhs.location.lat
            && lhs.location.lon == rhs.location.lon
    }
}

/// 지도의 초기 카메라(중심 좌표 + 줌), 현재 줌, 하위 화면이 선언한 레이어를 들고 있다 —
/// Android `MapState`에 해당한다.
///
/// Map Shell(`RunvealHomeShell`)이 하나만 만들어 환경에 넣고, 하위 화면은 `@EnvironmentObject`로 읽는다.
@MainActor
final class RunvealMapState: ObservableObject {
    let initialCenter: LatLon
    let initialZoom: Double

    @Published private(set) var currentZoom: Double

    /// 카메라가 **멈춘** 자리의 중심 좌표. 움직이는 동안에는 갱신하지 않는다 — 매 프레임 바뀌면
    /// 이 값을 보고 서버를 부르는 쪽(홈의 지도 중심 행정동)이 요청을 쏟아낸다.
    @Published private(set) var currentCenter: LatLon

    /// 지금 지도 가운데 보이는 "메인" 행정동 코드 — 그 동 라벨만 크고 굵게 그린다.
    /// nil이면 모든 동이 같은 크기다(아직 못 받았거나 서비스 지역 밖).
    @Published var mainDongCode: String?

    /// [moveTo]가 마지막으로 넘긴 목표 자리와 줌.
    @Published private(set) var moveToCenter: LatLon?
    @Published private(set) var moveToZoom: Double?
    /// 그 이동을 애니메이션으로 할지 — [moveTo]의 `animated` 참고.
    @Published private(set) var moveToAnimated: Bool = true
    @Published private(set) var moveToRequestId: Int = 0

    /// 지도 위에 그릴 핀. 하위 화면(예: 출발/도착 선택)이 쓰고 지운다.
    @Published var pin: MapPin?

    /// 지도 위에 늘 떠 있는 점 마커들(추천 코스의 출발·도착 등) — 선택 중 임시 핀([pin])과 별개로,
    /// 설정한 화면이 떠 있는 동안 계속 보인다. 직접 쓰지 말고 `.runvealMapDotMarkers(_:)`를 쓴다.
    @Published var dotMarkers: [MapPin] = []

    /// [dotMarkers]를 지금 띄워 둔 화면을 가리키는 표식 — "내가 올린 것만 치우기"를 판단하는 데 쓴다.
    /// 화면이 사라질 때 읽는 값이라 발행(@Published)하지 않는다.
    var dotMarkersOwner: UUID?

    /// 지도 위에 늘 떠 있는 핀 마커들(코스 만들기에서 확정한 출발·도착 등) — [dotMarkers]와 같은
    /// 용도지만 Pin 스타일로 그린다. [pin](선택 중 임시 핀)과도 별개.
    @Published var pinMarkers: [MapPin] = []

    /// 지도를 탭한 마지막 좌표 — 지도 뷰가 탭마다 채우고, 소비한 화면이 바로 nil로 되돌려
    /// 한 번만 처리되는 이벤트처럼 쓴다.
    @Published var lastMapClick: LatLon?

    /// 0부터 시작 — 이 값이 바뀔 때마다(첫 조립 제외) 현재 위치로 카메라를 다시 옮긴다.
    /// 값 자체는 의미가 없고 변경 이벤트만 쓴다(일종의 one-shot 커맨드).
    @Published private(set) var recenterRequestId: Int = 0

    /// [recenterToCurrentLocation]이 같이 맞출 줌 — nil이면 지금 줌을 그대로 둔다.
    @Published private(set) var recenterZoom: Double?

    /// [focusOnBounds]가 마지막으로 넘긴 좌표 — 이 좌표가 전부 보이게 카메라를 맞춘다.
    @Published private(set) var boundsFocusPoints: [LatLon]?

    /// `focusOnBounds`가 쓸 네 방향 여백. 경로가 가장자리에 딱 붙지 않게 하는 기본 여백에 더해,
    /// **화면 위아래를 덮는 UI(앱바·칩 줄·하단 카드)만큼 더 비워 두는** 데 쓴다 — 안 비우면 경로가
    /// 그 UI 뒤로 숨어서 일부만 보인다.
    @Published private(set) var boundsFocusHorizontalPadding: CGFloat = RunvealMapState.boundsFocusPadding
    @Published private(set) var boundsFocusTopPadding: CGFloat = RunvealMapState.boundsFocusPadding
    @Published private(set) var boundsFocusBottomPadding: CGFloat = RunvealMapState.boundsFocusPadding

    /// 그 맞춤을 애니메이션으로 할지 — [focusOnBounds]의 `animated` 참고.
    @Published private(set) var boundsFocusAnimated: Bool = true

    /// [recenterRequestId]와 같은 one-shot 커맨드 패턴.
    @Published private(set) var boundsFocusRequestId: Int = 0

    /// 하위 화면이 선언한 선 레이어 — 소스 ID → GeoJSON.
    @Published private(set) var layers: [String: String] = [:]

    /// 현재 위치 마커에 "지금 바라보는 방향" 화살표를 띄울지(러닝 중). 기기 나침반(지자기 센서)을
    /// 따라 도는 부채꼴이 마커 둘레에 붙는다 — 달리는 방향(GPS 진행 방향)이 아니라 **기기가 향한
    /// 쪽**이다. 홈 지도처럼 둘러보기만 하는 화면에서는 꺼 둔다(가만히 서 있어도 계속 떨린다).
    /// Android `MapState.showsHeadingIndicator`.
    @Published var showsHeadingIndicator = false

    /// 현재 위치 추적 명령 — `startFollowingCurrentLocation`/`stopFollowingCurrentLocation` 호출
    /// 한 번이 하나를 만들고 `RunvealMap`이 적용한다.
    @Published private(set) var followCommand: FollowCurrentLocationCommand?
    private var followCommandCount = 0

    /// 추적 중 지도 아래쪽이 가려지는 높이(러닝 패널 등) — 그만큼 카메라 여백을 줘서 현재 위치가
    /// **가려지지 않고 보이는 영역의 가운데**에 오게 한다([focusOnBounds]의 `bottomPadding`과
    /// 같은 뜻). 추적 on/off와 별개인 상태다.
    @Published var followBottomInset: CGFloat = 0

    /**
     이 지도가 **SDK의 현위치 표시를 켤지** — 켜면 MapLibre가 `CLLocationManager`를 돌리고, 그 순간
     **OS 권한 창이 뜬다.**

     그래서 **튜토리얼 지도는 끈다**(2026-12-02 사용자: "튜토리얼 뜨고 권한 요청 떠야 한다").
     튜토리얼은 현위치가 필요 없다 — 현위치 점을 **실제 위치가 아니라 시안 자리에** 그리고
     (`TutorialHomeStage`, `TutorialRunningStage`), 추적·내 위치 버튼도 쓰지 않는다. Android도 같은
     원리다(`feature/tutorial`에 권한 코드가 없고, 권한을 묻는 자리는 홈 지도 하나뿐이다).

     기본값은 **true**다 — 앱 화면은 전부 현위치를 쓰고, 묻는 자리는 홈 셸의 안내 시트
     (`requireLocationPermission`)다. 끄는 건 튜토리얼 하나이므로 그쪽만 false로 넘긴다.
     **런타임에 바뀌지 않는다**(지도 인스턴스의 성질이라 `@Published`가 아니다).
     */
    let showsCurrentLocation: Bool

    init(
        initialCenter: LatLon = RunvealMapConfig.seoulCityHall,
        initialZoom: Double = RunvealMapConfig.initialZoom,
        showsCurrentLocation: Bool = true
    ) {
        self.initialCenter = initialCenter
        self.initialZoom = initialZoom
        self.currentZoom = initialZoom
        self.currentCenter = initialCenter
        self.showsCurrentLocation = showsCurrentLocation
    }

    /**
     홈 지도가 무엇을 보여줄지 — 홈 상단 토글("길 단위" / "동네 단위")이 정한다.

     **줌 레벨과 완전히 무관하다**(v2). 예전에는 줌아웃이면 동·시군구·시도 경계, 줌인이면 가본 길
     선이었는데, 이제 토글만이 그걸 가른다 — 길 단위면 줌아웃에서도 가본 길이 보이고, 동네 단위면
     줌인에서도 동 경계가 보인다.
     */
    @Published var homeMapScale: HomeMapScale = .dong

    /**
     **오늘 달린 길** 선을 보기 단위가 정하는 화면인지 — 켜면 그 레이어의 **줌 하한을 놓는다.**

     러닝 중 화면은 끈 채로 둔다(기본값): 줌 하한 `zoomInThreshold`(14) 아래로 줌아웃하면 선이
     숨는 게 그 화면의 규칙이다. 반면 홈처럼 "길 단위 / 동네 단위"가 있는 화면은 **토글이** 선을
     켜고 끄므로(그래서 누적 가본 길도 하한을 쓰지 않는다 — [layers] 쪽 근거 참고) 줌으로 또 가리면
     규칙이 두 군데로 갈라진다.

     2026-12-01에 TU_05에서 **선이 통째로 안 보이는 버그**로 드러났다. 코스 A가 도로에 스냅된 선으로
     바뀌며 bbox가 1521 x 1451m가 되어 `focusOnBounds`가 짧은 화면에서 z14 아래로 내려가는데, 선은
     러닝 중 규칙(하한 14)을 쓰고 있었다 — Android는 모든 기기에서, iOS는 SE 같은 짧은 화면에서
     걸린다. 보기 단위를 선언하는 쪽으로 양쪽을 맞췄다.
     */
    @Published var liveRunFollowsHomeScale = false

    /**
     지도에 걸 줌 범위 — nil이면 제한 없음(기본값으로 되돌린다).

     홈 "길 단위"에서만 [RunvealMapConfig.roadScaleMinZoom]~[RunvealMapConfig.roadScaleMaxZoom]을
     건다(A3-1). **동네 단위에는 걸지 않는다** — 시도·시군구 경계가 줌 8~9.6에서 나와서 하한 12에
     묶이면 볼 수가 없다. 홈 밖(러닝·코스 추천)도 건드리지 않으려고, 거는 쪽이 화면을 떠날 때
     nil로 되돌린다.
     */
    @Published var zoomRange: ClosedRange<Double>?

    /**
     지금 보여 주는 행정 경계 단계 — 읍·면·동이냐 시·군·구냐(A3-2).

     **히스테리시스라 "지금 단계"가 다음 기준을 정한다**: 읍·면·동을 보는 중이면
     [RunvealMapConfig.sigunguShowZoom] **아래로** 내려가야 시·군·구로 넘어가고, 시·군·구를 보는
     중이면 [RunvealMapConfig.dongRestoreZoom] **위로** 올라가야 돌아온다. 그 사이 0.3은 어느 쪽도
     아닌 띠여서 경계에서 레이어가 깜빡이지 않는다.

     **두 값을 여기 숫자로 적지 않는다** — 사양이 바뀌며 이미 한 번 내려갔다. 상수를 보면 된다.

     **사양서 A3-2의 "13.0~15.9"를 사용자 결정으로 덮었다** — 사양서대로 12.7/13.0을 쓰면 동이 너무
     일찍 시·군·구로 바뀌어 동을 찾기 힘들다는 피드백이 있었다. 더 축소해도 동이 보이게 두 임계값을
     1.2씩 내렸다. 띠 0.3은 그대로다 — 깜빡임을 막는 게 그 띠의 존재 이유다.

     **길 단위에서는 이제 이 전환이 일어나지 않는다**: 길 단위 줌 범위의 하한
     ([RunvealMapConfig.roadScaleMinZoom])이 두 임계값보다 위다. 하한이 없는 동네 단위에서만 넘어간다.

     고정 임계값 하나로는 두 기준을 낼 수 없어서 상태를 둔다 — 레이어에 거는 숫자를 이 단계가
     정한다(`RunvealMap.applyRegionSwitchZoom`).

     시·도 전환은 여기 안 들어온다 — 현행 [RunvealMapConfig.sidoSwitchZoom](8.0) 그대로다.
     */
    @Published private(set) var regionLevel: RegionLevel = .dong

    /**
     줌이 바뀔 때마다 단계를 다시 본다 — **사용자 제스처로 움직이는 동안에도** 부른다.

     멈춤(`regionDidChangeAnimated`)만 보면 핀치하는 내내 경계가 안 바뀌고 손을 떼야 넘어간다.
     Android도 같은 이유로 카메라 이동을 따로 듣는다.

     **앱이 옮기는 카메라는 이동 중에 부르지 않는다** — 진입 애니메이션의 첫 프레임이 아직 옛 줌이라
     들어오면서 해 둔 리셋([resetRegionLevelToDong])을 무효로 만든다. 거르는 건 부르는 쪽
     (`RunvealMap`의 `regionIsChangingWith:`)이 맡고, 멈춤에서 한 번 확정한다.

     **바뀔 때만 발행한다** — 움직이는 내내 발행하면 그때마다 지도 상태 반영이 돈다.
     */
    func updateRegionLevel(forZoom zoom: Double) {
        let next: RegionLevel = regionLevel == .dong
            ? (zoom <= RunvealMapConfig.sigunguShowZoom ? .sigungu : .dong)
            : (zoom >= RunvealMapConfig.dongRestoreZoom ? .dong : .sigungu)
        guard next != regionLevel else { return }
        regionLevel = next
    }

    /**
     보기 단위를 길 단위로 되돌린다 — 하단 GNB "홈"을 눌렀을 때.

     **카메라를 옮기기 전에 불러야 한다.** 동네 단위 상한(15.9)이 걸린 채로 옮기면 진입 줌 16이
     거기서 잘려 "15.9에서 멈추고 토글은 동네 단위"인 어중간한 자리가 된다 — 동네 단위 진입에서
     "범위 먼저, 이동 나중"을 지킨 것과 같은 이유다.
     */
    func resetHomeScaleToRoad() {
        homeMapScale = .road
        zoomRange = RunvealMapConfig.roadScaleMinZoom...RunvealMapConfig.roadScaleMaxZoom
    }

    /**
     단계를 읍·면·동으로 되돌린다 — **동네 단위로 들어오는 순간**에만 쓴다.

     동네 단위는 줌 하한이 없어 [RunvealMapConfig.sigunguShowZoom] 아래까지 축소할 수 있고, 거기서
     [regionLevel]이 `.sigungu`로 넘어간다. **직전에 그렇게 축소해 뒀다면 단계가 그대로 남아**, 다시
     들어올 때 진입 줌([RunvealMapConfig.dongScaleEntryZoom])에 닿기 전 한 순간 시·군·구가 비친다 —
     들어오면서 한 번 되돌려 그 경우를 없앤다.

     길 단위를 거쳐 들어오는 경로는 **지금은** 문제가 아니다 — 길 단위 하한이 두 임계값보다 위여서
     그 사이 카메라가 잘리고, 그 멈춤에서 단계가 `.dong`으로 확정된다. 그래도 남겨 두는 자리다:
     두 값의 관계가 바뀌면 다시 문제가 되고, 그 확정도 "카메라 이동이 멈췄다"는 콜백에 달려 있는데
     줌 범위를 거는 것만으로 그 콜백이 오는지는 MapLibre가 보장하지 않는다. 안 걸리면 가드에서 바로
     빠져나오니 비용도 없다.
     */
    func resetRegionLevelToDong() {
        guard regionLevel != .dong else { return }
        regionLevel = .dong
    }

    /// [regionLevel]이 레이어에 거는 임계값 — 그 아래면 시·군·구, 그 위면 읍·면·동이 보인다.
    var regionSwitchZoom: Double {
        regionLevel == .dong ? RunvealMapConfig.sigunguShowZoom : RunvealMapConfig.dongRestoreZoom
    }

    func setLayer(id: String, geoJson: String) {
        layers[id] = geoJson
    }

    func clearLayer(id: String) {
        layers.removeValue(forKey: id)
    }

    /// 지도 뷰가 카메라 이동이 멈출 때마다 알려준다.
    /// 지도 뷰가 카메라 이동이 멈출 때마다 알려준다 — 중심이 실제로 달라졌을 때만 발행한다.
    func updateCenter(_ center: LatLon) {
        guard currentCenter.lat != center.lat || currentCenter.lon != center.lon else { return }
        currentCenter = center
    }

    /**
     지정한 자리로 카메라를 옮긴다. `focusOnBounds`와 달리 **줌을 그대로 두거나 직접 정한다** —
     범위를 꽉 채우지 않아서 "그 동이 가운데 오되 줌아웃 상태 유지"가 된다(앱 시작 포커싱).

     - Parameter zoom: nil이면 지금 줌을 유지한다.
     - Parameter animated: `false`면 **그 자리에 꽂는다**. 화면이 어두워진 사이에 카메라를 옮겨 두는
       자리(튜토리얼 단계 전환)에서 쓴다 — 애니메이션은 페이드 인보다 길어서 밝아진 뒤까지 지도가
       혼자 날아가는 게 보인다(Android가 실측하고 되돌린 자리다).
     */
    func moveTo(center: LatLon, zoom: Double? = nil, animated: Bool = true) {
        moveToCenter = center
        moveToZoom = zoom
        moveToAnimated = animated
        moveToRequestId += 1
    }

    func updateZoom(_ zoom: Double) {
        guard abs(zoom - currentZoom) > 0.0001 else { return }
        currentZoom = zoom
    }

    /// "내 위치" 버튼 등에서 호출 — 위치 권한/서비스가 꺼져 있으면 지도 뷰가 조용히 무시한다.
    ///
    /// [zoom]을 주면 옮기면서 그 배율로 맞춘다(기록 탭에서 홈 줌인 뷰로 보낼 때 등). nil이면 지금
    /// 줌을 그대로 둔다 — "내 위치" 버튼은 보고 있던 배율을 유지해야 한다.
    func recenterToCurrentLocation(zoom: Double? = nil) {
        recenterZoom = zoom
        recenterRequestId += 1
    }

    /**
     현재 위치를 계속 따라가는 카메라 추적을 켠다(러닝 중 지도). 방위는 북쪽으로 고정이다 —
     달리는 방향으로 지도가 돌면 길을 알아보기 어렵다(Android `CameraMode.TRACKING_GPS_NORTH`).

     지도를 드래그·핀치하면 추적이 자동으로 꺼진다. 지도는 화면보다 오래 살아 있으니, 켠 화면은
     나갈 때 [stopFollowingCurrentLocation]으로 꼭 꺼 준다.

     현재 위치를 둘 자리는 [followBottomInset]이 정한다.

     - Parameter zoom: 켜면서 맞출 줌. nil이면 지금 줌을 그대로 둔다("내 위치" 버튼·러닝 재개).
     */
    func startFollowingCurrentLocation(zoom: Double? = nil) {
        followCommandCount += 1
        followCommand = FollowCurrentLocationCommand(
            id: followCommandCount, isFollowing: true, zoom: zoom, resetAnchor: false
        )
    }

    /**
     추적을 끈다. 카메라는 지금 보이는 자리에 그대로 둔다 — 러닝 일시정지처럼 "따라가기만 멈추는"
     경우다.

     - Parameter resetAnchor: [followBottomInset]으로 준 카메라 여백까지 되돌릴지 — 러닝 화면을
       나갈 때처럼 이 지도를 다른 화면에 돌려줄 때만 true로 둔다(그대로 두면 다음 화면에서도 지도가
       계속 치우쳐 보인다).
     */
    func stopFollowingCurrentLocation(resetAnchor: Bool = false) {
        followCommandCount += 1
        followCommand = FollowCurrentLocationCommand(
            id: followCommandCount, isFollowing: false, zoom: nil, resetAnchor: resetAnchor
        )
    }

    /// 아무것도 안 덮을 때 가장자리에 딱 붙지 않을 만큼의 기본 여백.
    static let boundsFocusPadding: CGFloat = 48

    /// [points]가 전부 화면에 보이게 카메라를 옮긴다. 2개 미만이면 무시한다.
    ///
    /// 여백은 **화면 가장자리에서 얼마나 떨어뜨릴지**다. 지도 위에 앱바·칩 줄·하단 카드가 얹히는
    /// 화면은 그 높이를 더해서 넘겨야 경로가 그 UI 뒤로 숨지 않는다.
    /// - Parameter animated: `false`면 그 범위에 **꽂는다**([moveTo]의 같은 인자 참고).
    func focusOnBounds(
        points: [LatLon],
        horizontalPadding: CGFloat = RunvealMapState.boundsFocusPadding,
        topPadding: CGFloat = RunvealMapState.boundsFocusPadding,
        bottomPadding: CGFloat = RunvealMapState.boundsFocusPadding,
        animated: Bool = true
    ) {
        guard points.count >= 2 else { return }
        boundsFocusPoints = points
        boundsFocusHorizontalPadding = horizontalPadding
        boundsFocusTopPadding = topPadding
        boundsFocusBottomPadding = bottomPadding
        boundsFocusAnimated = animated
        boundsFocusRequestId += 1
    }
}

/// 지도에 그릴 행정 경계 단계 — 읍·면·동과 시·군·구 사이를 히스테리시스로 오간다
/// ([RunvealMapState.regionLevel]). 시·도는 줌 임계값(8.0)이 따로 가른다.
enum RegionLevel {
    case dong
    case sigungu
}

/// 홈 지도가 보여줄 단위 — 홈 상단 토글이 고른다([RunvealMapState.homeMapScale]).
enum HomeMapScale {
    /// 가본 길 선을 보여주고 동·시군구·시도 경계는 숨긴다.
    case road
    /// 동·시군구·시도 경계를 보여주고 가본 길 선은 숨긴다.
    case dong
}

/// Map Shell이 지도 위에 떠 있는 하단 패널(탭바 등)에 얹은 높이 — 줌인 오버레이의 하단 액션 줄처럼
/// 그 패널과 겹치지 않게 띄워야 할 때 쓴다. Map Shell 밖에서는 항상 0.
private struct MapOverlayBottomInsetKey: EnvironmentKey {
    static let defaultValue: CGFloat = 0
}

extension EnvironmentValues {
    var runvealMapOverlayBottomInset: CGFloat {
        get { self[MapOverlayBottomInsetKey.self] }
        set { self[MapOverlayBottomInsetKey.self] = newValue }
    }
}

extension View {
    /**
     이 화면이 보이는 동안만 [layers]를 지도 상태에 등록하고, 사라지면 해제한다 —
     Android `MapLayers(vararg MapLayerSpec)`에 해당한다.

     ⚠ **아래 `runvealMapDotMarkers`와 달리 소유자를 가리지 않는다.** 마커 쪽은 "떠나는 화면이
     다음 화면이 올린 것까지 지우는" 문제 때문에 `owner`를 받게 고쳤는데, 여기는 그대로다. 두 화면이
     **같은 소스 id**를 쓰면(튜토리얼 TU_04·TU_05의 `sourceLiveRunNew`가 그렇다) 떠나는 쪽의 정리가
     새 화면의 등록보다 뒤에 돌 때 **새 화면 선이 지워진다.**

     지금 실제로 깨지는 자리는 없다(2026-12-02 확인) — 튜토리얼 무대 교체는 `switch`로 **즉시**
     갈려서 `onDisappear`가 먼저 돌고, 애니메이션이 걸린 내비게이션 전환에서는 소스 id가 겹치는
     화면 짝이 없다(추천 결과와 코스 상세가 소스를 따로 쓰는 이유가 그것이다). 그래서 `owner`를
     받게 고치는 건 **보류**했다 — 호출부가 여럿이고 최악이 안 일어난다.
     ⚠ **소스 id를 공유하는 화면을 새로 만들거나 전환에 애니메이션을 붙이면 이 가정이 깨진다.**
     그때는 마커와 같은 모양으로 `owner`를 받아 **자기가 올린 id만** 치우게 해야 한다.
     */
    func runvealMapLayers(_ state: RunvealMapState, _ layers: [String: String]) -> some View {
        onAppear {
            layers.forEach { state.setLayer(id: $0.key, geoJson: $0.value) }
        }
        .onChange(of: layers) { _, newLayers in
            newLayers.forEach { state.setLayer(id: $0.key, geoJson: $0.value) }
        }
        .onDisappear {
            layers.keys.forEach { state.clearLayer(id: $0) }
        }
    }

    /// 이 화면이 떠 있는 동안 [markers]를 지도에 띄우고, 화면을 벗어나면 **자기가 올린 마커일 때만**
    /// 치운다 — Android `MapDotMarkers`에 해당한다.
    ///
    /// 화면 전환은 "다음 화면이 먼저 뜨고, 전환이 끝나면 이전 화면이 사라지는" 순서라, 떠나는 화면이
    /// 무조건 비우면 다음 화면이 올려 둔 마커까지 지워진다. 빈 목록은 "아직 띄울 게 없다"는 뜻으로
    /// 보고 지도를 건드리지 않는다.
    func runvealMapDotMarkers(_ state: RunvealMapState, _ markers: [MapPin], owner: UUID) -> some View {
        onAppear {
            guard !markers.isEmpty else { return }
            state.dotMarkersOwner = owner
            state.dotMarkers = markers
        }
        .onChange(of: markers) { _, newMarkers in
            guard !newMarkers.isEmpty else { return }
            state.dotMarkersOwner = owner
            state.dotMarkers = newMarkers
        }
        .onDisappear {
            guard state.dotMarkersOwner == owner else { return }
            state.dotMarkersOwner = nil
            state.dotMarkers = []
        }
    }
}
