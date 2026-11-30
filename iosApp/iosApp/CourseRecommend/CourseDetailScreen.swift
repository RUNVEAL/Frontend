import SharedLogic
import SwiftUI

/// B2 — 추천 코스 결과에서 카드를 눌러 들어가는 코스 상세. 지도(Map Shell)는 그대로 보이고 이 위에
/// 뒤로가기와 바텀시트만 얹는다 — 배경을 깔지 않는다. 코스는 [source]가 정한 곳에서 읽어 온다.
/// Android `CourseDetailScreen`에 해당한다.
struct CourseDetailScreen: View {
    @ObservedObject var mapState: RunvealMapState
    /// 추천 결과에서 왔는지, "내 코스"에서 왔는지 — 읽어 오는 곳이 달라진다.
    let source: CourseDetailSource
    let onBack: () -> Void
    let onStartRunning: () -> Void

    @StateObject private var viewModel = CourseDetailViewModel()
    @State private var dotMarkersOwner = UUID()
    /// 손잡이를 끌기 **전**, 내용 크기대로 잡힌 시트 높이. 처음엔 아직 못 재서 0 — 측정되면 한 번 더
    /// 맞춘다. 두 곳에 쓴다: 손잡이 드래그의 **하한**, 그리고 지도 카메라 포커싱의 **아래 여백**.
    ///
    /// 카메라에 현재 높이가 아니라 이 값을 쓰는 게 중요하다 — 끌 때마다 경로가 다시 맞춰지면
    /// 출렁이고, 최대 높이에서는 보이는 지도가 24pt 띠뿐이라 다시 맞출 의미도 없다.
    @State private var baseSheetHeight: CGFloat = 0

    /**
     손잡이로 정해진 높이. **nil이면 기본**(내용 크기대로)이다 — 고정 높이를 아예 안 걸어서 끌기 전
     상태가 예전과 똑같이 유지된다.

     **이 값(과 [contentOffset]·[maxContentOffset])으로 뷰 트리를 `if`로 가르지 마라.** SwiftUI의 `if`는
     뷰 **아이덴티티**를 가르므로, 드래그 중에 조건이 뒤집히면 그 서브트리가 교체되고 **제스처를 들고
     있던 뷰가 사라져 드래그가 취소된다** — "첫 드래그만 몇 px 움직이고 죽는" 증상이 그것이다(Android가
     `if (contentFillsHeight)` 분기로 실제로 겪었다).

     그래서 여기서는 **모디파이어 값으로만** 쓴다: `.frame(minHeight:maxHeight:)`, `.offset(y:)`,
     `RouteStepsSection`의 `.frame(maxHeight: 조건 ? .infinity : 기본)`. 삼항은 **인자 값**이라 안전하고,
     모디파이어가 조건부로 **붙거나 떨어지지도** 않아서 체인 모양이 늘 같다.
     */
    @State private var resizedSheetHeight: CGFloat?

    /// 드래그가 시작된 시점의 높이. 제스처는 **누적** 이동량을 주므로 기준점이 필요하다.
    @State private var dragStartHeight: CGFloat?

    /// "경로 정보" 목록이 얼마나 내려가 있는지(pt). **0이 맨 위**다.
    ///
    /// 네이티브 스크롤을 쓰지 않고 이 값으로 직접 돌린다 — 본문 드래그 하나가 시트 높이와 스크롤을
    /// **순서대로** 소비해야 하는데, `ScrollView`가 같은 터치를 가져가면 그 순서를 만들 수 없다.
    /// 자세한 이유는 [bodyDragGesture].
    @State private var contentOffset: CGFloat = 0

    /// 드래그가 시작된 시점의 [contentOffset].
    @State private var dragStartContentOffset: CGFloat?

    /// 더 내릴 수 있는 최대량 — 목록이 재서 올려 준다(자연 높이 − 보이는 높이). 드래그를 여기서 자른다.
    @State private var maxContentOffset: CGFloat = 0

    private var ready: CourseDetailReady? {
        guard case .ready(let ready) = viewModel.state else { return nil }
        return ready
    }

