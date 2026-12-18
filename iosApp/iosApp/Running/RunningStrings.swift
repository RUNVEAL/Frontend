import Foundation

/// 러닝 기록·결과 화면의 정적 텍스트 — Android `feature:running`의 `res/values/strings.xml`과 1:1 대응.
enum RunningStrings {
    static let recordingElapsedLabel = "경과 시간"
    static let recordingPaceLabel = "평균 페이스"
    static let recordingDistanceUnit = "km"
    static let recordingStopButton = "종료하기"
    static let recordingResumeButton = "재개"
    static let recordingFinishDialogTitle = "러닝을 끝낼까요?"
    static let recordingFinishDialogDescription = "지금까지 달린 기록이 저장되고 탐험 지도에 반영돼요."
    static let recordingFinishDialogConfirm = "끝내기"
    static let recordingFinishDialogCancel = "취소"
    static let recordingFinishDialogUnsavedTitle = "러닝 기록이 너무 짧아요"
    static let recordingFinishDialogUnsavedDescription = "100m 또는 1분 미만은 저장되지 않아요."
    static let recordingFinishDialogUnsavedConfirm = "저장 없이 종료"
    static let recordingFinishDialogUnsavedCancel = "계속 달리기"
    static let recordingLegendTodayLabel = "오늘 달린 길"
    static let recordingLegendNewLabel = "새로 탐험한 길"
    static let recordingLegendCourseLabel = "추천 코스"
    static func recordingCourseRemainingDistance(_ km: String) -> String { "남은 거리 \(km)km" }
    static let recordingCourseProgressLabel = "코스 진행"
    static let recordingCourseProgressUnit = "%"
    static let recordingLocateAccessibilityLabel = "내 위치"
    static func recordingNewDistance(_ km: String) -> String { "+\(km)km" }

    static let resultTitle = "러닝 완료!"
    static func resultNewRoadValue(_ km: String) -> String { "+\(km)" }
    static func resultDongRateLabel(_ name: String) -> String { "\(name) 탐험률" }
    static let resultRateArrow = "→"
    static func resultRatePercent(_ percent: Int) -> String { "\(percent)%" }
    static let resultDistanceLabel = "거리"
    static let resultElapsedLabel = "시간"
    static let resultDetailButton = "기록 상세보기"
    static let resultSaveImageButton = "이미지 저장하기"
    // 저장 이미지에서 지나간 동이 여럿일 때 — 첫 동만 적고 나머지는 개수로 줄인다.
    static func resultShareMoreDong(_ count: Int) -> String { "외 \(count)개 동" }
    // 결과 이미지 저장 안내
    static let resultSaveImageSuccess = "사진에 저장했어요"
    static let resultSaveImageFailure = "저장하지 못했어요"
    static let resultSaveImagePermissionDenied = "저장하려면 사진 추가 권한이 필요해요"
    static let resultCloseAccessibilityLabel = "닫기"
    static let resultMapAccessibilityLabel = "이번 러닝 경로 지도"

    // 일시정지 배너 — 지도 위에 띄워 기록이 멈춘 걸 알린다(시안 C0-1).
    static let pausedBannerTitle = "일시정지 중"
    static let pausedBannerDescription = "러닝 기록이 멈췄어요"
    // GPS 신호 약함 안내 — 기록이 끊길 수 있다는 걸 러닝 중에 알린다.
    static let weakGpsBannerTitle = "GPS 신호가 약해요"
    static let weakGpsBannerDescription = "일부 구간이 기록되지 않을 수 있어요."

    // MARK: - 코스 길안내 배너 (설계서 C0-1 §2)

    /// ⚠ **설계서에 문구가 없다.** 2026-12-18 설계서의 배너 표에서 "코스 이탈"만 문구 칸이 비어
    /// 있다(일시정지·GPS 약함은 기존 문구를 쓰라는 뜻의 빈칸이지만, 이탈은 새 배너라 쓸 게 없다).
    /// 아래는 **확정 전 임시 문구**다 — 사용자 확인이 오면 바꾼다. 내가 지어낸 copy라는 걸
    /// 알아볼 수 있게 여기 적어 둔다.
    static let offCourseBannerTitle = "코스에서 벗어났어요"
    static let offCourseBannerDescription = "코스로 돌아가면 안내를 다시 시작해요."

    /// 완주 — 최초 노출부터 5초만 띄운다(설계서 9번).
    static let destinationReachedBannerTitle = "목적지에 도착했어요"
    static let destinationReachedBannerDescription = "설정한 코스를 완주했어요."

    /// 회전 뒤 진입하는 도로 이름 — 보조 문구로 붙는다. 모르는 구간이면 호출부가 생략한다.
    static func towardRoad(_ name: String) -> String { "\(name) 방면" }

    /// 15m 이하 — 거리 대신 "잠시 후"다(설계서 10번).
    static func guidanceSoon(_ kind: CourseGuidance.Kind) -> String {
        "잠시 후 \(guidanceNoun(kind))"
    }

    /// 15m 초과 — 10m 단위로 반올림된 거리를 앞세운다. 반올림은 공용 쪽에서 끝내 온다.
    static func guidanceDistance(_ kind: CourseGuidance.Kind, meters: Int) -> String {
        "\(meters)m 앞 \(guidanceNoun(kind))"
    }

    /// 두 문구가 **같은 명사**를 쓰므로 한 곳에서 낸다 — "잠시 후 좌회전"과 "50m 앞 좌회전".
    private static func guidanceNoun(_ kind: CourseGuidance.Kind) -> String {
        switch kind {
        case .turnLeft: return "좌회전"
        case .turnRight: return "우회전"
        case .uTurn: return "유턴"
        case .arrival: return "도착"
        }
    }
}

/// 경과 시간·페이스 포맷 — 기록 화면과 결과 화면, 기록 탭이 같은 공식을 써야 한다
/// (결과에서 6'05″로 보이는 페이스가 목록에서 다르면 안 된다).
enum RunFormat {
    /// "MM:SS" — 60분을 넘어도 분으로만 센다(Android와 같다).
    static func elapsed(_ elapsedMs: Int64) -> String {
        let totalSeconds = elapsedMs / 1000
        return String(format: "%02d:%02d", totalSeconds / 60, totalSeconds % 60)
    }

    /// "6'02″" 형태 — km당 분'초″.
    static func pace(elapsedMs: Int64, distanceMeters: Double) -> String {
        guard distanceMeters > 0 else { return "0'00″" }
        let paceSecondsPerKm = (Double(elapsedMs) / 1000) / (distanceMeters / 1000)
        let minutes = Int(paceSecondsPerKm / 60)
        let seconds = Int(paceSecondsPerKm.truncatingRemainder(dividingBy: 60))
        return "\(minutes)'" + String(format: "%02d", seconds) + "″"
    }

    static func kilometers(_ meters: Double, fractionDigits: Int = 2) -> String {
        String(format: "%.\(fractionDigits)f", meters / 1000)
    }
}
