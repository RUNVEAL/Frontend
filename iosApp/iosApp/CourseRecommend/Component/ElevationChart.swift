import SharedLogic
import SwiftUI

/// 고도 프로필 그래프. 디자인시스템엔 이 차트 전용 컴포넌트가 없어 `RouteDto.elevationProfile`
/// 좌표로 여기서 직접 그린다.
///
/// **Y축은 공용 계산([IosElevationAxis])을 쓴다** — 10m 단위 스냅, 최소 범위 30m, 가운데 값까지
/// Android와 **같은 숫자**여야 한다. X축은 0~코스 전체 거리를 그래프 너비에 맞춰 펴고 라벨·눈금은
/// 두지 않는다(사양).
struct ElevationChart: View {
    let points: [ElevationPoint]

    private static let chartHeight: CGFloat = 80
    /// 라벨 칸의 **최소** 폭 — 숫자가 길면 이보다 넓어진다.
    private static let legendMinWidth: CGFloat = 30

    var body: some View {
        if points.count < 2 {
            EmptyView()
        } else {
            chart
        }
    }

    private var chart: some View {
        let colors = RunvealTheme.colors
        let axis = IosElevationAxis.shared.of(
            minElevationM: points.map(\.elevationM).min() ?? 0,
            maxElevationM: points.map(\.elevationM).max() ?? 0
        )

        return HStack(spacing: RunvealSpacing.space8) {
            VStack(alignment: .leading) {
                // 세 값 모두 10의 배수(가운데는 5의 배수)라 **정수 표시가 무손실**이다 —
                // 반올림할 게 없다. 근거는 공용 `ElevationAxis` KDoc에 있다.
                legendText("\(Int(axis.maxM))m")
                Spacer()
                legendText("\(Int(axis.midM))m")
                Spacer()
                legendText("\(Int(axis.minM))m")
            }
            // **내용에 맞춰 늘어나고 최소 폭만 고정이다.** 스냅이 자릿수를 늘릴 수 있고(98 → 100),
            // 산악 코스는 네 자리가 된다(1950m). 어떤 고정 폭을 박아도 언젠가 잘린다.
            .frame(minWidth: Self.legendMinWidth, alignment: .leading)

            GeometryReader { geometry in
                let size = geometry.size
                let maxDistance = max(points.last?.cumulativeDistanceM ?? 1, 1)
                // **선도 축과 같은 범위로 그린다.** 예전에는 원본 최저~최고를 그래프 전체 높이에
                // 펴서, 2m 차이도 산처럼 보였다 — 사양의 "평지 과장 방지"는 라벨이 아니라 이 선에
                // 대한 요구다. 축 범위는 늘 30m 이상이라 0으로 나눌 일이 없다.
                let elevationRange = axis.maxM - axis.minM

                // ViewBuilder 클로저 안에서는 `func` 선언을 할 수 없다(result builder 제약) —
                // 같은 일을 하는 클로저 상수로 둔다.
                let point: (ElevationPoint) -> CGPoint = { item in
                    CGPoint(
                        x: CGFloat(item.cumulativeDistanceM / maxDistance) * size.width,
                        y: size.height - CGFloat((item.elevationM - axis.minM) / elevationRange) * size.height
                    )
                }

                let linePath = Path { path in
                    for (index, item) in points.enumerated() {
                        let position = point(item)
                        if index == 0 {
                            path.move(to: position)
                        } else {
                            path.addLine(to: position)
                        }
                    }
                }
                let fillPath = Path { path in
                    path.addPath(linePath)
                    path.addLine(to: CGPoint(x: size.width, y: size.height))
                    path.addLine(to: CGPoint(x: 0, y: size.height))
                    path.closeSubpath()
                }

                ZStack {
                    fillPath.fill(
                        LinearGradient(
                            colors: [colors.accent.default.opacity(0.3), colors.accent.default.opacity(0)],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )
                    linePath.stroke(colors.accent.default, lineWidth: 2)
                }
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: Self.chartHeight)
    }

    private func legendText(_ text: String) -> some View {
        Text(text)
            .runvealTextStyle(RunvealTheme.typography.unitS)
            .foregroundStyle(RunvealTheme.colors.text.tertiary)
    }
}
