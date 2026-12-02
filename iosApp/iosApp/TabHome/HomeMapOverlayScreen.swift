import SharedLogic
import SwiftUI

enum TabHomeStrings {
    static let currentLocation = "현재 위치"
    // 동 이름에 붙는 꼬리표 — 탐험률 최고 동이면 "내 동네", 지금 서 있는 동이면 "현위치".
    // **문구는 Kotlin `IosDongLabelText`가 갖는다** — 지도 라벨도 같은 꼬리표를 쓰는데 그쪽은
    // GeoJSON에 미리 구워 넣어야 해서 Swift 문자열을 읽을 수 없다. 여기서 가져오면 한 곳에 남는다.
    static let tagMyDong = IosDongLabelText.shared.MY_DONG
    static let tagCurrentLocation = IosDongLabelText.shared.CURRENT_LOCATION
    static let headline = "오늘도 새로운 길을\n밝혀볼까요?"
    /// 홈 지도 토글 — 지도에 **길이 보이냐 동네가 보이냐**를 고른다(v2). 예전의 "탐험한 길 /
    /// 안 가본 길"을 대신한다. Android와 문구가 같아야 한다.
    static let toggleScaleRoad = "길 단위"
    static let toggleScaleDong = "동네 단위"
    static let exploredSuffix = "탐험했어요"
    static let createCourse = "코스 만들기"
    static let myLocation = "내 위치"
    /// "누적 35.1km" / "전체 128.4km" — **소수 한 자리까지만**. 미터 단위 원자료를 그대로 쓰면
    /// "3.4821…km"가 된다(Android `appendDistanceLine`과 같은 규칙).
    static func cumulative(_ exploredKm: Double, _ totalKm: Double) -> String {
        "누적 \(kilometerLabel(exploredKm))\n전체 \(kilometerLabel(totalKm))"
    }

    /// 홈에서 쓰는 거리 표기 — 값이 얼마든 소수 한 자리로 끊는다.
    static func kilometerLabel(_ km: Double) -> String {
        String(format: "%.1fkm", km)
    }
}

/// 보기 전환 토글에서 "안 가본 길"의 인덱스 — 아래 옵션 목록 순서와 짝이다.
/// 토글 순서 — 0: 길 단위, 1: 동네 단위. **기본은 길 단위**다(사양 "A3-1 홈 · 길 단위 (기본)").
/// 그래야 실행 즉시 길 단위 줌 범위(12~19)가 걸리고 진입 줌 16과 앞뒤가 맞는다.
private let toggleIndexRoad = 0
private let toggleIndexDong = 1

/// 홈 지도 오버레이. 지도 자체와 위치 권한 요청은 Map Shell([RunvealHomeShell])이 맡고,
/// 여기서는 줌 레벨을 읽어 그 위에 얹는 UI만 그린다. Android `HomeMapOverlayScreen`에 해당한다.
struct HomeMapOverlayScreen: View {
    @ObservedObject var mapState: RunvealMapState
    var onCreateCourseClick: () -> Void = {}
    var onRunStartClick: () -> Void = {}

    /// 동 조회가 **서버 실패**로 끝났는지 알린다 — 배너는 홈 셸이 그리고(탭 화면 밖), 조회는 여기가
    /// 한다. 서비스 지역 밖·위치 권한 없음은 false다(정상 상황이라 안내할 게 없다).
    var onDongLoadFailedChange: (Bool) -> Void = { _ in }

    /// 셸의 "다시 시도"가 올리는 값 — 바뀔 때마다 동 조회를 다시 돌린다(값 자체는 쓰지 않는다).
    /// Swift는 호출 인자 순서가 선언을 따라야 해서, 콜백들을 모으고 이 값을 맨 뒤에 둔다.
    var retryToken: Int = 0

    @State private var selectedToggleIndex = toggleIndexRoad

