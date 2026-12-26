import ActivityKit
import Foundation

/**
 러닝 실시간 현황(Live Activity)을 켜고 갱신하고 끄는 자리 — **앱 쪽 몫**이다. 그리는 건 위젯
 extension(`iosApp/LiveActivity/`)이고 여기서는 값만 보낸다.

 부르는 곳은 **`RecordingViewModel`의 티커 한 자리**다(1초마다 [sync]). 거기서 거리·시간·페이스를
 이미 계산하므로 같은 값을 그대로 넘긴다 — 띄울지·보낼지 판단은 전부 이 클래스가 한다.
 종료는 두 곳에서 내린다: 종료 인텐트(`stopTracking` 직전)와, 그 경로를 안 거친 경우를 받는
 티커의 "기록 중이 아님" 가지.

 **코스 러닝이든 자유 러닝이든 똑같이 뜬다.** `courseRun`은 2차 회전 안내를 가르는 값일 뿐이다
 ([RunvealActivityAttributes] 주석).

 ⚠ **아직 기기에서 뜨는 걸 본 사람이 없다.** 2026-12-26 기준 `mode: compile`은 통과했지만
 (타깃 배선·ActivityKit 호출·동기화 그룹 공유가 전부 확인됐다) **`com.sloth.runveal.LiveActivity`용
 Ad Hoc 프로파일이 아직 없어** `mode: archive`를 못 돌렸고, 그래서 `dev-ios`(테스터 배포)에도
 들어가지 않았다. 실제로 뜨는지·멈춤 표시가 맞는지는 그 뒤에 확인한다.
 */
@MainActor
final class RunvealLiveActivityController {
    static let shared = RunvealLiveActivityController()

    private var activity: Activity<RunvealActivityAttributes>?
    private var lastPushedAt: Date?
    private var lastDistanceMeters: Double?
    /// 마지막으로 보낸 일시정지 여부 — 경계에서만 즉시 보내려고 들고 있는다.
    private var lastIsPaused = false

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
    /// 거리가 안 변해도 이만큼 지나면 한 번은 보낸다 — 제자리에 서 있을 때 페이스가 멈추지 않게.
    private static let refreshInterval: TimeInterval = 30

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

    /**
     지금 상태를 위젯에 맞춘다 — **러닝 화면 티커가 1초마다 이 하나만 부른다.**

     호출부가 "언제 보낼지"를 몰라도 되게 **판단을 전부 여기 모았다**: 아직 안 떴으면 띄우고,
     일시정지/재개 경계면 즉시 보내고, 달리는 중이면 임계값을 넘을 때만 보낸다. 호출부에
     `if`를 뿌리면 그 규칙이 두 군데로 갈라진다.

     **멈춰 있어도 주기적으로 한 번은 보낸다**([refreshInterval]). 제자리에 서 있으면 거리는 그대로인데
     시간은 흘러 **평균 페이스가 계속 나빠지므로**, 거리만 기준으로 삼으면 위젯의 페이스가 앱과
     어긋난 채 멈춘다.
     */
    func sync(
        courseRun: Bool,
        isPaused: Bool,
        distanceMeters: Double,
        distanceText: String,
        paceText: String,
        elapsed: TimeInterval,
        elapsedText: String
    ) {
        guard activity == nil || isPaused != lastIsPaused || shouldRefresh(distanceMeters: distanceMeters) else { return }

        let state = RunvealActivityAttributes.ContentState(
            distanceText: distanceText,
            paceText: paceText,
            timer: isPaused
                ? .paused(elapsedText: elapsedText)
                : .running(since: Date(timeIntervalSinceNow: -elapsed)),
            accessory: isPaused ? .paused : nil
        )
        lastIsPaused = isPaused
        lastDistanceMeters = distanceMeters

        if let activity {
            push(activity, state)
            return
        }
        guard isEnabledBySetting else { return }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        activity = try? Activity.request(
            attributes: RunvealActivityAttributes(courseRun: courseRun),
            content: ActivityContent(state: state, staleDate: Date(timeIntervalSinceNow: Self.staleAfter))
        )
        lastPushedAt = Date()
    }

    func end() {
        guard let activity else { return }
        self.activity = nil
        lastPushedAt = nil
        lastDistanceMeters = nil
        lastIsPaused = false
        Task { await activity.end(nil, dismissalPolicy: .immediate) }
    }

    // MARK: - 내부

    private func shouldRefresh(distanceMeters: Double) -> Bool {
        guard let lastPushedAt else { return true }
        let waited = Date().timeIntervalSince(lastPushedAt)
        if waited >= Self.refreshInterval { return true }
        guard waited >= Self.minimumInterval else { return false }
        return abs(distanceMeters - (lastDistanceMeters ?? 0)) >= Self.distanceStepMeters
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
