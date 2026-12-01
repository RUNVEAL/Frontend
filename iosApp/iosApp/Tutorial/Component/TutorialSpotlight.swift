import SwiftUI

/// 강조 대상을 재는 기준 좌표계 — 무대 전체를 덮는 **하나**다.
enum TutorialStage {
    static let space = "tutorialStage"
}

/// 강조 대상 이름 — 무대가 표시할 때와 [TutorialSpotlight]에 넘길 때 **같은 문자열**을 써야 한다.
/// Android `TutorialAnchors`와 같은 목록이다.
enum TutorialAnchors {
    /// TU_01 — 홈 하단 "코스 만들기" 버튼(아래 라벨까지 한 덩어리). **밝아지는 범위**다.
    static let createCourse = "createCourse"
    /// TU_01 — 그 버튼의 **아이콘 원(52x52)**. 강조 링은 라벨을 감싸지 않는다(시안 `3072:34472`).
    static let createCourseIcon = "createCourseIcon"
    /// TU_05 — 홈 상단 요약 줄의 **`N% 탐험했어요` 블록**(시안 `3072:34276`, 160x33). 카드 전체가
    /// 아니다 — 시안은 그 블록만 스크림 위로 올린다.
    static let summary = "summary"
    /// TU_05 — 홈 토글의 "동네 단위" 세그먼트.
    static let dongSegment = "dongSegment"
    /// TU_02 — 코스 만들기 패널의 "경로 추천 받기" 버튼.
    static let recommend = "recommend"
    /// TU_03 — 추천 결과의 코스 A 카드.
    static let courseCard = "courseCard"
}

/// 강조 대상들의 사각형을 무대 좌표로 올려 보내는 통로 — **이름 → 사각형**이다.
///
/// 한 단계에 둘이 밝아지는 자리가 있다(TU_05는 요약 줄과 세그먼트를 **둘 다** 밝힌다). 그래서
/// 하나만 들고 있지 않고 이름을 붙여 모은다 — Android `TutorialBoundsScope`와 같은 모양이다.
private struct TutorialTargetsKey: PreferenceKey {
    static let defaultValue: [String: CGRect] = [:]
    static func reduce(value: inout [String: CGRect], nextValue: () -> [String: CGRect]) {
        value.merge(nextValue()) { _, next in next }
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
    /// 무대 안에서 **여기가 [key] 강조 대상**이라고 표시한다.
    ///
    /// 사각형은 [TutorialStage.space] 좌표계로 잰다 — **바로 위 부모가 아니다.** 부모 기준으로
    /// 재면 하단 버튼 줄처럼 여러 겹 안에 박힌 요소에서 **좌표가 통째로 어긋나** 링이 엉뚱한 데
    /// 뜬다(Android가 기기 확인 전에 잡은 버그다).
    ///
    /// 무대를 두 번 그려도(스크림 위 copy) 두 copy가 같은 자리에 놓이므로 **같은 값이 올라온다** —
    /// 나중 값이 앞 값을 덮을 뿐 결과가 달라지지 않는다.
    func tutorialHighlightTarget(_ key: String) -> some View {
        background {
            GeometryReader { geometry in
                Color.clear.preference(
                    key: TutorialTargetsKey.self,
                    value: [key: geometry.frame(in: .named(TutorialStage.space))]
                )
            }
        }
    }
}

/**
 튜토리얼 한 단계의 틀 — **무대(가짜 화면) + 스크림 + 강조 + 말풍선**을 한자리에서 조립한다.

 ```
 TutorialSpotlight(
     stage: { ZoomedInMapOverlay(...) },               // 무대: 실제 앱 컴포넌트에 가짜 값
     highlightKeys: [TutorialAnchors.createCourse],
     ringKey: TutorialAnchors.createCourse,
     bubbleText: "...",
     bubbleKey: TutorialAnchors.createCourse
 )
 ```

 **강조는 구멍 뚫기가 아니라 다시 그리기다.** 마스크로 뚫으면 아래 컴포넌트가 비쳐 눌린 상태·
 그림자까지 같이 보인다. 그래서 스크림 위에 **무대를 한 번 더 그리고 강조 사각형만 남기고
 잘라낸다** — 두 copy가 같은 뷰·같은 값이라 픽셀이 정확히 겹치고, 밝아진 쪽이 탭도 받는다
 (Android `clipToHighlights`와 같은 수법이다).

 **무대에 지도가 없다.** 지도는 `TutorialScreen`이 **하나만** 들고 무대 뒤에 깔고, 무대는 카메라와
 레이어만 선언한다 — 그래서 무대를 두 번 그려도 MapLibre 뷰가 늘지 않는다. 전에는 무대가
 `drawsMap`을 받아 첫 copy에만 지도를 그렸는데, **단계마다 지도를 새로 만드는 게 전환을 끊는
 원인이어서**(Android 실측: 첫 전체 렌더까지 480~940ms) 소유권을 화면으로 올렸다. 그 플래그는
 더 필요하지 않아 걷어냈다.

 **말풍선은 직접 만든다.** 꼬리가 대상 가운데를 가리키려면 **잰 말풍선 너비**가 필요해서,
 바깥에서 받은 뷰로는 꼬리 위치를 정할 수 없다.

 ⚠ **MapLibre 레이어는 스크림 위로 올라오지 못한다.** 두 번째 copy에는 지도가 없으므로 지도 위의
 선·동 빛은 스크림 아래에서 함께 어두워진다. 시안 TU_03은 코스 A 선도 밝히는데 iOS는 카드만
 밝아진다(2026-12-01 확정 — 지도 스냅샷을 떠서 올리는 건 훨씬 큰 작업이다).
 */
struct TutorialSpotlight<Stage: View>: View {

