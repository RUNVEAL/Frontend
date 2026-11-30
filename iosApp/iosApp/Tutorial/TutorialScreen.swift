import SwiftUI

/**
 온보딩 직후 한 번 보여주는 7단계 튜토리얼(디자인 섹션 `3072:33630`) — Android `TutorialScreen`.

 **실제 화면을 재사용하지 않는 독립 화면이다.** 홈·러닝 화면에 "튜토리얼 모드" 분기를 넣지 않는다
 (2026-11-30 사용자 확정). 지도만 진짜 MapLibre를 쓰고 카메라·데이터는 고정값을 주입한다 —
 시안의 동 빛·라벨이 실제 컴포넌트가 `percents` 맵으로 그리는 그림이라, 그림 20장을 굽는 것보다
 데이터를 먹이는 쪽이 작고 선명하다.

 **단계당 탭 1회다.** TU_04(러닝)·TU_06(탐험률)은 한 단계 안에서 여러 컷이 **자동 재생**되고,
 재생이 끝나야 다음 단계로 간다 — 컷마다 탭하지 않는다(사용자 확정).

 어느 단계에서든 하단 `튜토리얼 건너뛰기`로 끝낼 수 있고, 끝까지 보든 건너뛰든 "봤다"로 적고
 홈으로 간다.

 ---
 **아직 비어 있다.** 공용 `TutorialStore`·`TutorialStep`(Android가 `commonMain`에 올리는 중)이
 오기 전까지는 **라우팅과 껍데기만** 둔다. 단계 내용·말풍선·지도 주입은 그 핀을 받은 뒤에 넣는다 —
 단계 모델을 여기서 먼저 만들면 핀이 올 때 통째로 바뀐다.
 */
struct TutorialScreen: View {
    let onFinished: () -> Void

    /// 화면 수. 공용 `TutorialStep`이 오면 그 enum의 개수로 바꾼다 — 지금은 라우팅만 확인하려고
    /// 숫자로 둔다. `OnboardingScreen`은 단계 enum을 iOS 쪽에 따로 뒀지만, 이쪽은 Android가
    /// **공용에** 올리기로 해서 양쪽이 같은 것을 쓴다.
    private static let stepCount = 7

    @State private var stepIndex = 0

    var body: some View {
        ZStack {
            RunvealTheme.colors.bg.canvas.ignoresSafeArea()

            // TODO(공용 핀): 단계별 화면(지도 + 말풍선 + 강조 링)을 여기 넣는다.
            Text(verbatim: "TU_0\(stepIndex + 1)")
                .runvealTextStyle(RunvealTheme.typography.heading3)
                .foregroundStyle(RunvealTheme.colors.text.primary)

            VStack {
                Spacer()
                Button(action: onFinished) {
                    Text(TutorialStrings.skip)
                        .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                        .foregroundStyle(RunvealTheme.colors.text.secondary)
                        .padding(RunvealSpacing.space12)
                }
                .buttonStyle(.plain)
            }
            // 배경만 `ignoresSafeArea`라 이 `VStack`은 safe area 안에 남는다 — 홈 인디케이터를
            // 따로 피할 필요가 없다(Android가 `navigationBars` 인셋을 직접 더하는 자리와 다르다).
        }
        // **화면 아무 데나 탭하면 다음 단계.** 자동 재생이 아니다(사용자 확정).
        .contentShape(Rectangle())
        .onTapGesture { advance() }
    }

    private func advance() {
        if stepIndex + 1 < Self.stepCount {
            stepIndex += 1
        } else {
            onFinished()
        }
    }
}

enum TutorialStrings {
    static let skip = "튜토리얼 건너뛰기"
}