    /**
     **직전** 보기 단위 — 전환 카메라를 옮길지 이 값과 지금 값의 **쌍**으로 판정한다.

     규칙은 하나다: 카메라는 **단위가 실제로 한쪽에서 다른 쪽으로 바뀐 경우에만** 옮긴다. 화면에 처음
     들어온 순간·탭에서 돌아온 순간은 이 값이 nil이라 어느 쌍에도 안 걸린다 — 그때 카메라를 건드리면
     셸이 맞추는 진입 위치와 겹쳐 두 번 움직인다.

     **"동네를 거친 적이 있는가" 같은 플래그로는 안 된다** — 그건 한 번 참이 되면 계속 참이라, 화면이
     다시 등장할 때 "돌아왔다"로 오판한다. 직전 값을 들고 쌍으로 보면 그 창이 없다. Android도 같은
     모델이다(`previousOverlayLevel`).
     */
    @State private var previousScale: HomeMapScale?

    /// 현재 위치의 행정동 — 서버에 한 번 물어 둔다(`IosCurrentDong`). 못 받으면 nil이고 화면은
    /// 대체 문구를 쓴다.
    @State private var currentDong: CurrentDong?

    /// 지도 가운데 보이는 행정동 — 카메라가 멈출 때마다 다시 받는다(이름·탐험률·거리).
    /// 지도를 끌어 다른 동네를 둘러보는 게 목적이라, 어느 줌에서든 화면에 보이는 곳의 이름이 맞다.
    @State private var centerDong: CurrentDong?

    /// 마지막으로 중심 동을 물어본 자리 — 여기서 [centerDongRefreshDistanceM]을 넘게 움직였을
    /// 때만 다시 묻는다.
    @State private var lastCenterQueried: LatLon?

    /// 스플래시가 미리 만들어 둔 오버레이 — 탐험률·거리를 여기서 꺼낸다.
    @ObservedObject private var overlayHolder = RunvealDongOverlayHolder.shared

    /**
     지도 중심 동을 다시 물어볼 최소 이동 거리(m). 줌아웃 화면에서 이 정도는 거의 같은 동이라,
     넘지 않으면 묻지 않는다 — 멈출 때마다 묻게 두면 지도를 조금씩 미는 동안 요청이 쏟아진다.
     Android와 같은 값이다.
     */
    private static let centerDongRefreshDistanceM: Double = 300

    /// `.task(id:)`에 쓸 키 — `LatLon`은 Kotlin 타입이라 Equatable을 기대할 수 없어 문자열로 만든다.
    private var centerKey: String {
        "\(mapState.currentCenter.lat),\(mapState.currentCenter.lon)"
    }

    /// 꼬리표 기준 — 홈 요약 카드와 같은 함수를 써서 두 패널이 같은 동을 "내 동네"로 본다.
    private var topExploredDongCode: String? {
        overlayHolder.bundle?.query.topDongCode()
    }



    /// 동 이름 뒤(줌아웃)·앞(줌인)에 붙는 꼬리표.
    private var dongTagLabel: String? {
        guard let code = centerDong?.code else { return nil }
        if code == topExploredDongCode { return TabHomeStrings.tagMyDong }
        if code == currentDong?.code { return TabHomeStrings.tagCurrentLocation }
        return nil
    }

