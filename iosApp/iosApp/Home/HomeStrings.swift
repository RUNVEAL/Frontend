import Foundation

/// 홈 셸의 정적 텍스트 — Android `feature:home`의 `res/values/strings.xml`과 1:1 대응.
enum HomeStrings {
    /// 요약 카드에서 동 이름을 아직 못 받았을 때 — 꼬리표 없이 이 문구만 보인다.
    static let locationPermissionOffBannerMessage = "위치 권한이 꺼져 있어요"
    static let locationPermissionOffBannerAction = "허용하기"
    static let locationServicesOffBannerMessage = "위치 서비스가 꺼져 있어요"
    static let locationServicesOffBannerAction = "위치 켜기"

    // 서버 데이터 안내 배너 — 뭘 못 받았는지에 따라 문구가 다르다. 동 이름만 실패했으면 지도는
    // 제대로 보이는데 "지도 데이터를 못 받았다"는 틀린 안내가 된다(Android와 같은 분기).
    static let serverDataErrorBannerMessageMap = "지도 데이터를 받지 못했어요"
    static let serverDataErrorBannerMessageDong = "현재 위치 정보를 받지 못했어요"
    static let serverDataErrorBannerMessageRetrying = "데이터를 다시 받고 있어요"
    static let serverDataErrorBannerAction = "다시 시도"

    /// 끊긴 러닝을 복구해 저장했을 때 — 거리를 함께 보여줘서 기록 목록에 새로 생긴 그 러닝이
    /// 무엇인지 바로 닿게 한다. **Android와 문구가 다르다**: Android는 다이얼로그로 띄우고
    /// "배터리 절전 설정이 원인일 수 있어요 → 설정 열기"를 같이 붙이는데, iOS에서 이 상황은 OS가
    /// 절전 정책으로 앱을 재우는 게 아니라 메모리 압박으로 백그라운드 앱을 종료하는 경우라
    /// **사용자가 설정에서 막을 수 있는 항목이 없다** — 짚어 줄 자리가 없으니 사실만 알린다.
    static func runRecoveredToast(_ km: String) -> String {
        "앱이 꺼져 끊긴 러닝을 \(km)km까지 저장했어요"
    }

    static let tabHome = "홈"
    static let tabCourse = "내 코스"
    static let tabRecord = "기록"
    static let tabMy = "MY"
}
