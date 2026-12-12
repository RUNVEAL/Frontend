import Lottie
import SharedLogic
import SwiftUI

enum SplashStrings {
    static let tagline = "달릴수록 채워지는\n우리 동네 지도"
}

/**
 스플래시 화면의 **치수** — 시안 `L0-1 스플래시`(Figma `node-id=3111-76573`, 360x800 기준)를
 **비율로** 옮긴 값들이다.

 시안은 좌표가 고정(로티 `y=244`, 태그라인 `top=446`)인데 **그대로 쓸 수 없다** — iOS 기기는
 폭 375~440 · 높이 667~956로 360x800이 하나도 없다(배포 타깃 iOS 18.2 · 세로 고정). 고정 pt로
 두면 짧은 기기에서 아래가 답답하고 긴 기기에서 위가 빈다. 그래서 **세 값만 남기고 나머지는
 거기서 계산**한다(같은 규칙을 Android도 쓴다 — 2026-12-03 합의).
 */
private enum SplashLayout {
    /// 로티 높이 ÷ 폭 — 캔버스 360x220이고 **폭을 화면 폭으로 꽉 채운다**(시안이 좌우 여백을
    /// 주지 않는다). 그래서 **넓은 기기에서는 로고도 커진다** — "가로 꽉 채움"이 그런 뜻이고
    /// 양쪽 플랫폼이 같은 성질이다(2026-12-03 확정).
    static let motionAspect: CGFloat = 220.0 / 360.0

    /**
     태그라인 **글자 윗변**이 로티 높이의 몇 배 위치에 오는가 — `(451.43 - 244) / 220 = 0.9429`다
     (Android가 글꼴 지표로 실측한 값, 2026-12-03 확정. 양쪽이 공유하는 **유일한 숫자**다).

     ⚠ **기준은 박스가 아니라 글자다.** 글꼴 보정([taglineBoxCorrection])을 빼서 박스 top으로
     되돌린다. 비율을 박스 기준(`202/220 = 0.918`)으로 두는 길도 2026-12-07부터는 같은 자리에
     떨어지지만(iOS가 줄 상자를 맞추게 되어 보정이 Android와 같은 5.43이 됐다), **양쪽이 공유하기로
     확정한 숫자가 글자 윗변 비율**이라 그대로 둔다 — 글꼴이 바뀌면 보정만 다시 재면 된다.

     ⚠ **비율이어야 한다. 고정 pt로 두면 넓은 기기에서 글자가 로고를 덮는다.** 로고 글자는 캔버스
     안 `y=152~172`(= 높이의 69~78%)라 **로티와 함께 커지는데** 간격만 고정이면 그만큼 잡아먹힌다 —
     440 폭(로티 269)에서 고정 202는 글자 아랫변(210)보다 위로 올라간다. 비율이면 그 기기에서
     간격이 43.2로 **비례해 커진다.**
     */
    static let taglineTopRatio: CGFloat = 0.9429

    /**
     [taglineTopRatio]가 가리키는 **글자 윗변**에서 **박스 top**으로 되돌리는 보정(pt).

     **Android와 같은 값이다**(2026-12-07부터). `runvealTextStyle`이 시안 `lineHeight` 상자를
     맞추게 되어 iOS도 박스 top 아래로 **행간 여백 1.68 + ascent top → 잉크 top 3.75 = 5.43**을
     갖는다. 그 전에는 행간이 없어 3.75뿐이었다.

     ```
     heading2 = Pretendard SemiBold 24 / lineHeight 32
     자연 줄높이 = (ascent 1950 + descent 494) / 2048 × 24 = 28.64
     여분 32 - 28.64 = 3.36, 위아래 절반씩이라 위 1.68          ← 박스top → ascent top
     ascent top → 잉크 top = (1950 - 1630) / 2048 × 24 = 3.75  ← 1630은 '달'의 ymax
     합 5.43
     ```

     검산: 360폭에서 간격은 `220 × (0.9429 − 1) − 5.43 = −17.99`이고, 박스 top은 202.01(절대
     446.01)다. 글자 윗변은 그 아래 5.43 = **451.44** — Android와 같은 자리다(시안 계산 451.43).

     ⚠ **글꼴이나 heading2 토큰이 바뀌면 다시 재야 한다.** 1.68은 코드가 계산하지만
     (`RunvealTextStyle.lineBoxExtra`) 잉크까지의 3.75는 글리프 모양이라 코드가 모른다.
     */
    static let taglineBoxCorrection: CGFloat = 5.43

