import Foundation
import SharedLogic

/// 튜토리얼이 지도에 올리는 추천 코스 하나 — 번들 에셋(`tutorial_course.geojson`)의 피처 하나다.
struct TutorialCourse {
    /// 에셋 피처의 `properties.id`. **강조 대상은 첫 피처**다 — 지금 에셋은 `"tutorial-course"`
    /// 한 줄이고, 시안의 A·B·C가 들어오면 그 순서대로 늘어난다.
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
     TU_03 카드 줄.

     **시안이 수치를 적어 둔 카드는 코스 A 하나뿐이다.** 에셋에 B·C가 들어오면 그 카드 수치도
     시안에서 받아 여기에 이어 붙인다 — 지금 지어내면 나중에 Android와 갈린다. 그래서 지도에
     그리는 선은 **에셋에 있는 만큼** 전부 그리고, 카드는 **이 목록만큼** 그린다.

     새 길이 거리와 같은 5.2km인 건 시안 컷2 기준이다 — 컷1은 1.3km로 그려져 있지만 말풍선이
     "새 길로만 된 5.2km"라고 말하므로 5.2가 맞고, 컷1 쪽을 베이스 컴포넌트 잔재로 본다.
     */
    static let cards: [TutorialCourseCard] = [
        TutorialCourseCard(
            label: "A",
            tags: [CourseRecommendStrings.tagPark, CourseRecommendStrings.tagRiverside],
            distance: "5.2",
            time: "32",
            elevation: "+45",
            newRoad: "5.2"
        ),
    ]
}
