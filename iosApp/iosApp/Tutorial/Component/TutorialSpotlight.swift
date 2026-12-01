import SwiftUI

/// 강조 대상을 재는 기준 좌표계 — 무대 전체를 덮는 **하나**다.
enum TutorialStage {
    static let space = "tutorialStage"
}

/// 강조 대상의 사각형을 무대 좌표로 올려 보내는 통로.
private struct TutorialTargetKey: PreferenceKey {
    static let defaultValue: CGRect? = nil
    static func reduce(value: inout CGRect?, nextValue: () -> CGRect?) {
        value = nextValue() ?? value
    }
}

/// 말풍선 크기를 올려 보내는 통로 — 꼬리 위치를 **재서** 계산하려고 쓴다.
private struct TutorialBubbleSizeKey: PreferenceKey {
    static let defaultValue: CGSize = .zero
    static func reduce(value: inout CGSize, nextValue: () -> CGSize) {
        let next = nextValue()
        if next != .zero { value = next }
    }
}

extension View {
    /// 무대 안에서 **여기가 강조 대상**이라고 표시한다. 한 단계에 하나만 쓴다.
    ///
    /// 사각형은 [TutorialStage.space] 좌표계로 잰다 — **바로 위 부모가 아니다.** 부모 기준으로
    /// 재면 하단 버튼 줄처럼 여러 겹 안에 박힌 요소에서 **좌표가 통째로 어긋나** 링이 엉뚱한 데
    /// 뜬다(Android가 기기 확인 전에 잡은 버그다).
    func tutorialHighlightTarget() -> some View {
        background {
            GeometryReader { geometry in
                Color.clear.preference(
                    key: TutorialTargetKey.self,
                    value: geometry.frame(in: .named(TutorialStage.space))
                )
            }
        }
    }
}

/**
 튜토리얼 한 단계의 틀 — **무대(가짜 화면) + 스크림 + 강조 + 말풍선**을 한자리에서 조립한다.

 ```
 TutorialSpotlight(bubbleText: "달린 길만큼 동네가 밝혀져요\\n먼저 코스를 만들어볼까요?") {
     ZoomedInMapOverlay(...)            // 무대: 실제 앱 컴포넌트에 가짜 값
         .tutorialHighlightTarget()     // 강조할 자리에 표시만
 } highlight: {
     MapActionButton(...)               // 스크림 위에 같은 컴포넌트를 한 번 더
 }
 ```

 **강조는 구멍 뚫기가 아니라 다시 그리기다.** 마스크로 뚫으면 아래 컴포넌트가 비쳐 눌린 상태·
 그림자까지 같이 보인다. 무대에서 **대상 사각형만 재고** 스크림 위에 **같은 컴포넌트를 그 자리에
 한 번 더** 그린다 — 픽셀이 정확히 겹치고, 밝아진 쪽이 탭도 받는다.

 **말풍선은 직접 만든다.** 꼬리가 대상 가운데를 가리키려면 **잰 말풍선 너비**가 필요해서,
 바깥에서 받은 뷰로는 꼬리 위치를 정할 수 없다.
 */
struct TutorialSpotlight<Stage: View, Highlight: View>: View {

    let bubbleText: String
    @ViewBuilder let stage: Stage
    /// 스크림 위에 다시 그릴 것 — 무대에 표시한 그 컴포넌트와 **같은 것**이어야 한다.
    @ViewBuilder let highlight: Highlight

    /// 말풍선이 대상의 **위**에 서면 `.bottom`(꼬리가 아래), **아래**에 서면 `.top`.
    var bubbleEdge: TutorialBubbleTailEdge = .bottom

    /**
     강조 대상에 **링을 두를지.**

     TU_02처럼 대상이 이미 금색 버튼이면 시안에 **링이 없다** — 다시 그린 것만으로 충분히 밝아서다.
     링을 넣으면 시안에 없는 테두리가 생긴다.
     */
    var showsRing = true

