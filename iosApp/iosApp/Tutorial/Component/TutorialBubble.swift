import SwiftUI

/**
 튜토리얼 말풍선 — 시안 컴포넌트 `Tutorial Bubble`(`1975:38057`).

 밝은 면(`surface/inverse`)에 어두운 글자를 얹고, 가리키는 쪽 변에 작은 삼각 꼬리가 붙는다.
 **디자인시스템이 아니라 feature에 둔다** — 튜토리얼 7단계 밖에서는 쓰이지 않고, 꼬리 방향과
 위치가 각 단계의 강조 대상에 묶여 있다. `core:designsystem`에도 말풍선·툴팁류가 하나도 없다
 (Android와 같은 판단).

 꼬리는 **그림을 쓰지 않고 직접 그린다.** 시안 에셋이 `M0 0 H16 L8 9 Z` 삼각형 하나뿐이라
 (16x9, 채움은 본체와 같은 `neutral/50`, 테두리도 같은 `border/subtle`) 좌표 세 개로 정확히
 재현된다 — 7일이면 만료되는 Figma 에셋 URL에 묶이거나 아이콘 파이프라인에 파일을 하나 더
 넣을 이유가 없다.
 */
struct TutorialBubble: View {
    /// 꼬리가 붙는 변 — 말풍선이 대상 **위**에 있으면 `.bottom`, **아래**에 있으면 `.top`이다.
    enum TailEdge {
        case top
        case bottom
    }

    let text: String
    var tailEdge: TailEdge = .bottom
    /// 꼬리의 가로 위치 — `0`이 왼쪽 끝, `0.5`가 가운데, `1`이 오른쪽 끝이다.
    ///
    /// 시안은 단계마다 다르다(TU_04는 가운데, TU_01은 왼쪽 치우침) — 말풍선이 강조 대상을
    /// 가리켜야 해서 본체 위치와 따로 논다.
    var tailPosition: CGFloat = 0.5

    /// 시안 값. `RunvealRadius`에 20이 없어 그대로 쓴다(이 저장소가 13·9·60을 다루는 방식과 같다).
    private static let cornerRadius: CGFloat = 20
    private static let tailWidth: CGFloat = 16
    private static let tailHeight: CGFloat = 9

    // MARK: - lineHeight 국소 보정
    //
    // **`runvealTextStyle`은 토큰의 lineHeight를 적용하지 않는다**(글꼴과 자간만 준다). 그래서
    // 시안대로 두면 두 줄 말풍선이 Android보다 **6.6pt 납작해진다**(전체 높이 59.4 vs 66).
    // 첫 실행 화면이고 두 줄이 기본이라 차이가 가장 잘 보이는 자리여서, **여기서만** 메운다.
    //
    // ⚠ **디자인시스템이 lineHeight를 제대로 적용하게 되면 이 보정을 빼야 한다** — 안 빼면
    // 양쪽에서 더해져 말풍선만 커진다. 보정이 사는 곳은 이 파일 하나뿐이다.

    /// 시안 `body/m-regular`의 lineHeight.
    private static let designLineHeight: CGFloat = 20
    /// Pretendard Regular 14pt의 자연 줄높이 — 글꼴 파일 실측값
    /// (`(ascent 1950 + |descent| 494) / upm 2048 × 14`). 추정이 아니다.
    private static let naturalLineHeight: CGFloat = 16.71
    /// 줄과 줄 **사이**에 모자란 양.
    private static let lineGap = designLineHeight - naturalLineHeight
    /// 첫 줄 위·마지막 줄 아래에 모자란 양 — Figma의 줄 상자는 남는 높이를 글자 위아래로 **절반씩**
    /// 나눠 갖는데 SwiftUI `.lineSpacing`은 **사이에만** 넣는다. 그 절반씩을 여백으로 되돌린다.
    private static let halfLeading = (designLineHeight - naturalLineHeight) / 2

    /// 시안 `drop-shadow 0 4px 5px rgba(0,0,0,0.3)`.
    ///
    /// `RunvealEffects`에 없다 — 토큰이 아니라 이 컴포넌트에 직접 걸린 효과여서 생성 파일에
    /// 안 들어온다. 그래서 여기서 만든다.
    private static let dropShadow = [
        RunvealShadow(color: Color(.sRGB, white: 0, opacity: 0.3), blur: 5, offsetY: 4),
    ]

    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: Self.cornerRadius) }

    var body: some View {
        let colors = RunvealTheme.colors
        return Text(text)
            .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
            .foregroundStyle(colors.text.onInverse)
            .multilineTextAlignment(.center)
            .lineSpacing(Self.lineGap)
            .padding(.horizontal, RunvealSpacing.space16)
            .padding(.vertical, RunvealSpacing.space12 + Self.halfLeading)
            .background(colors.surface.inverse, in: shape)
            .overlay(shape.stroke(colors.border.subtle, lineWidth: 1))
            // 꼬리는 **본체 밖**에 그린다 — `.overlay`는 레이아웃 크기를 바꾸지 않으므로 말풍선이
            // 차지하는 자리는 본체 그대로다. 부모가 꼬리까지 포함해 배치할 필요가 없다.
            .overlay { tail }
            // **꼬리까지 같이** 그림자를 받는다 — 본체에만 걸면 꼬리가 종이처럼 떠 보인다.
            // 그래서 꼬리를 얹은 **뒤에** 건다.
            .runvealDropShadow(Self.dropShadow)
    }

    private var tail: some View {
        GeometryReader { geometry in
            Path { path in
                path.move(to: .zero)
                path.addLine(to: CGPoint(x: Self.tailWidth, y: 0))
                path.addLine(to: CGPoint(x: Self.tailWidth / 2, y: Self.tailHeight))
                path.closeSubpath()
            }
            .fill(RunvealTheme.colors.surface.inverse)
            .frame(width: Self.tailWidth, height: Self.tailHeight)
            // 아래를 가리키는 모양으로 그려 두고, 위쪽 변이면 뒤집는다(시안도 같은 조각을
            // `-scale-y-100`으로 돌려 쓴다).
            .scaleEffect(y: tailEdge == .top ? -1 : 1)
            .offset(
                x: (geometry.size.width - Self.tailWidth) * tailPosition,
                y: tailEdge == .bottom ? geometry.size.height : -Self.tailHeight
            )
        }
    }
}

#Preview {
    VStack(spacing: 40) {
        TutorialBubble(text: "달린 길만큼 동네가 밝혀져요\n먼저 코스를 만들어볼까요?", tailEdge: .bottom, tailPosition: 0.15)
        TutorialBubble(text: "화면을 터치해\n직접 만든 코스를 보며 달려보세요", tailEdge: .top)
    }
    .padding(40)
    .frame(maxWidth: .infinity, maxHeight: .infinity)
    .background(RunvealTheme.colors.bg.canvas)
}
