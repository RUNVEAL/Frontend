import SharedLogic
import SwiftUI

/**
 온보딩 직후 한 번 보여주는 7단계 튜토리얼(디자인 섹션 `3072:33630`) — Android `TutorialScreen`.

 **실제 화면을 재사용하지 않는 독립 화면이다.** 홈·러닝 화면에 "튜토리얼 모드" 분기를 넣지 않는다
 (2026-11-30 사용자 확정). 지도만 진짜 MapLibre를 쓰고 카메라·데이터는 고정값을 주입한다 —
 시안의 동 빛·라벨이 실제 컴포넌트가 `percents` 맵으로 그리는 그림이라, 그림 20장을 굽는 것보다
 데이터를 먹이는 쪽이 작고 선명하다. 경계는 번들 파일 하나를 쓴다
 (`RunvealBundleAsset.tutorialDongGeoJson`) — 서버를 타지 않으므로 네트워크와 무관하다.

 **단계당 탭 1회다.** `Running`·`ExploreRate`는 한 단계 안에서 여러 컷이 **자동 재생**되고,
 재생 중에 탭하면 **그 단계의 끝 상태로 점프**한다(한 번 더 탭하면 다음 단계). 두 번째로 보는
 사람이 컷에 갇히지 않게 — Android와 같은 판단이다. `Running` 첫 컷의 말풍선이 "화면을 터치해"라고
 직접 요구하는 자리라, 탭을 먹어 버리면 안내와 어긋나기도 한다.

 끝까지 보든 "튜토리얼 건너뛰기"를 누르든 **"봤다"로 적고**(`IosTutorial.markCompleted`) 홈으로 간다.
 적기 전에 앱을 끄면 다음 실행에 **다시 이 화면으로 돌아온다**(`SplashScreen.resolveStartDestination`).
 */
struct TutorialScreen: View {
    let onFinished: () -> Void

    /// 지금 단계. 공용 `TutorialStep`(commonMain)을 그대로 쓴다 — Android와 순서·개수가 한 벌이다.
    /// `OnboardingScreen`은 단계 enum을 iOS 쪽에 따로 뒀지만, 이쪽은 공용에 있어 복제하지 않는다.
    @State private var step: TutorialStep = .home

    var body: some View {
        ZStack {
            RunvealTheme.colors.bg.canvas.ignoresSafeArea()

            stageContent

            VStack {
                Spacer()
                bottomButton
            }
            // 배경만 `ignoresSafeArea`라 이 `VStack`은 safe area 안에 남는다 — 홈 인디케이터를
            // 따로 피할 필요가 없다(Android가 `navigationBars` 인셋을 직접 더하는 자리와 다르다).
        }
        // 화면 아무 데나 탭하면 진행한다. 자동 재생으로 단계가 넘어가지는 않는다.
        .contentShape(Rectangle())
        .onTapGesture { advance() }
    }

    /// 지금 단계의 무대. **TU_02·TU_03이 들어왔다** — 나머지는 단계 이름만 띄우는 자리로 둔다.
    ///
    /// 공용 `TutorialStep`은 Kotlin enum이라 Swift에는 **클래스로** 건너온다. `switch`의 패턴
    /// 매칭도 되지만 그건 `Equatable`을 타는 것이라 결국 같은 비교다 — 단계가 늘면 `else if`로
    /// 이어 붙인다.
    @ViewBuilder
    private var stageContent: some View {
        if step == .makeCourse {
            // TU_02 — 코스 만들기 패널에서 "경로 추천 받기"를 가리킨다.
            TutorialMakeCourseStage(onTap: advance)
        } else if step == .courseRecommend {
            // TU_03 — 추천 결과에서 코스 A 카드를 가리킨다.
            TutorialCourseRecommendStage(onTap: advance)
        } else {
            // TODO(다음 커밋): 나머지 단계 — 지도(고정 카메라 + 주입 데이터) + 말풍선 + 강조 링.
            //  `Running`·`ExploreRate`는 그 안에서 컷을 재생한다.
            Text(verbatim: "\(step)")
                .runvealTextStyle(RunvealTheme.typography.heading3)
                .foregroundStyle(RunvealTheme.colors.text.primary)
        }
    }

    /// 하단 버튼 — 시안의 `Tutorial btn` 자리다. **마지막 단계에서만 모양이 바뀐다.**
    ///
    /// TU_01~06은 "튜토리얼 건너뛰기" **텍스트 버튼**이고, TU_07(`Finish`)은 **금색 `시작하기`**다
    /// (시안 `3072:34574`). 누르면 둘 다 같은 일을 한다 — "봤다"로 적고 홈으로.
    @ViewBuilder
    private var bottomButton: some View {
        if step.isLast {
            RunvealButtonGroupSingle(label: TutorialStrings.start, onClick: finish)
        } else {
            RunvealButtonGroup {
                RunvealButton(label: TutorialStrings.skip, style: .text, fillWidth: true, onClick: finish)
            }
        }
    }

    private func advance() {
        // `next()`는 마지막 단계에서 nil — 그때가 끝이다(`isLast`와 같은 판단을 한 번만 한다).
        if let next = step.next() {
            step = next
        } else {
            finish()
        }
    }

    /// 끝까지 봤든 건너뛰었든 같은 처리 — "봤다"로 적고 홈으로.
    private func finish() {
        Task {
            // **적기를 기다렸다가 넘어간다.** 먼저 넘어가면 그 사이에 앱이 죽었을 때 다음 실행에
            // 튜토리얼이 또 뜬다. 적기에 실패해도 홈으로는 보낸다 — 여기서 막히는 게 더 나쁘고,
            // 다음 실행에 한 번 더 보는 건 감수할 수 있다(`IosOnboarding` 쪽과 같은 판단).
            do {
                try await IosTutorial.shared.markCompleted()
            } catch {
                print("[Tutorial] 완료를 못 적었다: \(error)")
            }
            onFinished()
        }
    }
}

enum TutorialStrings {
    static let skip = "튜토리얼 건너뛰기"
    /// 마지막 단계의 금색 버튼.
    static let start = "시작하기"

    /// TU_02 말풍선.
    static let bubbleMakeCourse = "안 가본 길 위주로\n5km 코스를 추천받아 보세요"
    /// TU_03 말풍선.
    static let bubbleCourseRecommend = "새 길로만 된 5.2km 코스예요\n코스 A로 바로 달려볼까요?"
    /// TU_03 조건 칩의 필터 개수 — 시안 고정값.
    static let courseRecommendFilterCount = "2"

    /// 코스 카드 단위 — 앱 결과 화면이 쓰는 것과 같은 문자열이다.
    static let unitKilometer = "km"
    static let unitMinute = "분"
    static let unitMeter = "m"

    /// 거리 칩 — 시안이 박아 둔 값이다(앱에서는 사용자가 고른 거리가 온다). TU_02 패널과 TU_03
    /// 조건 칩이 같은 값을 쓴다.
    ///
    /// 패널에 들어가는 나머지 글자는 **앱의 기본값을 그대로 가져다 쓴다**
    /// (`CourseRecommendStrings`) — 앱이 "현위치"를 다르게 쓰기 시작하면 튜토리얼도 따라가야
    /// 한다. Android는 모듈이 갈려 문자열을 복제했지만 iOS는 한 타깃이라 그럴 이유가 없다.
    static let makeCourseDistance = "5km"
}
