import SwiftUI
import WidgetKit

/**
 잠금화면 카드 — 시안 01 Lock Screen(371x120).

 **지도·위치·동 이름을 그리지 않는다.** 잠금화면은 남이 볼 수 있다는 게 설계서의 명시 조항이다.
 거리·시간·페이스와 상태 문구까지만 올린다.

 ⚠ 하단 버튼이 들어가는 **172 높이 변형은 1차에서 만들지 않는다**(시안 "개발 확인 후 적용").
 붙일 때는 이 뷰 아래에 버튼 줄을 더하는 모양이 된다 — 지금 구조를 바꿀 필요는 없다.
 */
struct RunvealLockScreenView: View {
    let state: RunvealActivityAttributes.ContentState

    var body: some View {
        VStack(alignment: .leading, spacing: RunvealActivityStyle.headerToValuesSpacing) {
            header
            RunvealActivityValuesRow(state: state)
        }
        .padding(.horizontal, RunvealActivityStyle.lockHorizontalPadding)
        .padding(.top, RunvealActivityStyle.lockTopPadding)
        .padding(.bottom, RunvealActivityStyle.lockBottomPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RunvealActivityStyle.background)
    }

    /// 워드마크 + **우측 상단 한 자리**(상태 문구 / 2차에는 회전 안내).
    private var header: some View {
        HStack(spacing: 0) {
            // `design/images/runveal_logo.png`를 이 폴더로 **손으로 복사해 둔 것**이다 —
            // 생성 이미지(`RunvealImages`)가 앱 타깃이라 넘어오지 않는다(`README.md`).
            Image("runveal_logo")
                .resizable()
                .scaledToFit()
                .frame(height: 16)
            Spacer(minLength: 0)
            if let accessory = state.accessory {
                RunvealActivityAccessoryView(accessory: accessory)
            }
        }
    }
}

/// 거리 · 경과 시간 · 평균 페이스 3열 — 잠금화면과 Expanded가 같이 쓴다.
struct RunvealActivityValuesRow: View {
    let state: RunvealActivityAttributes.ContentState

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            value(state.distanceText, unit: "km")
            Spacer(minLength: 0)
            elapsed
            Spacer(minLength: 0)
            value(state.paceText, unit: "/km")
        }
    }

    private func value(_ text: String, unit: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 2) {
            Text(text)
                .font(.system(size: 24, weight: .semibold))
                .foregroundStyle(RunvealActivityStyle.textPrimary)
            Text(unit)
                .font(.system(size: 12))
                .foregroundStyle(RunvealActivityStyle.textSecondary)
        }
    }

    /**
     경과 시간 — **달리는 중에는 위젯이 스스로 센다.**

     `Text(timerInterval:)`이 업데이트 없이 흘러서 `Activity.update`를 초마다 보낼 필요가 없다
     (`RunvealActivityTimer` 주석에 그 이유가 있다). 멈추면 고정 문자열로 바뀐다.
     */
    @ViewBuilder
    private var elapsed: some View {
        switch state.timer {
        case .running(let since):
            Text(timerInterval: since...Date.distantFuture, countsDown: false)
                .font(.system(size: 24, weight: .semibold).monospacedDigit())
                .foregroundStyle(RunvealActivityStyle.textPrimary)
        case .paused(let elapsedText):
            Text(elapsedText)
                .font(.system(size: 24, weight: .semibold).monospacedDigit())
                .foregroundStyle(RunvealActivityStyle.textPrimary)
        }
    }
}

/// 우측 상단 한 자리. **2차에 회전 안내가 같은 자리로 온다** — 그때 `case`만 늘리면 된다.
struct RunvealActivityAccessoryView: View {
    let accessory: RunvealActivityAccessory

    var body: some View {
        switch accessory {
        case .paused:
            Text("일시정지 중")
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(RunvealActivityStyle.accent)
        }
    }
}

/// 다이내믹 아일랜드 Expanded — 시안 04. 잠금화면과 같은 수치 줄을 쓴다.
struct RunvealExpandedView: View {
    let state: RunvealActivityAttributes.ContentState

    var body: some View {
        VStack(alignment: .leading, spacing: RunvealActivityStyle.headerToValuesSpacing) {
            if let accessory = state.accessory {
                RunvealActivityAccessoryView(accessory: accessory)
            }
            RunvealActivityValuesRow(state: state)
        }
        // 시안 04 — 상단 콘텐츠 좌우 32 / 상 8 / 하 16.
        .padding(.horizontal, 32)
        .padding(.top, 8)
        .padding(.bottom, 16)
    }
}

/// Compact Leading — 시안 02. 심볼만 둔다(외측 여백 12는 시스템이 준다).
struct RunvealCompactLeadingView: View {
    let state: RunvealActivityAttributes.ContentState

    var body: some View {
        Image(systemName: state.accessory == .paused ? "pause.fill" : "figure.run")
            .foregroundStyle(RunvealActivityStyle.accent)
    }
}

/// Compact Trailing — 시안 02. **거리 소수 1자리 + km.** 카메라 영역을 침범하지 않게 짧게 둔다.
struct RunvealCompactTrailingView: View {
    let state: RunvealActivityAttributes.ContentState

    var body: some View {
        Text("\(state.distanceText)km")
            .font(.system(size: 13, weight: .semibold).monospacedDigit())
            .foregroundStyle(RunvealActivityStyle.textPrimary)
    }
}

/// Minimal — 시안 03. 영역 37x37, **아이콘은 최대 20x20**.
struct RunvealMinimalView: View {
    let state: RunvealActivityAttributes.ContentState

    var body: some View {
        Image(systemName: state.accessory == .paused ? "pause.fill" : "figure.run")
            .resizable()
            .scaledToFit()
            .frame(width: RunvealActivityStyle.minimalIconSize, height: RunvealActivityStyle.minimalIconSize)
            .foregroundStyle(RunvealActivityStyle.accent)
    }
}
