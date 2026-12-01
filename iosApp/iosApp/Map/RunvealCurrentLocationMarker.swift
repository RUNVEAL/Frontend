import SwiftUI

/**
 지도 위 **현재 위치 마커**의 치수와 도형 — 파란 점 하나와 진행 방향 화살표.

 Android `androidApp/core/map/.../drawable/map_location_bearing.xml`과 **글자까지 같은 값**이다
 (56 캔버스 · pivot `(8.91, 6.64)` · translate `(19.09, 3.09)` · 회전 `-6.43°` ·
 fill `#4286E0` / stroke `#F4EEEA`). 2026-12-01에 양쪽 벡터를 대조해 확인했다.

 **두 곳이 이 값을 쓴다.**
 - 지도 SDK 마커 — `RunvealUserLocationAnnotationView`(CALayer로 그린다).
 - 튜토리얼 TU_04 — [RunvealCurrentLocationMarkerView](SwiftUI로 그린다).

 전에는 수치가 앞쪽 파일의 `private`에 있었는데, 튜토리얼이 "**앱의 실제 마커와 같은 그림**"이어야
 해서(2026-12-01 사용자 지목) 여기로 꺼냈다 — 복사해 두면 앱 마커를 조정할 때 튜토리얼만 옛 모양
 으로 남는다.
 */
enum RunvealCurrentLocationMarker {

    /// 화살표 캔버스 — Android 벡터와 같은 56. **회전 중심도 이 한가운데(28, 28)**다.
    static let canvas: CGFloat = 56

    /// 점 지름 18 — 디자인시스템 `RunvealMapMarker(type: .current)`와 같은 값.
    /// 테두리는 가운데 정렬로 그려져 반지름 8 + 선 2 = 바깥 지름 18이 된다.
    static let dotDiameter: CGFloat = 18
    static let dotBorderWidth: CGFloat = 2

    /// 아이콘 안에서 회전 보정의 중심이 되는 점(Android `group`의 pivot).
    static let arrowPivot = CGPoint(x: 8.91, y: 6.64)
    /// 캔버스 안에서 아이콘을 놓는 자리(Android `group`의 translate).
    static let arrowOffset = CGPoint(x: 19.09, y: 3.09)
    /// **아이콘이 기울어져 있어서 넣는 보정**(축이 똑바로 위에서 시계방향 6.43°). Android 쪽
    /// TODO대로 똑바로 선 아이콘으로 다시 받으면 양쪽 다 이 값을 지운다.
    static let arrowSkewCorrection: CGFloat = -6.43 * .pi / 180

    /// 화살표 도형 — 디자인시스템이 생성한 `RunvealIcons.polygon2`(= `design/icons/polygon2.svg`).
    private static var arrowLayer: RunvealIconLayer? { RunvealIcons.polygon2.layers.first }

    static var arrowFill: Color? { arrowLayer?.fill }
    static var arrowStroke: Color? { arrowLayer?.stroke }
    static var arrowStrokeWidth: CGFloat { arrowLayer?.strokeWidth ?? 0 }

    /**
     [canvas] 좌표에 놓인 화살표 경로 — 기울기 보정과 translate까지 적용한 결과다.

     Android `group`의 변환 순서를 그대로 옮긴다: pivot을 원점으로 → 기울기 보정 회전 →
     pivot 복귀 + translate(둘 다 평행이동이라 한 번에 더한다).

     ⚠ **`RunvealIcon`으로 그리면 안 된다.** `RunvealIconSpec.viewBox`가 **24로 하드코딩**돼 있는데
     이 아이콘의 실제 viewBox는 **16x15**다 — 그 경로로 그리면 **2/3 크기로 줄어든다.** 그래서
     경로를 직접 받아 네이티브 좌표로 쓴다. (그 하드코딩 자체는 디자인시스템 전역에 걸려서
     여기서 고치지 않는다 — 다른 아이콘이 같이 흔들린다.)
     */
    static func arrowPath() -> Path {
        guard let layer = arrowLayer, case .path(let d) = layer.geometry else { return Path() }
        let transform = CGAffineTransform(translationX: -arrowPivot.x, y: -arrowPivot.y)
            .concatenating(CGAffineTransform(rotationAngle: arrowSkewCorrection))
            .concatenating(
                CGAffineTransform(
                    translationX: arrowPivot.x + arrowOffset.x,
                    y: arrowPivot.y + arrowOffset.y
                )
            )
        return RunvealSvgPath.path(from: d).applying(transform)
    }
}

