import SwiftUI

/// Figma 효과 한 겹. RunvealEffects(자동 생성)의 shadow 토큰이 이 타입의 배열이다.
/// blur는 Figma 값 그대로라 기기에서 눈으로 한 번 맞춰야 할 수 있다.
struct RunvealShadow {
    let color: Color
    let blur: CGFloat
    var offsetX: CGFloat = 0
    var offsetY: CGFloat = 0
    var spread: CGFloat = 0
    /// true면 안쪽 빛(inner shadow)
    var inset: Bool = false
    /// Figma LINEAR_DODGE = .plus
    var blendMode: BlendMode = .normal
}

extension View {
    /// 바깥 빛(inset = false)만 그린다.
    /// `someView.runvealDropShadow(RunvealEffects.glowGold)`
    func runvealDropShadow(_ layers: [RunvealShadow]) -> some View {
        layers.filter { !$0.inset }.reduce(AnyView(self)) { view, layer in
            AnyView(view.shadow(color: layer.color, radius: layer.blur, x: layer.offsetX, y: layer.offsetY))
        }
    }

    /// TODO: 진짜 inner shadow는 SwiftUI 기본 API로 불가 (Android는 Modifier.innerShadow로 구현됨).
    /// 현재는 no-op — UIKit CALayer 기반 구현이나 별도 라이브러리 도입 시 교체.
    func runvealInnerShadow(_ layers: [RunvealShadow]) -> some View {
        self
    }

    /// 글래스 표면 — **뒤 배경을 블러로 흐리고** 그 위에 반투명 면과 1pt 테두리를 얹는다.
    ///
    /// 시안 `effect/glass`: 배경 `surface/default`(#272626 **50%**) + 테두리 `border/default` 1px,
    /// 블러 반경 13(`RunvealEffects.glassBlur`). 계속 떠 있는 요소(탭바, 지도 위 버튼, 토글, 칩,
    /// 패널, 다이얼로그)가 이걸 쓴다 — **토스트·바텀시트는 불투명**(`surface/raised`)이라 제외다.
    ///
    /// **블러는 `.ultraThinMaterial`로 낸다.** SwiftUI에는 **반경을 숫자로 주는 배경 블러가 없고**
    /// Material 단계(ultraThin~ultraThick)만 있어서 13을 그대로 넣을 자리가 없다. 위에
    /// `surface/default`를 얹으므로 Material 자체 틴트는 가장 옅은 단계여야 한다.
    ///
    /// **`RunvealEffects.glassFallbackSurface`는 쓰지 않는다.** 그건 블러를 못 쓰는
    /// **Android 12 미만**용으로 불투명도를 0.85까지 올린 대체값이고, 같은 이유로 디자이너가 준
    /// `surface/floating-aos`도 **Android 전용**이다. iOS는 진짜 블러가 되니 시안 값 50%를 쓴다.
    /// 토큰 생성기에 플랫폼 필터가 없어 Swift에도 그 상수들이 생기지만 **안 쓰는 값**이다.
    ///
    /// 테두리는 `border/default`다 — `border/subtle`의 설명이 "글래스 카드 가장자리 하이라이트"여서
    /// 헷갈리지만, `effect/glass.blur`와 시안 `Overlay/Dialog` 둘 다 `border/default`를 가리킨다
    /// (`RunvealDialog`가 그 값을 직접 쓰고 있었다).
    /// - Parameter border: 테두리 색. `nil`이면 `border/default`다. 선택 상태에서 테두리만 강조색이
    ///   되는 자리(`RunvealCourseCard`)가 있어 열어 둔다 — 그 자리도 블러는 같이 받아야 한다.
    func runvealGlass<S: Shape>(_ shape: S, border: Color? = nil) -> some View {
        self
            // `.background`는 뒤에 붙는 쪽이 **더 아래**에 깔린다 — Material이 맨 아래, 그 위에 틴트.
            .background(RunvealTheme.colors.surface.default, in: shape)
            .background(.ultraThinMaterial, in: shape)
            .overlay(shape.stroke(border ?? RunvealTheme.colors.border.default, lineWidth: 1))
    }
}
