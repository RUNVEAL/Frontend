import SwiftUI

/// "저장한 코스" 정렬 기준을 고르는 팝업 메뉴 내용.
///
/// 바텀시트가 아니라 **팝업**이다 — 고를 게 셋뿐이라 시트는 과하고, 같은 화면의 더보기 메뉴
/// ([CourseMoreMenuContent])가 이미 팝업이라 관례를 맞춘다(Android도 팝업으로 간다).
///
/// 패널은 디자인시스템([RunvealMenu])이 그리고 **줄은 여기서 그린다.** [RunvealMenuItem]은 아이콘이
/// 필수이고 높이 48이 박혀 있어서 이 메뉴의 치수(아이콘 없음, 높이 44)가 안 나온다. 높이·패딩·아이콘을
/// 파라미터로 뚫는 건 한 화면 때문에 과해서, 더보기 메뉴(이름 수정/GPX 내보내기/삭제)가 쓰는 공용 줄은
/// 그대로 두고 이쪽만 직접 그린다 — Android도 같은 판단이다. 누를 때 반응(하이라이트 색, 코너
/// radius 8)은 [RunvealMenuItem]과 같은 값으로 맞춘다.
///
/// 띄울 자리와 닫기는 더보기 메뉴와 똑같이 화면 루트(`CourseScreen`)가 맡는다.
struct CourseSortMenuContent: View {
    let selected: CourseSortOption
    let onSelect: (CourseSortOption) -> Void

    /**
     패널 치수 — **108 × 148pt** 고정. 사용자가 직접 준 숫자라 실측으로 정하지 않는다.

     ```
      가로 108 = 16 + 76 + 16   좌우 패딩 + 라벨 자리 + 좌우 패딩
      세로 148 =  8 + 44×3 + 8  위아래 패딩 + 줄 3개 + 위아래 패딩
      radius 16                 [RunvealMenu]가 그린다
     ```

     **좌우 16은 8+8로 쪼개서 만든다** — [RunvealMenu]가 상하좌우 8을 박아 두고 있는데 그걸 고치면
     더보기 메뉴까지 같이 움직이므로, 모자란 8을 줄([CourseSortMenuItem])이 자기 좌우 패딩으로 더한다.
     누름 하이라이트는 패널 패딩 안쪽 전체 폭(92)을 덮고, 라벨만 그보다 8씩 들어간다.

     **세로는 따로 박지 않았다** — [RunvealMenu]는 폭만 받고 높이는 내용이 정하므로, 줄 높이 44를
     세 줄 쌓은 132에 위아래 패딩 8+8이 더해져 148이 저절로 나온다. 줄 높이를 바꾸면 패널 세로가
     같이 틀어진다([CourseSortMenuItem] 주석 참고).

     라벨이 76에 들어가는지는 **두 굵기 다** 쟀다 — 고른 줄은 semibold, 나머지는 regular로 그려진다.
     글꼴 파일(`pretendard_*.otf`, 2048 upem)을 `fontTools`로 열어 글자 전진폭을 더하고 14pt
     (`bodyMRegular`/`bodyMSemibold`, 둘 다 tracking 0)로 환산했다:
     ```
                      regular              semibold
      "최근 저장순"     9364 = 64.01pt      9336 = 63.82pt
      "자주 달린 순"    9878 = 67.53pt      9822 = 67.14pt
      "새 길 많은 순"  10392 = 71.04pt     10308 = 70.46pt   ← 가장 길다
     ```
     **제약은 regular다.** Pretendard는 이 글자들에서 semibold가 오히려 0.6pt 좁아서, 고른 줄이
     굵어져도 넓어지지 않는다. 가장 긴 라벨 71.04pt에 76까지 **4.96pt** 남는다.

     여유가 5pt뿐이어도 안전한 이유: 이 앱은 **기기 글꼴 배율을 따르지 않는다**
     (`RunvealTextStyle.font`가 `size:`가 아니라 `fixedSize:`다 — 의도된 것이고 `lineBoxExtra`도 그
     전제로 배율을 곱하지 않는다). 14pt가 어느 기기에서도 그대로라서 위 숫자가 곧 실제 폭이고,
     여유가 설정에 따라 줄어들 일이 없다. 배율을 따르게 바꾸는 날에는 **이 폭부터 다시 재야 한다.**
     */
    private static let panelWidth: CGFloat = 108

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

/// 정렬 메뉴 한 줄 — 라벨만 있다.
///
/// **선택 표시는 글자 색과 굵기가 한다.** 전엔 라벨 왼쪽에 체크 아이콘을 뒀는데, 아이콘 슬롯이 빈
/// 자리를 만들어 라벨이 안쪽으로 밀려서 뺐다. 체크가 하던 일을 글자로 옮긴 것이다 — 고른 줄은
/// `text/primary` + `body/m-semibold`, 나머지는 `text/tertiary` + `body/m-regular`. 그러니
/// **아이콘을 되살리지 마라**: 표시가 없어진 게 아니라 자리를 차지하지 않는 방식으로 바뀐 것이다.
///
/// [isSelected]는 색·굵기만 고르는 값이 아니다 — `.isSelected` 접근성 트레이트도 같이 붙인다.
/// 색과 굵기는 **시각적 구분뿐**이라 색각 이상·고대비 설정에서는 전달이 약하고, VoiceOver에는
/// 애초에 둘 다 전달되지 않는다. 트레이트가 그 자리를 메운다.
private struct CourseSortMenuItem: View {
    /// 줄 높이 — 더보기 메뉴 줄의 48이 아니라 **44**다. 패널 세로 148에서 **역산한** 값이다:
    /// 148 − 패딩 8+8 = 132, 세 줄로 나눠 44. **48로 되돌리지 마라** — 패널이 160이 되어 사용자가
    /// 정한 148을 넘는다([CourseSortMenuContent.panelWidth] 주석의 내역 참고).
    private static let rowHeight: CGFloat = 44

    let label: String
    let isSelected: Bool
    let onClick: () -> Void

    var body: some View {
        let colors = RunvealTheme.colors
        let typography = RunvealTheme.typography
        // 체크 아이콘이 하던 선택 표시를 색과 굵기가 대신한다.
        let labelStyle = isSelected ? typography.bodyMSemibold : typography.bodyMRegular
        let labelColor = isSelected ? colors.text.primary : colors.text.tertiary

        return Button(action: onClick) {
            HStack(spacing: 0) {
                Text(label)
                    .runvealTextStyle(labelStyle)
                    .foregroundStyle(labelColor)
                    // 폭이 모자라면 **줄바꿈 대신 말줄임**으로 떨어뜨린다 — 두 줄이 되면 줄 높이가
                    // 깨져 패널 세로 148이 틀어진다(Android도 한 줄이다). 실측으로는 세 라벨이 두
                    // 굵기 모두 들어간다.
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            // 패널 패딩 8에 이 8을 더해 좌우 16을 만든다 — [RunvealMenu]를 고치면 더보기 메뉴까지
            // 같이 움직여서 여기서 더한다. 패딩 안쪽이 라벨 자리 76이다.
            .padding(.horizontal, RunvealSpacing.space8)
            .frame(maxWidth: .infinity)
            .frame(height: Self.rowHeight)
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
