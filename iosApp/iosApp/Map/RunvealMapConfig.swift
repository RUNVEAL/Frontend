import Foundation
import SharedLogic

/// sharedLogic `MapConfig`(두 플랫폼 공용 지도 상수)를 Swift에서 쓰기 좋게 한 번 감싼 것.
///
/// 값 자체는 전부 Kotlin 쪽 한 곳에서 온다 — 여기에 숫자를 다시 적지 않는다. Kotlin/Native가
/// `const val`을 내보내는 이름(대문자 스네이크)에 기대는 코드가 여기에만 모이게 하는 목적도 있다.
enum RunvealMapConfig {
    private static var config: MapConfig { MapConfig.shared }

    static let styleURL = URL(string: MapConfig.shared.STYLE_URL)

    static var seoulCityHall: LatLon { config.SEOUL_CITY_HALL }
    static var initialZoom: Double { config.INITIAL_ZOOM }
    /// 러닝을 시작할 때 맞추는 줌 — 달리는 길이 보일 만큼 가깝게.
    static var recordingZoom: Double { config.RECORDING_ZOOM }
    /// A3-4(줌 인) 전환 기준. 동 레이어가 사라지는 기준도 같은 값이다.
    static var zoomInThreshold: Double { config.ZOOM_IN_THRESHOLD }
    /// 다른 탭에서 홈 줌인 뷰로 보낼 때 맞추는 줌 — [zoomInThreshold]보다 넉넉히 위다.
    static var homeZoomIn: Double { config.HOME_ZOOM_IN }
    static var sigunguSwitchZoom: Double { config.SIGUNGU_SWITCH_ZOOM }
    static var sidoSwitchZoom: Double { config.SIDO_SWITCH_ZOOM }
    static var minZoomPreference: Double { config.MIN_ZOOM_PREFERENCE }
    /// A3-1 "길 단위" 홈 지도의 줌 범위 — 동네 단위에는 걸지 않는다(시도·시군구가 그 아래에서 나온다).
    static var roadScaleMinZoom: Double { config.ROAD_SCALE_MIN_ZOOM }
    static var roadScaleMaxZoom: Double { config.ROAD_SCALE_MAX_ZOOM }
    /// A3-1 진입 줌 — "내 동네" 중심으로 이만큼 당겨서 연다(반경 약 400m).
    static var roadScaleEntryZoom: Double { config.ROAD_SCALE_ENTRY_ZOOM }
    /// A3-2 "동네 단위"의 줌 상한 — 길 단위 진입 줌(16) 바로 아래다. 하한은 안 둔다.
    static var dongScaleMaxZoom: Double { config.DONG_SCALE_MAX_ZOOM }
    static var dongScaleEntryZoom: Double { config.DONG_SCALE_ENTRY_ZOOM }
    /// 읍·면·동 ↔ 시·군·구 히스테리시스 — 지금 단계에 따라 이 둘 중 하나가 임계값이 된다.
    static var sigunguShowZoom: Double { config.SIGUNGU_SHOW_ZOOM }
    static var dongRestoreZoom: Double { config.DONG_RESTORE_ZOOM }
    static var koreaBoundsNorthWest: LatLon { config.KOREA_BOUNDS_NORTH_WEST }
    static var koreaBoundsSouthEast: LatLon { config.KOREA_BOUNDS_SOUTH_EAST }

    static var sourceVisitedRoad: String { config.SOURCE_VISITED_ROAD }
    static var sourceLiveRunOld: String { config.SOURCE_LIVE_RUN_OLD }
    static var sourceLiveRunNew: String { config.SOURCE_LIVE_RUN_NEW }
    static var sourceRecommendedRoute: String { config.SOURCE_RECOMMENDED_ROUTE }
    static var sourceCourseDetailRoute: String { config.SOURCE_COURSE_DETAIL_ROUTE }
    static var sourceRecordingCourseGuide: String { config.SOURCE_RECORDING_COURSE_GUIDE }

