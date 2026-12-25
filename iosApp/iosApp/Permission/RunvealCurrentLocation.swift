import CoreLocation
import SharedLogic

/// 현재 위치를 한 번만 받아 온다 — Android `CourseCreateScreen.fetchCurrentLocationOrNull`에 해당.
///
/// 권한을 먼저 확인하고 없으면 조용히 nil을 돌려준다(위치 서비스가 꺼져 있어 못 받아도 nil).
/// 호출부는 nil이면 기본 좌표로 떨어진다.
final class RunvealCurrentLocation: NSObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private var continuation: CheckedContinuation<LatLon?, Never>?

    /// 위치를 못 받고 매달려 있지 않게 두는 기본 상한.
    ///
    /// **부르는 쪽마다 급한 정도가 달라 상수 하나로 내리지 않았다.** 짧아야 하는 건 추천 버튼 하나뿐이다
    /// — 거기만 API 요청 앞에 직렬로 붙어서 사용자가 그 시간을 그대로 기다린다
    /// (`CourseCreateScreen.recommend`가 2초를 넘긴다). 나머지는 기다려도 막는 게 없고, 코스 만들기
    /// **진입 조회는 오히려 길게 기다리는 쪽이 낫다** — 그 값이 추천의 마지막 폴백이라
    /// (`CourseCreateViewModel.recommendRoutes`의 `state.currentLocation`) 여기서 포기하면 쿠션이 빈다.
    private static let defaultTimeout: TimeInterval = 5

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
    }

    /// ⚠ **상한 타이머는 위치를 받아도 취소되지 않는다.** [resume]은 `continuation`이 비었는지만 보고
    /// "누구의 타이머인지"는 보지 않아서, 같은 인스턴스로 두 번째 fetch가 진행 중이면 앞선 호출의
    /// 타이머가 그 두 번째 호출을 nil로 조기 종료시킨다. `CourseCreateScreen`이 인스턴스 하나를 진입
    /// 조회와 추천 버튼 두 곳에서 쓰므로 실제로 걸릴 수 있다 — 다만 추천은 그래도 진입 때 받아 둔
    /// 위치로 떨어져 결과가 달라지지 않는다. 동작은 그대로 두고 사실만 적어 둔다(2026-12-13 발견).
    ///
    /// 기본값을 `Self.defaultTimeout`으로 쓰면 **컴파일이 안 된다** — 클래스의 `Self`는 공변 타입이라
    /// 기본 인자 표현식에서 거부된다(`covariant 'Self' type cannot be referenced from a default
    /// argument expression`). `final`이어도 막히므로 타입 이름을 그대로 적는다. 본문 안에서 쓰는
    /// `Self.`는 괜찮다 — 기본 인자만 안 된다.
    ///
    /// - Parameter timeout: 이 시간 안에 못 받으면 nil. 기본값은 [defaultTimeout].
    func fetch(timeout: TimeInterval = RunvealCurrentLocation.defaultTimeout) async -> LatLon? {
        let status = manager.authorizationStatus
        guard status == .authorizedWhenInUse || status == .authorizedAlways else { return nil }

        return await withCheckedContinuation { continuation in
            self.continuation = continuation
            manager.requestLocation()
            DispatchQueue.main.asyncAfter(deadline: .now() + timeout) { [weak self] in
                self?.resume(with: nil)
            }
        }
    }

    private func resume(with location: LatLon?) {
        guard let continuation else { return }
        self.continuation = nil
        continuation.resume(returning: location)
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        resume(with: locations.last.map { LatLon(lat: $0.coordinate.latitude, lon: $0.coordinate.longitude) })
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        resume(with: nil)
    }
}
