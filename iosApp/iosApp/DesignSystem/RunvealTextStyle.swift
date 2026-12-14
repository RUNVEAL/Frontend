import SwiftUI
import UIKit

/**
 Figma 타이포그래피 한 묶음. RunvealTypography(자동 생성)의 각 항목이 이 타입이다.

 **글꼴 이름·크기를 `Font`로 미리 말아 두지 않고 따로 들고 있다.** 줄 상자를 맞추려면 글꼴의
 자연 줄높이를 코드에서 꺼내야 하는데(`UIFont(name:size:)`), SwiftUI `Font`에서는 그 값을
 되읽을 수 없기 때문이다. `font`는 이 둘로 만든다.
 */
struct RunvealTextStyle {
    let fontName: String
    let fontSize: CGFloat
    /// 시안의 줄 높이(pt). **글꼴 자연 줄높이보다 작을 수 있다** — Geist 숫자 스타일이 그렇다
    /// (48/48인데 자연 줄높이는 62.4). 그때는 글자가 상자를 넘친다.
    let lineHeight: CGFloat
    let tracking: CGFloat

    /// **기기의 텍스트 크기 설정을 따르지 않는다** — `size:`가 아니라 `fixedSize:`다.
    ///
    /// `.custom(_:size:)`는 body 기준으로 Dynamic Type을 따라 커지는 게 기본인데, 시안 수치를
    /// 그대로 내보내기로 정해서(2026-12-07) 껐다. **Android는 `.sp`라 계속 설정을 따른다** —
    /// 글자 크기를 키워 둔 사용자에게는 양쪽이 다르게 보인다. 알고 둔 차이다.
    ///
    /// 되돌릴 땐 여기와 [lineBoxExtra]의 배율을 **같이** 되살려야 한다. 한쪽만 바꾸면 글자는
    /// 고정인데 줄 상자만 설정을 따라 움직인다.
    var font: Font { .custom(fontName, fixedSize: fontSize) }

    /**
     시안 줄 상자에서 글꼴 자연 줄높이를 뺀 **여분**. 양수면 글자 위아래에 여백이 붙고, 음수면
     글자가 상자를 넘친다.

     자연 줄높이는 `UIFont.lineHeight`(= `ascent + |descent| + lineGap`)로 **잰다** — 숫자를 박지
     않으므로 글꼴이나 토큰 값이 바뀌어도 따라간다. Android가 쓰는 값과 같은 양이다(두 글꼴 모두
     `lineGap`이 0이라 `ascent + |descent|`와 같다).

     검산(기본 글자 크기): Pretendard 16 → 자연 19.09, 여분 `24 − 19.09 = +4.91`.
     Geist 48 → 자연 62.40, 여분 `48 − 62.40 = −14.40`.

     글꼴을 못 찾으면 0을 내서 **보정 없이** 예전 모양으로 떨어진다 — 글꼴 누락이 레이아웃
     붕괴로 번지지 않게.
     */
    var lineBoxExtra: CGFloat {
        guard fontSize > 0, let uiFont = UIFont(name: fontName, size: fontSize) else { return 0 }
        // 배율을 곱하지 않는다 — [font]가 `fixedSize:`라 글자가 안 커지므로 상자도 그대로다.
        // 전에는 `UIFontMetrics(forTextStyle: .body).scaledValue(for: fontSize) / fontSize`를
        // 곱했다. Dynamic Type을 되살린다면 그 줄도 같이 되살려야 한다 — 안 그러면 글자는
        // 고정인데 줄 간격만 설정을 따라 움직인다.
        return lineHeight - uiFont.lineHeight
    }
}

extension Text {
    /**
     `Text("37").runvealTextStyle(RunvealTheme.typography.numDisplay)`

     글꼴·자간에 더해 **시안의 줄 상자까지** 맞춘다 — Android 토큰이 쓰는
     `LineHeightStyle(alignment = Center, trim = None)`과 같은 기준이다
     (`gradle/runveal-tokens.gradle.kts`):

     - 상자 높이는 `lineHeight`다. 자연 줄높이보다 **작아도** `lineHeight`로 둔다.
     - 여분([RunvealTextStyle.lineBoxExtra])을 글자 **위아래로 절반씩** 나눈다.
     - 여러 줄이면 줄 **사이**에도 그만큼 넣는다. 그래서 n줄 높이가 `n × lineHeight`가 된다.

     ⚠ **`Text`가 아니라 `View`를 돌려준다.** 여백·줄간격이 `View` 모디파이어라서다. `Text`끼리
     `+`로 잇는 자리에서는 못 쓴다 — 지금 그런 호출부는 없다.

     ⚠ **여분이 음수인 여러 줄은 줄 사이를 못 줄인다.** `.lineSpacing`이 음수를 안 받는다. 여분이
     음수인 건 Geist 숫자 스타일뿐이고 전부 한 줄이라 지금은 걸리지 않는다 — 숫자를 여러 줄로
     쓰게 되면 그때는 UIKit 레이아웃이나 `TextRenderer`가 필요하다.
     */
    func runvealTextStyle(_ style: RunvealTextStyle) -> some View {
        let extra = style.lineBoxExtra
        return self
            .font(style.font)
            .tracking(style.tracking)
            .lineSpacing(max(extra, 0))
            .padding(.vertical, extra / 2)
    }
}
