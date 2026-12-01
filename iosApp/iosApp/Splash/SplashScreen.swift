import SharedLogic
import SwiftUI

enum SplashStrings {
    static let tagline = "달릴수록 채워지는\n우리 동네 지도"
}

/// 스플래시 — Android `SplashGraph` + `SplashScreen`에 해당한다.
///
/// 홈 지도의 동/시군구/시도 오버레이를 여기서 미리 만든다 — 전국 경계 GeoJSON 파싱과 동별 탐험률
/// 집계에 몇 초가 걸려서, 홈에 들어간 뒤에 시작하면 빈 지도를 보다가 뒤늦게 동이 떠오른다.
/// `/meta`와 **같이** 시작한다 — 서버가 죽어 있으면 `/meta`가 타임아웃까지 10초를 쓰는데, 그 뒤에
/// 시작하면 스플래시가 그만큼 더 길어진다.
struct SplashScreen: View {
    /// 다음 화면 — 온보딩을 아직 안 봤으면 온보딩, 봤으면 홈.
    let onFinished: (RunvealAppRoute) -> Void

    /// `/meta`가 실패(오프라인·서버 꺼짐)하면 거의 즉시 지나가 버리니 그때만 채우는 최소 노출 시간.
    private static let minimumVisibleDuration: Duration = .seconds(2)

    /// 동 오버레이 사전 생성을 기다려 주는 상한. 넘기면 그냥 홈으로 보내고, 다 만들어지는 대로
    /// 홀더를 통해 지도에 얹힌다 — 동이 늦게 뜨는 건 참을 만하지만 스플래시에 오래 잡아 두는 건 아니다.
    private static let overlayWarmUpTimeout: Duration = .seconds(8)

    /// 사전 생성이 끝났는지 되묻는 간격 — 상한만 지키면 되니 촘촘할 필요가 없다.
    private static let overlayWarmUpPollInterval: Duration = .milliseconds(100)

    /// 동 오버레이 사전 생성이 끝났는가(성공·실패 둘 다). 상한까지만 기다리는 데 쓴다 —
    /// `waitForOverlayWarmUp()` 주석 참고.
    @State private var overlayWarmUpFinished = false

    var body: some View {
        VStack(spacing: RunvealSpacing.space16) {
            RunvealImages.splash
                .resizable()
                .scaledToFit()
                .frame(width: 210, height: 140)
            Text(SplashStrings.tagline)
                .runvealTextStyle(RunvealTheme.typography.heading2)
                .foregroundStyle(RunvealTheme.colors.text.secondary)
                .multilineTextAlignment(.center)
        }
        .padding(.horizontal, RunvealLayout.marginScreen)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background {
            ZStack {
                RunvealTheme.colors.bg.canvas
                // 우상단에서 번져 내려오는 금빛 — 시안 `L0-1 스플래시`의 배경 그라데이션
                // (CSS 212.83deg = 좌하단으로 흐르므로 시작이 우상단이다). 끝 색은 투명이라
                // 중간부터는 canvas만 남는다.
                LinearGradient(
                    stops: [
                        .init(color: RunvealTheme.colors.accent.default.opacity(0.3), location: 0.035),
                        .init(color: .clear, location: 0.626),
                    ],
                    startPoint: .topTrailing,
                    endPoint: .bottomLeading
                )
            }
            .ignoresSafeArea()
        }
        .task { await bootstrap() }
    }

    /// **메인 액터에서 돈다.** `onFinished()`가 `RunvealAppNavigator`(`@MainActor`)의 `@Published`
    /// route를 바꾸는데, 비격리 `async` 함수는 호출자의 액터를 물려받지 않고 글로벌 풀로 넘어가서
    /// (SE-0338) 그 변경이 메인 아닌 스레드에서 일어난다 — SwiftUI가 화면을 갈아 끼우지 않아
    /// 스플래시가 그대로 남는다. `@State` 플래그를 읽고 쓰는 쪽도 같은 이유로 여기 묶는다.
    @MainActor
    private func bootstrap() async {
        // 홈이 홀더로 받아 쓰니 스플래시를 넘어가도 계속 돌아야 한다 — 그래서 구조적 자식이 아니라
        // 별도 Task로 띄우고, 상한은 "기다리는 쪽"에만 둔다.
        Task {
            await warmUpDongOverlay()
            overlayWarmUpFinished = true
        }
        // 어디로 보낼지는 `/meta`보다 **먼저** 정해 둔다 — 서버가 죽어 있으면 `/meta`가 타임아웃까지
        // 10초를 쓰는데, 그 뒤에 판정하면 그만큼 늦어진다(Android `splashGraph`와 같다).
        let destination = await resolveStartDestination()
        // 바로 홈으로 갈 때만 지도 오버레이를 기다린다 — 튜토리얼을 거쳐 갈 거면 그 사이에 만들어진다.
        let goingHome = destination == .home

        let metaSucceeded = await fetchMeta()

        if !metaSucceeded {
            try? await Task.sleep(for: Self.minimumVisibleDuration)
        }
        if goingHome {
            // 오버레이가 준비될 때까지(상한까지) 기다렸다 넘어간다.
            await waitForOverlayWarmUp()
        }

        onFinished(destination)
    }

