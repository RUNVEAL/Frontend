import SharedLogic
import SwiftUI

/**
 TU_01 — 홈(길 단위). **"코스 만들기"를 가리킨다.**

 아직 아무것도 안 달린 상태(0%)다. 버튼과 **그 아래 라벨이 함께** 밝아진다 — 시안이 `MapAction`을
 통째로 다시 그리고, iOS도 `MapActionButton`이 아이콘·글자 한 덩어리라 그대로 잡힌다.

 무대는 `TutorialHomeStage`가 맡는다(TU_05·TU_06·TU_07과 같은 홈 화면이다).
 */
struct TutorialHomeIntroStage: View {
    let onTap: () -> Void

    /// 길 단위 줌 — 도로가 읽히는 자리다.
    @StateObject private var mapState = RunvealMapState(
        initialCenter: LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
        initialZoom: TutorialCamera.roadZoom
    )

    var body: some View {
        TutorialHomeStage(
            mapState: mapState,
            tagLabel: TutorialStrings.tagCurrentLocation,
            dongName: TutorialStrings.dongName,
            ratePercent: 0,
            exploredKm: 0,
            totalKm: TutorialExploreRates.shared.TOTAL_KM,
            toggleIndex: TutorialToggle.road,
            onTap: onTap,
            scrim: true,
            highlightKeys: [TutorialAnchors.createCourse],
            ringKey: TutorialAnchors.createCourse,
            bubbleText: TutorialStrings.bubbleHome,
            bubbleKey: TutorialAnchors.createCourse
        )
    }
}