    var body: some View {
        // 패널은 **줌과 무관하게 하나**다(v2) — 예전의 줌아웃 전용 오버레이([HomeMapOverlay])로
        // 갈라지지 않는다.
        //
        // TODO: 동 상세 진입은 아직 — Android도 `onDongClick = {}`으로 비워 둔 상태다.
        ZoomedInMapOverlay(
            dongName: centerDong?.name ?? TabHomeStrings.currentLocation,
            tagLabel: dongTagLabel,
            ratePercent: ratePercent,
            exploredKm: exploredKm,
            totalKm: totalKm,
            selectedToggleIndex: selectedToggleIndex,
            onToggleSelect: { selectedToggleIndex = $0 },
            onDongClick: {},
            onCreateCourseClick: onCreateCourseClick,
            onRunStartClick: onRunStartClick,
            onMyLocationClick: { mapState.recenterToCurrentLocation() }
        )
        // retryToken이 바뀌면 다시 돈다 — 셸의 "다시 시도" 버튼이 그 값을 올린다.
        .task(id: retryToken) {
            // 위치를 못 받으면(권한 없음·위치 꺼짐) 동 조회를 건너뛴다 — 흔한 상황이라 오류가 아니다.
            // 이때는 실패로도 알리지 않는다(위치 안내 배너가 먼저 뜬다).
            guard let location = await RunvealCurrentLocation().fetch() else { return }
            // Kotlin suspend 함수는 Swift에 async throws로 들어온다(완료 핸들러가 NSError를
            // 받기 때문) — 던지면 못 받은 것으로 보고 실패를 알린다.
            guard let result = try? await IosCurrentDong.shared.fetch(lat: location.lat, lon: location.lon)
            else {
                onDongLoadFailedChange(true)
                return
            }
            currentDong = result.dong
            onDongLoadFailedChange(result.loadFailed)
        }
        // 카메라가 멈출 때마다 지도 가운데 동을 다시 묻는다 — `currentCenter`는 멈출 때만 바뀌므로
        // (regionDidChangeAnimated) 끌고 있는 동안에는 요청이 나가지 않는다.
        .task(id: centerKey) { await loadCenterDong(mapState.currentCenter) }
        // 지도 라벨도 같은 동을 "메인"으로 크게 그린다 — 패널 이름과 지도에서 도드라지는 동이
        // 달라지면 어디를 보고 있는지 헷갈린다.
        .onChange(of: centerDong?.code) { _, code in
            mapState.mainDongCode = code
        }
        .onDisappear { mapState.mainDongCode = nil }
        // 토글이 정한 보기 단위를 지도에 알린다 — 줌 **레벨**은 더 이상 이걸 정하지 않는다(v2).
        // 셸이 이 값으로 동 경계 묶음과 가본 길 소스를 가른다.
        .onChange(of: selectedToggleIndex, initial: true) { _, index in
            applyScale(isRoad: index == toggleIndexRoad)
        }
        // 셸이 보기 단위를 바꾸면(GNB "홈" → 길 단위) 토글 UI도 따라간다. 지도는 셸이 이미
        // 맞췄으므로 `applyScale`이 또 건드리지 않게 거기서 거른다.
        .onChange(of: mapState.homeMapScale) { _, scale in
            selectedToggleIndex = scale == .road ? toggleIndexRoad : toggleIndexDong
        }
        // 홈을 떠나면 줌 범위를 푼다 — 러닝·코스 추천은 자기 줌으로 움직여야 한다.
        .onDisappear { mapState.zoomRange = nil }
    }

