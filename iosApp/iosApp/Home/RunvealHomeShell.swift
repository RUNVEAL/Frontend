import SharedLogic
import SwiftUI

/// 홈 화면 — Map Shell. 지도([RunvealMap])는 여기서 하나만 그리고, 탭 화면과 지도 위 흐름(홈 지도,
/// 코스 추천, 러닝 기록/결과)은 전부 이 아래에서 조립한다. 탭바 노출 규칙도 여기 한 곳에만 둔다.
/// Android `HomeScreen`에 해당한다.
/**
 떠 있는 탭바가 차지하는 자리 — **탭바 위에 무언가를 띄우는 화면이 전부 여기서 값을 받는다.**

 탭바는 세이프에어리어 **안쪽** 맨 아래에 서고, 자기 컨테이너에 위아래 [verticalMargin]씩을 두고
 있다(`RunvealHomeShell.bottomBar`). 그래서 세이프에어리어 아래 끝을 0으로 보면 **보이는 위
 모서리가 `sizeTabBar + verticalMargin` = 64**에 있다.

 화면들이 손으로 더하다 **셋이 제각각이 됐다**(토스트 `+8`, 목록 `+24`, 지도 액션 줄 `+32`) — 같은
 "탭바 위" 뜻인데 실제 간격은 0·16·24였고, 토스트는 간격이 0이라 탭바에 붙어 보였다(2026-12-01
 사용자 지적). 이제 **원하는 빈 간격을 그대로 적는다**: [contentBottomPadding].
 */
enum RunvealTabBarLayout {
    /// 탭바 컨테이너의 위아래 여백 — 셸이 실제로 주는 값과 **같은 상수를 쓴다**(따로 적으면 어긋난다).
    static let verticalMargin: CGFloat = RunvealSpacing.space8


    /**
     탭바의 **보이는 위 모서리**에서 [gap]만큼 빈 간격을 두는 하단 패딩.

     세이프에어리어 기준이라 기기별 홈 인디케이터 높이는 따로 더하지 않는다 — 탭바도 콘텐츠도
     같은 세이프에어리어 안에 있다.
     */
    static func contentBottomPadding(gap: CGFloat) -> CGFloat {
        RunvealLayout.sizeTabBar + verticalMargin + gap
    }
}

struct RunvealHomeShell: View {
    /**
     MY 탭의 "튜토리얼 다시 보기" — **앱 최상위 라우트를 튜토리얼로 갈아 끼운다.**

     셸이 자기 안에서 처리할 수 없어서 **인자로 받는다.** 앱 최상위 내비게이터
     (`RunvealAppNavigator`)를 환경에 흘리면 한 줄로 끝나지만, 그러면 "누가 어느 층을 갈아 끼울 수
     있는가"가 코드에서 안 보인다 — 이 저장소는 각 층이 자기 내비게이터만 들고 **명시적으로
     내려 주는** 쪽을 택해 왔다(`MyScreen.onTermsItemClick`·`TutorialScreen.onFinished`가 그 모양).
     MY가 루트를 통째로 바꾼다는 사실이 인자로 드러나는 게 이 경우엔 특히 낫다.

     ⚠ **튜토리얼이 끝나면 홈 셸이 새로 만들어진다.** 루트가 `.home`으로 다시 갈리면서 이 뷰가
     새 인스턴스가 되고, 그러면 `MLNMapView`도 새로 서서 첫 전체 렌더 비용(Android 실측 480~940ms)
     이 한 번 든다 — "튜토리얼 다시 보기 뒤 홈이 잠깐 빈다"의 원인이 이것이다. 드물게 누르는
     메뉴라 감수한다(2026-12-01 결정). 동 오버레이는 홀더에 캐시돼 있어 다시 만들지 않는다.
     끝낸 뒤 MY 탭으로 돌려보내는 선택지는 **양쪽을 같게 두려고 지금 하지 않는다.**
     */
    let onReplayTutorial: () -> Void

    /// 홈 하단 패널이 탭바를 바깥에서 6만큼 감싼다(너비 = 탭바 + 좌우 6).
    private static let panelInnerInset: CGFloat = 6

    /// 하단 패널 상자의 좌우 여백 — **화면 마진(16)의 예외로, 시안이 10을 정해 뒀다.**
    ///
    /// 패널이 탭바를 좌우 [panelInnerInset](6)씩 감싸는 구조라, **10이어야 그 안의 탭바가 다른
    /// 탭의 단독 탭바와 같은 16에 선다**(10 + 6 = 16). 임의로 고른 값이 아니라 그 역산값이다 —
    /// 16으로 되돌리면 배너가 떴다 사라질 때 탭바가 좌우로 6씩 움직인다.
    /// Android `HOME_PANEL_SIDE_MARGIN`과 같은 값이다.
    private static let panelSideMargin: CGFloat = RunvealLayout.marginScreen - panelInnerInset

