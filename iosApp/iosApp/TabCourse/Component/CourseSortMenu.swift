import SwiftUI

/// "저장한 코스" 정렬 기준을 고르는 팝업 메뉴 내용.
///
/// 바텀시트가 아니라 **팝업**이다 — 고를 게 셋뿐이라 시트는 과하고, 같은 화면의 더보기 메뉴
/// ([CourseMoreMenuContent])가 이미 팝업이라 관례를 맞춘다(Android도 팝업으로 간다).
///
/// 패널은 디자인시스템([RunvealMenu])이 그리고 **줄은 여기서 그린다** — [RunvealMenuItem]은 아이콘이
/// 필수라서 "고른 줄에만 체크"를 만들 수 없는데, 디자인시스템 컴포넌트 자체는 이 작업에서 손대지
/// 않기로 했다. 줄 치수(높이 48, 가로 여백 8, 눌림 오버레이)는 [RunvealMenuItem]과 같은 값이다.
///
/// 띄울 자리와 닫기는 더보기 메뉴와 똑같이 화면 루트(`CourseScreen`)가 맡는다.
struct CourseSortMenuContent: View {
    let selected: CourseSortOption
    let onSelect: (CourseSortOption) -> Void

    var body: some View {
        RunvealMenu {
            ForEach(CourseSortOption.allCases, id: \.self) { option in
                CourseSortMenuItem(
                    label: option.label,
                    isSelected: option == selected,
                    onClick: { onSelect(option) }
                )
            }
        }
        .fixedSize()
    }
}

/// 정렬 메뉴 한 줄 — 라벨 + (고른 줄만) 체크.
private struct CourseSortMenuItem: View {
    let label: String
    let isSelected: Bool
    let onClick: () -> Void

    var body: some View {
        let colors = RunvealTheme.colors

        return Button(action: onClick) {
            HStack(spacing: RunvealSpacing.space16) {
                Text(label)
                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                    .foregroundStyle(colors.text.primary)
                Spacer(minLength: 0)
                // 체크 자리는 **고르지 않은 줄에도 비워 둔다** — 숨기면 줄마다 라벨 폭이 달라진다.
                RunvealIcon(RunvealIcons.check, tint: colors.accent.default, size: 20)
                    .opacity(isSelected ? 1 : 0)
            }
            .padding(.horizontal, RunvealSpacing.space8)
            .frame(maxWidth: .infinity)
            .frame(height: 48)
        }
        .runvealPressOverlayStyle(shape: RunvealShapes.radius8, overlay: colors.state.pressedOnSurface)
        // Button이 .isButton은 이미 붙여 준다 — 고른 줄에만 선택 상태를 더한다.
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

#Preview {
    CourseSortMenuContent(selected: .mostNewRoad, onSelect: { _ in })
        .padding()
        .background(RunvealTheme.colors.bg.canvas)
}