    // 탐험률·거리는 지도 빛과 **같은 집계**에서 꺼낸다 — 다른 데서 계산하면 헤더는 8%인데 지도는
    // 안 빛나는 상태가 된다. 동 코드를 아직 못 받았거나 그 동이 집계에 없으면 0으로 둔다.
    //
    // 기준은 **지도 가운데 동**이다 — 이름은 가운데 동인데 퍼센트가 내가 선 동이면 둘이 어긋난다.
    /**
     보기 단위가 정해질 때 지도에 거는 것 — 레이어 가시성, 줌 범위, 카메라(A3-1).

     **두 방향이 대칭이다**: 어느 쪽으로 토글해도 **보던 중심은 그대로 두고 줌만** 그 단위의 진입
     줌으로 바꾼다. 길 단위로 돌아올 때만 "떠나기 전 자리"를 복원하던 걸 버렸다 — 이유는
     [moveToRoadScaleEntry]에 적어 뒀다.

     **줌 범위와 카메라를 따로 판정한다**:
     - **줌 범위**는 지금 보기 단위만 보고 **늘** 적용한다. 홈을 떠날 때 범위를 풀어 두므로
       (`onDisappear`), 돌아왔을 때 카메라를 안 옮기더라도 범위는 다시 걸려 있어야 한다.
     - **카메라**는 단위가 **실제로 바뀐 경우에만** 옮긴다([previousScale]와 쌍으로 판정).

     **순서가 중요하다**: 범위를 먼저 걸고 카메라를 옮긴다. 동네 단위(예: 줌 8)에서 길 단위로
     넘어올 때 범위가 아직 동네 단위면 진입 줌 16이 상한 15.9에 잘린다. 반대 방향도 같다.
     */
    private func applyScale(isRoad: Bool) {
        let next: HomeMapScale = isRoad ? .road : .dong
        // **셸이 먼저 바꿔 둔 걸 토글 UI가 따라온 경우**(GNB "홈") — 카메라는 셸이 이미 맞췄으니
        // 여기서 또 옮기면 두 번 움직인다. 범위는 아래에서 그대로 다시 건다(같은 값이면 지도 쪽에서
        // 걸러진다). 사용자가 토글을 누른 경우에는 아직 안 바뀌어 있어 false다.
        let shellAlreadyMoved = mapState.homeMapScale == next

        let previous = previousScale
        previousScale = next
        mapState.homeMapScale = next

        switch next {
        case .road:
            mapState.zoomRange = RunvealMapConfig.roadScaleMinZoom...RunvealMapConfig.roadScaleMaxZoom
        case .dong:
            // 상한만 건다(A3-2) — 확대해도 길 단위로 넘어가지 않으므로 16 위로 갈 이유가 없다.
            // **하한은 두지 않는다**: 축소하면 시·군·구/시·도로 가야 한다(사양의 읍·면·동 구간은
            // 동네 단위 전체가 아니다 — 그 구간의 하한도 사용자 결정으로 내려갔다).
            mapState.zoomRange = RunvealMapConfig.minZoomPreference...RunvealMapConfig.dongScaleMaxZoom
        }

        guard !shellAlreadyMoved else { return }

        // **쌍 판정** — 첫 진입·탭 복귀는 `previous`가 nil이라 어느 쪽도 아니다(카메라 그대로).
        switch (previous, next) {
        case (.some(.road), .dong):
            // **카메라를 옮기기 전에** 단계를 읍·면·동으로 되돌린다 — 동네 단위에서 시·군·구가
            // 나올 만큼 축소해 둔 적이 있으면 단계가 남아, 진입 줌에 닿기 전 한 순간 비칠 수 있다.
            mapState.resetRegionLevelToDong()
            moveToDongScaleEntry()
        case (.some(.dong), .road):
            moveToRoadScaleEntry()
        default:
            break
        }
    }

    /**
     동네 단위 진입 카메라 — **보던 자리는 그대로 두고 줌만 바꾼다.**

     사양서(A3-2)는 "직전 길 단위 중심이 속한 동 전체 + 주변 동 일부가 보이도록"이었지만 사용자
     결정으로 덮었다 — "내가 보고 있던 곳 기준으로 줌 레벨이랑 UI만 바뀌게". 그래서 중심은 안
     건드리고 줌만 옮긴다. 동을 조회할 필요도, 경계를 받을 필요도 없어졌다.

     중심이 그대로라 "메인 동" 강조도 보던 동에 그대로 남는다.

     **줌 값을 고른 근거는 공용 `MapConfig.DONG_SCALE_ENTRY_ZOOM` KDoc에 있다**(화면 가로 환산, 세
     줌 비교, 동 크기 편차를 한 값으로 덮을 수 없다는 점). 여기 옮겨 적지 않는다 — 양쪽 플랫폼이
     같은 값을 쓰니 근거도 한 자리에 둔다.

     **애니메이션으로 옮긴다**(`moveTo`). 비애니메이션 경로는 원래 "범위에 맞춘 뒤 결과 줌을
     잘라야 해서" 만든 것이라, 자를 일이 없어진 지금은 쓸 이유가 없다. 보이는 변화가 줌뿐이라
     미끄러지듯 바뀌는 쪽이 자연스럽고, 이동 중 단계가 흔들릴 걱정은 제스처 가드가 막아 준다
     (`RunvealMap`의 `regionIsChangingWith:`).

     줌 범위는 부르는 쪽([applyScale])이 **먼저** 바꿔 둔다 — 순서가 뒤집히면 상한에 잘린다.
     */
    private func moveToDongScaleEntry() {
        mapState.moveTo(
            center: mapState.currentCenter,
            zoom: RunvealMapConfig.dongScaleEntryZoom
        )
    }

