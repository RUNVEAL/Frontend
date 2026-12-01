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

    /// 지도에 깔 **달린 길** — 코스 A **전체**다(에셋을 자르지 않는다). `@State` 기본값이라
    /// 뷰 인스턴스당 한 번 읽는다.
    @State private var courseLine: [LatLon] = TutorialCourseAsset.firstCourse()?.points ?? []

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
        .runvealMapLayers(mapState, runRoadLayer)
    }

    /**
     러닝을 마치고 돌아온 홈이라 **달린 길이 금색으로 깔려 있다** — 시안 TU_05 컷1의
     `map/road-new (코스 중 새 길) + glow-gold-strong`이 그것이다.

     **코스 A 전체(5.2km)를 쓴다.** TU_04가 `runPreviewMeters`로 앞 500m만 달리는 건 4초 안에
     보여 주려고 줄인 연출이고 "거기까지만 달렸다"는 뜻이 아니다 — 이 단계의 요약 줄이
     `누적 5.2km` · `4% 탐험했어요`(공용 `TutorialExploreRates` 첫 단계)라 **코스를 다 달린 것으로
     친다.**

     좌표는 **에셋 그대로 139점**을 넣는다. 솎거나 두 점을 직선으로 잇는 근사를 하면 선이 도로에서
     벗어난다 — 그 에셋 자체가 앱이 쓰는 타일의 도로를 따라 만든 것이다.

     소스는 TU_04가 쓰던 `sourceLiveRunNew`다. 그쪽 색이 `map/roadNew`(gold100) + `roadNewHalo`이고
     시안 레이어 이름이 바로 그걸 가리킨다 — 홈의 누적 "가본 길"(`sourceVisitedRoad`,
     `roadExplored` = gold200)과는 **다른 금색**이라 소스를 바꾸면 톤이 달라진다.
     */
    private var runRoadLayer: [String: String] {
        guard courseLine.count >= 2 else { return [:] }
        return [RunvealMapConfig.sourceLiveRunNew: IosRouteGeoJson.shared.lines(routes: [courseLine])]
    }
}