    /**
     튜토리얼 TU_03이 코스 A·B·C를 올리는 소스 — **iOS에만 있다**(공용 `MapConfig`에는 없다).

     추천 결과 화면과 같은 레이어 묶음(`RecommendedRouteLayer`)을 쓰지만 **글로우만 다르다**:
     추천·상세는 2026-12-02에 글로우를 뺐고 튜토리얼은 **그대로 두라는 사용자 결정**이다. 같은
     소스 ID에 화면별 설정을 걸면 규칙이 두 군데로 갈라지므로 소스를 갈랐다 — 글로우를 쓰는 소스가
     어느 것인지는 `RunvealMap.applyLineLayers`의 호출 한 자리에서 읽힌다.

     공용에 올리지 않은 이유: 이 소스를 쓰는 건 iOS 튜토리얼 화면뿐이고, Android는 자기 쪽에서
     같은 결과를 다른 구조로 낼 수 있다(보이는 결과만 같으면 된다).
     */
    static let sourceTutorialRoute = "tutorial-course-route"


    static var layerVisitedRoadLine: String { config.LAYER_VISITED_ROAD_LINE }

    static var sourceDongFill: String { config.SOURCE_DONG_FILL }
    static var sourceDongLine: String { config.SOURCE_DONG_LINE }
    static var sourceDongLabel: String { config.SOURCE_DONG_LABEL }
    static var layerDongFill: String { config.LAYER_DONG_FILL }
    static var layerDongLine: String { config.LAYER_DONG_LINE }
    static var layerDongLabel: String { config.LAYER_DONG_LABEL }
    /// 메인 동 라벨(현위치 동)만 그리는 레이어 — 일반 라벨 레이어와 **배타 필터**로 갈린다.
    static var layerDongLabelMain: String { config.LAYER_DONG_LABEL_MAIN }

    static var sourceSigunguLine: String { config.SOURCE_SIGUNGU_LINE }
    static var sourceSigunguLabel: String { config.SOURCE_SIGUNGU_LABEL }
    static var layerSigunguLine: String { config.LAYER_SIGUNGU_LINE }
    static var layerSigunguLabel: String { config.LAYER_SIGUNGU_LABEL }

    static var sourceSidoLine: String { config.SOURCE_SIDO_LINE }
    static var sourceSidoLabel: String { config.SOURCE_SIDO_LABEL }
    static var layerSidoLine: String { config.LAYER_SIDO_LINE }
    static var layerSidoLabel: String { config.LAYER_SIDO_LABEL }

    static var baseStylePlaceLabelLayers: [String] { config.BASE_STYLE_PLACE_LABEL_LAYERS }
    static var baseStyleRoadLabelLayers: [String] { config.BASE_STYLE_ROAD_LABEL_LAYERS }
    static var baseStyleBoundaryLayers: [String] { config.BASE_STYLE_BOUNDARY_LAYERS }
    static var baseStyleMajorRoadLayers: [String] { config.BASE_STYLE_MAJOR_ROAD_LAYERS }
    static var baseStyleRoadLayers: [String] { config.BASE_STYLE_ROAD_LAYERS }

    static var sourceBaseStyle: String { config.SOURCE_BASE_STYLE }
    static var layerBaseBuilding: String { config.LAYER_BASE_BUILDING }
    /// 줌 단계별로 띄울 장소 이름 묶음 — 어느 분류를 어느 줌부터 보일지가 여기 있다.
    /// 레이어로 옮기는 건 `PlaceLabelLayers`가 한다.
    static var placeLabelSpecs: [PlaceLabelSpec] { config.PLACE_LABEL_SPECS }
    /// 위 레이어들에 주는 상수 sortKey — 우리 동 라벨(음수)보다 커서 충돌 때 밀린다.
    static var placeLabelSortKey: Double { config.PLACE_LABEL_SORT_KEY }
    /// 지도 라벨 자간(em) — **장소 이름과 동 라벨이 같이 읽는다.** 양쪽 플랫폼이 각자 숫자를
    /// 적으면 조용히 갈리는 값이라 공용으로 둔 것이다(상수 KDoc에 네 자리 표가 있다).
    static var mapLabelLetterSpacingEm: Double { config.MAP_LABEL_LETTER_SPACING_EM }
    static var layerBaseLandusePark: String { config.LAYER_BASE_LANDUSE_PARK }
    static var layerBaseLandcoverWood: String { config.LAYER_BASE_LANDCOVER_WOOD }
    static var layerBaseLandcoverGrass: String { config.LAYER_BASE_LANDCOVER_GRASS }
}
