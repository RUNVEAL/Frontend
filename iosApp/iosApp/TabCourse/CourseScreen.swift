import SharedLogic
import SwiftUI

enum TabCourseStrings {
    static let title = "내 코스"
    static func metaLabel(_ count: Int) -> String { "저장한 코스 \(count)개" }
    static let recommendBadge = "다음에 달려볼 코스"
    static let sectionTitle = "저장한 코스"
    // 정렬 기준 — 섹션 헤더 레이블과 정렬 메뉴 항목이 같은 문구를 쓴다(`CourseSortOption.label`).
    static let sortRecent = "최근 저장순"
    static let sortNewRoad = "새 길 많은 순"
    static let sortMostRun = "자주 달린 순"
    static let sortMenuLabel = "정렬 기준"
    static let emptyTitle = "아직 저장한 코스가 없어요"
    static let emptyDescription = "만든 코스를 저장하면\n여기서 바로 달릴 수 있어요"
    static let emptyAction = "코스 만들기"
    static let addCourse = "코스 추가"
    static let more = "더보기"
    static let startWithThisCourse = "이 코스로 러닝 시작"
    static let startNow = "바로 시작"
    static let moreRename = "이름 수정"
    static let moreExportGpx = "GPX 내보내기"
    static let moreDelete = "삭제"
    static let deleteDialogTitle = "코스를 삭제할까요?"
    static let deleteDialogDescription = "삭제하면 되돌릴 수 없어요"
    static let deleteDialogConfirm = "삭제"
    static let deleteDialogCancel = "취소"
    static let renameSheetTitle = "코스 이름 수정"
    static let renameInputLabel = "코스 이름"
    static let renameInputPlaceholder = "코스 이름을 입력하세요"
    static let renameCancel = "취소"
    static let renameConfirm = "저장"
    // 저장한 코스를 다 달렸을 때 — "다음에 달려볼 코스" 카드 자리에 새 코스를 권한다.
    static let allRunTitle = "저장한 코스를 모두 달렸어요"
    static let allRunDescription = "새로운 길로 코스를 만들어볼까요?"
    static let allRunAction = "코스 만들기"
    static let notReady = "아직 개발 중입니다"
}

/// "내 코스" 탭 — Android `CourseScreen` + `CourseListViewModel`에 해당한다.
///
/// 탭을 나갔다 들어올 때마다 다시 불러온다 — 그 사이 새로 저장한 코스가 반영돼야 한다.
struct CourseScreen: View {
    let onCreateCourseClick: () -> Void
    /// 줄 전체를 누르면 코스 상세로 — 값은 id만 넘기고 화면이 로컬 DB에서 다시 읽는다.
    /// 줄 오른쪽 아이콘은 그 코스로 **바로 시작**이라 화면 안에서 끝낸다([start]).
    let onCourseClick: (SavedCourseItem) -> Void

    @State private var courses: [SavedCourseItem] = []
    @State private var isLoading = true
    /// 더보기에서 고른 코스 — 이름 수정 시트/삭제 다이얼로그가 어떤 코스인지 들고 있는다.
    @State private var renameTarget: SavedCourseItem?
    @State private var deleteTarget: SavedCourseItem?
    @State private var isNotReadyToastVisible = false
    /// 떠 있는 더보기 메뉴 — 어느 코스의 어느 자리인지. nil이면 안 떠 있다.
    @State private var moreMenu: CourseMoreMenuTarget?
    /// 메뉴를 띄울 좌표 공간의 높이. 아래로 띄우면 탭바에 가리는지 재는 기준이다.
    @State private var menuSpaceHeight: CGFloat = 0
    /// 떠 있는 메뉴의 높이. 항목 수에 따라 달라져서 그릴 때 재 둔다.
    @State private var menuHeight: CGFloat = 0
    /// 목록 정렬 기준. **세션 안에서만** 산다 — 앱을 다시 켜면 기본값으로 돌아온다.
    @State private var sortOption: CourseSortOption = .recentlySaved
    /// 떠 있는 정렬 메뉴 — 섹션 헤더의 정렬 버튼이 차지한 자리. nil이면 안 떠 있다.
    @State private var sortMenu: CGRect?
    /// 떠 있는 정렬 메뉴의 높이 — 더보기 메뉴와 **따로** 잰다(둘이 한 값을 쓰면 서로 엉킨다).
    @State private var sortMenuHeight: CGFloat = 0

