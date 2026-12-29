import SharedLogic
import SwiftUI

enum TabRecordStrings {
    static let title = "기록"
    /// 요약 줄 앞머리 — 보고 있는 달이 늘 이번 달은 아니라서 그 달을 가리키는 말을 끼운다.
    static func runCountPrefix(_ periodLabel: String) -> String { "\(periodLabel) 러닝" }
    static let previousYear = "이전 해"
    static let nextYear = "다음 해"
    static let monthPicker = "달 선택"
    static func yearLabel(_ year: Int) -> String { "\(year)년" }
    static func monthLabel(_ month: Int) -> String { "\(month)월" }
    static let newRoadLabel = "새로 탐험한 길"
    static let distanceUnit = "km"
    static let emptyTitle = "아직 달린 기록이 없어요"
    static let emptyDescription = "코스를 만들고 첫 길을 밝혀보세요"
    static let emptyAction = "러닝 시작하기"

    // MARK: 기록 상세

    /// 요약의 "새로 탐험한 길"과 달리 상세는 수치 옆 짧은 라벨이라 따로 둔다.
    static let detailNewRoadLabel = "새 길"
    static let elapsedLabel = "러닝 시간"
    static let paceLabel = "평균 페이스"
    static let caloriesLabel = "칼로리"
    static let mapLabel = "이 러닝의 경로 지도"
    static let legendNew = "새로 탐험한 길"
    static let legendToday = "오늘 달린 길"
    static let dongRateTitle = "탐험률 변화"
    static let dongRateEmpty = "이 러닝으로 집계된 동네가 없어요"
    static let splitsTitle = "구간 기록"
    static let splitsEmpty = "1km를 넘겨야 구간 기록이 생겨요"
    static let rateArrow = "→"
    static func percent(_ value: Int) -> String { "\(value)%" }

    static let moreLabel = "더보기"
    static let moreRename = "이름 수정"
    static let moreExportGpx = "GPX 내보내기"
    static let moreDelete = "삭제"

    static let renameSheetTitle = "기록 이름 수정"
    static let renameInputLabel = "기록 이름"
    static let renameInputPlaceholder = "기록 이름을 입력하세요"
    static let renameCancel = "취소"
    static let renameConfirm = "저장"

    static let deleteDialogTitle = "러닝을 기록을 삭제할까요?"
    static let deleteDialogDescription = "삭제하면 해당 러닝이 목록에서 사라져요."
    static let deleteDialogConfirm = "삭제"
    static let deleteDialogCancel = "취소"

    /// 내보낼 GPX 파일이 없을 때. 사용자가 할 수 있는 게 없어서 방법을 적지 않았다 — 러닝은
    /// 저장될 때 GPX를 같이 쓰므로, 없다는 건 그 파일이 나중에 사라졌다는 뜻이다.
    static let exportGpxEmpty = "내보낼 기록 파일이 없어요"
    /// 파일은 있는데 읽거나 복사하다 실패했을 때 — "없다"와 섞지 않는다. 다시 누르면 될 수도 있다.
    static let exportGpxFailed = "기록을 내보내지 못했어요. 잠시 후 다시 시도해 주세요"
}

/// "기록" 탭 — Android `RecordScreen` + `RecordViewModel`에 해당한다.
///
/// 러닝을 끝내면 최종 매칭 후 결과가 `TrackResultHolder`에 publish된다 — 그걸 구독해 그때마다 DB를
/// 다시 읽어, 방금 끝낸 러닝이 목록과 월간 요약에 바로 올라오게 한다.
struct RecordScreen: View {
    /// 목록에서 기록 하나를 눌렀다 — 상세로 올리는 건 홈 셸이 맡는다(탭 화면은 내비게이터를 모른다).
    let onRecordClick: (String) -> Void

    /// 기록이 없을 때 뜨는 "러닝 시작하기" — 홈 탭 줌인 뷰로 보내는 일이라 홈 셸이 맡는다.
    let onStartRunningClick: () -> Void

    @State private var summary: MonthlyRecordSummary?
    @State private var isLoading = true
    @State private var subscription: FlowSubscription?