    /**
     덩어리(로티 윗변~태그라인 아랫변)를 세로 중앙에서 **위로** 올리는 양.

     시안에서 덩어리는 `244~510`(태그라인 2줄 64 기준)이라 중심이 **377**이고, 화면 중앙 400보다
     **23 위**다. 높이가 667~956으로 달라져도 "약간 위" 느낌을 유지하는 기준이라 **이 값만 고정**으로
     둔다(비율로 바꾸면 긴 기기에서 과하게 올라간다).
     */
    static let upwardBias: CGFloat = 23
}

/**
 스플래시 로고 자리의 모션(`runveal_splash.json`) — 전에 있던 정지 이미지(`RunvealImages.splash`)를
 대신한다(2026-12-03 사용자가 올린 모션).

 **한 번만 재생하고 마지막 프레임에 머문다**(`.playOnce`). 준비가 모션보다 오래 걸려도 완성된
 로고가 그대로 떠 있고, 반복으로 두면 **두 바퀴째가 잘려** 되감기는 모양이 된다.

 **모션이 끝나기 전에는 넘어가지 않는다** — 2026-12-03 사용자 지시로 **뒤집힌 규칙**이다
 ("혹시라도 앱 준비가 스플래시 모션보다 빨리 끝나면 모션 끝나면 넘어가게 해주라"). 그 전에는
 "준비 끝나면 바로"여서 모션이 중간에 잘렸다. 지금 넘어가는 시점은
 `max(앱 준비 완료, 모션 1회 재생 완료)`다.

 끝난 시점은 **Lottie 완료 콜백으로 받는다**([onFinished]) — 길이를 재서 그만큼 기다리는 방법도
 됐지만, 재생이 **첫 렌더 뒤에** 시작돼 타이머보다 한두 프레임 늦어서 **끝 프레임이 잘릴 수**
 있었다. 콜백은 그 틈이 없다. 대신 콜백이 영영 안 올 경우(에셋 누락·재생 실패)를
 [SplashScreen.motionFinishTimeout]이 받는다 — Android와 같은 구조다.

 **크기는 화면 폭 × [SplashLayout.motionAspect]** — 시안이 100%(360x220 원본, 확대 없음)로
 확정했다(2026-12-03).

 ## 한때 1.722배로 확대했다 — 그 기록
 프레임을 210x140으로 두던 때는 로고가 **42% 작아 보였다.** 모션의 **실제 그려지는 범위가
 캔버스의 48.6% x 51.1%**(175.1x112.5 / 360x220)뿐이라서다 — 그림 둘레에 여백이 구워져 있고
 모든 프레임이 같다(Android가 JSON을 디코딩해 실측). 그래서 `1.722 = 171 / 99.3`(옛 PNG의 글자
 폭 ÷ 그때 보이던 폭)으로 `scaleEffect`를 걸었다. 폭 기준은 **R + 워드마크(170.2)**이고 베이스
 라인의 빛 꼬리는 제외한 값이다 — 전체 bbox(175.1)로 재면 1.675가 나온다.

 **지금은 확대가 필요 없다** — 시안이 좌우 여백 없이 폭을 꽉 채우는 쪽으로 확정했고, 확대는
 애초에 "16pt 여백 때문에 360을 못 쓴다"를 우회하던 수단이었다. 수치를 남겨 두는 건 **크기
 얘기가 다시 나올 때 다시 재지 않으려고**다.
 */
private struct SplashMotion: View {
    /// 폭은 부모가 준 만큼 다 쓰고, 높이만 받는다([SplashLayout.motionAspect]로 계산한 값).
    let height: CGFloat

