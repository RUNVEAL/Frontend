import SwiftUI

/// 코스 조건 설정 바텀시트 — 거리(프리셋 + 직접입력 휠), 안 가본 길 우선, 러닝 필터.
struct FilterBottomSheet: View {
    let selectedDistance: String
    let isCustomDistanceSelected: Bool
    let customDistanceIndex: Int
    let avoidVisitedPreferred: Bool
    let selectedFilters: Set<String>
    let onDistanceSelect: (String) -> Void
    let onCustomDistanceChipClick: () -> Void
    let onCustomDistanceIndexChange: (Int) -> Void
    let onAvoidVisitedPreferredChange: (Bool) -> Void
    let onFilterToggle: (String) -> Void
    let onBack: () -> Void
    let onReset: () -> Void
    let onApply: () -> Void

    var body: some View {
        // **뒤로가기 전용 시트**를 쓴다 — 공용 `RunvealBottomSheet`/헤더는 그대로 두고, 핸들↔제목
        // 20을 그 컴포넌트가 자기 안에서 책임진다. 공용 `.toolbar` 헤더를 쓰면 뒤로가기 터치 영역
        // 48이 머리 줄 높이를 밀어 간격이 ~36/~33이 된다(`RunvealBackBottomSheet` doc 참고).
        RunvealBackBottomSheet(
            title: CourseRecommendStrings.filterSheetTitle,
            actionLabel: CourseRecommendStrings.filterSheetReset,
            onBackClick: onBack,
            onActionClick: onReset,
            content: {
                content
            },
            footer: {
                RunvealButtonGroup {
                    RunvealButtonGroupSingle(label: CourseRecommendStrings.filterSheetApply, onClick: onApply)
                }
            }
        )
    }