    /**
     길 단위 진입 카메라 — **보던 자리는 그대로 두고 줌만 바꾼다.** [moveToDongScaleEntry]와 대칭이다.

     예전에는 "동네 단위로 떠나기 전의 길 단위 카메라"를 기억해 두고 그 자리로 **복원**했다. 양방향을
     같은 모양으로 맞추면서 버렸다 — 어느 쪽으로 토글해도 "보고 있던 곳에서 축척만 바뀐다"가 되는
     편이 체감이 일정하다. 기억해 두던 `lastRoadScaleCamera`와 `MapCamera`도 같이 지웠다(다른 사용처
     없음).

     줌은 홈 진입과 **같은 상수**([RunvealMapConfig.roadScaleEntryZoom], 16)를 쓴다. "길 단위 진입 줌"
     이라는 뜻이 같아서 상수를 따로 두지 않는다.

     **처음 화면에 들어온 순간에는 부르지 않는다**([previousScale]가 nil이라 쌍에 안 걸린다). 그때도
     [applyScale]이 길 단위로 불리지만, 진입 위치는 셸(`focusInitiallyIfNeeded`)이 현위치를 받아
     맞춘다. 여기서 또 옮기면 현위치를 두 번 받아 카메라가 두 번 움직이고, 그 순간 중심은 아직 지도
     기본 좌표라 눈에 보이게 튄다.

     줌 범위는 부르는 쪽([applyScale])이 **먼저** 바꿔 둔다 — 순서가 뒤집히면 동네 단위 상한에 잘린다.
     */
    private func moveToRoadScaleEntry() {
        mapState.moveTo(
            center: mapState.currentCenter,
            zoom: RunvealMapConfig.roadScaleEntryZoom
        )
    }


    private var ratePercent: Int {
        guard let code = centerDong?.code else { return 0 }
        // Kotlin `Int`는 Swift에 `Int32`로 넘어온다.
        return Int(overlayHolder.bundle?.query.percentOf(admCd2: code) ?? 0)
    }

    private var exploredKm: Double {
        guard let code = centerDong?.code else { return 0 }
        return (overlayHolder.bundle?.query.walkedMetersOf(admCd2: code) ?? 0) / 1000.0
    }

    private var totalKm: Double {
        guard let code = centerDong?.code else { return 0 }
        return (overlayHolder.bundle?.query.totalMetersOf(admCd2: code) ?? 0) / 1000.0
    }

    /**
     지도 가운데 동을 받아 온다.

     **조금 움직인 건 무시한다** — 멈출 때마다 묻게 두면 지도를 조금씩 미는 동안 요청이 쏟아지는데,
     줌아웃 화면에서 몇백 미터는 거의 같은 동이라 결과도 대개 똑같다.

     서비스 지역 밖(바다·해외)이나 실패면 이름을 비운다 — 옛 이름을 그대로 두면 지도를 바다로
     끌어도 엉뚱한 동네 이름이 남는다. 실패한 경우에는 "물어본 자리"를 되돌려 같은 자리에서 다시
     시도할 수 있게 한다.
     */
    private func loadCenterDong(_ center: LatLon) async {
        if let last = lastCenterQueried,
           IosGeo.shared.distanceMeters(from: last, to: center) < Self.centerDongRefreshDistanceM {
            return
        }
        lastCenterQueried = center
        guard let dong = try? await IosMapCenterDong.shared.fetch(lat: center.lat, lon: center.lon) else {
            lastCenterQueried = nil
            centerDong = nil
            return
        }
        // 그 사이 지도를 더 끌었으면 버린다 — 늦게 온 응답이 지금 보는 곳과 다른 동일 수 있다.
        guard lastCenterQueried?.lat == center.lat, lastCenterQueried?.lon == center.lon else { return }
        centerDong = dong
    }

}