    /**
     "다음에 달려볼 코스" 카드에 띄울 코스 — **아직 안 달린** 코스 중 가장 최근에 저장한 것.

     [courses]가 이미 저장 최신순이라 앞에서부터 처음 걸리는 안 달린 코스가 그 코스다. 전부
     달렸으면 nil — 그때는 카드 자리에 새 코스를 만들라고 권하는 안내를 띄운다.

     **[sortedCourses]가 아니라 [courses]에서 고른다.** 사용자가 고른 정렬이 섞이면 "앞에서부터
     처음"이 더 이상 "가장 최근에 저장한"이 아니라서, 정렬만 바꿔도 추천 코스가 바뀐다.
     */
    private var featuredCourse: SavedCourseItem? { courses.first { !$0.hasRun } }

    /**
     목록에 그릴 순서 — [courses]에 고른 정렬([sortOption])을 적용한 것.

     **원본 [courses]는 저장 최신순 그대로 둔다.** 정렬은 **목록 표시용**이고, 추천 카드는 저장
     최신순을 전제로 고른다([featuredCourse]).
     */
    private var sortedCourses: [SavedCourseItem] { sortOption.sorted(courses) }

    /// 더보기 아이콘 자리를 재는 기준 좌표 공간 — 화면 루트에 이름을 붙여 둔다.
    private static let menuSpace = "course-more-menu"
    /// 아이콘과 메뉴 사이 간격. 아이콘을 가리지 않게 띄운다. **더보기(⋯) 메뉴 몫이다** — 정렬
    /// 메뉴는 [sortMenuGap]을 따로 쓴다.
    private static let menuGap: CGFloat = 4
    /**
     정렬 Row 아래 → 정렬 메뉴 top 간격. 사용자가 정한 **보이는 8pt**다.

     ```
      8   이 상수
    + 0   정렬 Row 아래 남는 몫 (없다)
    ─────
      8   보이는 간격
     ```
     남는 몫이 0인 이유: 메뉴는 `SavedCourseSectionHeader`의 정렬 **Button이 스스로 잰 자리**
     (`sortFrame`)의 `maxY`를 기준으로 뜬다. 헤더 Row가 아니라 그 Row 자체라 사이에 끼는 것이 없다.
     헤더가 `HStack(alignment: .bottom)` + `.frame(height: 24)`인데, 제목(`bodyLSemibold` 16/24)
     상자가 정확히 24라 Row 높이가 24로 정해지고 정렬 Row(20)는 `.bottom`으로 그 아래에 붙는다 —
     중앙 정렬이 아니므로 아래에 남는 여백이 없다.

     **Android도 상수 8이고 내역까지 같다** — 거기도 헤더 `Row`가 `Alignment.Bottom`이라 남는 몫이
     0이다(안쪽 정렬 Row의 `CenterVertically`는 라벨과 chevron을 서로 맞추는 용도라 바깥 간격에
     끼지 않는다). 양쪽 숫자가 같은 건 우연이 아니라 세로 정렬 방식이 같아서다.

     다만 **chevron 아이콘(16)을 기준으로 재면 10으로 보인다** — 아이콘이 20짜리 줄 안에서 세로
     중앙이라 아래로 2가 남는다. 기준은 아이콘이 아니라 **정렬 Row 상자**다.

     **[menuGap](더보기 4)과 일부러 다르다 — 하나로 합치지 마라.** 더보기는 ⋯ 아이콘을 가리지 않을
     만큼만 띄우는 4이고, 정렬은 시안이 정한 8이다. 둘이 `menuTop(anchor:height:gap:)`을 같이 쓰므로
     상수를 공유하게 되돌리면 더보기 메뉴가 같이 움직인다. Android도 같은 구조로 갈라 둔다
     (`CourseMoreMenu.kt`가 자기 파일에 `MENU_ANCHOR_GAP = 4.dp`를 따로 갖고 있다).
     */
    private static let sortMenuGap: CGFloat = 8
    /// 하단 플로팅 탭바가 덮는 높이 — 목록이 탭바를 피할 때 쓰는 값과 같다. 메뉴도 여기까지만 내려간다.
    /// 목록 아래 여백 — 탭바 위로 16을 띄운다(지금까지 쓰던 `sizeTabBar + 24`와 같은 값이다).
    private static let tabBarInset: CGFloat =
        RunvealTabBarLayout.contentBottomPadding(gap: RunvealSpacing.space16)

    /// 상단 히어로 크기(시안 `Graphic/My Course`). 기록 탭(`RecordScreen`)과 **같은 값**이다 —
    /// 같은 그래픽이 탭마다 다른 크기로 보이지 않게 맞췄다.
    private static let heroWidth: CGFloat = 480
    private static let heroHeight: CGFloat = 136

