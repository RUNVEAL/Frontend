import SharedLogic
import SwiftUI

/**
 TU_07 — 마무리. 동네 단위 홈 위에 스크림을 깔고 **가운데 카드**를 세운다.

 **지도가 0%로 돌아간다**(`TutorialExploreRates.emptyStage`). 바로 앞 단계에서 52%까지 밝아진
 그림이 남아 있으면 카드의 "이제 0%에서 시작해요"와 어긋난다 — 튜토리얼 동안 보여 준 진행은
 연출이지 사용자의 기록이 아니다.

 **다시 그릴 대상이 없다** — `highlightKeys`를 비워 두면 스크림만 깔리고 화면 전체가 어두워진다.
 하단 "시작하기"(금색)는 화면이 그린다(`TutorialScreen`) — 건너뛰기와 같은 자리의 같은 버튼
 묶음이고 하는 일도 같다.
 */
struct TutorialFinishStage: View {
    let onTap: () -> Void

    @State private var overlay: RunvealDongOverlayBundle?

    @StateObject private var mapState = RunvealMapState(
        initialCenter: LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
        initialZoom: TutorialCamera.dongZoom
    )

    private var stage: TutorialExploreStage { TutorialExploreRates.shared.emptyStage }

    var body: some View {
        ZStack {
            TutorialHomeStage(
                mapState: mapState,
                tagLabel: TutorialStrings.tagMyDong,
                dongName: TutorialStrings.dongName,
                ratePercent: Int(stage.myDongPercent),
                exploredKm: stage.cumulativeKm,
                totalKm: TutorialExploreRates.shared.TOTAL_KM,
                toggleIndex: TutorialToggle.dong,
                onTap: onTap,
                dongOverlay: overlay,
                scrim: true
            )

            // 이 카드가 다른 단계의 말풍선 자리다 — 등장 순서도 같게 조금 늦게 붙인다.
            TutorialMessageCard(
                title: TutorialStrings.finishTitle,
                description: TutorialStrings.finishDescription
            )
            .tutorialOverlayFade()
        }
        .onAppear { overlay = TutorialDongOverlay.build(stage: stage) }
    }
}
