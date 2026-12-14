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

 **지도를 그리지 않는다.** 지도는 `TutorialScreen`이 하나만 들고 무대 뒤에 깔고, 여기서는
 **카메라만 맞춘다**([mapZoom]) — 길 단위(TU_01·TU_05)와 동네 단위(TU_06·TU_07)의 줌이 다르다.
 카메라를 `onAppear`에서 옮기는 건 그 시점이 **전환의 가장 어두운 지점**이어서다(교체가 거기서
 일어난다).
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

    /**
     이 단계가 볼 줌 — 길 단위 15, 동네 단위 12.5(`TutorialCamera`). 성수동 고정 중심에 그 줌으로 꽂는다.

     **nil이면 카메라를 건드리지 않는다** — 좌표 묶음에 맞춰야 하는 단계가 자기 `onAppear`에서
     직접 `focusOnBounds`를 부른다(TU_05). 여기서 먼저 꽂아 두면 두 번 움직인다.
     */
    var mapZoom: Double? = TutorialCamera.roadZoom
    var scrim = false
    var highlightKeys: [String] = []
    var ringKey: String?
    var bubbleText: String?
    var bubbleKey: String?
    var bubbleEdge: TutorialBubbleTailEdge = .bottom
    var bubbleTarget: CGRect?
    /// **눌러야 하는 대상** — nil이면 화면 전체가 탭을 받는다(`TutorialSpotlight.tapKey`).
    var tapKey: String?

    var body: some View {
        TutorialSpotlight(
            stage: { stageContent },
            scrim: scrim,
            highlightKeys: highlightKeys,
            ringKey: ringKey,
            bubbleText: bubbleText,
            bubbleKey: bubbleKey,
            bubbleEdge: bubbleEdge,
            bubbleTarget: bubbleTarget,
            tapKey: tapKey,
            onTap: onTap
        )
        // 전환의 **가장 어두운 지점**에서 카메라를 **꽂는다**(애니메이션 없음) — 무대가 뜨는 순간이
        // 그 지점이다. 지도를 단계끼리 공유하니 카메라가 이미 앞 단계 자리에 있고, 애니메이션은
        // 페이드 인(150ms)보다 길어서 **밝아진 뒤까지 지도가 혼자 날아가는 게 보인다**(Android가
        // 실측하고 되돌린 자리다 — 지도를 새로 만들던 때는 안 보였으니 공유로 바뀌며 생긴 문제다).
        .onAppear {
            guard let mapZoom else { return }
            mapState.moveTo(
                center: LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
                zoom: mapZoom,
                animated: false
            )
        }
    }

    /// 스크림 위 copy에서는 **강조 사각형만 남고** 잘린다.
    private var stageContent: some View {
        ZStack {
            // 현위치 점은 실제 위치가 아니라 시안 자리에 그린다 — 튜토리얼은 권한·GPS를 타지 않는다.
            // 기준이 **화면 전체**여야 해서(지도가 엣지투엣지다) safe area를 벗어난다.
            RunvealMapMarker(type: .current)
                .offset(y: currentLocationOffsetY)
                .ignoresSafeArea()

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
