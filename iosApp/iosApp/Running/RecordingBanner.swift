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
 안내 종류 — 공용 `CourseTurnKind`(`LEFT`/`RIGHT`/`U_TURN`/`ARRIVAL`)와 **같은 자리**다.

 공용 타입이 `dev-ios`로 넘어오면 이 enum을 지우고 그걸 쓴다. 그래서 **중첩하지 않고 최상위**에
 뒀다 — Kotlin 쪽도 `CourseGuidance` 밖의 독립 enum이라 중첩으로 두면 갈아끼울 때 참조가 전부 바뀐다.

 **케이스 철자는 확인됐다.** Kotlin enum 항목은 `SCREAMING_SNAKE` → `lowerCamelCase`로
 내보내진다 — 추측이 아니라 이 저장소에 **이미 빌드를 통과해 돌아가는 사례**가 있다:
 `SnapshotVariant.RESULT_CARD`(`snapshot/SnapshotRequest.kt:12`)를 Swift가 `.resultCard`로 받는다
 (`CourseSnapshotRenderer.swift:379`·`410`, `ResultViewModel.swift:55`). 그래서 `U_TURN`은 `uTurn`이다.
 */
enum CourseTurnKind: Equatable {
    case left
    case right
    /// 순환 코스 반환점.
    case uTurn
    /// 도착 예정 — **코스 마지막 구간에서만**. 출발지와 도착지가 같아도 출발 때는 안 띄운다
    /// (설계서 5번). 그 판정은 공용 `CourseGuideEngine`이 한다.
    case arrival
}

/**
 지금 안내할 회전·도착 예정 하나 — 공용 `com.sloth.runveal.guide.CourseGuidance`와 **필드까지 같게**
 맞춰 둔 자리다(`kind` / `distanceMeters` / `roadName`). 공용 타입이 오면 이걸 지우고 그대로 바꿔 끼운다.

 **거리 반올림까지 끝난 값을 받는다.** 설계서 10번의 "15m 초과는 10m 단위 반올림 / 15m 이하는
 `잠시 후`"와 그 히스테리시스("`잠시 후`를 띄운 뒤에는 거리가 늘어도 되돌리지 않는다")는
 **양쪽이 같아야 하는 규칙**이라 공용 `CourseGuideEngine`이 정한다 — 여기서 다시 계산하면 갈린다.

 ⚠⚠ **갈아끼울 땐 이 struct(와 [CourseTurnKind])를 먼저 지워라.** 공용 타입이 `dev-ios`로 오면
 `SharedLogic.CourseGuidance`와 이 로컬 타입이 **같은 이름으로 동시에 보인다.** 그때 Swift는
 **로컬 타입을 조용히 우선한다** — 에러도 경고도 없이 예전 껍데기가 계속 돈다("타입을 갈아끼웠는데
 왜 안 움직이지"가 되는 자리다). 먼저 지우면 멤버 이름이 같아서 호출부는 그대로 컴파일된다.

 ⚠ **아직 실증이 없는 것** — `distanceMeters`가 Swift에서 **`KotlinInt?`**로 온다는 것. `Int?`가
 아니라서 `.intValue` 변환이 붙을 텐데, 열거형 철자와 달리 저장소에 선례를 못 찾았다. 미확인으로 둔다.

 **단, 그건 갈아끼울 때의 이야기다.** 지금 이 struct와 [CourseTurnKind]는 **Swift로 직접 선언한
 로컬 타입**이라 브리징이 끼어들지 않고, **2026-12-22 `build-ios` 통과로 컴파일이 확인됐다**
 (`RecordingBanner`·`RunningStrings`의 문구 포맷까지 전부). 공용 타입으로 바꾸는 날에만 위 두 줄
 (`KotlinInt?` 변환, 그리고 그림자 때문에 로컬 타입을 먼저 지우는 순서)이 다시 쟁점이 된다.
 */
struct CourseGuidance: Equatable {
    let kind: CourseTurnKind
    /// 반올림까지 끝난 남은 거리. **nil이면 "잠시 후"**(15m 이하).
    let distanceMeters: Int?
    /**
     회전 뒤 진입하는 구간의 도로명(`milestones.name`) — 좌·우회전에만 붙는다(설계서 2·3번).

     ⚠ **1차에는 항상 nil이다**(2026-12-18 사용자 확정: 도로명은 2차). 그래서 지금은 보조 문구가
     아예 안 뜬다 — 배선과 문구(`RunningStrings.towardRoad`)는 2차에 바로 쓰도록 남겨 둔다.
     */
    let roadName: String?

    /**
     아이콘 넷은 전부 `design/icons`에서 생성기가 내보낸 것이다(`RunvealIcons`).

     ⚠ **`design/icons/`에 svg를 넣을 땐 `<g clip-path>`를 벗기고 viewBox가 24×24인지 확인해라.**
     그 폴더는 생성기가 **스캔**해서, 규칙을 어긴 svg는 **두기만 해도 빌드가 깨진다**(루트의
     `path`/`circle`만 받고 그 외 엘리먼트에서 `error(...)`로 멈춘다 — 2026-12-16에 겪었다).
     `u-turn.svg`는 그 둘을 다 충족하는 걸 확인하고 넣었다(2026-12-20).
     */
    var icon: RunvealIconSpec {
        switch kind {
        case .left: return RunvealIcons.turnLeft
        case .right: return RunvealIcons.turnRight
        case .uTurn: return RunvealIcons.uTurn
        case .arrival: return RunvealIcons.pin
        }
    }

    var instruction: String {
        guard let distanceMeters else { return RunningStrings.guidanceSoon(kind) }
        return RunningStrings.guidanceDistance(kind, meters: distanceMeters)
    }
}