    /// 보고 있는 달. 0이면 아직 안 골랐다는 뜻이라 이번 달을 읽는다.
    @State private var shownYear = 0
    @State private var shownMonth = 0
    @State private var isMonthPickerOpen = false
    /// 월 선택 패널을 앱바 **바로 아래**에 놓으려고 재는 값 — 앱바 높이는 글꼴·안전 영역에 따라 달라진다.
    @State private var appBarHeight: CGFloat = 0

    /// 상단 배경 그래픽 크기(시안 `Graphic/My Course`). **화면보다 넓어서 좌우가 잘린다** — 시안
    /// 수치가 그렇고, 저장 이미지 템플릿(`ResultShareImage`)도 같은 480x136을 쓴다.
    private static let heroWidth: CGFloat = 480
    private static let heroHeight: CGFloat = 136

    var body: some View {
        let colors = RunvealTheme.colors
        ZStack(alignment: .top) {
            colors.bg.canvas.ignoresSafeArea()

            ScrollView {
                VStack(spacing: 0) {
                    RunvealTopAppBarLarge(
                        title: TabRecordStrings.title,
                        metaLabel: summary?.monthLabel ?? "",
                        titleStyle: RunvealTheme.typography.heading1,
                        onMetaLabelClick: { isMonthPickerOpen = true }
                    )
                    .background {
                        GeometryReader { geometry in
                            Color.clear
                                .onAppear { appBarHeight = geometry.size.height }
                                .onChange(of: geometry.size.height) { _, height in appBarHeight = height }
                        }
                    }

                    MonthlyRunningSummary(
                        periodLabel: summary?.periodLabel ?? "이번 달",
                        runCountLabel: summary?.runCountLabel ?? "0회",
                        totalDistanceValue: summary?.totalDistanceValue ?? "0.00",
                        newRoadValue: summary?.newRoadValue ?? "+0.00"
                    )
                    .padding(.horizontal, RunvealLayout.marginScreen)
                    // 앱바 아래와 "이번 달 러닝 N회" 사이 **12** — 시안 `D0 기록 목록_레이아웃 가이드`에
                    // **적힌 라벨**이다(2026-12-02 QA 요청으로 13에서 바꿨다).
                    //
                    // **가이드 도형을 좌표로 재면 13이 나오는데 적힌 라벨은 12다** — 경계선 1px을
                    // 간격에 넣느냐 빼느냐의 차이로 보이고, **라벨을 따른다**(디자이너가 QA로 요청한
                    // 값이다). 기준은 **앱바 프레임 하단**이고, 시안 가이드 첫 경계선 y=164가
                    // `Navigation/Top App Bar/Large` 하단과 정확히 맞는다.
                    //
                    // 12에 맞는 토큰이 없어 하드코딩한다(이 파일의 36·60과 같은 처리다).
                    .padding(.top, 12)

                    RunvealImages.record
                        .resizable()
                        // **비율을 박아 두지 않는다 — 에셋 치수로 따라간다.**
                        // 전에는 `1816.0 / 405.0`이 적혀 있었는데 에셋이 **1362x304**로 바뀌어
                        // 조용히 낡아 있었다. `RunvealImages`는 에셋 카탈로그가 아니라 번들 PNG를
                        // 그대로 읽어서 intrinsic 크기가 **픽셀 치수**라, `.scaledToFit()`이 그
                        // 비율을 그대로 쓴다. 에셋이 또 바뀌어도 코드가 따라갈 필요가 없다.
                        //
                        // `.fit`이어야 한다 — `.fill`은 제안 공간을 덮도록 키워서 세로가 넉넉한
                        // 자리에선 가로로 터진다(CourseScreen 히어로 주석 참고).
                        .scaledToFit()
                        // **좌우 여백도, 둥근 모서리도 시안에 없다** — 화면 가로를 꽉 채운다.
                        // 걷어낸 것: `.padding(.horizontal, marginScreen)`, `.clipShape(radius16)`.
                        // 모서리를 깎을 자리가 화면 밖이라 둥글릴 이유도 없어진다.
                        .frame(maxWidth: .infinity)
                        // **위 12 / 아래 24 — 둘 다 시안 값 그대로다**(2026-12-02).
                        //
                        // **위 12는 새 에셋이 들어와서 성립한다.** 전 에셋은 1362x304에 보이는 곡선이
                        // 862x100뿐이어서 **위 182px(59.9%)이 투명**이었고, 393pt 폭에서 그 투명분만
                        // **52.5pt**였다 — 12를 더하면 보이는 간격이 65가 되어 시안의 다섯 배였다.
                        // 그래서 2026-11-30에 **0**으로 뒀다(그때 주석이 그 근거였다).
                        // 새 에셋은 **1080x150**(보이는 곡선 863x100, 위 투명 **28px**)이고 **360pt 폭에서
                        // 높이가 정확히 50** — 시안 `Graphic/Record` 360x50과 **프레임이 같다.** 비율이
                        // 같아 393pt·430pt에서도 그대로 성립한다. 이제 코드 12가 **시안의 프레임
                        // 기준 12와 같은 뜻**이다.
                        //
                        // 보이는 간격은 393pt에서 `12 + 에셋 위 투명 10.19 = 22.19`인데, **시안도 같은
                        // 에셋을 쓰므로 Figma에서도 같은 22.19**다 — 어긋나지 않는다.
                        //
                        // 아래 24도 시안 그대로다 — 아래 투명 22px이 393pt에서 8.01pt라 보이는 간격은
                        // 32.01이고, 이 역시 시안과 같다. 예전엔 `.vertical`로 위아래 다 12였고 곡선과
                        // 기록 리스트가 붙어 보였다.
                        .padding(.top, RunvealSpacing.space12)
                        .padding(.bottom, RunvealSpacing.space24)

                    let items = summary?.items ?? []
                    if !items.isEmpty {
                        // Android는 아이템 사이 간격을 -12로 줘서 타임라인 선이 이어 붙는다 — 여기서는
                        // 아이템 자체가 아래 여백을 갖지 않으므로 음수 간격으로 같은 모양을 만든다.
                        VStack(spacing: -12) {
                            ForEach(items, id: \.trackId) { item in
                                RecordListItemRow(item: item)
                                    .contentShape(Rectangle())
                                    .onTapGesture { onRecordClick(item.trackId) }
                            }
                        }
                        .padding(.horizontal, RunvealLayout.marginScreen)
                    } else if !isLoading {
                        RunvealEmptyState(
                            title: TabRecordStrings.emptyTitle,
                            description: TabRecordStrings.emptyDescription,
                            actionLabel: TabRecordStrings.emptyAction,
                            onActionClick: onStartRunningClick
                        ) {
                            RunvealImages.emptyCourse
                                .resizable()
                                .scaledToFit()
                        }
                        .padding(.horizontal, RunvealLayout.marginScreen)
                        // 60에 맞는 spacing 토큰이 없어 그대로 하드코딩(Android와 같다).
                        .padding(.top, 60)
                    }
                }
                .frame(maxWidth: .infinity)
                // 탭바 위로 16 — `sizeTabBar + 24`와 같은 값이다.
                .padding(.bottom, RunvealTabBarLayout.contentBottomPadding(gap: RunvealSpacing.space16))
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

            if isMonthPickerOpen {
                // 바깥을 탭하면 닫힌다(Android Popup의 focusable과 같은 역할). 투명해도 터치를
                // 받으려면 모양을 줘야 한다.
                Color.clear
                    .contentShape(Rectangle())
                    .ignoresSafeArea()
                    .onTapGesture { isMonthPickerOpen = false }

                MonthPicker(
                    selectedYear: Int(summary?.selectedYear ?? 0),
                    selectedMonth: Int(summary?.selectedMonth ?? 0),
                    onSelect: { year, month in
                        isMonthPickerOpen = false
                        shownYear = year
                        shownMonth = month
                        Task { await reload() }
                    }
                )
                .accessibilityLabel(TabRecordStrings.monthPicker)
                // 앱바 바로 아래, 화면 좌우 여백에 맞춰 왼쪽에 붙인다.
                .padding(.leading, RunvealLayout.marginScreen)
                .padding(.top, appBarHeight + RunvealSpacing.space4)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            }
        }
        .onAppear { observe() }
        .onDisappear {
            subscription?.cancel()
            subscription = nil
        }
    }

    private func observe() {
        guard subscription == nil else { return }
        subscription = RunvealFlowWatchers.shared.watchTrackResult { _ in
            Task { await reload() }
        }
    }

    private func reload() async {
        let year = shownYear
        let month = shownMonth
        let loaded = await Task.detached(priority: .userInitiated) {
            // Kotlin `Int`는 Swift에 `Int32`로 넘어간다.
            if year > 0 {
                return IosRecordList.shared.load(year: Int32(year), month: Int32(month))
            }
            return IosRecordList.shared.loadThisMonth()
        }.value
        summary = loaded
        isLoading = false
    }
}

/**
 기록 탭 앱바 바로 아래, 이번 달 러닝 총 거리 + 새로 탐험한 길 요약(가운데 정렬).

 ## 간격 기준은 **프레임 경계**다 — "보이는 간격"이 아니다

 시안이 `※ 왼쪽 가이드의 프레임 경계 기준`이라고 명시한다. 그래서 여기 숫자(12 / 4 / 8)는
 **텍스트 상자끼리의 거리**이고, 글자 잉크 사이의 거리는 그보다 넓거나 좁다.

 **iOS에도 그 상자가 있다**(2026-12-07부터) — `runvealTextStyle()`이 시안 `lineHeight`로 상자를
 맞춘다(`RunvealTextStyle`). 그래서 **여기 값은 그대로 두면 맞다.** 2026-12-02에 글꼴을 직접 재서
 남긴 수치를 보존해 둔다:

 | 스타일 | 코드 size / 시안 lineHeight | 글꼴 자연 줄높이 | 시안 상자 | 한쪽 여유 |
 |---|---|---|---|---|
 | bodyL(Pretendard 1.1934em) | 16 / 24 | 19.09 | 24 | **+2.45** |
 | numDisplay(Geist 1.300em) | 48 / 48 | 62.40 | 48 | **−7.20** |
 | numM | 24 / 24 | 31.20 | 24 | −3.60 |

 ⚠ **숫자 스타일은 여유가 음수다** — 시안 lineHeight(48)가 글꼴 자연 줄높이(62.4)보다 **작아서**
 숫자 잉크가 상자 위·아래로 7.2씩 **삐져나온다**(= 윗줄과 겹친다). Android도 같다
 (`LineHeightStyle(trim = None)`은 상자를 넘치게 두고 높이는 lineHeight로 유지한다).

 전에는 그 상자를 **메우지 않는 것이 결정이었다**(2026-12-02) — 음수 여백을 기기 확인 없이 넣을
 자리가 아니라고 봤다. 2026-12-07에 "iOS 폰트가 Android보다 작아 보인다"는 피드백이 와서 전역으로
 맞추는 쪽으로 뒤집었다. 숫자 덩어리가 상자보다 커 보이던 게 그 원인이었다.
 */
private struct MonthlyRunningSummary: View {
    /// "이번 달"처럼 어느 달인지 가리키는 앞머리 — 달을 고를 수 있어서 늘 이번 달은 아니다.
    let periodLabel: String
    let runCountLabel: String
    let totalDistanceValue: String
    let newRoadValue: String