    /// 토스트가 떠 있는 시간 — 디자인시스템 토스트 주석의 "3초"를 그대로 따른다.
    private static let toastDuration: Duration = .seconds(3)

    /// 줌인 오버레이의 하단 액션 줄이 위치 안내 배너 때문에 더 높아진 패널과 안 겹치게 추가로 띄워야
    /// 하는 높이. 배너(40) + 패널 안쪽 top padding(12) + 배너·탭바 사이 gap(4) - 패널이 대신하는
    /// 탭바 단독 바깥 padding(16) = 56. 매칭되는 토큰이 없어 직접 계산해 하드코딩했다(Android와 같다).
    private static let locationBannerExtraInset: CGFloat = 56

    @StateObject private var navigator = RunvealHomeNavigator()
    @StateObject private var mapState = RunvealMapState()
    @StateObject private var mapData = HomeMapDataModel()
    @StateObject private var permissionState = RunvealLocationPermissionState()
    @ObservedObject private var pendingCourseRun = RunvealPendingCourseRun.shared


    /// 서버에서 동 이름을 못 받았는지 — 조회는 홈 지도 오버레이가 하고 그 결과만 올려 준다.
    @State private var isDongLoadFailed = false

    /// 앱을 열고 지도를 한 번만 맞췄는지.
    @State private var didInitialFocus = false
    /// "다시 시도"를 눌러 다시 받는 중 — 누른 직후에도 같은 배너가 그대로면 눌린 줄 모른다.
    @State private var isRetryingServerData = false
    /// 올릴 때마다 동 조회가 다시 돈다([HomeMapOverlayScreen.retryToken]).
    @State private var serverDataRetryToken = 0

    /**
     끊긴 러닝을 복구해 저장했다는 알림 — 떠 있으면 그 문구다.

     **다이얼로그가 아니라 토스트다.** Android는 다이얼로그로 띄우면서 "배터리 절전 설정 → 설정
     열기"를 같이 주는데, iOS에는 사용자가 막을 수 있는 설정이 없어서(메모리 압박으로 백그라운드
     앱이 종료된 경우다) 누를 것이 없는 모달이 된다. 알릴 내용은 **이미 끝난 일**이고 사용자가
     할 일이 없으니, 한 번 보여주고 지나가는 쪽이 맞다.
     */
    @State private var recoveredRunToast: String?
    @State private var recoveredRunSubscription: FlowSubscription?

    /**
     러닝을 시작하기 전에 위치가 준비됐는지 보고, 안 됐으면 그 자리에서 안내 시트를 띄운다.
     여기에 담긴 동작은 권한·위치 서비스가 갖춰지면 이어서 실행된다.

     그냥 보내면 기록이 시작돼도 좌표가 하나도 안 들어와서, 러닝이 끝날 때까지 빈 화면을 보게 된다
     (Android는 Foreground Service가 SecurityException으로 죽는 자리다 — 증상은 달라도 원인은 같다).

     **코스 탐색에는 걸지 않는다.** 코스를 찾아보는 데까지는 위치가 없어도 되고, 실제로 뛰기
     시작할 때만 필요하다.
     */
    @State private var pendingRunStart: (() -> Void)?

    /// 위치가 준비됐으면 바로 실행하고, 아니면 시트를 띄운 뒤 갖춰질 때까지 미뤄 둔다.
    private func requireLocationForRun(_ proceed: @escaping () -> Void) {
        if permissionState.isGranted && permissionState.isLocationServicesEnabled {
            proceed()
        } else {
            pendingRunStart = proceed
        }
    }

    /// 위치가 준비된 뒤 한 번만 현재 위치로 옮겼는가 — 앱을 켠 뒤 처음 한 번이다.
    @State private var didRecenterOnLocationReady = false

