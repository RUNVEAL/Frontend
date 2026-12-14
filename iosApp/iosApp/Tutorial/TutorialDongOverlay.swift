import SharedLogic
import SwiftUI

/**
 튜토리얼이 지도에 올리는 동 오버레이 — **번들 경계 + 공용 탐험률**로 만든다.

 **서버를 타지 않는다.** 튜토리얼은 온보딩 직후에 뜨는데 통신이 나쁘면 말풍선만 뜬 검은 화면이
 된다. 경계는 번들 `tutorial_dong.geojson`(25개 동)이고 퍼센트는 공용 `TutorialExploreRates`다
 (둘의 동 코드 집합이 같은지는 Android 쪽 테스트가 지킨다).

 **시군구·시도는 만들지 않는다** — 동네 단위 줌에서 보이지도 않고, 전국 경계를 파싱하는 데 몇 초가
 걸린다. 그 결정은 `IosDongOverlayBuilder.buildDongOnly`에 적혀 있다.
 */
enum TutorialDongOverlay {

    /// 빛 이미지 캐시 키에 들어가는 경계 출처 — 번들 파일이라 버전이 없다(Android와 같은 값).
    static let boundarySourceKey = "tutorial"

    /**
     [stage]의 탐험률로 오버레이를 만든다. 번들에 경계가 없으면 nil — 그때는 경계·빛 없이 바탕
     지도만 보인다(튜토리얼이 통째로 막히는 것보다 낫다).

     **단계가 바뀔 때마다 다시 만든다** — 경계 파싱까지 다시 하지만 25개 동 271정점 9KB라 가볍다.
     그래서 async로 빼지 않았다.
     */
    static func build(stage: TutorialExploreStage) -> RunvealDongOverlayBundle? {
        guard let geoJson = RunvealBundleAsset.textIfPresent(RunvealBundleAsset.tutorialDongGeoJson) else {
            return nil
        }
        let bundle = IosDongOverlayBuilder.shared.buildDongOnly(
            dongBoundaryGeoJson: geoJson,
            dongPercents: stage.percents,
            boundarySourceKey: boundarySourceKey
        )
        // 내 기록으로 만든 묶음이 아니라 연출용이라 `builtForTrackId`가 없다 — 홈이 "지금 기록과
        // 같은 오버레이인지" 판단하는 값이고, 튜토리얼 지도는 홈과 따로 산다.
        return RunvealDongOverlayBundle(bundle: bundle, builtForTrackId: nil)
    }
}
