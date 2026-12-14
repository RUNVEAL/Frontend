import SwiftUI

/**
 **뒤로가기가 있는 바텀시트** — 왼쪽에 뒤로가기, 그 옆에 제목, 오른쪽에 글자 액션(선택).

 [RunvealBottomSheet]을 감싸고 **머리 줄만 자기 것으로** 갖는다. 핸들·둥근 모서리·배경·터치 차단·
 footer 처리는 그쪽 것을 그대로 쓴다 — 그건 "시트 껍데기"라 공유가 맞고, 거기 들어간 수정
 (터치 차단, 하단 배경 확장)이 이 시트에도 그대로 와야 한다. 통째로 다시 구현하면 그 수정들이
 여기까지 오지 않는다.

 **머리 줄은 공유하지 않는다.** `RunvealBottomSheetHeader`의 `.toolbar`를 쓰지 않고 여기서 직접
 그린다 — 아래 간격 상쇄가 **이 시트에서만** 걸려야 하기 때문이다. 공용 헤더를 고치면 영향이 지금은
 한 곳이어도 나중에 `.toolbar`를 쓰는 시트가 생기면 끌려간다.

 ---
 **왜 따로 만드나 — 간격 때문이다.**

 뒤로가기는 터치 영역이 48이어야 하는데(접근성), 그걸 **프레임으로** 주면 머리 줄 높이가 48이 되고
 제목이 그 안에 가운데 놓인다. 그러면 제목 상자 위아래로 각 `(48 − 제목높이) / 2 ≈ 13`이 생겨
 **핸들↔제목이 20이 아니라 ~36**, **제목↔내용이 20이 아니라 ~33**으로 보인다(시안은 **상자 경계**
 기준 20이다).

 그래서 **아이콘은 24로 두고 48은 오버레이로만** 얹는다. 오버레이는 레이아웃 크기에 영향을 주지
 않으므로 머리 줄 높이가 24로 남고, 터치 영역은 48 그대로다 — 접근성을 깎지 않는다.

 덤으로 공용 `.toolbar`에 있던 `offset(x:)` 보정이 **필요 없어진다**. 거기선 48 프레임이 아이콘
 왼쪽에 12를 깔아서 통째로 당겨야 했는데, 여기선 아이콘의 레이아웃 폭이 24라 **왼쪽 변이 곧 콘텐츠
 여백**이다(다른 화면 뒤로가기와 같은 16pt 자리).
 */
struct RunvealBackBottomSheet<Content: View, Footer: View>: View {
    private let title: String
    private let actionLabel: String?
    private let onBackClick: () -> Void
    private let onActionClick: () -> Void
    @ViewBuilder private let content: () -> Content
    @ViewBuilder private let footer: () -> Footer

    init(
        title: String,
        actionLabel: String? = nil,
        onBackClick: @escaping () -> Void,
        onActionClick: @escaping () -> Void = {},
        @ViewBuilder content: @escaping () -> Content,
        @ViewBuilder footer: @escaping () -> Footer = { EmptyView() }
    ) {
        self.title = title
        self.actionLabel = actionLabel
        self.onBackClick = onBackClick
        self.onActionClick = onActionClick
        self.content = content
        self.footer = footer
    }

    var body: some View {
        RunvealBottomSheet(header: { backRow }, content: content, footer: footer)
    }

    private var backRow: some View {
        let colors = RunvealTheme.colors
        return HStack(spacing: RunvealSpacing.space8) {
            Button(action: onBackClick) {
                // `RunvealIcon`이 이미 `size`로 프레임을 잡아 둔다 — 레이아웃은 24다.
                RunvealIcon(RunvealIcons.back, tint: colors.icon.primary, size: RunvealLayout.sizeIcon)
                    .overlay {
                        // **터치 영역 48은 오버레이로만.** 사방으로 12씩 넘치지만 오버레이는 크기에
                        // 영향을 주지 않아 머리 줄 높이는 24로 남는다. 넘치는 자리는 핸들 쪽과
                        // 내용 쪽인데 둘 다 누를 게 없어 충돌하지 않는다.
                        Color.clear
                            .frame(
                                width: RunvealLayout.sizeTouchTargetMin,
                                height: RunvealLayout.sizeTouchTargetMin
                            )
                            .contentShape(Rectangle())
                    }
            }
            .buttonStyle(.plain)

            Text(title)
                .runvealTextStyle(RunvealTheme.typography.heading3)
                .foregroundStyle(colors.text.primary)
                .frame(maxWidth: .infinity, alignment: .leading)

            if let actionLabel {
                Button(action: onActionClick) {
                    Text(actionLabel)
                        .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                        .foregroundStyle(colors.text.tertiary)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .frame(maxWidth: .infinity)
    }
}

#Preview {
    RunvealBackBottomSheet(
        title: "코스 조건 설정하기",
        actionLabel: "초기화",
        onBackClick: {},
        onActionClick: {},
        content: {
            Text("내용")
                .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                .foregroundStyle(RunvealTheme.colors.text.primary)
        },
        footer: {
            RunvealButtonGroup {
                RunvealButtonGroupSingle(label: "적용") {}
            }
        }
    )
    .background(RunvealTheme.colors.bg.canvas)
}
