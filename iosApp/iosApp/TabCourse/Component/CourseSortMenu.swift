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

    /**
     패널 폭 — 더보기 메뉴의 기본 184가 아니라 **148**이다. 정렬 라벨이 짧아 184는 오른쪽이 비어
     보인다(그렇게 피드백이 왔다). Android와 **같은 값**을 쓴다.

     내역(Android가 기기에서 실측해 정한 것, 고정분 68은 양쪽이 같다):
     ```
       8 + 8  패널 좌우 패딩
       8 + 8  줄 좌우 패딩
          20  체크 아이콘(안 고른 줄도 같은 크기로 자리를 비운다)
          16  체크–라벨 간격
          80  라벨 자리
      ------
         148
     ```
     라벨 80에 들어가는지는 글꼴 파일(`pretendard_regular.otf`, 2048 upem)의 글자 전진폭을 14pt로
     환산해 확인했다 — 가장 긴 "새 길 많은 순"이 **71.0**, 나머지는 67.5 / 64.0으로 여유 9pt다.
     (Android 실측은 69.33 — 커닝까지 반영한 값이라 2.4% 좁다. 어느 쪽이든 80 안이다.)
     */
    private static let panelWidth: CGFloat = 148

    var body: some View {
        RunvealMenu(width: Self.panelWidth) {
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
                // 체크는 **라벨 왼쪽**이다. iOS 네이티브 메뉴 관례는 오른쪽이지만, 이 앱은 양쪽을
                // 디자인시스템으로 맞추는 쪽이고 두 안을 비교해 왼쪽으로 결정했다(Android와 같은 모양).
                //
                // 자리는 **고르지 않은 줄에도 같은 크기로 비워 둔다** — 숨기면 세 줄의 라벨 왼쪽 선이
                // 어긋난다.
                RunvealIcon(RunvealIcons.check, tint: colors.accent.default, size: 20)
                    .opacity(isSelected ? 1 : 0)
                Text(label)
                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                    .foregroundStyle(colors.text.primary)
                    // 폭이 모자라면 **줄바꿈 대신 말줄임**으로 떨어뜨린다 — 두 줄이 되면 줄 높이 48이
                    // 깨진다(Android `RunvealMenuItem`도 한 줄이다). 실측으로는 세 라벨 다 들어간다.
                    .lineLimit(1)
                Spacer(minLength: 0)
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
