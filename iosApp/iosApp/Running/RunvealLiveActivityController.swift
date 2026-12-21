import ActivityKit
import Foundation

/**
 러닝 실시간 현황(Live Activity)을 켜고 갱신하고 끄는 자리 — **앱 쪽 몫**이다. 그리는 건 위젯
 extension(`iosApp/LiveActivity/`)이고 여기서는 값만 보낸다.

 ⚠ **아직 아무도 부르지 않는다.** 1단계는 "타깃이 붙고 컴파일되는지"까지라, 러닝 화면 배선
 (`RecordingViewModel`이 시작·일시정지·종료에서 이걸 부르는 것)은 다음 단계다. 지금 이 파일이 있는
 이유는 `mode: compile`이 ActivityKit 호출부까지 같이 검증하게 하려는 것이다.
 */
@MainActor
final class RunvealLiveActivityController {
    static let shared = RunvealLiveActivityController()

    private var activity: Activity<RunvealActivityAttributes>?
    private var lastPushedAt: Date?
    private var lastDistanceMeters: Double?
    private var lastPaceSecondsPerKm: Double?

    private init() {}

    // MARK: - 갱신 임계값

    /**
     ⚠ **ActivityKit의 실제 갱신 예산은 이 저장소에서 확인할 수 없다.** 아래 값은 "호출을 최소화하는
     설계"지 검증된 한도가 아니다 — 실기에서 갱신이 끊기면 여기부터 늘린다.

     초마다 보낼 필요가 **애초에 없다**: 경과 시간은 위젯이 `Text(timerInterval:)`로 스스로 센다
     (`RunvealActivityTimer` 주석). 그래서 거리·페이스가 의미 있게 바뀔 때만 보낸다.

     러닝 트래커가 위치를 **5초 간격**으로 흘리므로(`RunvealRunTracker.minUpdateInterval`) 아래
     10초 바닥은 그 절반 이하로 호출을 줄인다.
     */
    private static let minimumInterval: TimeInterval = 10
    private static let distanceStepMeters: Double = 50
    private static let paceStepSecondsPerKm: Double = 3

    /**
     앱이 죽은 뒤 위젯이 **낡은 값을 영원히 띄우지 않게** 두는 상한.

     강제 종료되면 앱이 아무것도 못 한다 — `staleDate`가 유일한 손잡이다. 10초마다 갱신하는 앱
     기준으로 2분이면 "뭔가 잘못됐다"가 분명하다.
     */
    private static let staleAfter: TimeInterval = 120

    /// 사용자가 설정에서 끌 수 있다(설계서) — 꺼져 있으면 아예 시작하지 않는다.
    ///
    /// ⚠ **설정 화면의 토글은 아직 없다.** 지금은 이 키를 읽기만 한다 — 기본값은 켜짐이다.
    static let enabledDefaultsKey = "runveal.liveActivity.enabled"

    private var isEnabledBySetting: Bool {
        UserDefaults.standard.object(forKey: Self.enabledDefaultsKey) as? Bool ?? true
    }

    // MARK: - 수명

    func start(courseRun: Bool, distanceText: String, paceText: String, elapsed: TimeInterval) {
        guard isEnabledBySetting, activity == nil else { return }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        let state = RunvealActivityAttributes.ContentState(
            distanceText: distanceText,
            paceText: paceText,
            timer: .running(since: Date(timeIntervalSinceNow: -elapsed)),
            accessory: nil
        )
        activity = try? Activity.request(
            attributes: RunvealActivityAttributes(courseRun: courseRun),
            content: ActivityContent(state: state, staleDate: Date(timeIntervalSinceNow: Self.staleAfter))
        )
        lastPushedAt = Date()
    }

    /// 달리는 중 갱신 — **임계값을 넘을 때만** 실제로 보낸다.
    func update(distanceMeters: Double, distanceText: String, paceSecondsPerKm: Double, paceText: String, elapsed: TimeInterval) {
        guard let activity else { return }
        guard shouldPush(distanceMeters: distanceMeters, paceSecondsPerKm: paceSecondsPerKm) else { return }
        let state = RunvealActivityAttributes.ContentState(
            distanceText: distanceText,
            paceText: paceText,
            timer: .running(since: Date(timeIntervalSinceNow: -elapsed)),
            accessory: nil
        )
        push(activity, state)
        lastDistanceMeters = distanceMeters
        lastPaceSecondsPerKm = paceSecondsPerKm
    }

    /// 일시정지 — 시간을 **멈춘 문자열**로 바꾼다. `timerInterval`로는 멈출 수 없다.
    func pause(distanceText: String, paceText: String, elapsedText: String) {
        guard let activity else { return }
        push(activity, RunvealActivityAttributes.ContentState(
            distanceText: distanceText,
            paceText: paceText,
            timer: .paused(elapsedText: elapsedText),
            accessory: .paused
        ))
    }

    /// 재개 — 다시 위젯이 세게 한다.
    func resume(distanceText: String, paceText: String, elapsed: TimeInterval) {
        guard let activity else { return }
        push(activity, RunvealActivityAttributes.ContentState(
            distanceText: distanceText,
            paceText: paceText,
            timer: .running(since: Date(timeIntervalSinceNow: -elapsed)),
            accessory: nil
        ))
    }

    func end() {
        guard let activity else { return }
        self.activity = nil
        lastPushedAt = nil
        lastDistanceMeters = nil
        lastPaceSecondsPerKm = nil
        Task { await activity.end(nil, dismissalPolicy: .immediate) }
    }

    // MARK: - 내부

    private func shouldPush(distanceMeters: Double, paceSecondsPerKm: Double) -> Bool {
        if let lastPushedAt, Date().timeIntervalSince(lastPushedAt) < Self.minimumInterval { return false }
        let movedEnough = abs(distanceMeters - (lastDistanceMeters ?? 0)) >= Self.distanceStepMeters
        let paceChangedEnough = abs(paceSecondsPerKm - (lastPaceSecondsPerKm ?? 0)) >= Self.paceStepSecondsPerKm
        return movedEnough || paceChangedEnough
    }

    private func push(_ activity: Activity<RunvealActivityAttributes>, _ state: RunvealActivityAttributes.ContentState) {
        lastPushedAt = Date()
        Task {
            await activity.update(
                ActivityContent(state: state, staleDate: Date(timeIntervalSinceNow: Self.staleAfter))
            )
        }
    }
}
