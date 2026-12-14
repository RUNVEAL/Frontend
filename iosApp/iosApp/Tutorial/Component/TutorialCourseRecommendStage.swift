import SharedLogic
import SwiftUI

/**
 TU_03 — 추천 코스 결과. **코스 A 카드를 가리킨다.**

 바탕은 추천 결과 화면(B1)과 같은 구성이다: 앱바 `추천 코스` + 조건 칩 줄 + 금색 코스 선 +
 하단 코스 카드 줄. 값은 전부 시안 고정이고, 누르는 곳은 전부 [onTap]이라 어디를 눌러도 다음
 단계로 간다.

 **시안은 컷이 두 장이지만 한 장만 만든다** — 컷1은 "말풍선 없는 결과 화면", 컷2가 "스크림 +
 강조 + 말풍선"이다. TU_01·TU_02와 같은 짝이고, 그쪽도 말풍선 있는 컷만 그린다(단계당 탭 1회라
 컷1은 따로 머무는 상태가 아니다).

 ⚠ **시안은 컷2에서 코스 A 선과 내 위치 마커도 스크림 위로 올려 밝힌다. 여기서는 카드만
 밝힌다.** 선과 마커는 MapLibre 레이어라 스크림 위 copy에 올라오지 못한다(`TutorialSpotlight`
 참고 — 지도는 첫 copy에만 그린다). 말풍선이 가리키는 대상은 카드라 안내는 그대로 서고,
 선·마커는 스크림 아래에서 함께 어두워진다(2026-12-01 확정).
 */
struct TutorialCourseRecommendStage: View {
    /// 화면이 들고 있는 **하나뿐인** 지도 — 무대는 카메라와 레이어만 선언한다.
    @ObservedObject var mapState: RunvealMapState
    let onTap: () -> Void

    /// 에셋은 **앱 실행 중 한 번만** 읽는다(`TutorialCourseAsset.courses`가 `static let`이다) —
    /// `@State` 기본값에 두면 뷰 struct가 다시 만들어질 때마다 식이 다시 돌아 매번 파싱한다.
    private var courses: [TutorialCourse] { TutorialCourseAsset.courses }
    @State private var markersOwner = UUID()

    var body: some View {
        TutorialSpotlight(
            stage: { stageContent },
            highlightKeys: [TutorialAnchors.courseCard],
            ringKey: TutorialAnchors.courseCard,
            // 알약이 아니라 **카드와 같은 라운드 사각**이고, 시안이 카드 바깥 1에 그렸다.
            ringCornerRadius: RunvealRadius.radius16,
            ringOutset: 1,
            bubbleText: TutorialStrings.bubbleCourseRecommend,
            bubbleKey: TutorialAnchors.courseCard,
            // **코스 A 카드를 눌러야** 넘어간다 — 옆 카드나 빈 자리는 아무 일도 하지 않는다.
            tapKey: TutorialAnchors.courseCard,
            onTap: onTap
        )
        .runvealMapLayers(mapState, routeLayers)
        .runvealMapDotMarkers(mapState, courseMarkers, owner: markersOwner)
        .onAppear { focusCourses() }
    }

    // MARK: - 무대

    /// 스크림 위 copy에서는 **코스 A 카드 자리만 남고** 잘린다(지도는 화면이 뒤에 깔아 둔다).
    private var stageContent: some View {
        ZStack {
            VStack(spacing: 0) {
                topBar
                Spacer(minLength: 0)
                cardRow
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    /// 앱바 + 조건 칩 줄. 칩은 B1의 요약 칩과 같은 조합이지만 그쪽이 파일 안에 숨은 타입이라
    /// 디자인시스템 칩을 직접 세운다 — 값이 고정이라 조건을 읽어 올 것도 없다.
    private var topBar: some View {
        VStack(spacing: 0) {
            RunvealTopAppBar(
                leading: .back,
                style: .map,
                title: CourseRecommendStrings.resultTitle,
                onLeadingClick: onTap
            )
            HStack(spacing: RunvealSpacing.space8) {
                RunvealChipDropdown(
                    label: TutorialStrings.makeCourseDistance,
                    usage: .onMap,
                    onClick: onTap
                )
                RunvealChipCondition(
                    checked: true,
                    label: CourseRecommendStrings.avoidVisitedPreferred,
                    usage: .onMap
                ) { _ in onTap() }
                RunvealChipCondition(
                    checked: true,
                    label: TutorialStrings.courseRecommendFilterCount,
                    icon: .filter,
                    usage: .onMap
                ) { _ in onTap() }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, RunvealLayout.marginScreen)
            .padding(.vertical, RunvealSpacing.space12)
        }
        .frame(maxWidth: .infinity)
    }

    /// 하단 카드 줄 — 좌 여백 16, 카드 간격 16(시안·앱 B1과 같다).
    ///
    /// **스크롤을 막아 둔다**: 단계당 탭 한 번으로 넘어가는 화면이라 쓸어 넘길 일이 없고, 양 끝에
    /// 걸친 카드가 시안 그대로 보이면 된다. `ScrollView`를 쓰는 건 카드가 화면보다 넓을 때
    /// `HStack`처럼 눌리지 않고 **잘려야** 하기 때문이다.
    private var cardRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: RunvealSpacing.space16) {
                ForEach(Array(TutorialCourseAsset.cards.enumerated()), id: \.element.label) { index, card in
                    courseCard(card, highlighted: index == 0)
                        // 강조 대상은 **첫 카드(코스 A)**다 — 재는 건 무대 쪽 한 장뿐이다.
                        .modifier(TutorialTargetIfFirst(isTarget: index == 0))
                }
            }
            .padding(.horizontal, RunvealLayout.marginScreen)
            .padding(.vertical, RunvealSpacing.space16)
        }
        .scrollDisabled(true)
        // "튜토리얼 건너뛰기" 자리를 비운다 — 앱 화면엔 없는 버튼이다.
        .padding(.bottom, TutorialBottomLift.bottomPanel)
    }