    /**
     위치 권한과 위치 서비스가 모두 갖춰지면 지도를 **기본 위치(서울시청)에서 현재 위치로** 한 번
     옮긴다.

     지도는 권한을 받기 **전에** 떠 있다 — 권한 안내 시트가 지도 위에 뜨기 때문이다. 그래서 허용한
     뒤에 옮겨 주는 경로가 없으면 앱을 다시 켤 때까지 기본 위치에 머문다. 이미 허용된 상태로 켰을
     때도 첫 등장에서 한 번 옮긴다(Android `CurrentLocationLayer.activate`가 켜지면서 `trackOnce`로
     하는 일과 같다).

     계속 따라가지는 않는다 — 한 번 옮기고 나면 사용자가 자유롭게 둘러볼 수 있어야 한다.
     */
    private func recenterOnceWhenLocationReady() {
        guard !didRecenterOnLocationReady else { return }
        guard permissionState.isGranted, permissionState.isLocationServicesEnabled else { return }
        didRecenterOnLocationReady = true
        mapState.recenterToCurrentLocation()
    }

    /**
     권한·위치 서비스가 **나중에** 켜졌을 때 **현위치 동 조회를 다시 걸게** 한다 — 토큰만 올리면
     탭 화면의 `.task(id: retryToken)`이 다시 돈다([HomeMapOverlayScreen]).

     ## 없으면 세션 내내 복구가 안 된다
     조회는 `RunvealCurrentLocation.fetch()`로 위치를 먼저 받는데, 권한이 **`.notDetermined`면
     즉시 nil**이다(그 함수는 권한을 요청하지도, 답을 기다리지도 않는다 — 요청은 여기
     [permissionState]가 주도한다). 홈이 뜨는 순간이 바로 그 상태라 조회가 **조용히 return**하고,
     그 return은 **실패 플래그를 세우지 않아** 서버 오류 배너도 "다시 시도" 버튼도 생기지 않는다.
     `.task(id:)`는 토큰이 바뀌어야 다시 도니까, **사용자가 그 뒤 허용해도 그 세션에서는 영영
     안 받는다**(앱을 다시 켜야 복구됐다 — 2026-12-03 실제로 그렇게 드러났다).

     **Android는 이 문제가 없다** — 화면이 뜰 때마다 `loadCurrentDong`을 불러서 허용 뒤 재진입·
     재구성에 자연히 복구된다. iOS는 `.task(id:)`가 토큰에 묶여 있어 그 자리를 이 한 줄이 맡는다.

     ## 증상이 이렇게 보였다
     현위치 동이 비고 **기록도 없으면**(`topCode`도 null) 지도 `mainCode`가 nil이 되어 **큰 라벨이
     통째로 사라진다** — 꼬리표만이 아니다. 패널에는 가운데 동 이름만 남는다. 그런데 **지도의 파란
     점은 멀쩡하다**(MapLibre가 자기 `CLLocationManager`로 띄운다) — "위치는 되는데 동은 빈다"는
     혼란이 거기서 나온다.

     ## 다른 두 길을 안 고른 이유
     - **`fetch()`가 `.notDetermined`를 기다리게 하는 길**: 권한 UI 주도권이 여기 있는데 그 함수도
       요청하면 **시스템 다이얼로그가 두 군데서** 뜰 수 있다.
     - **조용한 실패를 배너로 올리는 길**: 권한 없음은 **정상 상황**이라 서버 오류 배너 문구가
       어긋난다(권한 안내 배너가 따로 뜬다). 권한 전용 분기가 필요해 범위를 넘는다.
     */
    private func retryCurrentDongWhenLocationReady() {
        guard permissionState.isGranted, permissionState.isLocationServicesEnabled else { return }
        serverDataRetryToken += 1
    }

    /// 시트에서 허용·켜기를 마치면 다시 누르게 하지 않고 바로 잇는다.
    private func resumePendingRunIfReady() {
        guard let proceed = pendingRunStart else { return }
        guard permissionState.isGranted && permissionState.isLocationServicesEnabled else { return }
        pendingRunStart = nil
        proceed()
    }

    private var isLocationBannerNeeded: Bool {
        !permissionState.isGranted || !permissionState.isLocationServicesEnabled
    }

