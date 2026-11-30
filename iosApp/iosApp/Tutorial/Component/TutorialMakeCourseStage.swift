import SharedLogic
import SwiftUI

/**
 TU_02 — 코스 만들기 패널. **"경로 추천 받기"를 가리킨다.**

 **코스 만들기 화면(B0)을 베끼지 않고 [MakeCoursePanel]을 그대로 가져다 쓴다** — 홈 오버레이와
 같은 이유다(튜토리얼에서 본 모양이 앱에 그대로 있어야 한다). 패널이 들고 있는 값은 전부 시안
 고정이다: 출발 "현위치", 도착 "출발지로 돌아오기", 5km, "안 가본 길 우선" 켜짐, 필터 없음.
 누르는 곳은 전부 [onTap]이라 어디를 눌러도 다음 단계로 간다.

 **링이 없다.** 다시 그려지는 게 금색 버튼이라 그 자체로 충분히 밝다(시안에도 링 노드가 없다) —
 `TutorialSpotlight(showsRing:)` 참고. Android TU_02도 `ringKey`를 주지 않는다.
 */
struct TutorialMakeCourseStage: View {
    let onTap: () -> Void

    /// 고정 카메라 — 길 단위 줌(TU_01~04)이다. 튜토리얼 전용 상태라 홈 Map Shell의 지도와
    /// 공유하지 않는다(튜토리얼은 홈 밖에 서는 독립 화면이다).
    @StateObject private var mapState = RunvealMapState(
        initialCenter: LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
        initialZoom: TutorialCamera.roadZoom
    )

    var body: some View {
        TutorialSpotlight(
            bubbleText: TutorialStrings.bubbleMakeCourse,
            stage: { stageContent },
            highlight: { highlightedRecommendButton },
            showsRing: false
        )
    }

    // MARK: - 무대

    /// 가짜 코스 만들기 화면 — 지도만 진짜고 값은 전부 고정이다.
    private var stageContent: some View {
        ZStack {
            // 지도와 현위치 점을 **한 묶음으로** safe area를 벗어난다 — 점은 "화면 한가운데보다
            // 조금 아래"(시안)라서 기준이 **지도 전체**여야 한다. 밖에 두면 노치·홈 인디케이터
            // 만큼 좁아진 영역의 가운데가 되어 Android보다 내려간다.
            ZStack {
                // 동 경계 오버레이도, 가본 길 레이어도 주지 않는다 — 길 단위 컷이라 바탕 지도만이다.
                RunvealMap(state: mapState)
                    // **지도를 못 만지게 한다.** 카메라가 고정이라는 게 전제다 — 끌어서 옮기면
                    // 현위치 점(화면 가운데에 그리는 SwiftUI 뷰)이 지도와 어긋나 버린다. 덤으로
                    // 지도 자리의 탭이 지도 SDK에 먹히지 않고 화면 탭 제스처로 내려간다.
                    .allowsHitTesting(false)
                RunvealMapMarker(type: .current)
                    .offset(y: currentLocationOffsetY)
            }
            .ignoresSafeArea()

            // 반대로 앱바와 패널은 safe area 안에 남는다 — Android가 `statusBars`·`navigationBars`
            // 인셋을 직접 더하는 자리를 iOS에서는 safe area가 맡는다(`TutorialScreen` 참고).
            VStack(spacing: 0) {
                RunvealTopAppBar(
                    leading: .back,
                    style: .map,
                    title: CourseRecommendStrings.createTitle,
                    onLeadingClick: onTap
                )
                Spacer(minLength: 0)
                panel
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var panel: some View {
        MakeCoursePanel(
            startLocation: CourseRecommendStrings.currentLocation,
            endLocation: CourseRecommendStrings.returnToStart,
            distanceLabel: TutorialStrings.makeCourseDistance,
            avoidVisitedPreferred: true,
            onStartLocationClick: onTap,
            onEndLocationClick: onTap,
            onDistanceClick: onTap,
            onAvoidVisitedPreferredChange: { _ in onTap() },
            onFilterClick: onTap,
            onRecommendClick: onTap,
            onMyLocationClick: onTap,
            recommendBackground: AnyView(Color.clear.tutorialHighlightTarget())
        )
        .padding(.horizontal, panelSideMargin)
        .padding(.vertical, RunvealSpacing.space8)
        // "튜토리얼 건너뛰기" 자리를 비운다 — 앱 화면엔 없는 버튼이다.
        .padding(.bottom, TutorialBottomLift.makeCoursePanel)
    }

    // MARK: - 강조

    /// 스크림 위에 다시 그리는 "경로 추천 받기" — 무대 패널 안의 그 버튼과 **같은 컴포넌트·같은
    /// 인자**여야 픽셀이 정확히 겹친다. 자리와 크기는 `TutorialSpotlight`가 잰 사각형이 정한다.
    private var highlightedRecommendButton: some View {
        RunvealButton(
            label: CourseRecommendStrings.recommendAction,
            style: .gold,
            size: .l,
            fillWidth: true,
            onClick: onTap
        )
    }
}

/// 패널은 화면 좌우 여백(16)의 **예외**다 — 시안이 10이고, 패널이 안쪽으로 6을 더 줘서 버튼이
/// 16에 선다(Android `MAKE_COURSE_PANEL_SIDE_MARGIN`과 같은 값).
///
/// ⚠ iOS `CourseCreateScreen`은 이 자리에 아직 `RunvealLayout.marginScreen`(16)을 쓴다 — 그쪽이
/// 시안·Android와 어긋난 자리고, 튜토리얼은 시안을 따랐다. 앱 화면을 10으로 고치면 이 값도
/// 그 상수를 가리키게 바꾼다.
private let panelSideMargin: CGFloat = 10

/// 시안에서 현위치 점이 화면 한가운데보다 조금 아래에 있다(Android `CURRENT_LOCATION_OFFSET_Y`).
private let currentLocationOffsetY: CGFloat = 19
