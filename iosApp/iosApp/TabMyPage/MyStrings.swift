import Foundation

/// MY 탭의 정적 텍스트 — Android `feature:tab-mypage`의 `res/values/strings.xml`과 1:1 대응.
enum MyStrings {
    static let title = "MY"

    static let statExploredDongLabel = "탐험한 동"
    static let statExploredDongUnit = "개"
    static let statTotalDistanceLabel = "누적 거리"
    static let statTotalDistanceUnit = "km"

    static let sectionSettings = "설정"
    static let menuLocationPermission = "위치 권한 설정"
    static let menuLocationPermissionGranted = "허용됨"
    static let menuLocationPermissionDenied = "허용 안 됨"

    // ⚠️ 테스트용 — UT 샘플 GPX 넣기. 머지 전에 이 여섯 줄과 `IosUtSampleGpx`를 지울 것.
    static let menuImportSampleGpx = "테스트 GPX 불러오기"
    static let menuImportSampleGpxDescription = "UT 샘플 러닝 기록을 저장해요"
    static let menuImportSampleGpxRunning = "저장하는 중…"
    static let sampleGpxImportedToast = "테스트 기록을 저장했어요"
    static let sampleGpxAlreadyToast = "테스트 기록이 이미 저장돼 있어요"
    static let sampleGpxFailedToast = "테스트 기록을 저장하지 못했어요"

    /// 섹션 머리 — 약관만 있던 자리가 아니라 **앱 정보 전반**이 됐다(튜토리얼 다시 보기·앱 버전).
    /// 아래 약관 항목 키들은 실제로 약관이라 이름을 그대로 둔다.
    static let appInfoTitle = "앱 정보"
    /// 그 섹션 **첫 줄** — 누르면 튜토리얼을 처음부터 다시 본다.
    static let appInfoReplayTutorial = "튜토리얼 다시 보기"
    static let termsPolicyService = "서비스 이용약관"
    static let termsPolicyPrivacy = "개인정보 처리방침"
    static let termsPolicyOpenSource = "오픈소스 라이선스"
    static let termsPolicyAppVersion = "앱 버전 정보"

    static let ossMapSection = "지도"
    static let ossMapData = "지도 데이터 © OpenStreetMap contributors"
    static let ossMapDataLicense = "ODbL 1.0"
    static let ossMapTiles = "지도 타일 OpenFreeMap · OpenMapTiles"
    static let ossMapTilesLicense = "BSD 3-Clause"
    static let ossMapDong = "행정동 경계 행정안전부 · vuski/admdongkor"
    static let ossMapDongLicense = "CC BY 4.0 · 공공누리 제1유형"
    static let ossLibrarySection = "라이브러리"
}