    var body: some View {
        ZStack(alignment: .top) {
            RunvealTopAppBar(leading: .back, style: .map, onLeadingClick: onBack)
                .frame(maxWidth: .infinity)

            switch viewModel.state {
            case .loading:
                ProgressView()
                    .tint(RunvealTheme.colors.accent.default)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            case .notFound:
                Text(CourseRecommendStrings.detailNotFound)
                    .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                    .foregroundStyle(RunvealTheme.colors.text.secondary)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            case .ready(let ready):
                VStack {
                    Spacer()
                    detailSheet(ready: ready)
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .runvealMapLayers(mapState, routeLayers)
        .runvealMapDotMarkers(mapState, courseMarkers, owner: dotMarkersOwner)
        .task { viewModel.onIntent(.load(source: source)) }
        .onChange(of: baseSheetHeight) { _, _ in focusCourse() }
        // 시트가 커지면 보이는 높이가 늘어 더 내릴 수 있는 양이 줄어든다 — 그만큼 오프셋을 당겨
        // 목록 끝 아래로 빈칸이 보이지 않게 한다. 기본 높이로 줄어들 때는 최대량이 커지므로 그대로다.
        .onChange(of: maxContentOffset) { _, maxOffset in
            contentOffset = min(contentOffset, max(maxOffset, 0))
        }
        .onChange(of: ready?.path.count) { _, _ in focusCourse() }
    }

    // MARK: - 지도

    private var routeLayers: [String: String] {
        guard let ready, ready.path.count >= 2 else { return [:] }
        let route = IosRecommendedRoute(id: source.id, points: ready.path, selected: true)
        return [
            RunvealMapConfig.sourceCourseDetailRoute: IosRouteGeoJson.shared.recommendedRoutes(routes: [route])
        ]
    }

    private var courseMarkers: [MapPin] {
        guard let ready, ready.path.count >= 2 else { return [] }
        var markers: [MapPin] = []
        if let start = ready.path.first {
            markers.append(MapPin(location: start, type: .start))
        }
        if !ready.isLoop, let end = ready.path.last {
            markers.append(MapPin(location: end, type: .end))
        }
        return markers
    }

    private func focusCourse() {
        guard let ready, ready.path.count >= 2 else { return }
        // 바텀시트가 덮는 만큼 아래를 더 비운다 — 기본 여백은 그대로 두고 시트 높이만 더한다.
        mapState.focusOnBounds(
            points: ready.path,
            bottomPadding: RunvealMapState.boundsFocusPadding + baseSheetHeight
        )
    }

    // MARK: - 바텀시트

    private func detailSheet(ready: CourseDetailReady) -> some View {
        GeometryReader { geometry in
            // **기본 높이의 상한.** 시트가 화면을 다 덮지 않게 85%로 묶는다. 이 아래에서 시트는 내용
            // 크기대로 잡히고, "경로 정보" 목록만 그 안에서 스크롤한다 — 통계·그래프는 항상 고정으로
            // 보이고, 경유지가 많아져도 버튼이 밀려서 찌그러지지 않는다.
            let baseCap = geometry.size.height * 0.85
            // "경로 정보" 목록을 뺀 나머지(손잡이·헤더·통계·그래프·버튼과 그 사이 여백)의 대략적인
            // 높이. **기본 높이에서만 쓰인다** — 늘린 뒤에는 목록이 남는 높이를 그대로 흡수하므로
            // 이 역산이 쓰이지 않는다. 기본 높이를 예전과 같게 유지하려고 남긴 값이다
            // (사양의 "하한 = 지금 높이").
            let otherContentEstimate: CGFloat = 360
            let baseMaxListHeight = min(max(baseCap - otherContentEstimate, 80), 280)
            // **손잡이로 끌어 올릴 수 있는 상한 — 앱바 아래까지다.**
            //
            // 앱바 높이(`sizeTopAppBar` = 56)만큼 남긴다. 예전에는 24만 남겨서 **뒤로가기 버튼을
            // 덮었다.** 이 화면의 뒤로가기는 지도 위에 뜨는 둥근 버튼(`RunvealIconButton(size: .m)`,
            // 44)이고 56 바에 가운데 놓이므로 바 안에서 y 6~50을 차지한다 — **바 아래(56)로 내리면
            // 버튼 전체가 6pt 여유로 비껴난다.** 버튼 아래변(50)에 딱 맞추지 않는 이유는 둘이다:
            // 시트 윗변이 버튼 테두리에 닿아 답답하고, 그 버튼은 **보이는 원**이라 경계가 겹치면
            // 눌리는 자리까지 가린다.
            //
            // 토큰에서 가져오므로 앱바 높이가 바뀌면 상한도 따라간다 — 숫자를 박지 않는다.
            //
            // `safeAreaInsets`는 **아직 적용되지 않은** 인셋을 알려준다 — 이 화면이 세이프에어리어
            // 안쪽에 놓였으면 `top`이 0이고, 바깥이면 그만큼 들어 있다. 그래서 이 식 하나가 두 경우
            // 모두 맞는다. 어느 쪽인지는 기기에서만 알 수 있는 값이라, **재지 않아도 되는 식**으로
            // 쓴다(추측으로 한쪽을 고르지 않는다).
            let maxSheetHeight = max(
                geometry.size.height - geometry.safeAreaInsets.top - RunvealLayout.sizeTopAppBar,
                0
            )

            VStack {
                Spacer()
                RunvealBottomSheet(
                    header: {
                        // 저장된 코스는 저장해 둔 이름을 그대로 쓴다 — "코스 {이름}"으로 조합하면
                        // "코스 코스 A"가 된다.
                        Text(ready.savedCourseName ?? CourseRecommendStrings.courseName(ready.courseLabel))
                            .runvealTextStyle(RunvealTheme.typography.heading2)
                            .foregroundStyle(RunvealTheme.colors.text.primary)
                            // 제목도 드래그 범위다 — 사용자 요구가 "손잡이를 포함한 제목·통계·그래프·
                            // 경로 정보 **어디를 끌어도**"다. 제목은 `content:`가 아니라 `header:`
                            // 클로저라 본문에 건 제스처가 닿지 않아 따로 걸어 준다.
                            //
                            // 글자 폭이 아니라 **줄 전체**가 잡혀야 해서 먼저 가로를 늘린다 — 안 늘리면
                            // 짧은 제목 오른쪽 빈 곳을 끌 때 반응이 없다.
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .contentShape(Rectangle())
                            .gesture(bodyDragGesture(maxSheetHeight: maxSheetHeight))
                    },
                    content: {
                        VStack(alignment: .leading, spacing: RunvealSpacing.space16) {
                            StatsRow(state: ready)
                            ElevationChart(points: ready.elevationProfile)
                            RouteStepsSection(
                                steps: ready.routeSteps,
                                baseMaxHeight: baseMaxListHeight,
                                fillsAvailableHeight: resizedSheetHeight != nil,
                                contentOffset: contentOffset,
                                maxContentOffset: $maxContentOffset
                            )
                        }
                        // 본문 전체가 드래그 영역이다 — 통계·그래프·빈 여백까지. footer(버튼)는 이
                        // 클로저 밖이라 탭이 그대로 버튼에 간다.
                        .contentShape(Rectangle())
                        .gesture(bodyDragGesture(maxSheetHeight: maxSheetHeight))
                    },
                    footer: {
                        RunvealButtonGroup {
                            RunvealButtonGroupSecondaryPrimary(
                                secondaryLabel: ready.isSaved
                                    ? CourseRecommendStrings.savedLabel
                                    : CourseRecommendStrings.saveAction,
                                onSecondaryClick: { viewModel.onIntent(.saveCourse) },
                                primaryLabel: CourseRecommendStrings.startRunningAction,
                                onPrimaryClick: {
                                    // 코스 경로를 기록 화면에 넘기기만 한다.
                                    RunvealAnalyticsLogger.logCourseStart(fromRecommend: true)
                                    // 로컬에 행이 있는 코스일 때만 id를 같이 넘긴다 — 저장 전
                                    // 추천 코스는 "달림"을 적을 데가 없다. 이 화면에서 방금
                                    // 저장했다면 그 id가 들어 있다.
                                    SelectedCourseHolder.shared.publish(
                                        path: ready.path,
                                        isLoop: ready.isLoop,
                                        courseId: ready.savedCourseId
                                    )
                                    onStartRunning()
                                }
                            )
                        }
                    }
                )
                // 끌기 전(`nil`)에는 **예전과 같은 유연 프레임**이다 — 최소값만 nil로 더 넘길 뿐 같은
                // 오버로드라 레이아웃이 달라지지 않는다. 끌면 최소·최대가 같아져 그 높이로 고정된다.
                .frame(minHeight: resizedSheetHeight, maxHeight: resizedSheetHeight ?? baseCap)
                // 손잡이 줄을 덮는 드래그 띠. **오버레이라 레이아웃을 바꾸지 않는다** — 시트 높이도
                // 손잡이 모양도 그대로다. 프레임을 정한 **뒤에** 얹어서 띠가 시트 위쪽 끝에 붙는다.
                .overlay(alignment: .top) { handleDragStrip(maxSheetHeight: maxSheetHeight) }
                .background(
                    GeometryReader { sheetGeometry in
                        Color.clear
                            .onAppear { recordBaseHeight(sheetGeometry.size.height) }
                            .onChange(of: sheetGeometry.size.height) { _, height in
                                recordBaseHeight(height)
                            }
                    }
                )
            }
        }
    }

    /// 시트 위쪽 끝에서 [handleDragStripHeight]만큼을 덮는 **투명 드래그 띠** — 가로는 시트 전체다.
    ///
    /// 디자인시스템 컴포넌트에 제스처를 넣지 않고 화면이 얹는다. 그래서 ⓐ 다른 시트 5곳은 **파일조차
    /// 바뀌지 않고**, ⓑ 하단 투명 구간 버그가 걸린 그 구조(`GeometryReader`·`.background`·`clipShape`)를
    /// 건드릴 일이 없고, ⓒ 오버레이는 크기에 영향을 주지 않으니 **시트가 한 픽셀도 높아지지 않는다**.
    ///
    /// 막대(36x4)만 조준해야 했던 걸 **손잡이 줄 전체**로 넓힌다 — 띠가 시트 위쪽 끝(0pt)에서 시작하므로
    /// 예전에 아무 반응이 없던 상단 12pt도 잡힌다. **위로는 넓히지 않는다**: 시트 밖은 지도이고, 거기까지
    /// 넓히려면 보류된 그 하단 구조를 건드려야 한다.
    private func handleDragStrip(maxSheetHeight: CGFloat) -> some View {
        Color.clear
            .frame(height: Self.handleDragStripHeight)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 1)
                    .onChanged { value in
                        dragSheet(translation: value.translation.height, maxSheetHeight: maxSheetHeight)
                    }
                    .onEnded { _ in snapSheet(maxSheetHeight: maxSheetHeight) }
            )
    }

    /// 드래그 띠의 높이 — 시트 위쪽 끝에서 **머리글 글자가 시작되기 전까지**다.
    ///
    /// 시트 안쪽 여백 12 + 막대 4 + 머리글 위 여백 20 = 36. 이 구간에는 누를 게 아무것도 없어서 띠가
    /// 덮어도 잃는 조작이 없다.
    private static let handleDragStripHeight: CGFloat = 36

    /**
     본문(손잡이 밖)을 끌 때 — **시트 높이와 스크롤을 한 제스처가 순서대로** 소비한다.

     ```
     위로:  남은 이동량 → 시트 높이(최대까지) → 넘치면 [contentOffset]
     아래로: [contentOffset](0까지) → 그 뒤 시트 높이(기본까지)
     ```

     **네이티브 스크롤을 쓰지 않는 이유**: `ScrollView`를 켜 두면 같은 터치를 가져가서, "시트가 다 커진
     **뒤에** 스크롤"이라는 순서를 만들 수 없다. 반대로 최대 높이에 닿는 순간 `scrollDisabled`를 풀어도
     **이미 시작된 터치는 넘겨받지 못한다** — 꺼져 있던 `UIScrollView`의 팬 레코그나이저는 `touchesBegan`
     에 참여하지 않았고, 도중에 켜도 그 시퀀스를 소급해서 받지 않는다. 그러면 사용자가 손을 한 번 떼야
     스크롤이 시작된다. 그래서 **스크롤을 끈 채로 우리가 직접 돌린다** — 한 제스처·한 핸들러라 전환
     지점에 경계가 없다.

     **대가는 관성(플링)이 없다는 것**이다. 끌면 따라오고 떼면 멈춘다. 되살리려면 최대 높이에서만
     네이티브 스크롤을 켜고 러버밴드(음수 오프셋)를 시트 축소로 매핑하는 방식이 있는데, 기기에서만
     드러나는 경계가 여러 개 생겨서 **이 단계에서는 택하지 않았다**(사용자 결정).

     손잡이 띠([handleDragStrip])는 이것과 **무관하게** 스크롤 위치와 상관없이 바로 시트를 움직인다.
     */
    private func bodyDragGesture(maxSheetHeight: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 1)
            .onChanged { value in
                dragBody(translation: value.translation.height, maxSheetHeight: maxSheetHeight)
            }
            .onEnded { _ in snapSheet(maxSheetHeight: maxSheetHeight) }
    }