    /**
     지도 위에 **다른 흐름이 올라가 있는지** — 코스 만들기·추천 결과·코스 상세·러닝 기록·러닝 결과.

     그 동안 **홈 지도 UI는 하나도 보이지 않는다**(2026-12-02 사용자 지시): 가본 길(금색+글로우),
     동·시군구·시도 경계선, 탐험률 빛, 동 이름·퍼센트 라벨. 과거 적립과 그 화면의 주인공이 같은
     금색 계열이라 구분이 안 되고, 러닝 중 시안 범례도 `추천 코스 / 오늘 달린 길 / 새로 탐험한 길`
     셋뿐이다.

     **가본 길과 동 오버레이가 이 조건 하나를 같이 본다** — 전에는 가본 길이 홈 토글만, 동 오버레이가
     코스 흐름만 보고 있어서 한쪽만 새는 일이 생겼다(Android도 이번에 같은 모양으로 모았다).

     ⚠ **상태(`isRecordingOrPaused`)가 아니라 화면(라우트)으로 가린다.** 데이터 모델은 이미 러닝
     상태로 둘 다 비우는데(`HomeMapDataModel.startLiveRunLoop`·`visibleOverlay`), 그 상태는 **기록
     화면에 들어온 뒤에 켜진다** — 들어가서 아직 시작하지 않은 동안에는 과거 적립이 그대로 깔려
     있었다(사용자가 "러닝을 시작하면 지나갔던 길이 보인다"고 한 그 장면). 라우트는 화면이 올라오는
     순간 바뀌므로 그 틈이 없다.
     */
    private var isFlowOverMap: Bool { navigator.isOverlayFlowActive }

    /// 지도 위 흐름(코스 추천~상세, 러닝 기록, 러닝 결과)에 들어가 있을 때만 탭바를 완전히 숨긴다.
    private var showTabBar: Bool { !navigator.isOverlayFlowActive }

    private var tabItems: [RunvealTabItemSpec] {
        [
            RunvealTabItemSpec(icon: RunvealIcons.home, label: HomeStrings.tabHome),
            RunvealTabItemSpec(icon: RunvealIcons.course, label: HomeStrings.tabCourse),
            RunvealTabItemSpec(icon: RunvealIcons.record, label: HomeStrings.tabRecord),
            RunvealTabItemSpec(icon: RunvealIcons.my, label: HomeStrings.tabMy),
        ]
    }

