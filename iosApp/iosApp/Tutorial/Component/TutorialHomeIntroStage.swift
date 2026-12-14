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
    /// 화면이 들고 있는 **하나뿐인** 지도 — 무대는 카메라만 맞춘다(`TutorialScreen.mapState`).
    @ObservedObject var mapState: RunvealMapState
    let onTap: () -> Void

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
            bubbleKey: TutorialAnchors.createCourse,
            /*
             **누르는 건 아이콘 원(52)이다 — 밝아지는 55x76이 아니다.**

             앱의 `MapActionButton`은 `VStack { RunvealIconButton; Text(label) }`이고 **버튼은
             아이콘 원 하나**다(라벨은 글자일 뿐 눌리지 않는다). 밝아지는 범위를 탭 영역으로 쓰면
             앱에서 안 눌리는 자리가 튜토리얼에서만 눌리게 되고, 그건 가르친 게 틀린 것이 된다.

             그래서 **탭 영역 = 링이 걸린 자리 = 앱에서 실제로 눌리는 자리**로 맞춘다. TU_02·TU_03·
             TU_05는 그 셋이 원래 같은 사각형이라 이 단계만 갈린다.
             */
            tapKey: TutorialAnchors.createCourseIcon
        )
    }
}