    /// [bodyDragGesture]의 상태 기계. `translation`은 **누적**값이고 위로 끌면 음수다.
    private func dragBody(translation: CGFloat, maxSheetHeight: CGFloat) {
        // 아직 기본 높이를 못 쟀으면 기준이 없다.
        guard baseSheetHeight > 0 else { return }
        if dragStartHeight == nil { dragStartHeight = resizedSheetHeight ?? baseSheetHeight }
        if dragStartContentOffset == nil { dragStartContentOffset = contentOffset }
        let startHeight = dragStartHeight ?? baseSheetHeight
        let startOffset = dragStartContentOffset ?? 0

        // 위로 끈 양(양수).
        let up = -translation
        if up >= 0 {
            // **시트가 먼저 커지고**, 최대에 닿아 남은 양이 스크롤로 넘어간다.
            let grow = min(up, max(maxSheetHeight - startHeight, 0))
            resizedSheetHeight = startHeight + grow
            contentOffset = min(startOffset + (up - grow), max(maxContentOffset, 0))
        } else {
            // **스크롤이 먼저 맨 위로** 돌아가고, 남은 양이 시트를 줄인다(기본 높이에서 멈춘다 —
            // 손잡이든 본문이든 드래그로는 닫히지 않는다).
            let down = -up
            let unscroll = min(down, startOffset)
            contentOffset = startOffset - unscroll
            resizedSheetHeight = max(startHeight - (down - unscroll), baseSheetHeight)
        }
    }

