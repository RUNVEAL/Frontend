import SwiftUI

/// 앱 최상위 — 스플래시 → 홈. Android `App.kt`의 최상위 `NavHost`에 해당한다.
///
/// 스플래시는 뒤로 돌아갈 곳이 아니라서 스택을 쌓지 않고 통째로 갈아 끼운다.
struct RunvealRootView: View {
    @StateObject private var navigator = RunvealAppNavigator()
    @StateObject private var networkState = RunvealNetworkState()

    var body: some View {
        ZStack {
            RunvealTheme.colors.bg.canvas.ignoresSafeArea()

            switch navigator.route {
            case .splash:
                SplashScreen { destination in navigator.replace(with: destination) }
            case .tutorial:
                TutorialScreen { navigator.replace(with: .home) }
            case .home:
                // MY 탭의 "튜토리얼 다시 보기"는 **이 층에서만** 할 수 있는 일이라 셸에 내려 준다
                // (`RunvealHomeShell.onReplayTutorial` 참고). 끝나면 다시 `.home`으로 돌아온다.
                RunvealHomeShell(onReplayTutorial: { navigator.replace(with: .tutorial) })
            }

            // 어느 화면에 있든 네트워크가 끊기면 그 위를 덮는다. 화면마다 붙이지 않고 여기 한 번만
            // 둔다 — 앱바의 뒤로가기로 닫으면 원래 화면으로 돌아간다(NetworkErrorOverlay 주석).
            NetworkErrorOverlay(state: networkState)
        }
        // 다크 모드 단일 테마 — Info.plist의 `UIUserInterfaceStyle`과 함께 시스템 설정과 무관하게 고정.
        .preferredColorScheme(.dark)
        // 지난 실행에서 끊긴 러닝을 끊긴 지점까지 저장한다 — **앱이 켜질 때 한 번**
        // (`IosRunSession.recoverInterruptedRun`). 스플래시가 떠 있는 동안 뒤에서 끝나고, 저장되면
        // 홈이 토스트로 알린다(`RunvealHomeShell`). 화면이 아니라 여기 둔 이유는 홈까지 못 가고
        // 튜토리얼로 빠지는 경로가 있어서다 — 그 경로에서도 복구는 돌아야 한다.
        //
        // `.task`가 아니라 `.onAppear`다 — `.task`의 클로저는 `@Sendable` 비격리라 `@MainActor`인
        // [RunvealRunTracker]를 `await` 없이 만지지 못한다. 이 뷰는 떴다 사라지지 않으므로 한 번만
        // 돈다(복구 쪽도 일지가 없으면 바로 빠진다).
        .onAppear { RunvealRunTracker.shared.recoverInterruptedRunIfAny() }
    }
}