/// **튜토리얼이 이 뷰를 그대로 쓴다** — 그래서 `private`이 아니다.
///
/// 상태를 들지 않고 값과 클로저만 받는 **순수 표현 컴포넌트**라, 튜토리얼이 가짜 값을 먹여
/// 같은 모양을 띄울 수 있다. 베껴 두면 홈이 바뀔 때 튜토리얼이 조용히 갈리고, "튜토리얼에서 본
/// 모양이 앱에 그대로 있어야 한다"는 전제가 깨진다(Android도 같은 판단).
///
/// 사용자가 막은 건 **실제 화면 ViewModel에 "튜토리얼 모드" 분기를 넣는 것**이고, 이건 그와 다르다 —
/// 여기에는 분기가 들어가지 않는다.
struct ZoomedInMapOverlay: View {
    let dongName: String
    /// 동 이름 앞에 붙는 꼬리표("내 동네" / "현위치"). nil이면 안 붙는다.
    let tagLabel: String?
    let ratePercent: Int
    let exploredKm: Double
    let totalKm: Double
    let selectedToggleIndex: Int
    let onToggleSelect: (Int) -> Void
    let onDongClick: () -> Void
    let onCreateCourseClick: () -> Void
    let onRunStartClick: () -> Void
    let onMyLocationClick: () -> Void
    /// 아래 넷은 **튜토리얼이 강조 대상의 화면 위 위치를 재는 데만** 쓰는 배경이다 — 기본이 nil이라
    /// 홈 동작은 그대로다(`MakeCoursePanel.recommendBackground`와 같은 장치).
    ///
    /// Android는 같은 자리에 `summaryModifier`·`createCourseModifier`·`toggleSegmentModifier`를 뒀다.
    ///
    /// **범위가 시안 그대로다.** TU_05가 밝히는 건 요약 카드 전체가 아니라 `N% 탐험했어요` **블록
    /// 하나**(시안 `3072:34276`, 160x33)이고, TU_01의 강조 링은 버튼+라벨이 아니라 **아이콘 원
    /// 52x52**(시안 `3072:34472`)다. 그래서 측정 통로가 "카드"와 "블록", "버튼"과 "아이콘"으로 갈린다.
    var exploredBackground: AnyView?
    var createCourseBackground: AnyView?
    /// 강조 링이 두를 **아이콘 원만** — 밝아지는 건 [createCourseBackground] 쪽(버튼+라벨)이다.
    var createCourseIconBackground: AnyView?
    /// 세그먼트는 **칸마다** 달라서 인덱스를 받는다(TU_05는 "동네 단위" 칸만 준다).
    var toggleSegmentBackground: ((Int) -> AnyView?)?

    @Environment(\.runvealMapOverlayBottomInset) private var overlayBottomInset

