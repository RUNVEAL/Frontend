import Foundation

/// 앱 번들에 들어 있는 공용 원본 에셋(전국 경계 GeoJSON, 로딩 모션 JSON 등)을 읽는다.
///
/// 원본은 아직 Android 모듈 안에 있고(`androidApp/core/map/src/main/assets/dong`,
/// `androidApp/core/designsystem/src/main/res/raw`), 빌드할 때 Gradle이
/// iosApp/iosApp/Resources/Generated로 복사해 둔다(gradle/runveal-bundle-assets-ios.gradle.kts).
///
/// Xcode가 번들 루트에 평평하게 복사하므로 Android처럼 디렉터리를 포함한 경로가 아니라 **파일
/// 이름만으로** 찾는다 — Android `assets/dong/korea_dong.geojson` ↔ iOS `korea_dong.geojson`.
enum RunvealBundleAsset {
    enum Failure: Error, LocalizedError {
        case notFound(name: String, extension: String)

        var errorDescription: String? {
            switch self {
            case .notFound(let name, let ext):
                return "번들에 \(name).\(ext)이 없다 — Gradle generateRunvealIosResources가 돌았는지 확인한다."
            }
        }
    }

    /// 경계 GeoJSON 전국 시군구 — Android `dong/korea_sigungu.geojson`.
    static let koreaSigunguGeoJson = Name("korea_sigungu", "geojson")
    /// 경계 GeoJSON 전국 시도 — Android `dong/korea_sido.geojson`.
    static let koreaSidoGeoJson = Name("korea_sido", "geojson")
    /// 튜토리얼 전용 행정동 경계 — 성수동 주변 12개 동만 잘라 둔 것. Android
    /// `core/map/assets/dong/tutorial_dong.geojson`.
    ///
    /// **튜토리얼은 서버를 한 번도 타지 않는다.** 첫 실행 직후에 뜨는 화면이라 경계를 서버에서
    /// 받게 두면 네트워크가 나쁠 때 **말풍선만 뜬 검은 사각형**이 된다. 그래서 경계도 탐험률도
    /// 이 파일 하나로 만든다 — 행정동 코드가 서버 스냅샷과 일부 달라도 상관없다(대조하지 않는다).
    ///
    /// 번들이 평평해서 `dong/` 접두어가 없다.
    static let tutorialDongGeoJson = Name("tutorial_dong", "geojson")
    /// 튜토리얼 TU_03·TU_04가 지도에 깔아 두는 추천 코스 A·B·C — 셋 다 닫힌 `LineString`이다.
    /// Android `core/map/assets/dong/tutorial_course.geojson`.
    ///
    /// **코스 A는 2026-12-01에 새 선으로 바뀌었다** — 324점, 5,115m, 점 간격 평균 16m다.
    /// 전에는 OpenFreeMap z14 타일의 `transportation` 레이어에서 달릴 수 있는 class만 뽑아 만든
    /// 루프였는데, 점 간격이 평균 38m라 지도를 크게 보면 선이 도로를 벗어나는 게 보였다 —
    /// 사용자가 도로에 스냅된 GPX를 받아 왔다. B·C는 그대로다(5,203m / 5,219m) — 선택되지 않는
    /// 배경 선이라 사용자가 감수하기로 했다.
    static let tutorialCourseGeoJson = Name("tutorial_course", "geojson")
    /// 시도 → 시군구 → 행정동 계층 — Android `dong/korea_region_hierarchy.json`.
    static let koreaRegionHierarchy = Name("korea_region_hierarchy", "json")
    /// 공용 로딩 모션 — Android `res/raw/runveal_loading_common.json`.
    static let loadingMotion = Name("runveal_loading_common", "json")
    /// 스플래시 로고 모션 — Android `res/raw/runveal_splash.json`. 360x220 캔버스 · 60fps ·
    /// 한 바퀴 2.05초이고, 이미지 에셋 없이 벡터만 쓴다.
    static let splashMotion = Name("runveal_splash", "json")

    struct Name {
        let resource: String
        let fileExtension: String

        init(_ resource: String, _ fileExtension: String) {
            self.resource = resource
            self.fileExtension = fileExtension
        }
    }

    static func url(_ name: Name) throws -> URL {
        guard let url = Bundle.main.url(forResource: name.resource, withExtension: name.fileExtension) else {
            throw Failure.notFound(name: name.resource, extension: name.fileExtension)
        }
        return url
    }

    static func text(_ name: Name) throws -> String {
        try String(contentsOf: url(name), encoding: .utf8)
    }

    static func data(_ name: Name) throws -> Data {
        try Data(contentsOf: url(name))
    }

    /// 없으면 `nil` — Android가 번들 에셋이 없을 때 조용히 빈 값으로 떨어지는 자리에 쓴다.
    static func textIfPresent(_ name: Name) -> String? {
        try? text(name)
    }
}