/// [RunvealCurrentLocationMarker.arrowPath]를 그리는 모양 — 좌표가 캔버스 기준 절대값이라
/// `path(in:)`이 받는 사각형을 쓰지 않는다(뷰를 캔버스 크기로 잡아 두면 그대로 맞는다).
private struct RunvealCurrentLocationArrow: Shape {
    func path(in rect: CGRect) -> Path { RunvealCurrentLocationMarker.arrowPath() }
}

/**
 현재 위치 마커를 **SwiftUI로** 그린다 — 지도 SDK 마커(`RunvealUserLocationAnnotationView`)와
 같은 치수·같은 도형·같은 색이다. 튜토리얼 TU_04가 쓴다.

 **정확도 원은 없다.** 그건 실제 위치의 오차를 보여 주는 것이고, 튜토리얼은 위치 권한을 타지 않는다.

 ⚠ **지도를 회전시키지 않는다는 전제**다. SDK 쪽은 `지도 방위 - 진행 방위`로 돌리는데, 여기서는
 지도가 북쪽 고정이라 진행 방위만 돌린다. 튜토리얼 지도를 돌리기로 하면 그 차이를 받아야 한다.
 */
struct RunvealCurrentLocationMarkerView: View {
    /// 진행 방향(도, 북쪽 0·시계방향). nil이면 화살표를 그리지 않는다.
    var bearingDegrees: Double?

    var body: some View {
        let colors = RunvealTheme.colors
        let inset = RunvealCurrentLocationMarker.dotBorderWidth / 2
        return ZStack {
            if let bearingDegrees {
                // 캔버스를 **통째로** 돌린다 — 화살표가 점 둘레를 도는 모양이 거기서 나온다.
                ZStack {
                    RunvealCurrentLocationArrow()
                        .fill(RunvealCurrentLocationMarker.arrowFill ?? .clear)
                    RunvealCurrentLocationArrow()
                        .stroke(
                            RunvealCurrentLocationMarker.arrowStroke ?? .clear,
                            lineWidth: RunvealCurrentLocationMarker.arrowStrokeWidth
                        )
                }
                .frame(
                    width: RunvealCurrentLocationMarker.canvas,
                    height: RunvealCurrentLocationMarker.canvas
                )
                .rotationEffect(.degrees(bearingDegrees))
            }

            // 점은 돌지 않는다. 테두리를 가운데 정렬로 그리려고 선 두께의 절반만큼 안쪽 원을 그린다 —
            // SDK 쪽과 같은 계산이다(반지름 8 원 + 선 2 중앙 정렬 = 바깥 지름 18).
            Circle()
                .inset(by: inset)
                .fill(colors.map.location)
                .overlay {
                    Circle()
                        .inset(by: inset)
                        .stroke(colors.icon.primary, lineWidth: RunvealCurrentLocationMarker.dotBorderWidth)
                }
                .frame(
                    width: RunvealCurrentLocationMarker.dotDiameter,
                    height: RunvealCurrentLocationMarker.dotDiameter
                )
        }
        .frame(
            width: RunvealCurrentLocationMarker.canvas,
            height: RunvealCurrentLocationMarker.canvas
        )
    }
}

#Preview {
    ZStack {
        RunvealTheme.colors.bg.canvas.ignoresSafeArea()
        HStack(spacing: 24) {
            RunvealCurrentLocationMarkerView()
            RunvealCurrentLocationMarkerView(bearingDegrees: 0)
            RunvealCurrentLocationMarkerView(bearingDegrees: 90)
            RunvealCurrentLocationMarkerView(bearingDegrees: 210)
        }
    }
}
