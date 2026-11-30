import MapLibre
import SwiftUI

/// MapLibre iOS 스타일 식(`NSExpression`)을 만드는 헬퍼를 한곳에 모았다.
///
/// Android는 `Expression.step(...)`/`Expression.interpolate(...)` 빌더 DSL을 쓰지만 iOS SDK는
/// `NSExpression`의 전용 이니셜라이저를 쓴다. 그 이니셜라이저 이름은 MapLibre 메이저 버전에 따라
/// 바뀌어 왔으므로(Mapbox GL iOS의 `MGL*` → MapLibre의 `MLN*`), **SDK 이름에 기대는 코드는 이 파일에만**
/// 둔다 — 버전을 올려서 이름이 달라지면 여기만 고치면 된다.
enum MapExpressions {

    /// 줌에 따라 색이 계단식으로 바뀌는 식 — `zoom < switchZoom`이면 [below], 그 이상이면 [atOrAbove].
    static func colorStep(switchZoom: Double, below: UIColor, atOrAbove: UIColor) -> NSExpression {
        NSExpression(
            forMLNStepping: .zoomLevelVariable,
            from: NSExpression(forConstantValue: below),
            stops: NSExpression(forConstantValue: [switchZoom: atOrAbove])
        )
    }

    /// 줌에 따라 숫자가 계단식으로 바뀌는 식.
    static func numberStep(switchZoom: Double, below: Double, atOrAbove: Double) -> NSExpression {
        NSExpression(
            forMLNStepping: .zoomLevelVariable,
            from: NSExpression(forConstantValue: below),
            stops: NSExpression(forConstantValue: [switchZoom: atOrAbove])
        )
    }

    /// 피처의 숫자 속성(`level` 0~6)에 따라 색이 바뀌는 계단식 식.
    /// 레벨은 순서가 있는 값이라 타입에 민감한 `match`보다 `step`이 안전하다.
    static func levelColorStep(maxLevel: Int, colorForLevel: (Int) -> UIColor) -> NSExpression {
        var stops: [NSNumber: UIColor] = [:]
        for level in 1...maxLevel {
            stops[NSNumber(value: level)] = colorForLevel(level)
        }
        return NSExpression(
            forMLNStepping: NSExpression(forKeyPath: "level"),
            from: NSExpression(forConstantValue: colorForLevel(0)),
            stops: NSExpression(forConstantValue: stops)
        )
    }

    /// 줌 [zoomSmall]에서 [base] * [smallScale], 줌 [zoomBase]에서 [base]로 선형 보간하는 두께·블러 식.
    static func zoomInterpolated(
        base: Double,
        zoomSmall: Double,
        zoomBase: Double,
        smallScale: Double
    ) -> NSExpression {
        NSExpression(
            forMLNInterpolating: .zoomLevelVariable,
            curveType: .linear,
            parameters: nil,
            stops: NSExpression(forConstantValue: [
                zoomSmall: base * smallScale,
                zoomBase: base,
            ])
        )
    }

    static func constant(_ color: Color) -> NSExpression {
        NSExpression(forConstantValue: UIColor(color))
    }

    static func constant(_ value: Double) -> NSExpression {
        NSExpression(forConstantValue: value)
    }

    /// 동/시군구/시도 라벨 — `name` 속성을 그대로 보여준다.
    static var nameAttribute: NSExpression {
        NSExpression(forKeyPath: "name")
    }

    /// 동 라벨 — "이름⏎숫자%" 두 줄.
    ///
    /// Android는 `Expression.format`으로 토큰마다 색을 다르게 주지만, iOS 심볼 레이어는 `textColor`
    /// 하나만 쓸 수 있어서 글자 색을 나누지 못한다. 문자열 합치기도 스타일 식으로 하지 않고
    /// `IosDongOverlayBuilder`가 GeoJSON의 `label` 프로퍼티에 미리 두 줄로 만들어 둔 값을 쓴다 —
    /// 식으로 조립하면 SDK 버전마다 함수 이름이 달라 깨지기 쉽다.
    /// 라벨이 겹쳐 하나만 남을 때 **탐험률 높은 쪽**을 살리는 정렬 키.
    ///
    /// `symbolSortKey`는 **값이 낮은 심볼이 먼저 배치되고** 자리를 차지한다 — 그래서 탐험률에
    /// -1을 곱해 높은 쪽이 먼저 놓이게 한다. Android `DongOverlayLayer`/`SigunguOverlayLayer`와
    /// 같은 규칙이고, 라벨 GeoJSON의 숫자 속성 `percent`를 쓴다(표시용 `percentValue`는 문자열이다).
    static var labelSortKeyByPercent: NSExpression {
        NSExpression(
            forFunction: "multiply:by:",
            arguments: [NSExpression(forConstantValue: -1), NSExpression(forKeyPath: "percent")]
        )
    }

    /**
     동 라벨 — **색이 다른 두 섹션**으로 조립한다.

     - `label` : 이름 + 줄바꿈 + 퍼센트 (`dongLabelPrimary`)
     - `labelTag` : 줄바꿈 + "내 동네" — **탐험률 최고 동에서만** 값이 있고 나머지는 빈 문자열이다
       (`dongLabelTertiary`). 조건 판단과 줄바꿈은 GeoJSON을 만드는 Kotlin 쪽에 있다
       (`IosDongOverlay.buildDongLabelGeoJson`).

     `MLNAttributedExpression`은 한 심볼 안에서 섹션마다 글꼴·크기 배수·색을 다르게 주는 타입이다
     (Android `Expression.format` + `formatTextColor`의 대응물). **레이어 하나로 끝나는 게 중요하다** —
     꼬리표를 별도 심볼 레이어로 띄우면 충돌 판정이 따로 돌아, 본문 라벨이 겹침으로 사라질 때
     **어느 동 것인지 모를 "내 동네"만 지도에 남는다.**

     ⚠ **컴파일로 검증하지 못한 코드다.** 작업 환경(Windows)에 SPM 체크아웃이 없어 MapLibre 헤더를
     읽을 수 없었고, 타입·속성 키 이름을 문서 기억에 의존해 썼다. **처음 빌드에서 심볼 이름이 틀릴 수
     있다** — 그때는 이름만 고치면 된다(구조는 바뀌지 않는다). 레이어의 `textColor`는 섹션에 색이
     없을 때의 기본값으로 그대로 남겨 둔다.
     */
    static func dongLabelText(colors: RunvealMapColors) -> NSExpression {
        // **속성 값도 `NSExpression`이다** — `UIColor`를 그대로 넣으면
        // "cannot convert value of type 'UIColor' to expected dictionary value type 'NSExpression'"로
        // 깨진다. 데이터로 색을 바꿀 수도 있어야 해서 상수까지 표현식으로 받는다.
        let body = MLNAttributedExpression(
            NSExpression(forKeyPath: "label"),
            attributes: [.fontColorAttribute: NSExpression(forConstantValue: colors.dongLabelPrimary)]
        )
        let tag = MLNAttributedExpression(
            NSExpression(forKeyPath: "labelTag"),
            attributes: [.fontColorAttribute: NSExpression(forConstantValue: colors.dongLabelTertiary)]
        )
        return NSExpression(
            forFunction: "mgl_attributed:",
            arguments: [
                NSExpression(forConstantValue: body),
                NSExpression(forConstantValue: tag),
            ]
        )
    }
}