    /// 손잡이를 끄는 **동안** — 하한은 [baseSheetHeight], 상한은 [maxSheetHeight]. 그 사이는 자유롭게
    /// 따라온다(스냅은 놓을 때 한다).
    ///
    /// 하한이 기본 높이라 **손잡이로는 닫히지 않는다** — 닫기는 예전 경로 그대로다.
    private func dragSheet(translation: CGFloat, maxSheetHeight: CGFloat) {
        // 아직 기본 높이를 못 쟀거나 늘릴 여지가 없으면 아무것도 하지 않는다.
        guard baseSheetHeight > 0, maxSheetHeight > baseSheetHeight else { return }
        if dragStartHeight == nil { dragStartHeight = resizedSheetHeight ?? baseSheetHeight }
        let start = dragStartHeight ?? baseSheetHeight
        // 위로 끌면 `translation`이 음수다 — 빼면 높이가 커진다.
        resizedSheetHeight = min(max(start - translation, baseSheetHeight), maxSheetHeight)
    }

    /// 놓으면 **가까운 쪽**(기본 / 최대)으로 스냅한다.
    private func snapSheet(maxSheetHeight: CGFloat) {
        dragStartHeight = nil
        dragStartContentOffset = nil
        guard let current = resizedSheetHeight, maxSheetHeight > baseSheetHeight else { return }
        let goesToMax = (current - baseSheetHeight) > (maxSheetHeight - current)
        withAnimation(.easeOut(duration: 0.2)) {
            // 기본으로 돌아갈 때도 **nil이 아니라 측정해 둔 기본 높이**를 넣는다. 고정 높이끼리
            // 애니메이션해야 매끄럽고(유연 프레임으로 되돌리면 중간 프레임이 튄다), 그 값은 애초에
            // 내용 크기대로 잡혔던 높이라 보이는 결과가 기본 상태와 같다.
            resizedSheetHeight = goesToMax ? maxSheetHeight : baseSheetHeight
        }
    }