    var body: some View {
        let colors = RunvealTheme.colors
        ZStack(alignment: .top) {
            colors.bg.canvas.ignoresSafeArea()

            ScrollView {
                VStack(spacing: 0) {
                    RunvealTopAppBarLarge(
                        title: TabCourseStrings.title,
                        metaLabel: TabCourseStrings.metaLabel(courses.count)
                    ) {
                        CourseTopBarActionButton(onClick: onCreateCourseClick)
                    }

                    // 카드 조건과 목록 조건을 **나눈다** — 전부 달려서 띄울 코스가 없을 때도
                    // (featuredCourse == nil) 저장한 코스 목록 자체는 그대로 보여야 한다.
                    if !courses.isEmpty {
                        if let featured = featuredCourse {
                            CourseRecommendationCard(
                                badgeLabel: TabCourseStrings.recommendBadge,
                                course: featured,
                                menuSpace: Self.menuSpace,
                                onMoreTap: { anchor in
                                    sortMenu = nil
                                    moreMenu = CourseMoreMenuTarget(course: featured, anchor: anchor)
                                },
                                onStartClick: { start(course: featured) },
                                // 카드를 누르면 코스 상세로 — 목록 줄을 누른 것과 같은 자리로 간다.
                                onClick: { onCourseClick(featured) }
                            )
                            .padding(.horizontal, RunvealLayout.marginScreen)
                        } else {
                            // 저장한 코스를 다 달렸다 — 카드 자리에 새 코스를 만들라고 권한다.
                            // TODO: 전용 시안이 나오면 교체한다. 지금은 빈 상태 컴포넌트를 그대로 쓴다.
                            RunvealEmptyState(
                                title: TabCourseStrings.allRunTitle,
                                description: TabCourseStrings.allRunDescription,
                                actionLabel: TabCourseStrings.allRunAction,
                                onActionClick: onCreateCourseClick
                            )
                            .frame(maxWidth: .infinity)
                            .padding(.horizontal, RunvealLayout.marginScreen)
                        }

                        SavedCourseSectionHeader(
                            title: TabCourseStrings.sectionTitle,
                            sortLabel: sortOption.label,
                            menuSpace: Self.menuSpace,
                            onSortTap: { anchor in
                                // 두 메뉴가 같이 뜰 자리가 아니다 — 하나를 열면 다른 하나는 닫는다.
                                moreMenu = nil
                                sortMenu = anchor
                            }
                        )
                        .padding(.horizontal, RunvealLayout.marginScreen)
                        .padding(.top, RunvealSpacing.space24)

                        VStack(spacing: 0) {
                            ForEach(sortedCourses, id: \.id) { course in
                                SavedCourseListItem(
                                    course: course,
                                    menuSpace: Self.menuSpace,
                                    onMoreTap: { anchor in
                                        sortMenu = nil
                                        moreMenu = CourseMoreMenuTarget(course: course, anchor: anchor)
                                    },
                                    onClick: { onCourseClick(course) },
                                    onStartClick: { start(course: course) }
                                )
                            }
                        }
                        .padding(.horizontal, RunvealLayout.marginScreen)
                    }
                }
                .frame(maxWidth: .infinity)
                // 하단 플로팅 탭바에 가리지 않게 — 탭바 높이 + 위아래 여백만큼 띄운다.
                .padding(.bottom, Self.tabBarInset)
            }
            // **상단 배경 그래픽을 형제가 아니라 배경으로 깐다**(시안 `Graphic/My Course`, 480x136).
            // **상태바·앱바 뒤**까지 올라간다.
            //
            // **형제로 두면 화면이 깨진다.** `ZStack`은 가장 큰 자식에 맞춰 크기가 정해지므로, 390
            // 화면에 480짜리 형제를 넣으면 ZStack이 480 폭이 되고 그 안의 앱바·제목·목록·탭바가
            // 480 기준으로 배치된다 — 왼쪽이 잘리고 전체가 밀려 보인다(실제로 그렇게 깨졌다).
            // **배경은 레이아웃에 영향을 주지 않아** 그 문제가 없다.
            //
            // **같은 480 글로우를 `ResultScreen`이 이미 배경으로 깔고 있다** — 거기 주석에 같은
            // 증상("닫기 버튼이 사라지고 글자가 양옆으로 잘리던 원인")과 해법이 적혀 있다. 이 파일을
            // 먼저 고칠 때 그걸 못 보고 형제로 뒀다가 같은 함정에 걸렸다. **셋이 같은 수법을 쓴다.**
            //
            // Android는 `requiredSize`로 같은 일을 한다 — 부모 제약을 무시하면서 부모 크기에는
            // 영향을 주지 않는다. SwiftUI `.frame`에는 그 성질이 없어서 배경으로 돌린다.
            //
            // `RunvealImages`는 에셋 카탈로그가 아니라 **번들 PNG**를 그대로 읽어서(배율 메타데이터가
            // 없다) 크기는 쓰는 쪽이 정해야 한다 — 생성 파일 주석에도 그렇게 적혀 있다.
            .background(alignment: .top) {
                RunvealImages.myCourse
                    .resizable()
                    .frame(width: Self.heroWidth, height: Self.heroHeight)
                    .ignoresSafeArea(edges: .top)
                    .allowsHitTesting(false)
            }

            if courses.isEmpty && !isLoading {
                RunvealEmptyState(
                    title: TabCourseStrings.emptyTitle,
                    description: TabCourseStrings.emptyDescription,
                    actionLabel: TabCourseStrings.emptyAction,
                    onActionClick: onCreateCourseClick
                ) {
                    RunvealImages.emptyCourse
                        .resizable()
                        .scaledToFit()
                }
                .padding(.horizontal, RunvealLayout.marginScreen)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }

            if isNotReadyToastVisible {
                // 시안은 토스트를 **하단**에 둔다(`Overlay/Toast`: "하단 GNB(또는 하단 버튼) 위 8").
                // 그 8은 **탭바의 보이는 모서리에서 재는 빈 간격**이다 — 전에는 `sizeTabBar + 8`로
                // 적어서 탭바 컨테이너의 위쪽 여백 8 안에 들어가 **딱 붙어** 보였다(2026-12-01 수정).
                VStack {
                    Spacer()
                    RunvealToast(message: TabCourseStrings.notReady)
                        .padding(.horizontal, RunvealLayout.marginScreen)
                        .padding(.bottom, RunvealTabBarLayout.contentBottomPadding(gap: RunvealSpacing.space8))
                }
            }

            moreMenuOverlay
            sortMenuOverlay
        }
        // 더보기 아이콘이 자기 자리를 재는 기준 — 메뉴를 띄우는 자리와 같은 공간이어야 한다.
        .coordinateSpace(name: Self.menuSpace)
        // 그 공간이 얼마나 높은지도 같이 재 둔다 — 메뉴를 위로 뒤집을지 여기서 갈린다.
        .background(
            GeometryReader { geometry in
                Color.clear
                    .onAppear { menuSpaceHeight = geometry.size.height }
                    .onChange(of: geometry.size.height) { _, next in menuSpaceHeight = next }
            }
        )
        .task { await reload() }
        // 토스트 자체는 타이머를 모르는 순수 컴포넌트라 사라지는 건 여기서 재운다.
        .task(id: isNotReadyToastVisible) {
            guard isNotReadyToastVisible else { return }
            try? await Task.sleep(for: Self.toastDuration)
            isNotReadyToastVisible = false
        }
        // `SavedCourseItem`은 Kotlin에서 건너온 타입이라 Identifiable이 아니다 — 값을 따로 들고
        // 표시 여부만 Binding으로 만든다(홈 셸의 위치 안내 시트와 같은 방식).
        .sheet(isPresented: Binding(get: { renameTarget != nil },
                                    set: { if !$0 { renameTarget = nil } })) {
            if let course = renameTarget {
                CourseRenameSheet(
                    initialName: course.title,
                    onConfirm: { name in
                        renameTarget = nil
                        Task { await rename(course: course, to: name) }
                    },
                    onCancel: { renameTarget = nil }
                )
                .runvealSheetContent()
            }
        }
        .runvealDialog(
            isPresented: deleteTarget != nil,
            onDismiss: { deleteTarget = nil }
        ) {
            RunvealDialog(
                title: TabCourseStrings.deleteDialogTitle,
                confirmLabel: TabCourseStrings.deleteDialogConfirm,
                cancelLabel: TabCourseStrings.deleteDialogCancel,
                description: TabCourseStrings.deleteDialogDescription,
                // 되돌릴 수 없는 동작이라 확인 버튼을 빨갛게 둔다.
                type: .destructive,
                onConfirm: {
                    guard let course = deleteTarget else { return }
                    deleteTarget = nil
                    Task { await delete(course: course) }
                },
                onCancel: { deleteTarget = nil }
            )
        }
    }