    var body: some View {
        ZStack(alignment: .top) {
            VStack(alignment: .leading, spacing: RunvealSpacing.space16) {
                ExploreSummaryCard(
                    dongName: dongName,
                    tagLabel: tagLabel,
                    ratePercent: ratePercent,
                    exploredKm: exploredKm,
                    totalKm: totalKm,
                    onClick: onDongClick,
                    exploredBackground: exploredBackground
                )
                RunvealSegmentedToggle(
                    options: [TabHomeStrings.toggleScaleRoad, TabHomeStrings.toggleScaleDong],
                    selectedIndex: selectedToggleIndex,
                    segmentBackground: toggleSegmentBackground,
                    onSelect: onToggleSelect
                )
                .padding(.leading, RunvealLayout.marginScreen)
                Spacer()
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            VStack {
                Spacer()
                MapActionRow(
                    onCreateCourseClick: onCreateCourseClick,
                    onRunStartClick: onRunStartClick,
                    onMyLocationClick: onMyLocationClick,
                    bottomInset: overlayBottomInset,
                    createCourseBackground: createCourseBackground,
                    createCourseIconBackground: createCourseIconBackground
                )
            }
        }
    }
}

/**
 하단 액션 줄 - 코스 만들기 / 러닝 시작 / 내 위치.

 **100 높이 프레임 안에서 가운데 정렬**이다 — 시안 `Home_Bottom`(`3072:34267`)의 `Controls`가 그
 구조이고, Android `MapActionRow`도 `CONTROLS_HEIGHT = 100.dp` + `CenterVertically`로 같다
 (2026-12-01 양쪽 맞춤).

 그래서 **세 버튼의 아래 변이 한 선에 서지 않는다**: 러닝 시작(92)은 프레임 안에서 위아래 4,
 작은 버튼(아이콘 52 + 간격 8 + 라벨 16 = 76)은 12씩 남는다. 맞는 건 **중심선**이다. 전에는
 `HStack(alignment: .bottom)`이라 아래 변이 한 선에 섰는데, 그러면 시안·Android와 다른 그림이고
 탭바와의 간격도 버튼마다 다르게 읽힌다.

 탭바와의 간격 8은 **이 프레임의 아래 변** 기준이다(시안도 프레임 사이 간격이다) — 그래서 보이는
 간격은 러닝 시작 아래 변 기준 **12**, 작은 버튼 기준 **20**이 된다. Android 실측(Pixel 6)이
 러닝 시작 12.2dp라 같은 값이다.
 */
private struct MapActionRow: View {
    /// 시안 `Controls` 프레임 높이 — Android `CONTROLS_HEIGHT`와 같다. 러닝 시작(92)보다 8 크고,
    /// 그 여유가 버튼마다 다른 위아래 여백으로 나뉜다.
    private static let controlsHeight: CGFloat = 100

    let onCreateCourseClick: () -> Void
    let onRunStartClick: () -> Void
    let onMyLocationClick: () -> Void
    /// 위치 권한/서비스 배너가 탭바 위에 얹혀 더 높아진 경우 Map Shell이 알려주는 차이.
    let bottomInset: CGFloat
    /// 튜토리얼이 "코스 만들기" 자리를 재는 데만 쓴다([ZoomedInMapOverlay] 참고).
    var createCourseBackground: AnyView?
    var createCourseIconBackground: AnyView?

    var body: some View {
        // 가운데 정렬 — 아래 변이 아니라 **중심선**이 맞는다(근거는 타입 주석).
        HStack(alignment: .center) {
            MapActionButton(
                icon: RunvealIcons.course,
                label: TabHomeStrings.createCourse,
                onClick: onCreateCourseClick,
                iconBackground: createCourseIconBackground
            )
            // 버튼과 아래 라벨이 한 덩어리로 잡힌다 — 시안도 글자까지 같이 밝아진다.
            .background { if let createCourseBackground { createCourseBackground } }
            Spacer()
            RunvealRunStartButton(onClick: onRunStartClick)
            Spacer()
            MapActionButton(icon: RunvealIcons.locate, label: TabHomeStrings.myLocation, onClick: onMyLocationClick)
        }
        // 시안 `Controls` 프레임 — 이 높이 안에서 가운데 정렬이라야 버튼마다의 여백이 시안대로 나온다.
        .frame(height: Self.controlsHeight)
        .padding(.horizontal, RunvealLayout.marginMapControls)
        // 프레임 아래 변을 탭바 위 8에 둔다(시안·Android와 같은 기준 — 타입 주석 참고).
        // [bottomInset]은 위치·서버데이터 배너처럼 탭바 위에 더 얹히는 높이다(세이프에어리어가 아니다).
        .padding(.bottom, RunvealTabBarLayout.contentBottomPadding(gap: RunvealSpacing.space8) + bottomInset)
        .frame(maxWidth: .infinity)
    }
}

/// 튜토리얼이 **스크림 위에 한 번 더** 그려 강조한다 — 그래서 `private`이 아니다.
/// 버튼과 아래 라벨이 한 덩어리라 시안처럼 글자까지 같이 밝아진다.
struct MapActionButton: View {
    let icon: RunvealIconSpec
    let label: String
    let onClick: () -> Void
    /// 튜토리얼이 **아이콘 원(52x52)만** 재는 데 쓴다 — 강조 링이 시안에서 그 크기의 정원이고
    /// 라벨까지 감싸지 않는다(밝아지는 건 라벨까지 한 덩어리다). 기본 nil.
    var iconBackground: AnyView?