    /// 1회 재생이 끝났을 때 한 번 불린다 — 중간에 끊겼을 때도 부른다(스플래시를 떠날 수 있어야
    /// 하므로 "완주했는가"로 가르지 않는다).
    let onFinished: () -> Void

    var body: some View {
        LottieView(animation: .named(RunvealBundleAsset.splashMotion.resource))
            .playing(loopMode: .playOnce)
            .animationDidFinish { _ in onFinished() }
            .frame(maxWidth: .infinity)
            .frame(height: height)
    }
}

/// 스플래시 — Android `SplashGraph` + `SplashScreen`에 해당한다.
///
/// 홈 지도의 동/시군구/시도 오버레이를 여기서 미리 만든다 — 전국 경계 GeoJSON 파싱과 동별 탐험률
/// 집계에 몇 초가 걸려서, 홈에 들어간 뒤에 시작하면 빈 지도를 보다가 뒤늦게 동이 떠오른다.
///
/// **네트워크를 기다리는 구간이 없다.** `/meta`와 오버레이 사전 생성을 둘 다 띄워 놓고, 스플래시는
/// 최소 노출만 채우면 넘어간다 — 기다리는 건 홈으로 바로 갈 때의 오버레이 하나뿐이고 그것도 상한이
/// 있다([overlayWarmUpTimeout]). `/meta`를 기다리던 때는 그 상한(엔진에 따라 10~30초)이 그대로
/// 스플래시 길이에 더해졌다 — Android 실측으로 홈 경로가 12.5초에서 **5.1초**, 튜토리얼 경로가
/// 2.8초에서 **1.1초**가 됐다(2026-12-01 수정). 남은 몫은 거의 오버레이다.
struct SplashScreen: View {
    /// 다음 화면 — 튜토리얼을 아직 안 봤으면 튜토리얼, 봤으면 홈(온보딩은 2026-12-01에 빠졌다).
    let onFinished: (RunvealAppRoute) -> Void

    /**
     스플래시가 **적어도** 이만큼은 보이게 채우는 시간.

     이제 네트워크를 기다리지 않아서 할 일이 거의 즉시 끝난다 — 안 채우면 로고가 **번쩍 지나간다.**
     전에는 "`/meta`가 실패했을 때만" 붙이는 2초였는데, 성공·실패를 가리지 않고 짧게 채우는 쪽으로
     바꿨다(2026-12-01). 정확한 값은 Android가 기기에서 보고 정하면 맞춘다.
     */
    private static let minimumVisibleDuration: Duration = .milliseconds(800)

    /**
     모션 재생이 끝나기를 기다려 주는 **안전망** 상한.

     ⚠ **모션 길이가 아니다**(지금 에셋은 2.05초다). 재생 완료를 **콜백으로 받는데**
     ([motionFinished]) 에셋이 번들에서 빠지거나 Lottie가 실패하면 그 콜백이 **영영 안 온다** —
     그때 스플래시에 갇히지 않으려고 둔 값이다. 에셋 길이가 늘어도 이 값은 안 건드린다(늘어난
     길이가 이 상한을 넘으면 그때 올린다). Android도 같은 뜻으로 5초를 둔다.
     */
    private static let motionFinishTimeout: Duration = .seconds(5)

    /// 재생 완료를 되묻는 간격 — `overlayWarmUpPollInterval`과 같은 이유로 촘촘할 필요가 없다.
    private static let motionFinishPollInterval: Duration = .milliseconds(50)

    /// 모션 1회 재생이 끝났는가 — [SplashMotion]이 Lottie 완료 콜백으로 켜 준다.
    @State private var motionFinished = false

    /// 동 오버레이 사전 생성을 기다려 주는 상한. 넘기면 그냥 홈으로 보내고, 다 만들어지는 대로
    /// 홀더를 통해 지도에 얹힌다 — 동이 늦게 뜨는 건 참을 만하지만 스플래시에 오래 잡아 두는 건 아니다.
    private static let overlayWarmUpTimeout: Duration = .seconds(8)

