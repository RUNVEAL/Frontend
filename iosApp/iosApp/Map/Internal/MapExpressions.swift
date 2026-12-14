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
     동 라벨 — **섹션 넷**으로 조립한다. 조건 판단과 줄바꿈은 GeoJSON을 만드는 Kotlin 쪽에 있다
     (`IosDongOverlay.buildDongLabelGeoJson`) — 여기서는 문자열을 만지지 않는다.

     | 섹션 | 내용 | 색 | 크기 |
     |---|---|---|---|
     | `labelName` | 동 이름 + 줄바꿈 | primary | `scaleName` |
     | `labelNum` | 퍼센트 숫자 | primary | `scaleNum` |
     | `labelUnit` | `%` | primary | `scaleUnit` |
     | `labelTag` | 줄바꿈 + "내 동네" — **최고 동에서만**, 아니면 빈 문자열 | **tertiary** | 기본 |

     **크기 배수를 GeoJSON 속성에서 읽는 게 핵심이다.** 일반 동은 숫자만 14로 커지고(나머지 1.0),
     **메인 라벨**로 뽑힌 동 하나만 이름 14 / 숫자 28 / `%` 16이 된다 — 크기가 속성에 실려 오므로
     **레이어를 건드리지 않는다.** 메인 라벨은 튜토리얼과 홈 둘 다에서 켠다.

     `MLNAttributedExpression`은 한 심볼 안에서 섹션마다 글꼴·크기 배수·색을 다르게 주는 타입이다
     (Android `Expression.format` + `formatTextColor`의 대응물). **레이어 하나로 끝나는 게 중요하다** —
     꼬리표를 별도 심볼 레이어로 띄우면 충돌 판정이 따로 돌아, 본문 라벨이 겹침으로 사라질 때
     **어느 동 것인지 모를 "내 동네"만 지도에 남는다.**

     레이어의 `textColor`·`textFontSize`는 **섹션이 값을 안 줄 때의 기본값**으로 그대로 남겨 둔다.
     */
    static func dongLabelText(colors: RunvealMapColors) -> NSExpression {
        // **속성 값도 `NSExpression`이다** — `UIColor`를 그대로 넣으면
        // "cannot convert value of type 'UIColor' to expected dictionary value type 'NSExpression'"로
        // 깨진다. 데이터로 색을 바꿀 수도 있어야 해서 상수까지 표현식으로 받는다.
        NSExpression(
            forFunction: "mgl_attributed:",
            arguments: [
                section("labelName", scaleKey: "scaleName", color: colors.dongLabelPrimary),
                section("labelNum", scaleKey: "scaleNum", color: colors.dongLabelPrimary),
                section("labelUnit", scaleKey: "scaleUnit", color: colors.dongLabelPrimary),
                // **꼬리표 양쪽의 투명 글자** — 그 줄의 최대 섹션 크기를 올려 줄 간격을 벌린다.
                // 같은 속성(`labelPad`)으로 섹션을 둘 만들어 **좌우 대칭**을 지킨다(한쪽만 넣으면
                // 가운데 정렬이 그만큼 틀어진다). 색이 투명이고 동 라벨에는 halo가 없어 자국이
                // 남지 않는다 — 근거는 Kotlin `TAG_PAD_SCALE` KDoc.
                section("labelPad", scaleKey: "scalePad", color: .clear),
                section("labelTag", scale: 1, color: colors.dongLabelTertiary),
                section("labelPad", scaleKey: "scalePad", color: .clear),
            ]
        )
    }

    /// 라벨 한 섹션 — 글자 크기 배수를 **GeoJSON 속성에서** 읽는다(동마다 다를 수 있다).
    private static func section(_ textKey: String, scaleKey: String, color: UIColor) -> NSExpression {
        NSExpression(forConstantValue: MLNAttributedExpression(
            NSExpression(forKeyPath: textKey),
            attributes: [
                .fontScaleAttribute: NSExpression(forKeyPath: scaleKey),
                // **속성 값도 `NSExpression`이다** — `UIColor`를 그대로 넣으면 "cannot convert value
                // of type 'UIColor' to expected dictionary value type 'NSExpression'"로 깨진다.
                .fontColorAttribute: NSExpression(forConstantValue: color),
            ]
        ))
    }

    /// 크기가 고정인 섹션.
    private static func section(_ textKey: String, scale: Double, color: UIColor) -> NSExpression {
        NSExpression(forConstantValue: MLNAttributedExpression(
            NSExpression(forKeyPath: textKey),
            attributes: [
                .fontScaleAttribute: NSExpression(forConstantValue: scale),
                .fontColorAttribute: NSExpression(forConstantValue: color),
            ]
        ))
    }
}