    /// 토스트가 떠 있는 시간 — 디자인시스템 토스트 주석의 "3초"를 그대로 따른다.
    private static let toastDuration: Duration = .seconds(3)

    /// 더보기 메뉴 — **화면 루트에서** 그린다.
    ///
    /// 카드 안에서 그리면 `clipShape`에 잘리고 러닝 시작 버튼이 위를 덮는다. 여기서 그리면 둘 다
    /// 없어지고, 바깥을 눌러 닫는 것도 같이 붙는다(Android `DropdownMenu`와 같은 동작).
    ///
    /// 자리는 아이콘 **바로 아래**다 — 아이콘을 가리지 않아야 어느 줄의 메뉴인지 보인다. 다만
    /// 목록 끝 줄처럼 아래로 띄우면 하단 플로팅 탭바에 덮이는 자리에서는 위로 뒤집는다([menuTop]).
    @ViewBuilder
    private var moreMenuOverlay: some View {
        if let target = moreMenu {
            ZStack(alignment: .topLeading) {
                // 바깥 어디를 눌러도 닫힌다. 보이지는 않지만 터치는 받아야 해서 `contentShape`를 준다.
                //
                // **`ignoresSafeArea`를 주지 않는다.** 그러면 이 ZStack이 화면 밖까지 커져서
                // 기준점(top-leading)이 위로 밀리고, 아이콘 자리를 잰 좌표와 어긋난다.
                Color.clear
                    .contentShape(Rectangle())
                    .onTapGesture { moreMenu = nil }

                CourseMoreMenuContent(
                    onRenameClick: {
                        moreMenu = nil
                        renameTarget = target.course
                    },
                    // TODO: GPX 파일로 내보내기는 아직이다 — 그때까지는 "개발 중" 안내만 띄운다
                    //  (Android도 같은 상태다).
                    onExportGpxClick: {
                        moreMenu = nil
                        isNotReadyToastVisible = true
                    },
                    onDeleteClick: {
                        moreMenu = nil
                        deleteTarget = target.course
                    }
                )
                // 항목 수에 따라 높이가 달라져서 그릴 때 재 둔다 — 위로 뒤집을지 이 높이로 가린다.
                .background(
                    GeometryReader { geometry in
                        Color.clear
                            .onAppear { menuHeight = geometry.size.height }
                            .onChange(of: geometry.size.height) { _, next in menuHeight = next }
                    }
                )
                // 재기 전 한 프레임은 자리를 모른다 — 아래에 잠깐 떴다가 올라가는 게 보이지 않게 숨긴다.
                .opacity(menuHeight > 0 ? 1 : 0)
                // 오른쪽 끝을 아이콘에 맞춘다. 가로는 메뉴 폭만큼 되돌려야 오른쪽 정렬이 된다.
                .alignmentGuide(.leading) { dimension in -(target.anchor.maxX - dimension.width) }
                .alignmentGuide(.top) { _ in -menuTop(anchor: target.anchor, height: menuHeight, gap: Self.menuGap) }
            }
        }
    }