    /// 무대 — **두 번 그린다**(한 번은 바탕, 한 번은 스크림 위에 잘려서). 지도는 여기 없다.
    @ViewBuilder let stage: Stage

    /// 화면을 어둡게 덮을지. TU_06처럼 스크림 없이 말풍선만 띄우는 단계가 있다.
    var scrim = true

    /// 스크림 위에 다시 그려 밝힐 대상들. 비어 있으면 **두 번째 copy를 아예 그리지 않는다** —
    /// 다시 그릴 게 없는데 올리면 화면 전체가 스크림 위로 올라와 어두워진 효과가 사라진다(TU_07).
    var highlightKeys: [String] = []

    /// 링을 두를 대상. 대상이 이미 금색 버튼인 단계(TU_02)는 시안에 링이 없어서 nil이다.
    var ringKey: String?
    /// 링의 모서리 반경 — nil이면 알약이다(`TutorialHighlightRing.cornerRadius`).
    var ringCornerRadius: CGFloat?
    /// 링을 대상 바깥으로 벌리는 양 — TU_03 시안은 카드 **바깥 1**에 그린다.
    var ringOutset: CGFloat = 0

    /// 말풍선 문구. nil이면 말풍선이 없다(TU_07은 가운데 카드가 그 자리를 맡는다).
    var bubbleText: String?
    /// 말풍선이 가리킬 대상.
    var bubbleKey: String?
    /// 말풍선이 대상의 **위**에 서면 `.bottom`(꼬리가 아래), **아래**에 서면 `.top`.
    var bubbleEdge: TutorialBubbleTailEdge = .bottom
    /// 가리킬 자리를 좌표로 직접 줄 때 — TU_06처럼 대상이 UI 요소가 아니라 **지도 위 한 점**일 때다.
    /// 주면 [bubbleKey]보다 이 값이 이긴다.
    var bubbleTarget: CGRect?

    /**
     **눌러야 하는 대상** — 그 사각형만 탭을 받는다.

     nil이면 무대 전체가 받는다(TU_06·TU_07처럼 가리키는 버튼이 없는 단계). 금색 글로우가 걸린
     것을 눌러야 넘어가게 하려는 것이고(2026-12-01 사용자 결정), 그래서 **무대는 탭을 아예 받지
     않는다** — 무대 안 컨트롤에 걸린 `onTap`은 닿지 않는 자리가 된다(그 배선을 지우지 않은 건
     무대가 앱 화면과 같은 모양이어야 하고, 히트 테스트를 되살리면 그대로 동작해야 해서다).

     ⚠ **스크림 위에 다시 그린 copy가 탭을 받으면 규칙이 두 군데로 갈라진다.** Android가 실기에서
     밟은 함정이다 — 그쪽 copy가 자기 `clickable`을 들고 있어서 **TU_05에서 밝아진 요약 줄을 눌러도
     넘어갔다**(요약 줄은 밝지만 링은 세그먼트에만 있다). iOS는 **두 copy가 들어 있는 ZStack 전체에
     `allowsHitTesting(false)`를 걸고** 탭받이를 그 **밖(overlay)** 에 두어서 그런 틈이 없다 —
     z순서에 기대지 않고 subtree를 통째로 끈 것이라, 밝은 영역과 탭 영역이 다른 단계(TU_01·TU_05)
     에서도 "어디를 눌러야 하는가"가 [tapKey] 한 자리로만 정해진다.
     */
    var tapKey: String?
    /// 그 탭이 할 일 — 보통 다음 단계로 간다. 디졸브 전에는 화면 쪽 잠금이 막는다.
    var onTap: () -> Void = {}