    /// 내용 크기대로 잡힌 높이만 [baseSheetHeight]에 기억한다.
    ///
    /// **한 번 끌면 다시 기억하지 않는다** — `resizedSheetHeight`가 그때부터 계속 값을 갖기 때문이다
    /// (기본으로 스냅할 때도 nil로 되돌리지 않는다). 따로 플래그를 둘 필요가 없고, 끌면서 바뀌는
    /// 높이가 기본값을 덮어써 카메라를 다시 맞추는 일도 없다. 내용은 한 번 받아 오면 안 바뀌므로
    /// 끌기 전에 확정된다.
    private func recordBaseHeight(_ height: CGFloat) {
        guard resizedSheetHeight == nil, height > 0 else { return }
        baseSheetHeight = height
    }
}

private struct StatsRow: View {
    let state: CourseDetailReady

    var body: some View {
        HStack(alignment: .top, spacing: RunvealSpacing.space16) {
            RunvealStat(
                value: state.distanceValue,
                label: RunvealDesignSystemStrings.courseCardStatDistance,
                unit: state.distanceUnit,
                type: .large
            )
            .frame(maxWidth: .infinity, alignment: .leading)
            RunvealStat(
                value: state.timeValue,
                label: RunvealDesignSystemStrings.courseCardStatTime,
                unit: state.timeUnit,
                type: .large
            )
            .frame(maxWidth: .infinity, alignment: .leading)
            RunvealStat(
                value: state.elevationValue,
                label: RunvealDesignSystemStrings.courseCardStatElevation,
                unit: state.elevationUnit,
                type: .large
            )
            .frame(maxWidth: .infinity, alignment: .leading)
            RunvealStat(
                value: state.newRoadValue,
                label: RunvealDesignSystemStrings.courseCardStatNewRoad,
                unit: state.newRoadUnit,
                type: .large,
                accent: true
            )
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(maxWidth: .infinity)
    }
}

private struct RouteStepsSection: View {
    let steps: [RouteStepUiModel]