    private var content: some View {
        let colors = RunvealTheme.colors
        return VStack(alignment: .leading, spacing: RunvealSpacing.space24) {
            VStack(alignment: .leading, spacing: chipSectionLabelSpacing) {
                Text(CourseRecommendStrings.desiredDistance)
                    .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                    .foregroundStyle(colors.text.primary)

                ChipWrap {
                    ForEach(CourseCreateOptions.distanceOptions, id: \.self) { option in
                        RunvealChipOption(
                            label: option,
                            selected: !isCustomDistanceSelected && option == selectedDistance
                        ) {
                            onDistanceSelect(option)
                        }
                    }
                    RunvealChipOption(
                        label: isCustomDistanceSelected
                            ? "\(CourseCreateOptions.customDistanceValues[customDistanceIndex])km"
                            : CourseRecommendStrings.customDistance,
                        selected: isCustomDistanceSelected,
                        onClick: onCustomDistanceChipClick
                    )
                }

                if isCustomDistanceSelected {
                    RunvealWheelPicker(
                        values: CourseCreateOptions.customDistanceValues,
                        selectedIndex: customDistanceIndex,
                        unit: "km",
                        onSelectedIndexChange: onCustomDistanceIndexChange
                    )
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            HStack(spacing: RunvealSpacing.space20) {
                VStack(alignment: .leading, spacing: RunvealSpacing.space4) {
                    Text(CourseRecommendStrings.avoidVisitedTitle)
                        .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                        .foregroundStyle(colors.text.primary)
                    Text(CourseRecommendStrings.avoidVisitedDescription)
                        .runvealTextStyle(RunvealTheme.typography.captionMRegular)
                        .foregroundStyle(colors.text.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                RunvealToggleSwitch(checked: avoidVisitedPreferred, onCheckedChange: onAvoidVisitedPreferredChange)
            }
            .frame(maxWidth: .infinity)

            VStack(alignment: .leading, spacing: chipSectionLabelSpacing) {
                Text(CourseRecommendStrings.runningFilter)
                    .runvealTextStyle(RunvealTheme.typography.bodyLSemibold)
                    .foregroundStyle(colors.text.primary)
                ChipWrap {
                    ForEach(CourseCreateOptions.filterOptions, id: \.self) { option in
                        RunvealChipOption(label: option, selected: selectedFilters.contains(option)) {
                            onFilterToggle(option)
                        }
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// 칩 하나가 알약 위아래로 갖는 **투명 여백** — `(48 − 32) / 2 = 8`.
///
/// 토큰에서 계산한다. 터치 영역이나 칩 높이가 바뀌면 간격도 따라가야 하는데, 숫자를 박아 두면 그때
/// 조용히 어긋난다.
private let chipTransparentInset = (RunvealLayout.sizeTouchTargetMin - RunvealLayout.sizeChipHeight) / 2

/// **보이는 줄 간격이 8이 되게 하는 레이아웃 값** — `8 − 8 − 8 = −8`.
///
/// 위 칩의 아래 여백 8과 아래 칩의 위 여백 8이 이미 간격처럼 보이므로, 레이아웃 간격에서 그 둘을
/// 뺀다. **음수가 맞다** — 알약끼리는 8만큼 떨어지고 투명 상자끼리는 겹친다. 터치 영역이 겹치는 건
/// 상관없다: 겹치는 자리는 양쪽 다 투명 여백이고, 칩은 그 안에서도 자기 알약 자리로만 눌린다.
///
/// **칩 컴포넌트를 고치지 않는 이유**: `RunvealChipOption`·`RunvealChipDropdown`·`RunvealChipCondition`
/// 이 공용이라 손대면 다른 화면으로 번진다. 그리고 터치 영역을 줄이는 건 접근성을 깎는 일이다 —
/// 보이는 간격은 간격 쪽에서 맞추는 게 맞다.
///
/// **타입 안이 아니라 파일 수준에 둔다** — [ChipWrap]이 제네릭이라 그 안의 static을 기본 인자에서
/// 참조하면 호출부에서 타입을 못 정하는 자리가 생긴다. 파일 수준 상수면 그 여지가 없다.
private let chipVisibleRowSpacing = RunvealSpacing.space8 - chipTransparentInset * 2

/// **섹션 라벨("원하는 거리"/"러닝 필터")과 그 아래 첫 칩 줄 사이** 간격 — `8 − 8 = 0`.
///
/// 시안은 8인데, 칩이 [chipTransparentInset]만큼 투명 여백을 이고 있어서 스택 간격을 8로 주면
/// **보이는 간격이 16**이 된다. 그 8을 빼서 상쇄한다.
///
/// **iOS에는 글자 쪽 선상자 여백이 없다.** `runvealTextStyle`이 `font`와 `tracking`만 걸고
/// `lineHeight`를 쓰지 않아서(그 파일 doc에 명시) 라벨 높이가 **폰트의 자연 줄 높이**다. Android는
/// Figma `lineHeight`(24 vs 글자 16) 상자가 있어 글자 쪽에도 여백이 생기는데, iOS는 그게 없다 —
/// **그래서 양쪽 상쇄값이 다른 게 정상이다.**
///
/// 남는 건 폰트 **자체의 하강부**(baseline 아래)뿐이다. 그 값은 Pretendard 메트릭에 달려 있고
/// 토큰이 SwiftUI `Font`만 들고 있어(폰트 이름·크기를 못 꺼낸다) **코드에서 알 수 없다** — 숫자를
/// 짐작해 넣지 않았다. 기기에서 아직 넓어 보이면 그 차이가 곧 하강부다.
private let chipSectionLabelSpacing = RunvealSpacing.space8 - chipTransparentInset

/// 칩을 줄바꿈해서 배치한다 — Compose `FlowRow` 대응. iOS 16+ `Layout`으로 직접 구현한다
/// (SwiftUI에는 FlowRow에 해당하는 기본 레이아웃이 없다).
///
/// **가로와 세로 간격이 다르다.** 칩은 터치 영역(48) 안에 알약(32)을 가운데 두므로 위아래로 각 8씩
/// **투명 여백**을 갖는다. 세로 간격을 그냥 8로 주면 아래위 칩의 그 여백이 더해져 **보이는 간격이
/// 24**가 된다 — 가로는 터치 영역이 폭을 늘리지 않아 8이 그대로 보인다. 자세한 셈은
/// [visibleRowSpacing].
struct ChipWrap<Content: View>: View {
    private let spacing: CGFloat
    private let rowSpacing: CGFloat
    @ViewBuilder private let content: () -> Content

    init(
        spacing: CGFloat = RunvealSpacing.space8,
        rowSpacing: CGFloat = chipVisibleRowSpacing,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.spacing = spacing
        self.rowSpacing = rowSpacing
        self.content = content
    }

    var body: some View {
        FlowLayout(spacing: spacing, rowSpacing: rowSpacing) {
            content()
        }
    }
}

private struct FlowLayout: Layout {
    /// 칩 사이 가로 간격.
    let spacing: CGFloat
    /// 줄 사이 세로 간격 — 칩의 투명 여백을 상쇄하려고 가로와 **따로** 받는다([ChipWrap]).
    let rowSpacing: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var rowWidth: CGFloat = 0
        var rowHeight: CGFloat = 0
        var totalHeight: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if rowWidth > 0, rowWidth + spacing + size.width > maxWidth {
                totalHeight += rowHeight + rowSpacing
                rowWidth = size.width
                rowHeight = size.height
            } else {
                rowWidth += rowWidth > 0 ? spacing + size.width : size.width
                rowHeight = max(rowHeight, size.height)
            }
        }
        totalHeight += rowHeight
        return CGSize(width: proposal.width ?? rowWidth, height: totalHeight)
    }

    func placeSubviews(
        in bounds: CGRect,
        proposal: ProposedViewSize,
        subviews: Subviews,
        cache: inout ()
    ) {
        var x = bounds.minX
        var y = bounds.minY
        var rowHeight: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > bounds.minX, x + size.width > bounds.maxX {
                x = bounds.minX
                y += rowHeight + rowSpacing
                rowHeight = 0
            }
            subview.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}
