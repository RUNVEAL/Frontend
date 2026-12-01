import SharedLogic
import SwiftUI

/**
 TU_01 — 홈(길 단위). **"코스 만들기"를 가리킨다.**

 아직 아무것도 안 달린 상태(0%)다. 버튼과 **그 아래 라벨이 함께** 밝아진다 — 시안이 `MapAction`을
 통째로 다시 그리고(`3072:34471`, 55x76), iOS도 `MapActionButton`이 아이콘·글자 한 덩어리라 그대로
 잡힌다. **링은 그보다 좁다** — 시안의 링은 아이콘 원 하나(52x52)를 두르는 정원이다.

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
            // 밝아지는 건 버튼+라벨 한 덩어리지만, **링은 아이콘 원(52x52)에만** 두른다 —
            // 시안이 그 자리에 52x52 정원을 그려 뒀다(`3072:34472`).
            highlightKeys: [TutorialAnchors.createCourse],
            ringKey: TutorialAnchors.createCourseIcon,
            bubbleText: TutorialStrings.bubbleHome,
            bubbleKey: TutorialAnchors.createCourse
        )
    }
}