    /// 메뉴 위쪽 모서리가 놓일 자리(좌표 공간 기준). 더보기 메뉴와 정렬 메뉴가 같이 쓴다 —
    /// 메뉴마다 높이가 다르므로 [height]로 받는다.
    ///
    /// 기본은 누른 자리 **바로 아래**다. 거기로 내리면 하단 플로팅 탭바에 덮이는 줄 — 목록 끝 쪽 —
    /// 에서만 누른 자리 **위로** 뒤집는다(Android `MenuBelowAnchorPositionProvider`와 같은 규칙).
    /// - Parameter gap: 기준 자리 아래(또는 위)로 띄울 간격 — 더보기는 [menuGap], 정렬은 [sortMenuGap].
    private func menuTop(anchor: CGRect, height: CGFloat, gap: CGFloat) -> CGFloat {
        let below = anchor.maxY + gap
        // 아직 못 잰 동안은 기본 자리 — 어차피 높이가 0이면 메뉴를 숨겨 둔다.
        guard height > 0, menuSpaceHeight > 0 else { return below }
        guard below + height > menuSpaceHeight - Self.tabBarInset else { return below }
        let above = anchor.minY - gap - height
        // 위로도 자리가 모자라면(화면이 아주 짧은 경우) 아래 그대로 둔다 — 잘려 나가는 것보단 낫다.
        return above >= 0 ? above : below
    }

