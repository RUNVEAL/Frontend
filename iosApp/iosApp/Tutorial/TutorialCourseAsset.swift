import Foundation
import SharedLogic

/// TU_03 코스 카드 한 장의 내용 — **길이만 에셋에서 나오고 나머지는 시안 고정값**이다
/// (포맷은 앱의 `CourseRecommendResultViewModel`과 같다 — "5.1"+"km").
struct TutorialCourseCard {
    /// `코스 A`의 "A".
    let label: String
    let tags: [String]
    let distance: String
    let time: String
    let elevation: String
    let newRoad: String
}

/**
 번들 에셋에서 튜토리얼 추천 코스를 읽는다 — TU_03(결과 화면)과 TU_04(러닝 중)가 같은 선을 쓴다.

 **파싱은 공용(`commonMain`) `TutorialCourseParser`가 한다.** 전에는 이 파일에서 Swift로 읽었는데,
 TU_04가 코스를 따라 "지금 몇 m 지점의 좌표·방위각"을 **매 프레임** 물어보게 되면서 누적 거리와
 선분 보간이 필요해졌다 — 그 계산은 양쪽 플랫폼이 같아야 하고 commonTest로 검증할 수 있어야 한다.
 여기 남은 건 **에셋을 읽어 넘기는 것**과 아래 카드 수치(화면 전용)뿐이다.

 **읽기는 앱 실행 중 한 번이다**([courses]가 `static let`). 뷰의 `@State` 기본값에 두면 뷰 struct가
 다시 만들어질 때마다 식이 다시 돌아 139점을 매번 파싱했다 — TU_04는 매 프레임 다시 그린다.
 한 번만 읽으면 `TutorialCourse`의 누적 거리 캐시(`by lazy`)도 그 한 인스턴스에 남는다.
 */
enum TutorialCourseAsset {

    /// 에셋에 들어 있는 순서 그대로. 못 읽으면 빈 배열이고, 그때 무대는 선 없이 바탕만 그린다
    /// (튜토리얼이 통째로 막히는 것보다 낫다 — 번들 생성이 안 돌았을 때의 모습이다).
    static let courses: [TutorialCourse] = {
        guard let text = RunvealBundleAsset.textIfPresent(RunvealBundleAsset.tutorialCourseGeoJson) else {
            return []
        }
        return TutorialCourseParser.shared.parse(geoJsonText: text)
    }()

    /// 강조·러닝에 쓰는 코스 — 첫 피처(코스 A)다.
    static let firstCourse: TutorialCourse? = courses.first

    /**
     TU_03 카드 줄 — 시안 `Course Cards`(`3072:34558`)의 **세 장**이다(화면에는 B가 반쯤 보인다).

     **길이는 에셋에서 꺼낸다** — 코스를 교체하면 카드가 따라 바뀌어야 한다(2026-12-01 코스 A가
     도로에 스냅된 선으로 바뀌면서 5.2 → 5.1이 됐다). A 5.1 / B·C 5.2로 **셋이 갈린다**. 시안은
     셋 다 5.2인데, 같게 보이려고 에셋과 다른 숫자를 적는 건 거꾸로다 — **B·C는 교체하지 않고
     섞여 보이는 것도 그대로 두는 게 사용자 결정이다**(2026-12-01). 선택되지 않는 배경 선이다.

     나머지는 시안 고정값이다. 시안 원본은 B의 새 길이 1.3km이고 C는 새 길 칸 자체가 없는데, 둘 다
     `List/Course Card` 컴포넌트 **기본값 잔재**다(기본 이름이 "코스 A", 기본 새 길이 1.3이다).
     지도에 A·B·C가 **전부 금색**으로 그려져 있고 튜토리얼 전제가 "한 번도 안 달림 = 전부 새
     길"이므로 **셋 다 새 길 = 거리**로 둔다. 고도가 셋 다 +45m인 것도 기본값이지만 지어내지 않고
     시안 그대로 간다(2026-12-01 확정).

     **A만 Selected다** — 가운데에 와 있는 카드가 선택이라는 앱 B1 규칙과 같고, 시안도 A에만
     테두리 `accent/default`와 이름 `text/accent`를 줬다. 강조는 그 **Selected 상태 + 바깥 1의
     링** 둘 다다(시안이 그렇게 겹쳐 뒀다).

     에셋을 못 읽으면 **카드도 없다**([courses]가 비어서) — 선도 없는 화면이라 카드만 남겨 두면
     "코스가 있는데 지도에 안 그려진" 모양이 된다(Android도 코스에서 카드를 만든다).
     */
    static var cards: [TutorialCourseCard] { courses.map(card(for:)) }

    /// 시간·32분·고도 +45m는 시안 고정값, 거리와 새 길은 에셋 길이다 — `"%.1f"`는 앱 B1과 같은
    /// 포맷이다(5115m → "5.1").
    private static func card(for course: TutorialCourse) -> TutorialCourseCard {
        let km = String(format: "%.1f", Double(course.distanceMeters) / 1000)
        return TutorialCourseCard(
            label: course.id,
            tags: [CourseRecommendStrings.tagPark, CourseRecommendStrings.tagRiverside],
            distance: km,
            time: "32",
            elevation: "+45",
            newRoad: km
        )
    }
}
