import Foundation
import SharedLogic

/// 튜토리얼이 지도에 올리는 추천 코스 하나 — 번들 에셋(`tutorial_course.geojson`)의 피처 하나다.
struct TutorialCourse {
    /// 에셋 피처의 `properties.id` — `"A"`·`"B"`·`"C"`다. **강조 대상은 첫 피처(코스 A)**이고,
    /// TU_04가 달리는 코스도 그것이다.
    let id: String
    let points: [LatLon]
    let distanceMeters: Int
}

/// TU_03 코스 카드에 들어가는 **시안 고정 수치** 한 벌. 서버에서 오는 값이 아니라 시안이 박아 둔
/// 숫자라 그대로 적어 둔다(포맷은 앱의 `CourseRecommendResultViewModel`과 같다 — "5.2"+"km").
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

 **Swift에서 파싱한다.** 입력이 번들 파일이고 결과가 화면 전용이라 공용 모듈로 올릴 게 없다
 (`CourseSnapshotRenderer`도 같은 방식으로 GeoJSON을 직접 읽는다). 139점짜리 한 줄이라 호출할
 때마다 읽어도 부담이 없어 캐시를 두지 않는다 — 각 무대가 `@State` 기본값으로 한 번만 부른다.
 */
enum TutorialCourseAsset {

    /// 에셋에 들어 있는 순서 그대로. 못 읽으면 빈 배열이고, 그때 무대는 선 없이 바탕만 그린다
    /// (튜토리얼이 통째로 막히는 것보다 낫다 — 번들 생성이 안 돌았을 때의 모습이다).
    static func courses() -> [TutorialCourse] {
        guard let data = try? RunvealBundleAsset.data(RunvealBundleAsset.tutorialCourseGeoJson) else {
            return []
        }
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              let features = root["features"] as? [[String: Any]]
        else { return [] }

        return features.enumerated().compactMap { index, feature -> TutorialCourse? in
            guard let geometry = feature["geometry"] as? [String: Any],
                  geometry["type"] as? String == "LineString",
                  let coordinates = geometry["coordinates"] as? [[Double]]
            else { return nil }

            let points = coordinates.compactMap { pair -> LatLon? in
                guard pair.count >= 2 else { return nil }
                // GeoJSON은 [경도, 위도] 순서다.
                return LatLon(lat: pair[1], lon: pair[0])
            }
            guard points.count >= 2 else { return nil }

            let properties = feature["properties"] as? [String: Any]
            return TutorialCourse(
                id: properties?["id"] as? String ?? "course-\(index)",
                points: points,
                distanceMeters: (properties?["distanceMeters"] as? NSNumber)?.intValue ?? 0
            )
        }
    }

    /// 강조·러닝에 쓰는 코스 — 첫 피처다.
    static func firstCourse() -> TutorialCourse? { courses().first }

    /**
     TU_03 카드 줄 — 시안 `Course Cards`(`3072:34558`)의 **세 장**이다(화면에는 B가 반쯤 보인다).

     **셋의 수치가 같다**: 태그 공원·하천길, 5.2km, 32분, +45m, 새 길 5.2km. 시안 원본은 B의 새
     길이 1.3km이고 C는 새 길 칸 자체가 없는데, 둘 다 `List/Course Card` 컴포넌트 **기본값
     잔재**다(기본 이름이 "코스 A", 기본 새 길이 1.3이다). 지도에 A·B·C가 **전부 금색**으로 그려져
     있고 튜토리얼 전제가 "한 번도 안 달림 = 전부 새 길"이므로 **셋 다 새 길 = 거리**로 둔다.
     고도가 셋 다 +45m인 것도 기본값이지만 지어내지 않고 시안 그대로 간다(2026-12-01 확정).

     **A만 Selected다** — 가운데에 와 있는 카드가 선택이라는 앱 B1 규칙과 같고, 시안도 A에만
     테두리 `accent/default`와 이름 `text/accent`를 줬다. 강조는 그 **Selected 상태 + 바깥 1의
     링** 둘 다다(시안이 그렇게 겹쳐 뒀다).
     */
    static let cards: [TutorialCourseCard] = ["A", "B", "C"].map { label in
        TutorialCourseCard(
            label: label,
            tags: [CourseRecommendStrings.tagPark, CourseRecommendStrings.tagRiverside],
            distance: "5.2",
            time: "32",
            elevation: "+45",
            newRoad: "5.2"
        )
    }
}