    /// 정렬 선택 메뉴 — 더보기 메뉴와 **같은 수법**으로 화면 루트에서 그린다. 섹션 헤더 안에서
    /// 그리면 스크롤 콘텐츠에 얹혀 잘리고, 아래 목록 줄이 메뉴 위를 덮는다.
    ///
    /// 자리는 헤더의 정렬 버튼 바로 아래, 오른쪽 끝을 버튼에 맞춘다([moreMenuOverlay]와 같다).
    @ViewBuilder
    private var sortMenuOverlay: some View {
        if let anchor = sortMenu {
            ZStack(alignment: .topLeading) {
                // 바깥 어디를 눌러도 닫힌다. `ignoresSafeArea`를 주지 않는 이유는 더보기 메뉴와 같다 —
                // 주면 이 ZStack이 화면 밖까지 커져서 기준점이 밀리고 잰 좌표와 어긋난다.
                Color.clear
                    .contentShape(Rectangle())
                    .onTapGesture { sortMenu = nil }

                CourseSortMenuContent(
                    selected: sortOption,
                    onSelect: { option in
                        sortMenu = nil
                        sortOption = option
                    }
                )
                .background(
                    GeometryReader { geometry in
                        Color.clear
                            .onAppear { sortMenuHeight = geometry.size.height }
                            .onChange(of: geometry.size.height) { _, next in sortMenuHeight = next }
                    }
                )
                // 재기 전 한 프레임은 자리를 모른다 — 엉뚱한 데 떴다 옮겨가는 게 보이지 않게 숨긴다.
                .opacity(sortMenuHeight > 0 ? 1 : 0)
                .alignmentGuide(.leading) { dimension in -(anchor.maxX - dimension.width) }
                .alignmentGuide(.top) { _ in -menuTop(anchor: anchor, height: sortMenuHeight, gap: Self.sortMenuGap) }
            }
        }
    }

    private func reload() async {
        let loaded = await Task.detached(priority: .userInitiated) {
            IosCourseList.shared.load()
        }.value
        // **목록을 화면에 올리기 전에** 비운다 — 뒤에 하면 카드가 옛 그림을 한 프레임 띄운다.
        // 적립이 그대로면 아무 일도 하지 않으므로 목록을 읽을 때마다 불러도 된다.
        CourseSnapshotRenderer.shared.invalidateCourseThumbnailsIfCoverageChanged(
            revision: loaded.coverageRevision,
            ownerIds: loaded.items.map(\.id)
        )
        courses = loaded.items
        isLoading = false
    }

    /// 이름만 바꾸고 목록을 다시 읽는다 — 썸네일은 경로로 캐시되니 이름이 바뀌어도 그대로 쓴다.
    private func rename(course: SavedCourseItem, to name: String) async {
        await Task.detached(priority: .userInitiated) {
            IosCourseList.shared.rename(courseId: course.id, name: name)
        }.value
        await reload()
    }

    /// 코스 행과 그 썸네일 캐시를 지우고 목록을 다시 읽는다(Android도 둘을 같이 지운다).
    private func delete(course: SavedCourseItem) async {
        await Task.detached(priority: .userInitiated) {
            IosCourseList.shared.delete(courseId: course.id)
        }.value
        CourseSnapshotRenderer.shared.delete(ownerId: course.id)
        await reload()
    }

    /// 코스 상세의 "이 코스로 러닝 시작"과 같은 패턴 — 기록 화면이 점선 안내선과 출발·도착 핀을
    /// 그리는 데 쓴다. 순환 코스는 도착 핀을 생략해야 해서 isLoop도 같이 넘긴다.
    private func start(course: SavedCourseItem) {
        RunvealAnalyticsLogger.logCourseStart(fromRecommend: false)
        // 저장된 코스라 id가 있다 — 러닝이 끝나 기록이 저장되면 이 코스를 "달림"으로 적는다.
        SelectedCourseHolder.shared.publish(path: course.path, isLoop: course.isLoop, courseId: course.id)
        // 탭 화면에서는 기록 화면으로 직접 못 가므로, 홈 셸이 보는 홀더에 담아 두고 탭을 홈으로
        // 돌린 뒤 기록 흐름으로 들어간다 — Android는 탭 NavHost가 같은 그래프라 바로 navigate한다.
        RunvealPendingCourseRun.shared.request()
    }
}

/// 탭 화면에서 "바로 시작"을 눌렀을 때 홈 셸이 기록 흐름으로 넘어가게 하는 신호.
///
/// Android는 탭 화면과 기록 화면이 같은 NavHost에 있어 바로 이동하지만, iOS는 탭 콘텐츠가
/// 홈 셸 아래에 있어서 셸에 올라가 있는 내비게이터를 탭 화면이 직접 못 만진다.
@MainActor
final class RunvealPendingCourseRun: ObservableObject {
    static let shared = RunvealPendingCourseRun()

    @Published private(set) var requestId = 0

    private init() {}

    func request() {
        requestId += 1
    }
}

/// 앱바 오른쪽의 코스 추가 버튼. 지도 위 글래스 버튼과 달리 불투명 카드 배경이라 여기서 직접 그린다.
private struct CourseTopBarActionButton: View {
    let onClick: () -> Void