    private func courseCard(_ card: TutorialCourseCard, highlighted: Bool) -> some View {
        RunvealCourseCard(
            name: CourseRecommendStrings.courseName(card.label),
            tags: card.tags,
            distanceValue: card.distance,
            distanceUnit: TutorialStrings.unitKilometer,
            timeValue: card.time,
            timeUnit: TutorialStrings.unitMinute,
            elevationValue: card.elevation,
            elevationUnit: TutorialStrings.unitMeter,
            newRoadValue: card.newRoad,
            newRoadUnit: TutorialStrings.unitKilometer,
            // 가운데에 와 있는 카드가 선택이다(앱 B1과 같은 규칙) — 시안도 코스 A가 선택 상태다.
            state: highlighted ? .selected : .default,
            onClick: onTap
        )
    }

    // MARK: - 지도

    /**
     **코스 A만 선택 스타일(금색 코어 + 글로우)이고 B·C는 `map/route-alt`(회색)다.**

     시안은 셋 다 금색이지만, 컷2에서 **코스 A만 밝아지는 것**을 지도에서 갈음해야 한다 — 지도
     레이어는 스크림 위 copy에 올라오지 못하므로(`TutorialSpotlight`) 셋 다 금색이면 40% 스크림
     아래에서 A가 도드라지지 않는다. 지도 자체에서 가르면 스크림 아래에서도 A만 빛난다
     (2026-12-01 Android가 실기에서 정하고 양쪽이 맞춘 값).
     */
    private var routeLayers: [String: String] {
        guard !courses.isEmpty else { return [:] }
        let routes = courses.enumerated().map { index, course in
            IosRecommendedRoute(id: course.id, points: course.points, selected: index == 0)
        }
        // **튜토리얼 전용 소스**다 — 추천 결과 화면과 레이어 구조는 같지만 글로우를 유지한다
        // (근거는 `RunvealMapConfig.sourceTutorialRoute`). 2색 분할도 타지 않는다: 적립 분류를
        // 부르지 않으니 `explored`가 전부 false여서 선택된 코스 A가 **전부 금색**으로 그려진다 —
        // 지금까지의 그림 그대로다.
        return [
            RunvealMapConfig.sourceTutorialRoute: IosRouteGeoJson.shared.recommendedRoutes(routes: routes)
        ]
    }

    /// 출발 점 하나 — 코스가 폐곡선이라 도착이 곧 출발이고, 앱 B1도 그때 출발만 띄운다.
    private var courseMarkers: [MapPin] {
        guard let start = courses.first?.points.first else { return [] }
        return [MapPin(location: start, type: .start)]
    }

    /**
     카메라 여백은 **시안(360x800)에서 읽은 자리**를 쓴다.

     `focusOnBounds`의 여백은 **화면 가장자리** 기준이라 안전 영역을 몰라도 된다. 시안에서 선이
     들어와야 하는 칸은 조건 칩 줄 아래끝(164)과 코스 카드 위끝(599) 사이이고, 거기서 16씩 더
     띄운다. 앱 B1은 이 값을 실제로 재서 넘기지만(기기마다 앱바·카드 높이가 달라서), 튜토리얼은
     띄우는 내용이 고정이라 시안 수치로 충분하다.
     */
    private func focusCourses() {
        let points = courses.flatMap(\.points)
        guard points.count >= 2 else { return }
        mapState.focusOnBounds(
            points: points,
            horizontalPadding: RunvealLayout.marginScreen,
            topPadding: 164 + RunvealLayout.marginScreen,
            bottomPadding: 800 - 599 + RunvealLayout.marginScreen,
            // 전환의 가장 어두운 지점에서 **꽂는다**(`TutorialHomeStage`에 근거 적어 뒀다).
            animated: false
        )
    }
}

/// 첫 카드에만 "여기가 강조 대상" 표시를 건다 — `ForEach` 안에서 조건부로 수식어를 걸면 분기마다
/// 뷰 타입이 달라지므로 `ViewModifier`로 감싼다.
private struct TutorialTargetIfFirst: ViewModifier {
    let isTarget: Bool

    @ViewBuilder
    func body(content: Content) -> some View {
        if isTarget {
            content.tutorialHighlightTarget(TutorialAnchors.courseCard)
        } else {
            content
        }
    }
}