    var body: some View {
        VStack(spacing: RunvealSpacing.space8) {
            RunvealIconButton(icon: icon, accessibilityLabel: label, onClick: onClick)
                .background { if let iconBackground { iconBackground } }
            Text(label)
                .runvealTextStyle(RunvealTheme.typography.captionSRegular)
                .foregroundStyle(RunvealTheme.colors.text.secondary)
        }
    }
}

/// 상단 고정 헤더 카드. 아래 모서리만 둥글게(20 — 매칭되는 radius 토큰 없어 하드코딩) 상태 바에 붙는다.
private struct ExploreSummaryCard: View {
    let dongName: String
    let tagLabel: String?
    let ratePercent: Int
    let exploredKm: Double
    let totalKm: Double
    let onClick: () -> Void
    /// 튜토리얼이 `N% 탐험했어요` **블록만** 재는 데 쓴다(시안이 그 블록만 스크림 위로 올린다).
    var exploredBackground: AnyView?

    var body: some View {
        let colors = RunvealTheme.colors
        let shape = UnevenRoundedRectangle(
            topLeadingRadius: 0,
            bottomLeadingRadius: 20,
            bottomTrailingRadius: 20,
            topTrailingRadius: 0
        )

        VStack(alignment: .leading, spacing: RunvealSpacing.space8) {
            Button(action: onClick) {
                HStack(spacing: RunvealSpacing.space4) {
                    if let tagLabel {
                        Text(tagLabel)
                            .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                            .foregroundStyle(colors.text.secondary)
                    }
                    Text(dongName)
                        .runvealTextStyle(RunvealTheme.typography.heading3)
                        .foregroundStyle(colors.text.primary)
                    Spacer(minLength: 0)
                }
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            HStack {
                HStack(alignment: .lastTextBaseline, spacing: 0) {
                    Text("\(ratePercent)")
                        .runvealTextStyle(RunvealTheme.typography.numL)
                        .foregroundStyle(colors.text.accent)
                    Text(RunvealDesignSystemStrings.percentUnit)
                        .runvealTextStyle(RunvealTheme.typography.unitL)
                        .foregroundStyle(colors.text.accent)
                    Spacer().frame(width: RunvealSpacing.space4)
                    Text(TabHomeStrings.exploredSuffix)
                        .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                        .foregroundStyle(colors.text.primary)
                }
                .background { if let exploredBackground { exploredBackground } }
                Spacer()
                Text(TabHomeStrings.cumulative(exploredKm, totalKm))
                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                    .foregroundStyle(colors.text.tertiary)
                    .multilineTextAlignment(.trailing)
            }
            .frame(maxWidth: .infinity)
        }
        .padding(.horizontal, RunvealLayout.marginScreen)
        .padding(.vertical, RunvealLayout.marginCardPadding)
        .frame(maxWidth: .infinity)
        // **배경만 상태 바 뒤까지 채운다** — 그래야 그 영역도 카드와 같은 색으로 보인다(안 그러면
        // 지도가 비친다). 내용은 safe area 아래에 그대로 남는다. Android가 배경을 먼저 칠하고
        // 그 위에 statusBars 인셋을 더하는 것과 같은 결과다. 하단 시트와 같은 컨벤션이다.
        .background {
            shape.fill(colors.surface.raised).ignoresSafeArea(edges: .top)
        }
    }
}