    /// 오버레이 사전 생성을 [overlayWarmUpTimeout]까지만 기다린다.
    ///
    /// `Task.value`를 기다리면 안 된다 — 취소에 반응하지 않아서, 그걸 자식 태스크로 감싸
    /// `Task.sleep`과 `withTaskGroup` 레이스를 걸면 상한 쪽이 먼저 끝나도 그룹이 **남은 자식을
    /// 계속 기다려** 리턴하지 않는다. 그래서 상한이 무의미해지고, 전국 경계 파싱이 끝날 때까지
    /// 스플래시에서 홈으로 넘어가지 못했다. 완료 플래그를 짧게 되묻는 쪽이 상한을 실제로 지킨다.
    @MainActor
    private func waitForOverlayWarmUp() async {
        let deadline = ContinuousClock.now.advanced(by: Self.overlayWarmUpTimeout)
        while !overlayWarmUpFinished && ContinuousClock.now < deadline {
            do {
                try await Task.sleep(for: Self.overlayWarmUpPollInterval)
            } catch {
                // 화면이 사라져 `.task`가 취소된 것 — 더 기다릴 이유가 없다.
                return
            }
        }
    }

    /// **메인 액터 밖에서 돈다**(`nonisolated`). 전국 경계 파싱과 Kotlin Map → Swift Dictionary
    /// 변환(동 3천여 개의 폴리곤)이 무거워서, 메인에서 돌리면 그 동안 화면이 멈추는 건 물론
    /// 상한을 재는 `waitForOverlayWarmUp()`까지 같이 멈춰 상한이 무의미해진다.
    private nonisolated func warmUpDongOverlay() async {
        do {
            let bundle = try await RunvealDongOverlayLoader.load(builtForTrackId: nil)
            // 홀더는 `@MainActor`다 — 비격리 컨텍스트에서 부르니 await로 넘긴다.
            await RunvealDongOverlayHolder.shared.publish(bundle)
        } catch {
            // 홈에서 다시 시도한다.
            print("[Splash] 동 오버레이 사전 생성 실패 — 홈에서 다시 시도한다: \(error)")
        }
    }

    /// 스플래시 다음에 어느 화면을 보여줄지 — Android `splashGraph.resolveStartDestination()`.
    ///
    /// TODO: 로그인 여부 확인 후 로그인 화면으로 분기. 로그인 기능 구현 전까지는 튜토리얼/홈만
    ///  판정한다(Android도 같은 TODO 상태다).
    private nonisolated func resolveStartDestination() async -> RunvealAppRoute {
        do {
            // 분기가 **둘**이다 — 튜토리얼 X → 튜토리얼 / O → 홈.
            //
            // **온보딩 가지가 2026-12-01에 빠졌다.** 소개 캐러셀이 글·그림으로 설명하던 것을
            // 튜토리얼이 실제 화면으로 보여 주므로 둘을 겹쳐 둘 이유가 없었다. 공용
            // `OnboardingStore`·`IosOnboarding`은 **Android가 아직 써서 그대로 뒀다** — 양쪽이
            // 다 떼어낸 뒤 한 번에 정리한다.
            //
            // **튜토리얼은 중간에 앱을 꺼도 다시 뜬다.** 끝까지 보거나 "튜토리얼 건너뛰기"를
            // 눌러야 "봤다"로 적힌다 — 2026-11-30 사용자 확정.
            //
            // `suspend fun` 의 반환값은 ObjC 블록 콜백으로 넘어오면서 **원시 타입이 박싱된다** —
            // Kotlin `Boolean`이 `Bool`이 아니라 `KotlinBoolean`(NSNumber)으로 온다. 같은 함수가
            // suspend가 아니었다면 `Bool`이었을 자리라 그냥 쓰면 컴파일이 깨진다.
            let tutorialSeen = try await IosTutorial.shared.isCompleted()
            return tutorialSeen.boolValue ? .home : .tutorial
        } catch {
            // 못 읽으면 홈으로 보낸다 — 튜토리얼을 한 번 더 보여주는 것보다, 첫 화면을 못 띄우는
            // 쪽이 나쁘다.
            print("[Splash] 튜토리얼 완료 여부를 못 읽었다: \(error)")
            return .home
        }
    }

    /// 앱 실행 시 1번 — `docs/api/API.md` §3.1/§9. 받아서 `MetaHolder`에만 둔다.
    private nonisolated func fetchMeta() async -> Bool {
        do {
            // MetaApi 생성자에 기본 인자가 있어 Swift에서 init()이 막힌다 — iosMain 래퍼를 쓴다.
            try await IosMeta.shared.fetchAndPublish()
            return true
        } catch {
            print("[Splash] GET /api/v1/meta 실패: \(error)")
            return false
        }
    }
}
