import SwiftUI

/// Gold=주요 행동, Secondary=일반 버튼, Danger=삭제처럼 되돌릴 수 없는 행동, Text=배경 없는 보조 행동.
enum RunvealButtonStyle { case gold, secondary, danger, text }

/// L=하단·시트 버튼, M=화면 안 인라인 버튼(빈 상태 등, Gold/Secondary만). Text는 둘 다 같은 모양이라 영향 없음.
enum RunvealButtonSize { case l, m }

struct RunvealButton: View {
    private let label: String
    private let style: RunvealButtonStyle
    private let size: RunvealButtonSize
    private let enabled: Bool
    private let fillWidth: Bool
    private let leadingIcon: RunvealIconSpec?
    private let onClick: () -> Void

    init(
        label: String,
        style: RunvealButtonStyle = .gold,
        size: RunvealButtonSize = .l,
        enabled: Bool = true,
        fillWidth: Bool = false,
        leadingIcon: RunvealIconSpec? = nil,
        onClick: @escaping () -> Void
    ) {
        self.label = label
        self.style = style
        self.size = size
        self.enabled = enabled
        self.fillWidth = fillWidth
        self.leadingIcon = leadingIcon
        self.onClick = onClick
    }

    var body: some View {
        if style == .text {
            textButton
        } else {
            filledButton
        }
    }

    private var textButton: some View {
        let colors = RunvealTheme.colors
        return Button(action: onClick) {
            HStack(spacing: RunvealSpacing.space8) {
                if let leadingIcon {
                    RunvealIcon(leadingIcon, tint: colors.text.tertiary, size: 20)
                }
                Text(label)
                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                    .foregroundStyle(colors.text.tertiary)
            }
            .padding(.horizontal, RunvealSpacing.space12)
            .frame(maxWidth: fillWidth ? .infinity : nil)
            .frame(minWidth: RunvealLayout.sizeTouchTargetMin, minHeight: RunvealLayout.sizeTouchTargetMin)
        }
        .runvealPressOverlayStyle(shape: RunvealShapes.full, overlay: colors.state.pressedOnSurface)
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.4)
    }

    private var filledButton: some View {
        let colors = RunvealTheme.colors
        let labelColor = Self.labelColor(for: style, colors: colors)
        let pressOverlay = style == .gold ? colors.state.pressedOnAccent : colors.state.pressedOnSurface
        let height = size == .l ? RunvealLayout.sizeButtonHeight : RunvealLayout.sizeButtonHeightM
        let minWidth: CGFloat? = size == .m ? RunvealLayout.sizeButtonMinWidthM : nil

        return Button(action: onClick) {
            let content = HStack(spacing: RunvealSpacing.space8) {
                if let leadingIcon {
                    RunvealIcon(leadingIcon, tint: labelColor, size: 20)
                }
                Text(label)
                    .runvealTextStyle(RunvealTheme.typography.labelButton)
                    .foregroundStyle(labelColor)
            }
            .padding(.horizontal, RunvealSpacing.space24)
            .frame(minWidth: minWidth, maxWidth: fillWidth ? .infinity : nil)
            .frame(height: height)

            switch style {
            case .gold:
                content.background(colors.accent.default, in: RunvealShapes.full)
            case .secondary, .danger:
                // **`runvealGlass`를 쓰지 않는다 — 지금 보이는 모양을 그대로 유지한다.**
                //
                // 2026-11-30 사용자 지시: `effect/glass`는 **표시한 면의 배경에만** 적용하고 그 면
                // 안에 든 버튼 같은 내부 컴포넌트는 그대로 둔다. 이 스타일을 쓰는 자리는
                // `RunvealButtonGroup`(바텀시트·하단 고정 버튼)과 `RunvealDialog`의 취소 버튼뿐이고
                // **전부 어떤 면 안**이다 — 지도 위에 홀로 떠 있는 컨트롤은 `RunvealIconButton`이다.
                //
                // 그래서 예전 `runvealGlass` 구현(= Android 12 미만 fallback 조합)을 여기에 그대로
                // 펼쳐 둔다. **의도된 중복이다** — 모디파이어가 시안대로 바뀌어도 이 버튼은 안 따라
                // 가야 한다. Android도 `Button.kt`의 Secondary·Danger를 같은 이유로 떼어냈다.
                content
                    .background(RunvealEffects.glassFallbackSurface, in: RunvealShapes.full)
                    .overlay(RunvealShapes.full.stroke(colors.border.subtle, lineWidth: 1))
            case .text:
                content
            }
        }
        .runvealPressOverlayStyle(shape: RunvealShapes.full, overlay: pressOverlay)
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.4)
    }

    private static func labelColor(for style: RunvealButtonStyle, colors: RunvealColors) -> Color {
        switch style {
        case .gold: return colors.text.onAccent
        case .secondary: return colors.text.primary
        case .danger: return colors.status.error
        case .text: return colors.text.tertiary
        }
    }
}

#Preview {
    VStack(spacing: 16) {
        RunvealButton(label: "러닝 시작") {}
        RunvealButton(label: "코스 만들기", style: .gold, size: .m, leadingIcon: RunvealIcons.plus) {}
        RunvealButton(label: "취소", style: .secondary) {}
        RunvealButton(label: "삭제", style: .danger) {}
        RunvealButton(label: "건너뛰기", style: .text) {}
    }
    .padding()
    .background(RunvealTheme.colors.bg.canvas)
}
