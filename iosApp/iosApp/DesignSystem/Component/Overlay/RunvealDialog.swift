import SwiftUI

/// Default=확인 Gold, Destructive=확인 Danger.
enum RunvealDialogType { case `default`, destructive }

/// 확인 다이얼로그. 뒤 bg/scrim은 호출하는 쪽의 다이얼로그 호스트가 맡는다 —
/// 이 뷰는 다이얼로그 카드 모양만 그린다.
struct RunvealDialog: View {
    private let title: String
    private let confirmLabel: String
    private let cancelLabel: String
    private let description: String?
    private let type: RunvealDialogType
    private let onConfirm: () -> Void
    private let onCancel: () -> Void

    init(
        title: String,
        confirmLabel: String,
        cancelLabel: String,
        description: String? = nil,
        type: RunvealDialogType = .default,
        onConfirm: @escaping () -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.title = title
        self.confirmLabel = confirmLabel
        self.cancelLabel = cancelLabel
        self.description = description
        self.type = type
        self.onConfirm = onConfirm
        self.onCancel = onCancel
    }

    var body: some View {
        let colors = RunvealTheme.colors
        VStack(alignment: .leading, spacing: RunvealSpacing.space16) {
            VStack(alignment: .leading, spacing: RunvealSpacing.space8) {
                Text(title)
                    .runvealTextStyle(RunvealTheme.typography.heading3)
                    .foregroundStyle(colors.text.primary)
                if let description {
                    Text(description)
                        .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                        .foregroundStyle(colors.text.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .padding(RunvealSpacing.space8)

            HStack(spacing: RunvealSpacing.space8) {
                RunvealButton(label: cancelLabel, style: .secondary, fillWidth: true, onClick: onCancel)
                RunvealButton(
                    label: confirmLabel,
                    style: type == .destructive ? .danger : .gold,
                    fillWidth: true,
                    onClick: onConfirm
                )
            }
        }
        .padding(RunvealSpacing.space16)
        .frame(width: RunvealLayout.sizeDialogWidth)
        // 시안(Overlay/Dialog) = `effect/glass`와 같은 조합이다 — surface/default(#272626 50%) +
        // border/default(#443F3D) + 배경 블러. 예전에는 `runvealGlass`가 **블러 없는 fallback**이라
        // 일부러 피하고 같은 색을 직접 썼는데, 이제 모디파이어가 블러까지 하므로 거기로 모았다.
        // 뒤에 스크림이 깔려서 50%로도 글자가 묻히지 않는다(Android와 같은 판단).
        .runvealGlass(RunvealShapes.radius24)
        .clipShape(RunvealShapes.radius24)
    }
}

#Preview {
    RunvealDialog(
        title: "코스를 삭제할까요?",
        confirmLabel: "삭제",
        cancelLabel: "취소",
        description: "삭제하면 되돌릴 수 없어요",
        type: .destructive,
        onConfirm: {},
        onCancel: {}
    )
    .padding()
    .background(RunvealTheme.colors.bg.canvas)
}
