import CoreLocation
import Foundation
import SharedLogic
import UIKit

/// 러닝 기록의 위치 수신 담당 — Android `TrackingService`의 **플랫폼 부분**에 해당한다.
///
/// Android는 Foreground Service + 알림으로 화면이 꺼져도 기록을 잇지만, iOS는
/// `allowsBackgroundLocationUpdates`(Info.plist `UIBackgroundModes: location`)로 같은 일을 한다 —
/// 그래서 알림 채널/알림 갱신 코드가 없다.
///
/// 받은 점을 넣고 나면 나머지(실시간 매칭, 종료 시 저장·최종 매칭·결과 publish)는 전부
/// sharedLogic [IosRunSession]이 처리한다.
///
/// 플랫폼 몫이 하나 더 있다 — **저장이 끝날 때까지 앱이 잠들지 않게 붙잡는 것**이다
/// ([beginSaveAssertion]). Android는 그 자리를 "저장 중" 포그라운드 알림으로 버틴다.
@MainActor
final class RunvealRunTracker: NSObject, ObservableObject, CLLocationManagerDelegate {
    static let shared = RunvealRunTracker()

    /// GPS 수신 최소 간격 — Android도 5초다(문서 원안의 1초에서 배터리·데이터량 고려해 조정).
    /// iOS `CLLocationManager`에는 "요청 간격" 설정이 없어서 들어온 점을 이 간격으로 걸러낸다.
    private static let minUpdateInterval: TimeInterval = 5

    /// 저장 보증에 붙이는 이름 — Instruments·콘솔에서 어느 작업이 시간을 쥐고 있는지 보인다.
    private static let saveAssertionName = "runveal.save-track"

    private let manager = CLLocationManager()
    private var session: IosRunSession?
    private var lastAcceptedAt: TimeInterval = 0

    /// 저장이 끝날 때까지 앱이 suspend되지 않게 잡아 두는 보증. `.invalid`면 안 잡은 상태다.
    private var saveAssertion: UIBackgroundTaskIdentifier = .invalid