    var body: some View {
        let colors = RunvealTheme.colors
        // 거리 ↔ "새로 탐험한 길" 사이 **8** — 시안 라벨 값이다(2026-12-02 QA 요청으로 9에서 바꿨다.
        // 가이드 도형은 9인데 적힌 라벨이 8이고, 라벨을 따른다 — ① 자리와 같은 이유다).
        // 36은 맞는 토큰이 없어 그대로 하드코딩(Android와 같다).
        VStack(spacing: RunvealSpacing.space8) {
            VStack(spacing: RunvealSpacing.space4) {
                HStack(spacing: RunvealSpacing.space4) {
                    Text(TabRecordStrings.runCountPrefix(periodLabel))
                        .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                        .foregroundStyle(colors.text.secondary)
                    Text(runCountLabel)
                        .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                        .foregroundStyle(colors.text.secondary)
                }
                HStack(alignment: .lastTextBaseline, spacing: RunvealSpacing.space4) {
                    Text(totalDistanceValue)
                        .runvealTextStyle(RunvealTheme.typography.numDisplay)
                        .foregroundStyle(colors.text.primary)
                    Text(TabRecordStrings.distanceUnit)
                        .runvealTextStyle(RunvealTheme.typography.unitDisplay)
                        .foregroundStyle(colors.text.secondary)
                }
            }
            .frame(maxWidth: .infinity)

            HStack(alignment: .bottom, spacing: 36) {
                Text(TabRecordStrings.newRoadLabel)
                    .runvealTextStyle(RunvealTheme.typography.bodyLRegular)
                    .foregroundStyle(colors.text.accent)
                HStack(alignment: .lastTextBaseline, spacing: RunvealSpacing.space2) {
                    Text(newRoadValue)
                        .runvealTextStyle(RunvealTheme.typography.numM)
                        .foregroundStyle(colors.text.accent)
                    Text(TabRecordStrings.distanceUnit)
                        .runvealTextStyle(RunvealTheme.typography.unitM)
                        .foregroundStyle(colors.text.accent)
                }
            }
        }
        .frame(maxWidth: .infinity)
    }
}

/// 기록 목록의 한 줄 — 날짜 + 타임라인 마커(점/세로선) + 러닝 카드(지도/코스/거리·시간·페이스).
private struct RecordListItemRow: View {
    let item: MonthlyRecordItem