    /// 사전 생성이 끝났는지 되묻는 간격 — 상한만 지키면 되니 촘촘할 필요가 없다.
    private static let overlayWarmUpPollInterval: Duration = .milliseconds(100)

    /// 동 오버레이 사전 생성이 끝났는가(성공·실패 둘 다). 상한까지만 기다리는 데 쓴다 —
    /// `waitForOverlayWarmUp()` 주석 참고.
    @State private var overlayWarmUpFinished = false

    var body: some View {
        // **화면 폭·높이를 직접 받아** 치수를 계산한다 — 로티가 폭을 꽉 채우고 덩어리 위치가
        // 화면 중앙 기준이라, 둘 다 있어야 [SplashLayout]의 비율을 적용할 수 있다.
        //
        // `ignoresSafeArea`는 **시안 기준을 맞추려고** 둔다 — 시안의 800은 상태바를 포함한 화면
        // 전체 높이다. 안전영역 안에서 중앙을 잡으면 노치가 큰 기기에서 덩어리가 위로 밀린다.
        GeometryReader { proxy in
            let motionHeight = proxy.size.width * SplashLayout.motionAspect
            VStack(
                // **음수 간격** — 태그라인이 로티 영역을 파고든다. 박스 top을 글자 기준 비율에서
                // 되돌려 계산한다: `박스 top = 높이 × 0.9429 − 5.43`이므로 간격은 그 값에서
                // 로티 높이를 뺀 만큼이다([SplashLayout.taglineTopRatio]·[SplashLayout.taglineBoxCorrection]).
                spacing: motionHeight * (SplashLayout.taglineTopRatio - 1) - SplashLayout.taglineBoxCorrection
            ) {
                SplashMotion(height: motionHeight) { motionFinished = true }
                Text(SplashStrings.tagline)
                    .runvealTextStyle(RunvealTheme.typography.heading2)
                    .foregroundStyle(RunvealTheme.colors.text.secondary)
                    .multilineTextAlignment(.center)
                    // 폭은 **주지 않는다** — 시안의 170은 실측 폭일 뿐이고, 문구에 줄바꿈이 박혀
                    // 있어 줄 수가 고정이다. 좁은 기기와 큰 글꼴 설정을 위해 여백만 남긴다.
                    .padding(.horizontal, RunvealLayout.marginScreen)
            }
            .frame(width: proxy.size.width, height: proxy.size.height)
            .offset(y: -SplashLayout.upwardBias)
        }
        .ignoresSafeArea()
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
        // `/meta`도 **기다리지 않는다** — 띄워 두고 넘어간다(근거는 [fetchMeta]).
        //
        // ⚠ **`Task {}`여야 한다.** 이건 비구조적 태스크라 이 함수를 돌리는 `.task`의 **자식이
        // 아니고**, 화면이 사라져 `.task`가 취소돼도 **같이 취소되지 않는다.** `async let`이나
        // `withTaskGroup`으로 두면 자식이 되어 800ms 뒤 화면을 떠나는 순간 끊기고, 그러면
        // `MetaHolder`가 영영 비어서 지도 동기화가 번들 에셋으로만 떨어진다(2026-12-01 Android가
        // 실측으로 잡은 함정 — 그쪽은 앱 스코프로 옮겨 고쳤다). 결과를 받는 `MetaHolder`는 Kotlin
        // `object`라 화면보다 오래 살아서, 늦게 도착해도 그때부터 쓰인다.
        Task { await fetchMeta() }

        let startedAt = ContinuousClock.now
        // 어디로 보낼지는 로컬 저장소만 보고 정한다 — 네트워크를 타지 않는다.
        let destination = await resolveStartDestination()
        // 바로 홈으로 갈 때만 지도 오버레이를 기다린다 — 튜토리얼을 거쳐 갈 거면 그 사이에 만들어진다.
        if destination == .home {
            // 오버레이가 준비될 때까지(상한까지) 기다렸다 넘어간다.
            await waitForOverlayWarmUp()
        }
        // **모션 1회가 끝나야 넘어간다**(2026-12-03). 준비가 더 오래 걸렸으면 이미 끝나 있어
        // 즉시 통과한다 — 그래서 `max(준비, 모션)`이 된다.
        await waitForMotionFinish()
        await Self.fillMinimumVisible(since: startedAt)

        onFinished(destination)
    }

