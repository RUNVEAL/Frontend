import ActivityKit
import SwiftUI
import WidgetKit

/**
 위젯 extension의 진입점 — 잠금화면과 다이내믹 아일랜드를 한 `ActivityConfiguration`이 모두 그린다.

 ⚠ **이 `@main`은 extension 타깃에만 있어야 한다.** 이 폴더가 `iosApp/iosApp/` 밖에 있는 이유가
 그것이다(`README.md` 참고) — 안에 두면 앱 타깃이 가져가서 `@main`이 둘이 된다.
 */
@main
struct RunvealLiveActivityBundle: WidgetBundle {
    var body: some Widget {
        RunvealRunActivityWidget()
    }
}

struct RunvealRunActivityWidget: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: RunvealActivityAttributes.self) { context in
            RunvealLockScreenView(state: context.state)
                // 탭하면 러닝 화면으로 — 설계서 05 동작 기준.
                //
                // ⚠ **앱 쪽 `onOpenURL` 처리는 아직 없다**(1단계 범위 밖). 지금은 이 URL로 앱이
                // 열리기만 하고 화면 전환은 안 된다 — 앱 배선 단계에서 `RunvealRootView`가 받는다.
                .widgetURL(URL(string: "runveal://running"))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.center) {
                    RunvealExpandedView(state: context.state)
                }
            } compactLeading: {
                RunvealCompactLeadingView(state: context.state)
            } compactTrailing: {
                RunvealCompactTrailingView(state: context.state)
            } minimal: {
                RunvealMinimalView(state: context.state)
            }
            .widgetURL(URL(string: "runveal://running"))
        }
    }
}

/**
 위젯 전용 색·치수 — **디자인시스템을 못 쓴다.**

 `RunvealTheme`은 앱 타깃 생성물이라 extension에서 참조할 수 없다(`README.md`의 "타깃 경계를 넘지
 못하는 것들"). 그래서 여기 따로 둔다.

 ⚠ **값은 1차 임시다.** 시안(`node-id=2570-51046`)의 토큰·오토레이아웃 값으로 맞추는 건 다음
 단계다 — 지금은 구조를 세우고 `mode: compile`로 타깃 배선을 검증하는 게 목적이다. 색은 앱 팔레트에서
 눈으로 옮긴 값이라 **토큰과 1:1이라고 믿지 마라.**
 */
enum RunvealActivityStyle {
    /// `bg/canvas`(neutral900) 자리.
    static let background = Color(.sRGB, red: 0.0549, green: 0.0549, blue: 0.0549, opacity: 1)
    /// `text/primary`(neutral50) 자리.
    static let textPrimary = Color(.sRGB, red: 0.9569, green: 0.9333, blue: 0.9176, opacity: 1)
    /// `text/secondary`(neutral200) 자리.
    static let textSecondary = Color(.sRGB, red: 0.8471, green: 0.8118, blue: 0.7961, opacity: 1)
    /// `accent/default`(gold100) 자리.
    static let accent = Color(.sRGB, red: 0.9843, green: 0.9373, blue: 0.7373, opacity: 1)

    /// 시안 01 Lock Screen 여백 — 좌우 20 / 상 16 / 헤더–수치 8 / 하 16.
    static let lockHorizontalPadding: CGFloat = 20
    static let lockTopPadding: CGFloat = 16
    static let lockBottomPadding: CGFloat = 16
    static let headerToValuesSpacing: CGFloat = 8

    /// 시안 03 Minimal — 영역 37x37, 아이콘은 최대 20x20.
    static let minimalIconSize: CGFloat = 20
}
