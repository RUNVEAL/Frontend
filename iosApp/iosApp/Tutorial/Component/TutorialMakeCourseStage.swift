import SharedLogic
import SwiftUI

/**
 TU_02 — 코스 만들기 패널. **"경로 추천 받기"를 가리킨다.**

 **코스 만들기 화면(B0)을 베끼지 않고 [MakeCoursePanel]을 그대로 가져다 쓴다** — 홈 오버레이와
 같은 이유다(튜토리얼에서 본 모양이 앱에 그대로 있어야 한다). 패널이 들고 있는 값은 전부 시안
 고정이다: 출발 "현위치", 도착 "출발지로 돌아오기", 5km, "안 가본 길 우선" 켜짐, 필터 없음.
 누르는 곳은 전부 [onTap]이라 어디를 눌러도 다음 단계로 간다.

 **링이 있다 — 시안에는 없지만 넣었다**(2026-12-01 사용자 결정). 시안 TU_02는 금색 버튼을 다시
 그리는 것만으로 끝내는데, 사용자 기준은 "**말풍선이 누르라고 가리키는 버튼에는 금색 테두리 +
 글로우가 함께 있어야 한다**"다(TU_01·TU_03·TU_05에는 시안에도 링이 있다). 모양은 버튼과 같은
 알약이라 `ringCornerRadius`를 주지 않는다 — `TutorialHighlightRing`의 기본값이 **짧은 변의 절반**
 이고, 버튼이 `RunvealShapes.full`이라 그게 같은 알약이 된다. 바깥 1은 TU_03 카드와 같은 규칙이다.

 **금색 채움 위의 금색 테두리는 묻히지 않는다 — 실기에서 재고 확인했다**(Android, 2026-12-01).
 버튼 채움이 `accent/default` `(251,239,188)`, 링이 `accent/glow` `(242,224,150)`로 차이가 주로
 파랑 채널(-38)에 있어 **살짝 깊은 금색 테**로 구분되고, 글로우가 버튼 바깥으로 번져 "눌러야 할
 것"이 한눈에 읽힌다. **테두리를 더 밝게 하지 않는다** — 채움보다 밝은 테는 디자인시스템에 없는
 색을 만들고, 밝은 면 위의 더 밝은 테는 링이 아니라 번쩍이는 아티팩트로 보인다.
 */
struct TutorialMakeCourseStage: View {
    /// 화면이 들고 있는 **하나뿐인** 지도 — 무대는 카메라만 맞춘다(`TutorialScreen.mapState`).
    @ObservedObject var mapState: RunvealMapState
    let onTap: () -> Void

    var body: some View {
        TutorialSpotlight(
            stage: { stageContent },
            highlightKeys: [TutorialAnchors.recommend],
            ringKey: TutorialAnchors.recommend,
            // 반경은 주지 않는다 — 기본값(짧은 변의 절반)이 버튼의 알약과 같은 모양이다.
            ringOutset: 1,
            bubbleText: TutorialStrings.bubbleMakeCourse,
            bubbleKey: TutorialAnchors.recommend,
            // **그 버튼을 눌러야** 넘어간다.
            tapKey: TutorialAnchors.recommend,
            onTap: onTap
        )
        // 길 단위 줌의 성수동 — 전환의 가장 어두운 지점에서 **꽂는다**(애니메이션 없음,
        // `TutorialHomeStage`에 근거 적어 뒀다).
        .onAppear {
            mapState.moveTo(
                center: LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
                zoom: TutorialCamera.roadZoom,
                animated: false
            )
        }
    }

    // MARK: - 무대

    /// 가짜 코스 만들기 화면 — 값은 전부 고정이다. 스크림 위 copy에서는 **추천 버튼 자리만 남고**
    /// 잘린다(지도는 화면이 뒤에 깔아 둔다 — `TutorialSpotlight` 참고).
    private var stageContent: some View {
        ZStack {
            // 현위치 점은 "화면 한가운데보다 조금 아래"(시안)라서 기준이 **화면 전체**여야 한다 —
            // 지도가 엣지투엣지라 safe area를 벗어나야 노치·홈 인디케이터만큼 내려가지 않는다.
            RunvealMapMarker(type: .current)
                .offset(y: currentLocationOffsetY)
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
            recommendBackground: AnyView(Color.clear.tutorialHighlightTarget(TutorialAnchors.recommend))
        )
        .padding(.horizontal, panelSideMargin)
        .padding(.vertical, RunvealSpacing.space8)
        // "튜토리얼 건너뛰기" 자리를 비운다 — 앱 화면엔 없는 버튼이다.
        .padding(.bottom, TutorialBottomLift.makeCoursePanel)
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
