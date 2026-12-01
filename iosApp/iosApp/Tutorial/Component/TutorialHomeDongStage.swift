import SharedLogic
import SwiftUI

/**
 TU_05 — 러닝을 마치고 돌아온 홈. **"동네 단위"로 넘어가 보라고 가리킨다.**

 **아직 길 단위다** — 동 지도가 실제로 나오는 건 다음 단계(TU_06)다. 요약 줄과 세그먼트가 **둘 다**
 밝아지고, 링은 세그먼트에만 붙는다. 말풍선은 토글 **아래**에 서고 꼬리가 위를 본다.

 숫자는 공용 `TutorialExploreRates`의 **첫 단계** 값이다 — "방금 5.2km 달렸다" 상태이고, 말풍선의
 퍼센트도 같은 값을 쓴다(지도 숫자와 글이 어긋나지 않게 한 곳에서 가져온다).
 */
struct TutorialHomeDongStage: View {
    let onTap: () -> Void

    /// TU_01과 같은 길 단위 줌 — 아직 동네 단위로 넘어가기 전이다.
    @StateObject private var mapState = RunvealMapState(
        initialCenter: LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
        initialZoom: TutorialCamera.roadZoom
    )

    /// 첫 단계. 공용 값이 비어 있을 일은 없지만, 강제 해제를 두지 않으려고 기본값으로 떨어뜨린다.
    private var firstStage: TutorialExploreStage? { TutorialExploreRates.shared.stages.first }
    private var ratePercent: Int { Int(firstStage?.myDongPercent ?? 0) }

    var body: some View {
        TutorialHomeStage(
            mapState: mapState,
            tagLabel: TutorialStrings.tagMyDong,
            dongName: TutorialStrings.dongName,
            ratePercent: ratePercent,
            exploredKm: firstStage?.cumulativeKm ?? 0,
            totalKm: TutorialExploreRates.shared.TOTAL_KM,
            toggleIndex: TutorialToggle.road,
            onTap: onTap,
            scrim: true,
            highlightKeys: [TutorialAnchors.summary, TutorialAnchors.dongSegment],
            ringKey: TutorialAnchors.dongSegment,
            bubbleText: TutorialStrings.bubbleDongToggle(ratePercent),
            bubbleKey: TutorialAnchors.dongSegment,
            // 말풍선이 토글 **아래**에 서므로 꼬리가 위를 본다.
            bubbleEdge: .top
        )
    }
}
