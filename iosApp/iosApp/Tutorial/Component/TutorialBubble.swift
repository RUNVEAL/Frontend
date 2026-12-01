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
/// 꼬리가 붙는 변 — 말풍선이 대상 **위**에 있으면 `.bottom`, **아래**에 있으면 `.top`이다.
///
/// `TutorialBubble` 안에 두지 않는 건 `TutorialSpotlight`가 이 타입을 인자로 받기 때문이다 —
/// 제네릭 타입 안에 중첩하면 쓰는 쪽이 제네릭 인자까지 적어야 한다.
enum TutorialBubbleTailEdge {
    case top
    case bottom
}

struct TutorialBubble: View {
    /**
     문구 — **일부만 굵을 수 있어서 `AttributedString`이다.**

     TU_04 ②의 `새로운 길`이 시안에서 볼드다. 대부분의 단계는 평문이라 `String`을 받는 init이
     따로 있고, 그쪽은 쓰는 자리에서 감쌀 것이 없다(Android도 `AnnotatedString`으로 같이 바꿨다).
     */
    let text: AttributedString
    var tailEdge: TutorialBubbleTailEdge = .bottom
    /// 꼬리의 가로 위치 — `0`이 왼쪽 끝, `0.5`가 가운데, `1`이 오른쪽 끝이다.
    ///
    /// 시안은 단계마다 다르다(TU_04는 가운데, TU_01은 왼쪽 치우침) — 말풍선이 강조 대상을
    /// 가리켜야 해서 본체 위치와 따로 논다.
    var tailPosition: CGFloat = 0.5

    init(text: AttributedString, tailEdge: TutorialBubbleTailEdge = .bottom, tailPosition: CGFloat = 0.5) {
        self.text = text
        self.tailEdge = tailEdge
        self.tailPosition = tailPosition
    }

    /// 평문 — TU_04 ②만 빼고 전부 이쪽이다.
    init(text: String, tailEdge: TutorialBubbleTailEdge = .bottom, tailPosition: CGFloat = 0.5) {
        self.init(text: AttributedString(text), tailEdge: tailEdge, tailPosition: tailPosition)
    }

    /// 시안 값. `RunvealRadius`에 20이 없어 그대로 쓴다(이 저장소가 13·9·60을 다루는 방식과 같다).
    private static let cornerRadius: CGFloat = 20
    /// 꼬리 폭 — 꼬리 위치를 계산하는 쪽(`TutorialSpotlight`)이 알아야 해서 공개한다.
    static let tailWidth: CGFloat = 16
    private static let tailHeight: CGFloat = 9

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
            // 뷰 수준 폰트는 **속성이 없는 구간**에만 걸린다 — 굵게 지정한 구간은 자기 font를
            // 들고 있어 그대로 남는다(`TutorialStrings.bubbleRunningGrow`).
            .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
            .foregroundStyle(colors.text.onInverse)
            .multilineTextAlignment(.center)
            // 폴더 규칙 — `TutorialTextMetrics` 참고. 두 줄 기준 전체 높이가 시안대로 66이 된다.
            .tutorialLineHeight(TutorialTextMetrics.bodyMRegular)
            .padding(.horizontal, RunvealSpacing.space16)
            .padding(.vertical, RunvealSpacing.space12)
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
            ZStack {
                // 채움 — 본체와 같은 면 색이라 맞닿는 변에 이음선이 생기지 않는다.
                TailShape()
                    .fill(RunvealTheme.colors.surface.inverse)
                // 테두리는 **비스듬한 두 변에만** 긋는다.
                //
                // Android는 본체와 꼬리를 **path 하나**로 그려서 테두리가 꼬리를 돌아 나간다.
                // 여기서는 꼬리를 `.overlay`로 따로 얹는데, 닫힌 삼각형을 그대로 stroke하면
                // **밑변이 본체 테두리 위에 겹쳐 그어진다.** 그 선은 본체 면과 같은 색 위에
                // 6%로 얹히는 것이라 눈에 안 띄지만, 굳이 두 번 그을 이유가 없다. 열린 경로로
                // 두 변만 그으면 **보이는 결과가 Android와 같다.**
                TailShape(sidesOnly: true)
                    .stroke(RunvealTheme.colors.border.subtle, lineWidth: 1)
            }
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

/// 말풍선 꼬리 — 아래를 가리키는 16x9 삼각형. 시안 에셋이 `M0 0 H16 L8 9 Z` 하나뿐이라
/// 그림을 쓰지 않고 좌표로 그린다.
private struct TailShape: Shape {
    /// `true`면 **비스듬한 두 변만** 그린다(밑변 없음) — 테두리용 열린 경로.
    var sidesOnly = false

    func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: CGPoint(x: rect.minX, y: rect.minY))
            if sidesOnly {
                path.addLine(to: CGPoint(x: rect.midX, y: rect.maxY))
                path.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
            } else {
                path.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
                path.addLine(to: CGPoint(x: rect.midX, y: rect.maxY))
                path.closeSubpath()
            }
        }
    }
}

#Preview {
    VStack(spacing: 40) {
        TutorialBubble(text: "달린 길만큼 동네가 밝혀져요\n먼저 코스를 만들어볼까요?", tailEdge: .bottom, tailPosition: 0.15)
        TutorialBubble(text: "화면을 터치해\n직접 만든 코스를 보며 달려보세요", tailEdge: .top)
        // TU_04 ② — `새로운 길`만 굵다.
        TutorialBubble(text: TutorialStrings.bubbleRunningGrow, tailEdge: .bottom)
    }
    .padding(40)
    .frame(maxWidth: .infinity, maxHeight: .infinity)
    .background(RunvealTheme.colors.bg.canvas)
}
