import SwiftUI

/**
 러닝 중 지도 위에 띄우는 배너 — **한 번에 하나뿐이다**(설계서 C0-1 "화면 상단에 1개만 표시").

 전에는 일시정지·GPS 약함을 각자 `if`로 그려 VStack에 쌓는 구조였다. 둘은 `phase`로 우연히
 배타라 하나만 떴지만, 길안내까지 다섯 종류가 되면 **겹쳐 쌓인다.** 그래서 "지금 띄울 배너"를
 [resolve]가 **하나만** 골라 주고 호출부는 그걸 한 번만 그린다.

 **우선순위는 [resolve] 한 곳에만 적혀 있다** — 호출부에 `if`를 뿌리면 규칙이 두 군데로 갈라진다.
 */
enum RecordingBanner: Equatable {
    case paused
    case weakGps
    case offCourse
    /// 완주 — 최초 노출부터 5초만 띄운다(그 타이머는 호출부가 들고 있다).
    case destinationReached
    case guidance(CourseGuidance)

    /**
     설계서 11번의 우선순위를 그대로 옮긴 자리다:

     ```
     일시정지 > GPS 약함 > 코스 이탈 > 목적지 도착 > 방향 안내 · 도착 예정
     ```

     **러닝 시작 전·종료 후에는 아무것도 띄우지 않는다**(설계서 11번) — `phase`가 `.recording`·
     `.paused`가 아니면 `nil`이다.

     일시정지 중에는 길안내·이탈 판정 자체가 멈추지만(설계서 8번), 그 판정은 **공용 쪽 몫**이라
     여기서는 우선순위로만 가린다 — 멈춘 판정이 남긴 마지막 값이 비쳐 보이지 않게 한다.

     - Parameters:
       - isOffCourse: 코스선에서 40m 이상이 5초 지속된 상태(복귀는 25m·5초). 판정은 공용 쪽이다.
       - hasReachedDestination: 완주 배너를 띄울 시간인지. 5초 타이머가 끝나면 false로 내려온다.
       - guidance: 지금 안내할 회전·도착 예정. 없으면 nil.
     */
    static func resolve(
        phase: RecordingScreenPhase,
        isGpsWeak: Bool,
        isOffCourse: Bool,
        hasReachedDestination: Bool,
        guidance: CourseGuidance?
    ) -> RecordingBanner? {
        switch phase {
        case .idle:
            // 시작 전에는 띄우지 않는다. 종료 후는 이 화면에 오지 않는다 —
            // `RecordingScreenPhase`가 FINISHED를 안 그린다(그쪽 주석 참고).
            return nil
        case .paused:
            return .paused
        case .recording:
            break
        }
        if isGpsWeak { return .weakGps }
        if isOffCourse { return .offCourse }
        if hasReachedDestination { return .destinationReached }
        if let guidance { return .guidance(guidance) }
        return nil
    }

    var icon: RunvealIconSpec {
        switch self {
        case .paused: return RunvealIcons.pause
        case .weakGps, .offCourse: return RunvealIcons.alert
        case .destinationReached: return RunvealIcons.check
        case .guidance(let guidance): return guidance.icon
        }
    }

    var instruction: String {
        switch self {
        case .paused: return RunningStrings.pausedBannerTitle
        case .weakGps: return RunningStrings.weakGpsBannerTitle
        case .offCourse: return RunningStrings.offCourseBannerTitle
        case .destinationReached: return RunningStrings.destinationReachedBannerTitle
        case .guidance(let guidance): return guidance.instruction
        }
    }

    var description: String? {
        switch self {
        case .paused: return RunningStrings.pausedBannerDescription
        case .weakGps: return RunningStrings.weakGpsBannerDescription
        case .offCourse: return RunningStrings.offCourseBannerDescription
        case .destinationReached: return RunningStrings.destinationReachedBannerDescription
        case .guidance(let guidance): return guidance.roadName.map(RunningStrings.towardRoad)
        }
    }
}

/**
 지금 안내할 회전·도착 예정 하나 — 공용 산출(`commonMain`)이 돌려주는 값을 그대로 담는다.

 **거리 반올림까지 끝난 값을 받는다.** 설계서 10번의 "15m 초과는 10m 단위 반올림 / 15m 이하는
 `잠시 후`"와 그 히스테리시스("`잠시 후`를 띄운 뒤에는 거리가 늘어도 되돌리지 않는다")는
 **양쪽이 같아야 하는 규칙**이라 공용 쪽에서 정한다 — 여기서 다시 계산하면 두 플랫폼이 갈린다.
 */
struct CourseGuidance: Equatable {
    enum Kind: Equatable {
        case turnLeft
        case turnRight
        /// 순환 코스 반환점. ⚠ **아이콘이 아직 없다** — [icon] 주석 참고.
        case uTurn
        /// 도착 예정 — **코스 마지막 구간에서만**. 출발지와 도착지가 같아도 출발 때는 안 띄운다
        /// (설계서 5번). 그 판정도 공용 쪽이다.
        case arrival
    }

    let kind: Kind
    /// 반올림까지 끝난 남은 거리. **nil이면 "잠시 후"**(15m 이하).
    let distanceMeters: Int?
    /// 회전 뒤 진입하는 구간의 도로명(`milestones.name`). 모르는 구간이면 nil이라 생략한다.
    /// 좌·우회전에만 붙는다(설계서 2·3번).
    let roadName: String?

    /**
     ⚠ **유턴 아이콘(`icon/u-turn`)이 아직 없다.** `design/icons`에 나머지 여섯은 다 있는데
     유턴만 빠져 있어 사용자에게 올려 뒀다(2026-12-18). 아이콘이 오기 전까지 **좌회전 아이콘을
     임시로 쓴다** — 유턴은 왼쪽으로 돌아 나오는 모양이라 오른쪽보다는 덜 틀리다. 방향을 잘못
     가리키는 안내라서 **아이콘이 들어오면 이 분기부터 고쳐라.**

     아이콘을 받으면 `design/icons/`에 **넣기 전에** `<g clip-path>`를 벗기고 viewBox가 24×24인지
     확인해라 — 그 폴더는 생성기가 스캔해서, 규칙을 어긴 svg는 **두기만 해도 빌드가 깨진다**.
     */
    var icon: RunvealIconSpec {
        switch kind {
        case .turnLeft: return RunvealIcons.turnLeft
        case .turnRight: return RunvealIcons.turnRight
        case .uTurn: return RunvealIcons.turnLeft
        case .arrival: return RunvealIcons.pin
        }
    }

    var instruction: String {
        guard let distanceMeters else { return RunningStrings.guidanceSoon(kind) }
        return RunningStrings.guidanceDistance(kind, meters: distanceMeters)
    }
}
