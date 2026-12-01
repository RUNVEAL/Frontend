import SharedLogic
import SwiftUI

/**
 TU_05 — 러닝을 마치고 돌아온 홈. **"동네 단위"로 넘어가 보라고 가리킨다.**

 **아직 길 단위다** — 동 지도가 실제로 나오는 건 다음 단계(TU_06)다. **둘이 밝아진다**: 요약 줄의
 `N% 탐험했어요` 블록(`3072:34276`)과 "동네 단위" 세그먼트(`3072:34283`)다 — 요약 **카드 전체가
 아니라 그 블록 하나**이고, 시안도 그 둘만 스크림 위로 올린다. 링은 세그먼트에만 붙는다(84x40
 알약, `3072:34282`). 말풍선은 토글 **아래**에 서고 꼬리가 위를 본다.

 숫자는 공용 `TutorialExploreRates`의 **첫 단계** 값이다 — "방금 5.2km 달렸다" 상태이고, 말풍선의
 퍼센트도 같은 값을 쓴다(지도 숫자와 글이 어긋나지 않게 한 곳에서 가져온다).
 */
struct TutorialHomeDongStage: View {
    /// 화면이 들고 있는 **하나뿐인** 지도. 줌은 TU_01과 같은 길 단위다 — 아직 동네 단위로 넘어가기
    /// 전이고, 그 줌은 `TutorialHomeStage`의 기본값이다.
    @ObservedObject var mapState: RunvealMapState
    let onTap: () -> Void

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
            bubbleEdge: .top,
            // 밝아지는 건 둘이지만 **누르는 건 세그먼트**다 — 링이 걸린 쪽이다.
            tapKey: TutorialAnchors.dongSegment
        )
    }
}