    var body: some View {
        let colors = RunvealTheme.colors
        return Button(action: onClick) {
            RunvealIcon(RunvealIcons.plus, tint: colors.icon.primary, size: RunvealLayout.sizeIcon)
                .frame(width: 44, height: 44)
                .background(colors.surface.default, in: RunvealShapes.full)
                .overlay { RunvealShapes.full.stroke(colors.border.default, lineWidth: 1) }
                .contentShape(RunvealShapes.full)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(TabCourseStrings.addCourse)
    }
}

/// 다음에 달려볼 코스 추천 카드 (내 코스 탭, 앱바 바로 아래). 저장한 코스가 있을 때 보여준다.
private struct CourseRecommendationCard: View {
    let badgeLabel: String
    let course: SavedCourseItem
    let menuSpace: String
    let onMoreTap: (CGRect) -> Void
    let onStartClick: () -> Void
    /// 카드(버튼 바깥)를 눌렀을 때 — 코스 상세로 간다. 안쪽 버튼이 먼저 이벤트를 받으므로
    /// 더보기·바로 시작을 눌러도 여기가 같이 불리지 않는다.
    let onClick: () -> Void

    private static let mapHeight: CGFloat = 160

    var body: some View {
        let colors = RunvealTheme.colors
        VStack(spacing: 0) {
            ZStack(alignment: .topLeading) {
                CourseSnapshotImage(request: course.snapshotRequest)
                    .frame(maxWidth: .infinity)
                    .frame(height: Self.mapHeight)
                    .background(colors.bg.map)

                Text(badgeLabel)
                    .runvealTextStyle(RunvealTheme.typography.captionSSemibold)
                    .foregroundStyle(colors.text.accent)
                    // 10/6에 맞는 spacing 토큰이 없어 그대로 하드코딩.
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(colors.surface.raised, in: RunvealShapes.full)
                    .padding(RunvealSpacing.space12)

                // **카드 가운데에 점을 그리지 않는다**(2026-12-01 제거). 현재 위치 마커와 같은 치수
                // (지름 18 + 테두리 2)로 **정가운데**에 금색 점을 그리고 있었는데, 스냅샷 카메라는
                // **코스 bbox**에 맞춰져 있어 그 지점이 사용자 위치가 아니었다 — 아무것도 가리키지
                // 않는 점이었고, 경로 위 출발 마커(겉지름 12.8)보다 1.6배 커서 그쪽이 작아 보였다.
                // 출발·도착 점은 스냅샷이 그린다(`CourseSnapshotRenderer`). Android에도 없다.
            }
            .frame(height: Self.mapHeight)

            VStack(spacing: RunvealSpacing.space16) {
                HStack(alignment: .top, spacing: RunvealSpacing.space12) {
                    VStack(alignment: .leading, spacing: RunvealSpacing.space4) {
                        Text(course.title)
                            .runvealTextStyle(RunvealTheme.typography.heading3)
                            .foregroundStyle(colors.text.primary)

                        VStack(alignment: .leading, spacing: RunvealSpacing.space4) {
                            HStack(spacing: RunvealSpacing.space8) {
                                Text(course.distanceLabel)
                                    .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                                    .foregroundStyle(colors.text.secondary)
                                Text(course.durationLabel)
                                    .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                                    .foregroundStyle(colors.text.secondary)
                                RunvealTag(label: course.tagLabel)
                            }
                            HStack(alignment: .top, spacing: RunvealSpacing.space8) {
                                Text(course.newRoadLabel)
                                    .runvealTextStyle(RunvealTheme.typography.bodyMSemibold)
                                    .foregroundStyle(colors.text.accent)
                                Text(course.notRunLabel)
                                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                                    .foregroundStyle(colors.text.accent)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    CourseMoreMenuButton(coordinateSpace: menuSpace, onTap: onMoreTap)
                }
                .frame(maxWidth: .infinity)

                RunvealButton(
                    label: TabCourseStrings.startWithThisCourse,
                    style: .gold,
                    size: .l,
                    fillWidth: true,
                    leadingIcon: RunvealIcons.play,
                    onClick: onStartClick
                )
            }
            .padding(RunvealSpacing.space16)
            .frame(maxWidth: .infinity)
        }
        .frame(maxWidth: .infinity)
        .background(colors.surface.default, in: RunvealShapes.radius24)
        .overlay { RunvealShapes.radius24.stroke(colors.border.default, lineWidth: 1) }
        .clipShape(RunvealShapes.radius24)
        // 카드 전체가 눌리되 안쪽 버튼(더보기·바로 시작)이 먼저 받는다 — Button으로 감싸면 그
        // 버튼들이 묻히므로 탭 제스처를 쓴다(`SavedCourseListItem`과 같다).
        .contentShape(RunvealShapes.radius24)
        .onTapGesture(perform: onClick)
    }
}

/// "저장한 코스" 목록 섹션 머리 — 제목 + 정렬 기준(누르면 정렬 메뉴).
///
/// 레이블과 화살표가 **한 버튼**이라 어느 쪽을 눌러도 메뉴가 열린다.
private struct SavedCourseSectionHeader: View {
    let title: String
    let sortLabel: String
    /// 정렬 버튼이 자기 자리를 재는 기준 좌표 공간 — 메뉴를 띄우는 공간과 같아야 한다.
    let menuSpace: String
    /// 정렬을 눌렀을 때 — 버튼이 차지한 자리를 넘겨 준다(메뉴는 화면 루트가 그 아래에 그린다).
    ///
    /// **nil이면 정렬 버튼을 아예 숨긴다** — 고를 게 없는데 화살표만 있으면 눌러 보게 되고 고장으로
    /// 보인다. Android 헤더도 같은 성질이다(정렬 콜백이 없으면 chevron을 숨긴다).
    let onSortTap: ((CGRect) -> Void)?

    /// 정렬 버튼이 차지한 자리. 스크롤하면 바뀌므로 계속 따라간다(`CourseMoreMenuButton`과 같다).
    @State private var sortFrame: CGRect = .zero

    var body: some View {
        let colors = RunvealTheme.colors
        HStack(alignment: .bottom) {
            Text(title)
                .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                .foregroundStyle(colors.text.primary)
            Spacer()
            if let onSortTap {
                Button {
                    onSortTap(sortFrame)
                } label: {
                    HStack(spacing: RunvealSpacing.space4) {
                        Text(sortLabel)
                            .runvealTextStyle(RunvealTheme.typography.bodyMSemibold)
                            .foregroundStyle(colors.text.primary)
                        RunvealIcon(RunvealIcons.expand, tint: colors.icon.primary, size: 16)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(TabCourseStrings.sortMenuLabel)
                .accessibilityValue(sortLabel)
                .background(
                    GeometryReader { geometry in
                        Color.clear
                            .onAppear { sortFrame = geometry.frame(in: .named(menuSpace)) }
                            .onChange(of: geometry.frame(in: .named(menuSpace))) { _, next in
                                sortFrame = next
                            }
                    }
                )
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: 24)
    }
}

/// 저장한 코스 목록의 한 줄 — 썸네일 + 정보 + 더보기 + 바로 시작.
private struct SavedCourseListItem: View {
    let course: SavedCourseItem
    let menuSpace: String
    let onMoreTap: (CGRect) -> Void
    /// 줄 전체를 눌렀을 때 — 코스 상세로 간다.
    let onClick: () -> Void
    /// 오른쪽 재생(▶) 아이콘을 눌렀을 때 — 이 코스로 바로 러닝을 시작한다.
    let onStartClick: () -> Void

    var body: some View {
        let colors = RunvealTheme.colors
        HStack(spacing: RunvealSpacing.space16) {
            CourseSnapshotImage(request: course.snapshotRequest)
                .frame(width: 72, height: 72)
                .background(colors.bg.map, in: RunvealShapes.radius8)
                .overlay { RunvealShapes.radius8.stroke(colors.border.subtle, lineWidth: 1) }
                .clipShape(RunvealShapes.radius8)

            VStack(alignment: .leading, spacing: RunvealSpacing.space2) {
                Text(course.title)
                    .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                    .foregroundStyle(colors.text.primary)
                    .lineLimit(1)
                    .truncationMode(.tail)
                HStack(spacing: RunvealSpacing.space8) {
                    Text(course.distanceLabel)
                        .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                        .foregroundStyle(colors.text.primary)
                    Text(course.durationLabel)
                        .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                        .foregroundStyle(colors.text.primary)
                    RunvealTag(label: course.tagLabel)
                }
                Text(course.notRunLabel)
                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                    .foregroundStyle(colors.text.tertiary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            CourseMoreMenuButton(coordinateSpace: menuSpace, onTap: onMoreTap)

            Button(action: onStartClick) {
                RunvealIcon(RunvealIcons.play, tint: colors.accent.default, size: 16)
                    .frame(width: 44, height: 44)
                    .background(colors.surface.default, in: RunvealShapes.full)
                    .overlay { RunvealShapes.full.stroke(colors.accent.default, lineWidth: 1) }
                    .contentShape(RunvealShapes.full)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(TabCourseStrings.startNow)
        }
        .padding(.vertical, RunvealSpacing.space12)
        .frame(maxWidth: .infinity)
        // 줄 전체가 눌리되 안쪽 버튼(더보기·바로 시작)이 먼저 받는다 — Button으로 감싸면 그
        // 버튼들이 묻히므로 탭 제스처를 쓴다.
        .contentShape(Rectangle())
        .onTapGesture(perform: onClick)
    }
}
