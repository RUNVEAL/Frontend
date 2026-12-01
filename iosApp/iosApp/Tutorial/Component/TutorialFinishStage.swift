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
    /// 마무리 카드가 올라온 정도 — 다른 단계의 딤·말풍선과 같은 타이밍이다.
    @Environment(\.tutorialFocusOpacity) private var focusOpacity

    /// 화면이 들고 있는 **하나뿐인** 지도 — 무대는 카메라와 오버레이만 선언한다.
    @ObservedObject var mapState: RunvealMapState
    /// 지도에 깔 동 오버레이를 화면에 올려 준다(TU_06과 같은 통로).
    let onDongOverlay: (RunvealDongOverlayBundle?) -> Void
    let onTap: () -> Void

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
                mapZoom: TutorialCamera.dongZoom,
                scrim: true
            )

            // 이 카드가 다른 단계의 말풍선 자리다 — 딤과 **같은 타이밍에** 올라온다.
            TutorialMessageCard(
                title: TutorialStrings.finishTitle,
                description: TutorialStrings.finishDescription
            )
            .opacity(focusOpacity)
            // 카드는 탭을 먹지 않는다 — 유리 면이라 그냥 두면 그 자리를 눌렀을 때 아래 탭받이에
            // 닿지 않는다(이 단계는 화면 전체가 탭을 받아야 한다).
            .allowsHitTesting(false)
        }
        .onAppear { onDongOverlay(TutorialDongOverlay.build(stage: stage)) }
    }
}