    var body: some View {
        ZStack {
            RunvealMap(
                state: mapState,
                // 동·시군구·시도 경계는 홈 토글이 "동네 단위"일 때만 — 코스 추천 흐름에서는 그대로 숨긴다.
                overlay: mapData.visibleOverlay(
                    hideRegionOverlays: isFlowOverMap || mapState.homeMapScale == .road
                )
            )
            .ignoresSafeArea()
            // 누적 "가본 길"은 반대로 "길 단위"일 때만 — 둘 중 하나만 보이는 게 토글의 뜻이다.
            //
            // **지도 위 흐름에서는 아예 숨긴다**(2026-12-02 사용자 요청): 코스 만들기·추천 결과·코스
            // 상세·러닝 중. 과거 적립과 그 화면의 주인공(추천 코스 금색, "오늘 달린 길")이 **같은
            // 금색 계열**이라 구분이 안 되고, 러닝 중 시안 범례도 `추천 코스 / 오늘 달린 길 /
            // 새로 탐험한 길` 셋뿐이다(과거 적립 자리가 없다).
            //
            // **여기 한 자리에서 막는다.** 이 레이어를 올리는 건 셸뿐이고(`HomeMapDataModel`),
            // 지도 위 흐름 화면들은 셸이 사라지지 않은 채 그 위에 올라오므로 `.runvealMapLayers`의
            // 정리가 돌지 않는다 — 화면마다 따로 지우면 지도 위 화면이 하나 늘 때 또 샌다.
            // 조건은 위 오버레이와 **같은 [isFlowOverMap]** 이다(그쪽에 근거 적어 뒀다).
            //
            // 숨기는 방식은 **레이어를 내리는 게 아니라 소스를 비우는 것**이다
            // (`HomeMapDataModel.visibleLayers`) — 레이어를 오가며 추가·삭제하면 스타일이 흔들린다.
            //
            // 튜토리얼은 **영향을 받지 않는다** — `TutorialScreen`은 셸의 형제이고(`RunvealRootView`)
            // 자기 지도를 쓰며, 어느 무대도 `sourceVisitedRoad`를 올리지 않는다.
            .runvealMapLayers(
                mapState,
                mapData.visibleLayers(hideVisitedRoad: mapState.homeMapScale == .dong || isFlowOverMap)
            )

            content

            // 토스트는 탭바 **위 8**에 온다(디자인시스템 `RunvealToast` 주석의 "하단 GNB 위 8").
            // 같은 스택에 쌓아서 탭바가 숨는 흐름에서는 자연히 그 자리만큼 내려오게 둔다.
            // 토스트가 없을 때는 스택을 아예 만들지 않는다 — 지도 위에 빈 레이어를 깔지 않으려고.
            if showTabBar || recoveredRunToast != nil {
                VStack(spacing: RunvealSpacing.space8) {
                    Spacer()
                    if let recoveredRunToast {
                        RunvealToast(message: recoveredRunToast)
                            .padding(.horizontal, RunvealLayout.marginScreen)
                    }
                    if showTabBar { bottomBar }
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        // 서버 데이터 배너도 같은 자리를 차지하므로 함께 본다 — 빠뜨리면 줌인 오버레이의
        // 하단 액션 줄이 배너와 겹친다(Android도 두 조건을 OR로 묶는다).
        .environment(\.runvealMapOverlayBottomInset,
                     (isLocationBannerNeeded || isServerDataMissing) ? Self.locationBannerExtraInset : 0)
        .requireLocationPermission(permissionState)
        .onAppear {
            mapData.start()
            recenterOnceWhenLocationReady()
        }
        // 오버레이 묶음이 오면 **한 번만** 지도를 맞춘다 — 탐험률과 동 경계가 거기 들어 있다.
        // 스플래시가 미리 만들어 두므로 보통 홈에 들어오는 순간 이미 있다.
        .onChange(of: mapData.overlay?.boundarySourceKey) { _, _ in focusInitiallyIfNeeded() }
        .onAppear { focusInitiallyIfNeeded() }
        .onDisappear { mapData.stop() }
        // 복구 알림은 앱이 켜질 때 올라오고(`RunvealRootView`) 소비될 때까지 홀더가 들고 있으므로,
        // 홈이 스플래시 뒤에 늦게 떠도 놓치지 않는다.
        .onAppear { observeRecoveredRun() }
        .onDisappear {
            recoveredRunSubscription?.cancel()
            recoveredRunSubscription = nil
        }
        // 토스트는 타이머를 모르는 순수 컴포넌트라 사라지는 건 여기서 재운다(다른 화면과 같은 규칙).
        .task(id: recoveredRunToast) {
            guard recoveredRunToast != nil else { return }
            try? await Task.sleep(for: Self.toastDuration)
            recoveredRunToast = nil
        }
        // "내 코스" 탭에서 코스를 바로 시작하면(탭 화면은 내비게이터를 직접 못 만진다) 여기서 받아
        // 기록 흐름으로 넘어간다 — 코스 자체는 `SelectedCourseHolder`에 이미 담겨 있다.
        .onChange(of: pendingCourseRun.requestId) { _, newValue in
            guard newValue > 0 else { return }
            navigator.replaceStack(with: .recording)
        }
        // 러닝 시작을 눌렀는데 위치가 준비 안 된 경우 — 무엇이 모자란지에 맞는 시트를 띄운다.
        // 권한을 먼저 보고, 권한이 있으면 위치 서비스를 본다(둘 중 하나만 꺼져도 좌표를 못 받는다).
        // 지도 위에 얹는다 — `.sheet`으로 띄우면 뒤 지도가 검게 보인다(`runvealBottomSheet` 참고).
        .runvealBottomSheet(
            isPresented: pendingRunStart != nil,
            onDismiss: { pendingRunStart = nil }
        ) {
            runStartLocationSheet
        }
        // 시트에서 허용·켜기를 마치고 돌아오면 미뤄 둔 러닝 시작을 잇고, 현위치 동 조회도 다시 건다.
        .onChange(of: permissionState.isGranted) { _, _ in
            recenterOnceWhenLocationReady()
            retryCurrentDongWhenLocationReady()
            resumePendingRunIfReady()
        }
        .onChange(of: permissionState.isLocationServicesEnabled) { _, _ in
            recenterOnceWhenLocationReady()
            retryCurrentDongWhenLocationReady()
            resumePendingRunIfReady()
        }
    }

    // MARK: - 탭/오버레이 콘텐츠

    @ViewBuilder
    private var content: some View {
        if let overlay = navigator.currentOverlay {
            overlayContent(overlay)
        } else {
            tabContent
        }
    }

    @ViewBuilder
    private var tabContent: some View {
        switch navigator.selectedTab {
        case .home:
            HomeMapOverlayScreen(
                mapState: mapState,
                // 코스 탐색은 위치 없이도 들어갈 수 있다 — 실제로 뛸 때만 위치가 필요하다.
                onCreateCourseClick: { navigator.push(.courseRecommend) },
                onRunStartClick: { requireLocationForRun { navigator.push(.recording) } },
                onDongLoadFailedChange: { isDongLoadFailed = $0 },
                retryToken: serverDataRetryToken
            )
        case .course:
            CourseScreen(
                onCreateCourseClick: { navigator.push(.courseRecommend) },
                onCourseClick: { course in navigator.push(.savedCourseDetail(courseId: course.id)) }
            )
        case .record:
            RecordScreen(
                onRecordClick: { trackId in navigator.push(.recordDetail(trackId: trackId)) },
                // 기록이 없을 때의 "러닝 시작하기" — 홈 탭으로 옮기고 지도를 줌인 뷰까지 확대한다.
                // 줌인이라야 러닝 시작 버튼이 있는 오버레이가 뜬다(Android와 같은 흐름).
                onStartRunningClick: {
                    navigator.select(tab: .home)
                    mapState.recenterToCurrentLocation(zoom: RunvealMapConfig.homeZoomIn)
                }
            )
        case .my:
            MyScreen(
                permissionState: permissionState,
                onTermsItemClick: { item in navigator.push(.termsDetail(item: item)) },
                onReplayTutorial: onReplayTutorial
            )
        }
    }

    @ViewBuilder
    private func overlayContent(_ overlay: RunvealHomeOverlayRoute) -> some View {
        switch overlay {
        case .courseRecommend:
            CourseCreateScreen(
                mapState: mapState,
                onBack: { navigator.pop() },
                onNavigateToResult: { navigator.push(.courseRecommendResult) }
            )
        case .courseRecommendResult:
            CourseRecommendResultScreen(
                mapState: mapState,
                onClose: { navigator.pop() },
                onCourseClick: { routeId in navigator.push(.courseDetail(routeId: routeId)) }
            )
        case .courseDetail(let routeId):
            CourseDetailScreen(
                mapState: mapState,
                source: .recommended(id: routeId),
                onBack: { navigator.pop() },
                // 코스 추천 흐름 스택을 전부 지우고 들어간다 — 안 지우면 러닝 종료 후 뒤로가기/닫기로
                // 홈이 아니라 코스 추천 화면으로 돌아간다.
                // 코스 상세에서 "이 코스로 러닝 시작" — 여기서부터 위치가 필요하다.
                onStartRunning: { requireLocationForRun { navigator.replaceStack(with: .recording) } }
            )
        case .savedCourseDetail(let courseId):
            CourseDetailScreen(
                mapState: mapState,
                source: .saved(id: courseId),
                onBack: { navigator.pop() },
                // 상세를 먼저 떼어낸다 — 러닝이 끝나고 돌아올 자리는 "내 코스" 목록이다.
                onStartRunning: {
                    requireLocationForRun {
                        navigator.pop()
                        navigator.push(.recording)
                    }
                }
            )
        case .recording:
            RecordingScreen(
                mapState: mapState,
                // 기록 화면을 스택에서 빼야 결과에서 닫으면 홈이 된다.
                onFinished: { navigator.replaceStack(with: .result) },
                // 저장하지 않은 러닝은 결과 화면이 없으니 홈 지도로 되돌리기만 한다. 왜 안 남았는지는
                // 바로 앞의 종료 다이얼로그("러닝 기록이 너무 짧아요")가 이미 알려 줘서, 돌아온 뒤에
                // 토스트로 한 번 더 말하지 않는다(Android도 같다).
                onDiscarded: { navigator.popToTab() }
            )
        case .result:
            // **상세를 결과 위에 쌓는다**(같은 오버레이 경로). 그래서 상세의 뒤로가기(`pop()`)가
            // 결과로 돌아오고, 결과의 X(`popToTab()`)가 흐름 전체를 닫는다 — 결과에만 있는
            // "이미지 저장"에 다시 닿을 수 있어야 해서 결과를 치우지 않는다.
            ResultScreen(
                onClose: { navigator.popToTab() },
                onDetailClick: { navigator.push(.recordDetail(trackId: $0)) }
            )
        case .recordDetail(let trackId):
            RecordDetailScreen(trackId: trackId, onBack: { navigator.pop() })
        case .termsDetail(let item):
            TermsDetailScreen(item: item, onBack: { navigator.pop() })
        }
    }

    // MARK: - 하단 패널/탭바

    /// 하단 패널 — **줌과 무관하게 줌인 모양 하나로 통일했다**(v2).
    ///
    /// 예전에는 줌아웃일 때 요약 카드가 들어간 패널 전체를 띄웠지만, 이제 그 분기는 없다. 남는 건
    /// 위치 배너가 있느냐뿐이다 — 있으면 배너를 탭바 위에 얹고, 없으면 탭바만 홀로 띄운다.
    @ViewBuilder
    private var bottomBar: some View {
        let banner = locationOffBanner

        if navigator.selectedTab == .home && banner != nil {
            // 홈 탭 · 위치 꺼짐: 배너만 탭바 위에 얹는다.
            RunvealHomeBottomPanel(banner: banner) {
                tabBar(container: .embedded)
            }
            .padding(.horizontal, Self.panelSideMargin)
            .padding(.top, RunvealSpacing.space8)
            .padding(.bottom, RunvealSpacing.space8 - Self.panelInnerInset)
        } else {
            // 그 외(위치 정상, 다른 탭): 탭바만 홀로 띄운다.
            //
            // **좌우는 화면 마진 16 그대로다 — `panelInnerInset`을 더하지 않는다.**
            // 예전에는 패널 바깥 여백이 16(시안은 10)이라 그 안의 탭바가 22에 섰고, 단독 탭바도
            // 거기 맞추느라 22였다. 패널을 시안값 10으로 되돌린 지금은 양쪽 모두 16이다
            // ([panelSideMargin]) — 배너가 떴다 사라져도 탭바가 움직이지 않는다.
            tabBar(container: .floating)
                .padding(.horizontal, RunvealLayout.marginScreen)
                // 위아래 여백을 `RunvealTabBarLayout`과 **같은 상수**로 준다 — 위에 무언가를 띄우는
                // 화면들이 그 값으로 간격을 계산한다.
                .padding(.vertical, RunvealTabBarLayout.verticalMargin)
        }
    }

    private func tabBar(container: RunvealTabBarContainer) -> some View {
        RunvealTabBar(
            items: tabItems,
            selectedIndex: navigator.selectedTab.rawValue,
            container: container
        ) { index in
            guard let tab = RunvealHomeTab(rawValue: index) else { return }
            // "홈"은 **이미 홈에 있어도** 보기 단위를 길 단위로 되돌리고 지도를 진입 위치로
            // 옮긴다 — 멀리 끌어 두거나 동네 단위로 바꿔 둔 채 홈을 다시 누르면 처음 모습으로
            // 돌아오는 게 이 버튼의 뜻이다.
            //
            // **순서가 중요하다**: 단위를 먼저 길 단위로 바꿔 줌 범위가 12.0~19.0이 된 뒤에 옮긴다.
            // 반대로 하면 동네 단위 상한(15.9)에 진입 줌 16이 잘린다.
            if tab == .home {
                mapState.resetHomeScaleToRoad()
                HomeCamera.moveToEntry(mapState)
            }
            navigator.select(tab: tab)
        }
    }

    @ViewBuilder
    private var runStartLocationSheet: some View {
        if permissionState.isPermanentlyDenied {
            RunvealLocationPermissionSettingsSheet(
                onSettingsClick: { permissionState.openSettings() },
                onCloseClick: { pendingRunStart = nil }
            )
        } else if !permissionState.isGranted {
            RunvealLocationPermissionSheet(
                onAllowClick: { permissionState.request() },
                onLaterClick: { pendingRunStart = nil }
            )
        } else {
            RunvealLocationServicesSheet(
                onSettingsClick: { permissionState.requestEnableLocationServices() },
                onCloseClick: { pendingRunStart = nil }
            )
        }
    }

    /**
     줌아웃 하단 요약 카드 — 지도 가운데 동의 이름·탐험률·꼬리표를 보여준다.

     `>`를 누르면 그 동을 가운데 두고 줌인한다(기록 탭 "러닝 시작하기"와 같은 배율). 아직 동을
     못 받았으면 아이콘을 그리지 않는다 — 눌러도 아무 일 없는 아이콘을 남기면 고장으로 보인다.
     */
    /**
     앱을 열고 처음 지도를 맞춘다.

      - 기록이 있으면 탐험률이 가장 높은 동으로 — 줌은 그대로 둬서 줌아웃 상태를 유지한다.
      - 기록이 없으면 현재 위치로.
      - 둘 다 없으면 아무것도 하지 않는다 — `recenterToCurrentLocation`은 위치를 못 받으면 조용히
        무시되므로 지도가 초기 좌표에 그대로 남는다.

     `recenterOnceWhenLocationReady`가 따로 현재 위치로 한 번 옮기지만, 기록이 있으면 이쪽이
     나중에 덮어쓴다 — 둘 다 "한 번만" 돌아서 서로 싸우지 않는다.
     */
    private func focusInitiallyIfNeeded() {
        guard !didInitialFocus else { return }
        didInitialFocus = true
        // 동 오버레이를 기다리지 않는다 — 진입 기준이 "내 동네"에서 **현재 위치**로 바뀌면서
        // 탐험률 집계가 필요 없어졌다.
        HomeCamera.moveToEntry(mapState)
    }

    /**
     복구 알림을 구독한다 — 받으면 토스트 문구로 바꾸고 **바로 홀더를 비운다.**

     1회성 값이라서다(`RecordingRecoveryHolder.consume`) — 비우지 않으면 홈에 다시 들어올 때마다
     같은 토스트가 뜬다. 비운 값(nil)이 이 콜백으로 되돌아오는데 아래 `guard`가 걸러낸다.
     */
    private func observeRecoveredRun() {
        guard recoveredRunSubscription == nil else { return }
        recoveredRunSubscription = RunvealFlowWatchers.shared.watchRecoveredRun { notice in
            guard let notice else { return }
            recoveredRunToast = HomeStrings.runRecoveredToast(
                RunFormat.kilometers(notice.distanceMeters, fractionDigits: 1)
            )
            RecordingRecoveryHolder.shared.consume()
        }
    }

    private var locationOffBanner: AnyView? {
        if !permissionState.isGranted {
            return AnyView(
                RunvealLocationOffBanner(
                    message: HomeStrings.locationPermissionOffBannerMessage,
                    actionLabel: HomeStrings.locationPermissionOffBannerAction
                ) {
                    // 거부가 굳어지면 시스템이 권한 다이얼로그를 더 띄워 주지 않는다 — 그대로
                    // request()를 부르면 아무 일도 안 일어난 것처럼 보인다. 그때는 설정으로 보낸다
                    // (마이페이지의 위치 권한 줄과 같은 처리).
                    if permissionState.isPermanentlyDenied {
                        permissionState.openSettings()
                    } else {
                        permissionState.request()
                    }
                }
            )
        }
        if !permissionState.isLocationServicesEnabled {
            return AnyView(
                RunvealLocationOffBanner(
                    message: HomeStrings.locationServicesOffBannerMessage,
                    actionLabel: HomeStrings.locationServicesOffBannerAction
                ) {
                    permissionState.requestEnableLocationServices()
                }
            )
        }
        // 위치 안내를 먼저 띄운다 — 위치를 못 받으면 동 조회를 아예 건너뛰므로, 위치가 꺼진
        // 상태에서 "데이터를 받지 못했어요"를 먼저 보여 주면 엉뚱한 안내가 된다(Android와 같은 순서).
        if isServerDataMissing {
            return AnyView(
                RunvealLocationOffBanner(
                    message: serverDataErrorMessage,
                    actionLabel: HomeStrings.serverDataErrorBannerAction,
                    icon: RunvealIcons.alert,
                    iconTint: RunvealTheme.colors.status.error,
                    onActionClick: retryServerData
                )
            )
        }
        return nil
    }

    /// 서버에서 지도 데이터를 못 받은 상태. 둘 중 하나라도 실패면 참이다 — 동 이름(`/dong`)과
    /// 동 경계·탐험률(`/meta` + 지도 파일).
    ///
    /// 오버레이 묶음이 아직 nil인 건 **만들고 있는 중**이라 실패로 보지 않는다.
    private var isServerDataMissing: Bool {
        isDongLoadFailed || mapData.overlay?.isServerDataMissing == true
    }

    /// 둘 중 뭘 못 받았는지에 따라 문구가 다르다 — 동 이름만 실패했으면 지도는 제대로 보이는데
    /// "지도 데이터를 못 받았다"는 틀린 안내가 된다.
    private var serverDataErrorMessage: String {
        if isRetryingServerData { return HomeStrings.serverDataErrorBannerMessageRetrying }
        if mapData.overlay?.isServerDataMissing == true { return HomeStrings.serverDataErrorBannerMessageMap }
        return HomeStrings.serverDataErrorBannerMessageDong
    }

    /// 동 조회와 지도 데이터를 다시 받는다. 받는 동안에는 문구를 "다시 받고 있어요"로 바꿔서
    /// 누른 게 먹었다는 걸 알린다.
    private func retryServerData() {
        guard !isRetryingServerData else { return }
        isRetryingServerData = true
        // 동 조회는 탭 화면(HomeMapOverlayScreen)이 하므로 trigger만 올린다.
        serverDataRetryToken += 1
        Task {
            // 지금 묶음이 반영하고 있던 기록을 그대로 유지한다 — 다른 값을 넣으면 지도 레이어가
            // 묶음을 "낡은 것"으로 보고 또 한 번 다시 만든다.
            await mapData.refreshOverlayFromServer()
            isRetryingServerData = false
        }
    }
}