    var body: some View {
        let colors = RunvealTheme.colors
        // 타임라인 세로선 그라디언트 — 0% 색은 gold/100 토큰, 나머지는 이 선 전용이라 하드코딩.
        let lineGradient = LinearGradient(
            stops: [
                .init(color: colors.accent.default.opacity(0.5), location: 0),
                .init(color: Color(red: 0.8745, green: 0.8314, blue: 0.6549, opacity: 0.363), location: 0.5),
                .init(color: Color(red: 0.5843, green: 0.5569, blue: 0.4392, opacity: 0), location: 1),
            ],
            startPoint: .top,
            endPoint: .bottom
        )

        HStack(alignment: .top, spacing: RunvealSpacing.space8) {
            ZStack(alignment: .top) {
                Rectangle()
                    .fill(lineGradient)
                    .frame(width: 1, height: 148)
                // 타임라인 점 — 색은 의미(semantic) 토큰이 아니라 원시 gold 토큰을 직접 쓴다.
                RunvealShapes.full
                    .fill(RunvealPalette.gold100)
                    .overlay { RunvealShapes.full.stroke(RunvealPalette.gold500, lineWidth: 2) }
                    .frame(width: 8, height: 8)
            }
            .frame(width: 8, height: 154, alignment: .top)

            VStack(alignment: .leading, spacing: RunvealSpacing.space8) {
                Text(item.dateLabel)
                    .runvealTextStyle(RunvealTheme.typography.captionMRegular)
                    .foregroundStyle(colors.text.tertiary)
                    .frame(maxWidth: .infinity, alignment: .leading)

                HStack(spacing: RunvealSpacing.space12) {
                    // 달린 경로 지도 스냅샷 — 캐시가 없으면 렌더링이 끝날 때까지 빈 지도색으로 보인다.
                    CourseSnapshotImage(request: item.thumbnailRequest)
                        .frame(width: 80, height: 80)
                        .background(colors.bg.map, in: RunvealShapes.radius8)
                        .overlay { RunvealShapes.radius8.stroke(colors.border.subtle, lineWidth: 1) }
                        .clipShape(RunvealShapes.radius8)

                    VStack(alignment: .leading, spacing: RunvealSpacing.space4) {
                        Text(item.courseTitle)
                            .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                            .foregroundStyle(colors.text.primary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        HStack(alignment: .top, spacing: RunvealSpacing.space8) {
                            Text(item.distanceLabel)
                                .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                                .foregroundStyle(colors.text.secondary)
                            Text(item.durationLabel)
                                .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                                .foregroundStyle(colors.text.secondary)
                            Text(item.paceLabel)
                                .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                                .foregroundStyle(colors.text.secondary)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(RunvealSpacing.space12)
                .frame(maxWidth: .infinity)
                .frame(height: 106)
                .background(colors.surface.default, in: RunvealShapes.radius16)
                .overlay { RunvealShapes.radius16.stroke(colors.border.default, lineWidth: 1) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(height: 154, alignment: .top)
    }
}