    /// 딤·링·말풍선이 올라온 정도 — 화면이 단계마다 0에서 올린다(`TutorialTransition` 참고).
    @Environment(\.tutorialFocusOpacity) private var focusOpacity

    @State private var targets: [String: CGRect] = [:]
    @State private var bubbleSize: CGSize = .zero

    /// 꼬리 끝과 대상 사이 틈 — 지도 위 마커를 가리키는 단계와 같은 값을 쓴다
    /// (`TutorialStyle.bubbleTailGap`).
    private static var bubbleGap: CGFloat { TutorialStyle.bubbleTailGap }

    /// 밝힐 사각형들 — 아직 못 잰 것은 빠진다.
    private var highlightRects: [CGRect] { highlightKeys.compactMap { targets[$0] } }

    /// 말풍선이 가리킬 사각형. 좌표로 직접 받은 쪽이 먼저다.
    private var bubbleAnchor: CGRect? { bubbleTarget ?? bubbleKey.flatMap { targets[$0] } }

    var body: some View {
        GeometryReader { stageGeometry in
            ZStack(alignment: .topLeading) {
                stage

                if scrim {
                    // **40%**다 — `colors.bg.scrim`(60%)이 아니다(`TutorialStyle.scrim` 참고).
                    // 딤도 링·말풍선과 **같은 타이밍에** 올라온다.
                    TutorialStyle.scrim
                        .ignoresSafeArea()
                        .opacity(focusOpacity)

                    if !highlightRects.isEmpty {
                        // **이쪽은 안 숨긴다.** 딤이 0일 때는 밑에 깔린 무대와 같은 그림이라 보이지
                        // 않고, 딤이 올라오면 그 사각형만 어두워지지 않은 것처럼 남는다 — 그래서
                        // 여러 대상을 밝히는 단계(TU_03 카드, TU_05 요약 블록 + 세그먼트)도 딤과
                        // 자동으로 맞물린다. 사각형마다 따로 맞출 게 없다.
                        stage
                            .clipShape(TutorialHighlightRects(rects: highlightRects))
                    }
                }

                // 링과 말풍선은 딤과 **함께** 올라온다.
                if let ring = ringKey.flatMap({ targets[$0] }) {
                    TutorialHighlightRing(
                        size: ring.size,
                        cornerRadius: ringCornerRadius,
                        outset: ringOutset
                    )
                    .offset(x: ring.minX, y: ring.minY)
                    .opacity(focusOpacity)
                }

                if let bubbleText, let anchor = bubbleAnchor {
                    bubbleView(text: bubbleText, target: anchor, stageWidth: stageGeometry.size.width)
                        .opacity(focusOpacity)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            // **무대·강조·말풍선 전부 탭을 받지 않는다** — 받는 건 아래 탭받이 하나뿐이다([tapKey]).
            .allowsHitTesting(false)
            .overlay(alignment: .topLeading) { tapCatcher }
        }
        .coordinateSpace(name: TutorialStage.space)
        .onPreferenceChange(TutorialTargetsKey.self) { targets = $0 }
        .onPreferenceChange(TutorialBubbleSizeKey.self) { bubbleSize = $0 }
    }

    /**
     탭을 받는 자리 — [tapKey]가 있으면 **그 사각형만**, 없으면 무대 전체다.

     아직 못 잰 동안에는 아무것도 없어서 탭이 안 먹는다. 그게 맞다 — 그 시점엔 딤·링도 아직
     안 올라와서 무엇을 누르라는 표시가 없다.
     */
    @ViewBuilder
    private var tapCatcher: some View {
        if let tapKey {
            if let rect = targets[tapKey] {
                Color.clear
                    .frame(width: rect.width, height: rect.height)
                    .contentShape(Rectangle())
                    .onTapGesture { onTap() }
                    .offset(x: rect.minX, y: rect.minY)
            }
        } else {
            Color.clear
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
                .onTapGesture { onTap() }
        }
    }

    private func bubbleView(text: String, target: CGRect, stageWidth: CGFloat) -> some View {
        let x = bubbleX(target: target, stageWidth: stageWidth)
        return TutorialBubble(
            text: text,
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

/// [rects] **안쪽만 남기고** 잘라내는 모양 — 스크림 위에 무대를 한 번 더 그릴 때 쓴다.
///
/// 좌표는 [TutorialStage.space] 기준 절대값이라 `path(in:)`이 받는 사각형을 쓰지 않는다 — 두 번째
/// copy가 무대와 같은 자리·같은 크기로 놓이므로 그 좌표가 그대로 맞는다.
private struct TutorialHighlightRects: Shape {
    let rects: [CGRect]

    func path(in rect: CGRect) -> Path {
        Path { path in
            for highlight in rects {
                path.addRect(highlight)
            }
        }
    }
}
