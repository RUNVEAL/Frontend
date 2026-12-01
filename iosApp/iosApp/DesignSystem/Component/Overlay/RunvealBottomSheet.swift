import SwiftUI

/// 하단 시트 내용(손잡이 → 머리 → 내용 → 버튼). 뒤 bg/scrim과 보이기/숨기기, 드래그 닫기는
/// 호출하는 쪽의 시트 호스트(`.sheet` / `.overlay` 등)가 맡는다 — 이 뷰는 시트 모양만 그린다.
/// 내용이 길면 [content]를 스크롤 가능한 컨테이너로 감싸서 전달한다.
///
/// **시트는 뒤에 있는 걸 만지지 못하게 막는다** — 아래가 지도여도 시트 표면을 누르면 지도가 반응하지
/// 않는다. 손잡이 드래그처럼 시트 위에서 할 제스처는 **화면이 오버레이로 얹는다**(이 컴포넌트는 위치도
/// 제스처 의미도 모르는 상태로 둔다).
struct RunvealBottomSheet<Header: View, Content: View, Footer: View>: View {
    @ViewBuilder private let header: () -> Header
    @ViewBuilder private let content: () -> Content
    @ViewBuilder private let footer: () -> Footer

    init(
        @ViewBuilder header: @escaping () -> Header = { EmptyView() },
        @ViewBuilder content: @escaping () -> Content,
        @ViewBuilder footer: @escaping () -> Footer = { EmptyView() }
    ) {
        self.header = header
        self.content = content
        self.footer = footer
    }

    var body: some View {
        let colors = RunvealTheme.colors
        let shape = UnevenRoundedRectangle(
            topLeadingRadius: RunvealRadius.radius24,
            bottomLeadingRadius: 0,
            bottomTrailingRadius: 0,
            topTrailingRadius: RunvealRadius.radius24
        )
        let hasFooter = !(Footer.self == EmptyView.self)

        VStack(spacing: 0) {
            RunvealShapes.full
                .fill(colors.border.default)
                .frame(width: 36, height: 4)

            VStack(alignment: .leading, spacing: RunvealSpacing.space20) {
                if !(Header.self == EmptyView.self) { header() }
                content()
            }
            .padding(.horizontal, RunvealLayout.marginScreen)
            .padding(.top, RunvealSpacing.space20)
            .frame(maxWidth: .infinity, alignment: .leading)

            if hasFooter {
                Spacer().frame(height: RunvealSpacing.space20)
                footer()
            } else {
                Spacer().frame(height: RunvealSpacing.space32)
            }
        }
        .padding(.top, RunvealSpacing.space12)
        .frame(maxWidth: .infinity)
        // 내용을 먼저 둥글게 자르고 **그 뒤에** 배경을 깐다 — 순서를 바꾸면 clipShape가 아래
        // 배경의 확장분까지 잘라낸다.
        .clipShape(shape)
        // **터치를 여기서 끝낸다.** 시트 표면 어디를 눌러도 뒤(지도 등)로 넘어가지 않는다 — 통계·그래프
        // 처럼 제스처가 없는 영역과 빈 여백까지 포함해서다.
        //
        // SwiftUI에서는 아래 `.background`의 채워진 Shape가 그 자체로 히트 테스트 대상이라 이미 막히지만,
        // **그 성질에 기대지 않고 명시**한다. Compose의 `background()`는 그리기만 하고 포인터를 소비하지
        // 않아서 Android는 같은 구조에서 지도가 따라 움직였다 — 같은 의도를 양쪽에서 코드로 적어 둔다.
        // 모양을 `shape`로 주는 건 위쪽 둥근 모서리 밖(지도가 보이는 자리)까지 먹지 않게 하려는 것이다.
        .contentShape(shape)
        // **배경만 OS 내비게이션 바(제스처 바) 뒤까지 채운다** — 그래야 그 영역도 시트와 같은
        // 색으로 보인다. 내용은 safe area 위에 그대로 남으므로 버튼이 가려지지 않는다.
        // Android가 배경을 먼저 칠하고 그 위에 navigationBars 인셋을 더하는 것과 같은 결과다.
        .background {
            shape.fill(colors.surface.raised).ignoresSafeArea(edges: .bottom)
        }
    }
}

#Preview {
    RunvealBottomSheet(
        header: {
            RunvealBottomSheetHeader(type: .title, title: "코스 정렬")
        },
        content: {
            VStack(alignment: .leading) {
                Text("거리순").foregroundStyle(RunvealTheme.colors.text.primary)
                Text("최신순").foregroundStyle(RunvealTheme.colors.text.primary)
            }
        },
        footer: {
            RunvealButtonGroup {
                RunvealButtonGroupSingle(label: "적용") {}
            }
        }
    )
    .background(RunvealTheme.colors.bg.canvas)
}
