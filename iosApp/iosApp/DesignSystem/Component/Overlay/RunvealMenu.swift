import SwiftUI

/// 더보기(⋯) 메뉴 패널. 글래스 없이 불투명. [content]에 [RunvealMenuItem]을 나열한다.
struct RunvealMenu<Content: View>: View {
    /// 패널 폭. 기본값 184는 더보기(⋯) 메뉴 치수다.
    ///
    /// **바깥에서 `.frame(width:)`로는 못 좁힌다** — 폭을 패널 안에서 고정하고 배경·테두리도 그
    /// 안에서 그리므로, 좁은 제안을 줘도 184짜리가 그대로 들어앉는다. 라벨이 짧아 184가 빈
    /// 메뉴(정렬 기준 선택)는 그래서 여기로 폭을 넘긴다. Android는 호출부 `Modifier.width()`가
    /// 안쪽 값을 덮는 구조라 컴포넌트를 안 건드렸다 — **기본값 184는 양쪽 다 그대로다.**
    private let width: CGFloat

    @ViewBuilder private let content: () -> Content

    init(width: CGFloat = 184, @ViewBuilder content: @escaping () -> Content) {
        self.width = width
        self.content = content
    }

    var body: some View {
        let colors = RunvealTheme.colors
        VStack(spacing: 0) {
            content()
        }
        .padding(RunvealSpacing.space8)
        .frame(width: width)
        .background(colors.surface.raised, in: RunvealShapes.radius16)
        .overlay { RunvealShapes.radius16.stroke(colors.border.default, lineWidth: 1) }
    }
}

enum RunvealMenuItemType { case `default`, danger }

/// 메뉴 한 줄. 아이콘 20 + 라벨.
struct RunvealMenuItem: View {
    private let label: String
    private let icon: RunvealIconSpec
    private let type: RunvealMenuItemType
    private let onClick: () -> Void

    init(
        label: String,
        icon: RunvealIconSpec,
        type: RunvealMenuItemType = .default,
        onClick: @escaping () -> Void
    ) {
        self.label = label
        self.icon = icon
        self.type = type
        self.onClick = onClick
    }

    var body: some View {
        let colors = RunvealTheme.colors
        let contentColor = type == .danger ? colors.status.error : colors.text.primary

        return Button(action: onClick) {
            HStack(spacing: RunvealSpacing.space16) {
                RunvealIcon(icon, tint: contentColor, size: 20)
                Text(label)
                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                    .foregroundStyle(contentColor)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, RunvealSpacing.space8)
            .frame(maxWidth: .infinity)
            .frame(height: 48)
        }
        .runvealPressOverlayStyle(shape: RunvealShapes.radius8, overlay: colors.state.pressedOnSurface)
    }
}

#Preview {
    RunvealMenu {
        RunvealMenuItem(label: "이름 수정", icon: RunvealIcons.edit) {}
        RunvealMenuItem(label: "GPX 내보내기", icon: RunvealIcons.download) {}
        RunvealMenuItem(label: "삭제", icon: RunvealIcons.delete, type: .danger) {}
    }
    .padding()
    .background(RunvealTheme.colors.bg.canvas)
}
