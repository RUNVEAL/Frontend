import SharedLogic
import SwiftUI

/// 홈 토글 인덱스 — 0 길 단위, 1 동네 단위(`ZoomedInMapOverlay`와 같은 순서).
enum TutorialToggle {
    static let road = 0
    static let dong = 1
}

/// 시안에서 현위치 점이 화면 한가운데보다 조금 아래에 있다(헤더가 위를 가려서).
private let currentLocationOffsetY: CGFloat = 19

/**
 홈 화면 단계(TU_01 · TU_05 · TU_06 · TU_07)가 공통으로 쓰는 무대.

 **홈 화면을 베끼지 않고 [ZoomedInMapOverlay]를 그대로 가져다 쓴다** — 튜토리얼에서 본 모양이
 앱에 그대로 있어야 가르친 게 맞아떨어지고, 복사해 두면 홈이 바뀔 때 조용히 갈린다.

 강조·스크림·말풍선은 [TutorialSpotlight]가 맡는다(단계마다 같은 틀이라 거기 모았다). 강조 대상
 넷(탐험률 블록 · 코스 만들기 · 그 아이콘 원 · 동네 단위 세그먼트)은 **단계와 무관하게 늘 잰다** —
 어느 걸 밝히고 어디에 링을 두를지는 [highlightKeys]·[ringKey]가 정하므로, 재는 쪽에 분기를
 두지 않는다.

 **지도 상태를 받는다.** 길 단위(TU_01·TU_05)와 동네 단위(TU_06·TU_07)의 줌이 달라서, 만드는 건
 각 단계가 하고 여기서는 쓰기만 한다(`@StateObject` 기본값은 다른 프로퍼티를 참고할 수 없다).
 */
struct TutorialHomeStage: View {
    @ObservedObject var mapState: RunvealMapState

    /// 동 이름 앞 꼬리표 — TU_01~04는 "현위치", TU_05부터 "내 동네".
    let tagLabel: String
    let dongName: String
    let ratePercent: Int
    let exploredKm: Double
    let totalKm: Double
    let toggleIndex: Int
    let onTap: () -> Void

    /// 동 경계·빛 오버레이. 길 단위 단계(TU_01·TU_05)는 주지 않는다.
    var dongOverlay: RunvealDongOverlayBundle?
    var scrim = false
    var highlightKeys: [String] = []
    var ringKey: String?
    var bubbleText: String?
    var bubbleKey: String?
    var bubbleEdge: TutorialBubbleTailEdge = .bottom
    var bubbleTarget: CGRect?

    var body: some View {
        TutorialSpotlight(
            stage: { drawsMap in stageContent(drawsMap: drawsMap) },
            scrim: scrim,
            highlightKeys: highlightKeys,
            ringKey: ringKey,
            bubbleText: bubbleText,
            bubbleKey: bubbleKey,
            bubbleEdge: bubbleEdge,
            bubbleTarget: bubbleTarget
        )
    }

    /// [drawsMap]이 false인 copy는 스크림 위에 **강조 사각형만 남기고 잘려** 올라간다.
    private func stageContent(drawsMap: Bool) -> some View {
        ZStack {
            if drawsMap {
                ZStack {
                    RunvealMap(state: mapState, overlay: dongOverlay)
                        // TU_02와 같은 이유로 못 만지게 한다 — 카메라가 고정이라는 게 전제고,
                        // 지도 자리의 탭도 화면 탭 제스처로 내려가야 한다.
                        .allowsHitTesting(false)
                    // 현위치 점은 실제 위치가 아니라 시안 자리에 그린다 — 튜토리얼은 권한·GPS를
                    // 타지 않는다. 기준이 **지도 전체**여야 해서 지도와 한 묶음으로 safe area를 벗어난다.
                    RunvealMapMarker(type: .current)
                        .offset(y: currentLocationOffsetY)
                }
                .ignoresSafeArea()
            }

            ZoomedInMapOverlay(
                dongName: dongName,
                tagLabel: tagLabel,
                ratePercent: ratePercent,
                exploredKm: exploredKm,
                totalKm: totalKm,
                selectedToggleIndex: toggleIndex,
                // 튜토리얼은 어디를 눌러도 다음으로 넘어간다 — 홈처럼 동작하지는 않는다.
                onToggleSelect: { _ in onTap() },
                onDongClick: onTap,
                onCreateCourseClick: onTap,
                onRunStartClick: onTap,
                onMyLocationClick: onTap,
                exploredBackground: AnyView(
                    Color.clear.tutorialHighlightTarget(TutorialAnchors.summary)
                ),
                createCourseBackground: AnyView(
                    Color.clear.tutorialHighlightTarget(TutorialAnchors.createCourse)
                ),
                createCourseIconBackground: AnyView(
                    Color.clear.tutorialHighlightTarget(TutorialAnchors.createCourseIcon)
                ),
                toggleSegmentBackground: { index in
                    guard index == TutorialToggle.dong else { return nil }
                    return AnyView(Color.clear.tutorialHighlightTarget(TutorialAnchors.dongSegment))
                }
            )
            // 하단 컨트롤 줄을 들어올리는 건 앱이 이미 가진 장치를 그대로 쓴다 — 홈에서 위치 안내
            // 배너가 탭바 위에 얹힐 때 쓰는 값이다.
            .environment(\.runvealMapOverlayBottomInset, TutorialBottomLift.home)

            VStack {
                Spacer()
                RunvealTabBar(items: Self.tabItems, selectedIndex: 0) { _ in onTap() }
                    .padding(.horizontal, RunvealLayout.marginScreen)
                    .padding(.vertical, RunvealSpacing.space8)
                    // "튜토리얼 건너뛰기" 자리를 비운다 — 앱 화면엔 없는 버튼이다.
                    .padding(.bottom, TutorialBottomLift.home)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    /// 탭바는 홈과 같은 네 칸이고 홈이 선택돼 있다 — 문구·아이콘도 홈에서 그대로 가져온다.
    private static let tabItems: [RunvealTabItemSpec] = [
        RunvealTabItemSpec(icon: RunvealIcons.home, label: HomeStrings.tabHome),
        RunvealTabItemSpec(icon: RunvealIcons.course, label: HomeStrings.tabCourse),
        RunvealTabItemSpec(icon: RunvealIcons.record, label: HomeStrings.tabRecord),
        RunvealTabItemSpec(icon: RunvealIcons.my, label: HomeStrings.tabMy),
    ]
}