    /// **기본 높이에서** 목록에 거는 상한. 시트가 내용 크기대로 잡히게 하는 값이다 — 상한이 유한해야
    /// 스크롤 뷰가 남는 높이를 다 먹지 않는다.
    let baseMaxHeight: CGFloat

    /// 시트 높이가 **고정된 상태**(손잡이로 정해진 상태)인지. 그때는 목록이 남는 높이를 **전부**
    /// 흡수한다 — Android의 `weight(1f)`와 같은 역할이다.
    ///
    /// 이렇게 두면 ⓐ 늘린 만큼이 목록에 그대로 가서 "안 보이던 경유지가 보인다"가 되고, ⓑ 버튼이
    /// 밀려서 찌그러지는 걸 **레이아웃이 구조적으로** 막는다(역산으로 막던 것). 기본 높이에서는
    /// 예전 상한이 그대로라 첫 인상이 바뀌지 않는다.
    let fillsAvailableHeight: Bool

    /// 화면이 정한 스크롤 양(pt) — 0이 맨 위다. 네이티브 스크롤 대신 이 값으로 내용을 밀어 올린다.
    let contentOffset: CGFloat

    /// 더 내릴 수 있는 최대량을 화면에 올려 준다 — **자연 높이 − 보이는 높이**. 화면이 드래그를 이
    /// 값에서 자른다. 둘 다 재야 나오는 값이라 여기서 계산해 올린다.
    @Binding var maxContentOffset: CGFloat

    /// 목록이 제약 없이 요구하는 높이(`ScrollView` 안이라 높이 제안이 무제한이다).
    @State private var naturalHeight: CGFloat = 0

    /// 목록에 실제로 주어진 높이.
    @State private var visibleHeight: CGFloat = 0

    var body: some View {
        VStack(alignment: .leading, spacing: RunvealSpacing.space8) {
            Text(CourseRecommendStrings.routeInfoTitle)
                .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                .foregroundStyle(RunvealTheme.colors.text.secondary)

            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(Array(steps.enumerated()), id: \.element.id) { index, step in
                        RunvealRouteStep(
                            place: step.place,
                            distance: step.distanceLabel,
                            type: step.type,
                            note: step.note,
                            showConnector: index != steps.count - 1
                        )
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .background { heightReader { naturalHeight = $0 } }
                // 네이티브 스크롤 대신 내용을 직접 밀어 올린다. `ScrollView`가 자기 프레임으로
                // 잘라 주므로 넘친 부분은 보이지 않는다.
                .offset(y: -contentOffset)
            }
            // **스크롤을 끈다.** 켜 두면 본문 드래그와 같은 터치를 다퉈 "시트가 커진 뒤에 스크롤"
            // 순서를 만들 수 없다 — `CourseDetailScreen.bodyDragGesture`에 이유를 적어 뒀다.
            .scrollDisabled(true)
            .frame(maxHeight: fillsAvailableHeight ? .infinity : baseMaxHeight)
            .background { heightReader { visibleHeight = $0 } }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onChange(of: naturalHeight) { _, _ in publishMaxContentOffset() }
        .onChange(of: visibleHeight) { _, _ in publishMaxContentOffset() }
    }

    private func publishMaxContentOffset() {
        maxContentOffset = max(naturalHeight - visibleHeight, 0)
    }

    /// 높이만 재서 알려주는 투명 뷰 — `.background`에 넣어 쓴다(레이아웃에 영향을 주지 않는다).
    private func heightReader(_ onChangeHeight: @escaping (CGFloat) -> Void) -> some View {
        GeometryReader { proxy in
            Color.clear
                .onAppear { onChangeHeight(proxy.size.height) }
                .onChange(of: proxy.size.height) { _, height in onChangeHeight(height) }
        }
    }
}