    /**
     모션 1회 재생이 끝나기를 [motionFinishTimeout]까지만 기다린다.

     `waitForOverlayWarmUp()`과 같은 **되묻기** 방식이다 — 그쪽 주석에 적힌 이유(완료를 태스크로
     감싸 레이스를 걸면 상한이 무의미해진다)가 여기도 그대로 적용된다.
     */
    @MainActor
    private func waitForMotionFinish() async {
        let deadline = ContinuousClock.now.advanced(by: Self.motionFinishTimeout)
        while !motionFinished && ContinuousClock.now < deadline {
            do {
                try await Task.sleep(for: Self.motionFinishPollInterval)
            } catch {
                // 화면이 사라져 `.task`가 취소된 것 — 더 기다릴 이유가 없다.
                return
            }
        }
    }

    /// [minimumVisibleDuration]에서 **이미 지난 만큼을 빼고** 남은 시간만 채운다 — 모션·오버레이를
    /// 기다리며 그 시간이 이미 흘렀으면 더 잡아 두지 않는다.
    private static func fillMinimumVisible(since startedAt: ContinuousClock.Instant) async {
        let remaining = startedAt.advanced(by: minimumVisibleDuration) - ContinuousClock.now
        guard remaining > .zero else { return }
        try? await Task.sleep(for: remaining)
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
            // `OnboardingStore`·`IosOnboarding`과 소개 그림도 같은 날 양쪽에서 **다 지웠다** —
            // 남은 분기가 이 둘뿐이다.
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

    /**
     앱 실행 시 1번 — `docs/api/API.md` §3.1/§9. 받아서 `MetaHolder`에만 둔다.

     **결과를 기다리지 않는다.** 서버가 **꺼져** 있으면 연결 거부로 금방 끝나지만, **붙었는데 응답이
     없으면** 상한까지 간다 — 그걸 await하던 때가 사용자가 "어쩔 땐 1분"이라고 한 증상이다.

     그 상한은 **플랫폼 엔진마다 다르다.** 공용 설정은 연결 10초 + 요청 30초 하나뿐이지만
     (`RunvealHttpClient`, 엔진별 설정은 없다), 엔진 자체의 기본값이 **먼저** 끊을 수 있다:
     - **Android(OkHttp)** — read timeout 기본 10초가 먼저 끊는다. 2026-12-01에 TCP만 받고 응답을
       주지 않는 서버로 재서 `/meta`가 **10.5초**에 끝나는 것을 확인했다. 요청 30초는 "응답이 찔끔씩
       이어져 read timeout이 계속 갱신될 때"만 닿는다.
     - **iOS(Darwin/URLSession)** — 그 기본값(`timeoutIntervalForRequest`)이 10초보다 커서 공용
       **요청 30초**가 먼저 걸릴 수 있다. ⚠ **기기에서 재지 않았다** — 단정하지 않는다.

     어느 쪽이든 결론은 같다: 스플래시가 그 시간을 떠안을 이유가 없다.

     **기다려 줄 쪽이 없다** — 홀더가 비어 있을 때 쓰는 쪽이 각자 알아서 한다(2026-12-01 확인):
     `IosCourseRecommend`·`IosRunSession`은 홀더가 비면 자기가 받아 오고(`?: MetaApi().fetchMeta()`),
     `IosServerDongData`는 자기 상한(5초)까지만 기다리고 없으면 받아 둔 서버 색인 파일로 떨어진다. Swift 쪽에서
     `/meta`를 직접 보는 건 이 함수뿐이다.
     */
    private nonisolated func fetchMeta() async {
        do {
            // MetaApi 생성자에 기본 인자가 있어 Swift에서 init()이 막힌다 — iosMain 래퍼를 쓴다.
            try await IosMeta.shared.fetchAndPublish()
        } catch {
            print("[Splash] GET /api/v1/meta 실패: \(error)")
        }
    }
}