    /// 링의 모서리 반경 — nil이면 알약이다. TU_03처럼 시안이 라운드 사각으로 그린 자리에서만 준다
    /// (`TutorialHighlightRing.cornerRadius`).
    var ringCornerRadius: CGFloat?

    /// 링을 대상 바깥으로 벌리는 양 — TU_03 시안은 카드 **바깥 1**에 그린다.
    var ringOutset: CGFloat = 0

    @State private var targetRect: CGRect?
    @State private var bubbleSize: CGSize = .zero

    /// 꼬리 끝과 대상 사이 틈 — 지도 위 마커를 가리키는 단계와 같은 값을 쓴다
    /// (`TutorialStyle.bubbleTailGap`).
    private static var bubbleGap: CGFloat { TutorialStyle.bubbleTailGap }

    var body: some View {
        GeometryReader { stageGeometry in
            ZStack(alignment: .topLeading) {
                stage

                if let rect = targetRect {
                    // **40%**다 — `colors.bg.scrim`(60%)이 아니다(`TutorialStyle.scrim` 참고).
                    TutorialStyle.scrim.ignoresSafeArea()

                    highlight
                        .frame(width: rect.width, height: rect.height)
                        .offset(x: rect.minX, y: rect.minY)

                    if showsRing {
                        TutorialHighlightRing(
                            size: rect.size,
                            cornerRadius: ringCornerRadius,
                            outset: ringOutset
                        )
                        .offset(x: rect.minX, y: rect.minY)
                    }

                    bubbleView(target: rect, stageWidth: stageGeometry.size.width)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
        .coordinateSpace(name: TutorialStage.space)
        .onPreferenceChange(TutorialTargetKey.self) { targetRect = $0 }
        .onPreferenceChange(TutorialBubbleSizeKey.self) { bubbleSize = $0 }
    }

    private func bubbleView(target: CGRect, stageWidth: CGFloat) -> some View {
        let x = bubbleX(target: target, stageWidth: stageWidth)
        return TutorialBubble(
            text: bubbleText,
            tailEdge: bubbleEdge,
            tailPosition: tailPosition(target: target, bubbleX: x)
        )
        .background {
            GeometryReader { geometry in
                Color.clear.preference(key: TutorialBubbleSizeKey.self, value: geometry.size)
            }
        }
        .offset(x: x, y: bubbleY(target: target))
    }

    /// 말풍선 왼쪽 자리 — 대상 가운데에 맞추되 **좌우 화면 여백 안에 머문다.**
    private func bubbleX(target: CGRect, stageWidth: CGFloat) -> CGFloat {
        let margin = RunvealLayout.marginScreen
        let centered = target.midX - bubbleSize.width / 2
        let rightLimit = max(margin, stageWidth - margin - bubbleSize.width)
        return min(max(centered, margin), rightLimit)
    }

    private func bubbleY(target: CGRect) -> CGFloat {
        switch bubbleEdge {
        case .bottom: return target.minY - bubbleSize.height - Self.bubbleGap
        case .top: return target.maxY + Self.bubbleGap
        }
    }

    /**
     꼬리의 가로 위치(0~1) — **잰 너비로 계산한다.**

     말풍선이 여백에 걸려 밀리면 가운데 정렬이 깨지는데, 그때도 꼬리는 대상을 가리켜야 한다.
     시안 비율을 그대로 박으면 글꼴·기기에 따라 너비가 달라질 때 꼬리가 대상에서 벗어난다.
     */
    private func tailPosition(target: CGRect, bubbleX: CGFloat) -> CGFloat {
        let travel = bubbleSize.width - TutorialBubble.tailWidth
        guard travel > 0 else { return 0.5 }
        let tailLeft = target.midX - bubbleX - TutorialBubble.tailWidth / 2
        return min(max(tailLeft / travel, 0), 1)
    }
}