    private override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.activityType = .fitness
        manager.pausesLocationUpdatesAutomatically = false
    }

    /// 러닝을 시작한다. 위치 권한은 이미 승인됐다고 전제한다(권한 흐름은
    /// [RunvealLocationPermissionState]가 먼저 거친다).
    func start() {
        let session = ensureSession()
        session?.start(nowEpochMs: Self.nowEpochMs)
        startLocationUpdates()
    }

    func pause() {
        manager.stopUpdatingLocation()
        session?.pause(nowEpochMs: Self.nowEpochMs)
    }

    func resume() {
        session?.resume(nowEpochMs: Self.nowEpochMs)
        startLocationUpdates()
    }

    /// [saveRecord]가 false면 100m·1분을 못 채운 러닝이라 기록으로 남기지 않는다
    /// (판단은 `RecordingSavePolicy`).
    func stop(saveRecord: Bool) {
        manager.stopUpdatingLocation()
        // 보증은 **저장을 시작하기 전에** 잡는다 — 먼저 `stop()`을 부르면 그 사이에 앱이 내려가
        // 잡을 기회를 놓친다.
        beginSaveAssertion()
        session?.stop(nowEpochMs: Self.nowEpochMs, saveRecord: saveRecord) { [weak self] in
            self?.endSaveAssertion()
        }
        // 세션이 없으면(에셋을 못 읽어 만들지 못한 경우) 위 콜백이 영영 오지 않는다.
        if session == nil { endSaveAssertion() }
    }

    /// 앱이 켜질 때 한 번 — 지난 실행에서 끊긴 러닝이 있으면 끊긴 지점까지 저장한다
    /// ([IosRunSession.recoverInterruptedRun]). 없으면 아무 일도 하지 않는다.
    ///
    /// **일지를 먼저 본다.** [ensureSession]은 계층 에셋(150KB) 읽기와 DB 열기를 끌고 오는데,
    /// 복구할 게 없는 보통의 실행에서 그걸 앱 시작 경로에 얹을 이유가 없다.
    func recoverInterruptedRunIfAny() {
        guard RecordingJournal.shared.exists() else { return }
        ensureSession()?.recoverInterruptedRun()
    }

    /**
     저장이 끝날 때까지 백그라운드 실행 시간을 잡아 둔다.

     `IosRunSession.stop()`은 저장을 코루틴으로 띄우고 바로 돌아오고, 그 저장은 GPX 쓰기 →
     `track` insert → **서버 최종 매칭**까지 간다. 종료를 누른 직후 앱을 내리면 iOS가 몇 초 만에
     suspend시켜 그 중간에서 끊긴다 — 그러면 다 뛴 러닝이 반쯤 저장된 채 남는다.

     ⚠ **보증을 놓는 건 두 경로뿐이다**: 저장 완료 콜백, 그리고 OS가 시간을 거둬갈 때 부르는
     만료 핸들러. 만료 핸들러에서 놓지 않으면 **앱이 강제 종료된다** — 거기서 끊긴 러닝은 일지가
     남아 있어 다음 실행이 복구한다.
     */
    private func beginSaveAssertion() {
        // 종료가 두 번 들어올 수 있다 — 보증은 하나만 잡는다(두 번 잡으면 하나가 영영 안 풀린다).
        guard saveAssertion == .invalid else { return }
        saveAssertion = UIApplication.shared.beginBackgroundTask(withName: Self.saveAssertionName) { [weak self] in
            self?.endSaveAssertion()
        }
    }

    private func endSaveAssertion() {
        guard saveAssertion != .invalid else { return }
        UIApplication.shared.endBackgroundTask(saveAssertion)
        saveAssertion = .invalid
    }

    /// 화면을 끄거나 앱을 내려도 수신이 이어지게 하는 자리다 — 이 플래그를 못 켜면
    /// `CLLocationManager`가 suspend되고 좌표가 그냥 멈춘다(실제로 그 피드백을 받았다).
    ///
    /// "앱을 사용하는 동안만"(`.authorizedWhenInUse`) 권한으로도 켤 수 있다 — 파란 상태바가 뜨는
    /// 그 상태다. `.authorizedAlways`가 필요한 건 지역 감시·중요 위치 변경처럼 앱을 깨우는 쪽이라
    /// 러닝 세션에는 해당하지 않는다(그래서 권한 요청은 WhenInUse 하나로 둔다).
    /// 권한이 없는 상태(`.notDetermined`/`.denied`)에서 켜면 런타임에 터지므로 승인된 두 상태에서만 켠다.
    private func startLocationUpdates() {
        let status = manager.authorizationStatus
        if status == .authorizedWhenInUse || status == .authorizedAlways {
            manager.allowsBackgroundLocationUpdates = true
        }
        lastAcceptedAt = 0
        manager.startUpdatingLocation()
    }

    /// 번들 계층 에셋이 필요해서 첫 시작 때 한 번 만든다 — 읽기에 실패하면 기록을 시작하지 않는다
    /// (동 이름을 못 찾아 결과 화면의 동별 탐험률을 만들 수 없다).
    ///
    /// 동 경계(4.3MB)는 더 이상 필요 없다 — 이름은 계층 파일(150KB)에서 꺼내고, 적립에 쓰는 경계는
    /// 서버에서 받는다(`IosServerDongData`).
    private func ensureSession() -> IosRunSession? {
        if let session { return session }
        guard let hierarchy = try? RunvealBundleAsset.text(RunvealBundleAsset.koreaRegionHierarchy) else {
            assertionFailure("계층 에셋을 읽지 못했다 — generateRunvealIosResources가 돌았는지 확인한다.")
            return nil
        }
        let session = IosRunSession(regionHierarchyJson: hierarchy)
        self.session = session
        return session
    }

    private static var nowEpochMs: Int64 {
        Int64(Date().timeIntervalSince1970 * 1000)
    }

    // MARK: - CLLocationManagerDelegate

    /// 화면이 꺼진 동안 OS가 점을 모아 한꺼번에 주는 경우가 있어 `locations`를 전부 넣는다 —
    /// `last`만 읽으면 중간이 버려져 경로가 직선으로 이어진다(Android도 같은 버그였다).
    /// 스로틀도 점마다 적용해야 한 묶음에서 한 점만 통과하는 일이 없다 — `locations`는 오래된
    /// 것부터 정렬돼 오므로 순서대로 돌면 된다.
    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let session else { return }

        for location in locations {
            let time = location.timestamp.timeIntervalSince1970
            guard time - lastAcceptedAt >= Self.minUpdateInterval else { continue }
            lastAcceptedAt = time

            session.addLocation(
                lat: location.coordinate.latitude,
                lon: location.coordinate.longitude,
                accuracyMeters: Float(max(location.horizontalAccuracy, 0)),
                speedMps: Float(max(location.speed, 0)),
                timeEpochMs: Int64(time * 1000)
            )
        }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        // 일시적인 실패는 다음 업데이트에서 복구된다 — Android도 따로 처리하지 않는다.
    }
}
