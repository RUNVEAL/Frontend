import SwiftUI

/**
 **`Tutorial/` 폴더 규칙 — 이 폴더의 텍스트는 시안 lineHeight를 국소 보정한다.**

 iOS `runvealTextStyle()`은 글꼴과 자간만 적용하고 **토큰의 `lineHeight`를 버린다.** Android는
 `lineHeight` + `lineHeightStyle`까지 주므로, 같은 코드 값이 **양쪽에서 다른 높이**로 보인다.
 보통은 화면마다 눈대중으로 맞춰 왔지만 튜토리얼은 **첫 실행 화면**이라 그 차이가 가장 먼저
 눈에 띄고, 전부 새로 만드는 코드라 보정 범위가 이 폴더 안에 머문다. 그래서 여기서는
 **시안 수치 그대로** 나오게 메운다(2026-11-30 결정). Android는 보정하지 않는다 — 원래 맞는다.

 ⚠ **디자인시스템이 `runvealTextStyle`에서 lineHeight를 적용하게 되면 이 폴더의 보정을 전부
 빼야 한다.** 안 빼면 양쪽에서 더해져 튜토리얼 글상자만 커진다. 보정은 `tutorialLineHeight(_:)`
 한 곳을 지나가므로, 그때 **이 파일을 지우고 호출부를 걷어내면** 끝난다.

 ---
 **왜 `lineSpacing`만으로는 모자란가.** Figma의 줄 상자는 남는 높이(= lineHeight − 글꼴 자연
 줄높이)를 글자 **위아래로 절반씩** 나눠 갖는다. SwiftUI `.lineSpacing`은 줄과 줄 **사이**에만
 넣어서, 첫 줄 위와 마지막 줄 아래가 비어 있다. 그 절반씩을 여백으로 되돌려야 시안 높이가 된다.
 */
enum TutorialTextMetrics {

    /// 한 타이포 토큰의 "시안 lineHeight"와 "글꼴 자연 줄높이" 한 쌍.
    struct LineHeight {
        /// 토큰에 적힌 값(`RunvealTypography`).
        let design: CGFloat
        /**
         글꼴 파일에서 잰 값 — `(hhea.ascent + |hhea.descent| + lineGap) / unitsPerEm × 글자 크기`.

         **추정이 아니라 실측이다.** 토큰이 SwiftUI `Font`만 들고 있어 코드에서 메트릭을 꺼낼 수
         없으므로(글꼴 이름·크기가 없다) 여기에 적어 둔다. 토큰의 글꼴이나 크기가 바뀌면 이 값도
         다시 재야 한다.
         */
        let natural: CGFloat

        /// 줄과 줄 사이에 넣을 양.
        var gap: CGFloat { design - natural }
        /// 첫 줄 위·마지막 줄 아래에 되돌릴 양.
        var halfLeading: CGFloat { gap / 2 }
    }

    /// `heading3` — Pretendard SemiBold 18pt, 자연 21.48 / 시안 24.
    static let heading3 = LineHeight(design: 24, natural: 21.48)
    /// `bodyMRegular` — Pretendard Regular 14pt, 자연 16.71 / 시안 20.
    static let bodyMRegular = LineHeight(design: 20, natural: 16.71)
}

extension View {
    /// 시안 lineHeight만큼 줄 높이를 메운다 — `Tutorial/` 안에서만 쓴다(위 규칙 참고).
    func tutorialLineHeight(_ metrics: TutorialTextMetrics.LineHeight) -> some View {
        lineSpacing(metrics.gap)
            .padding(.vertical, metrics.halfLeading)
    }
}

/// 튜토리얼이 쓰는 값 중 **앱 토큰과 다른 것**들.
enum TutorialStyle {

    /**
     강조할 때 화면을 덮는 어둠 — **40%**다.

     ⚠ **`colors.bg.scrim`(60%)을 쓰면 안 된다.** 시안의 레이어 **이름이 `bg/scrim`이라 헷갈리는데
     값은 `rgba(14,14,14,0.4)`**다(TU_01 `3072:34470`에서 확인). TU_03의 `map/dim`도 40%라
     튜토리얼은 전부 40%로 본다. 토큰을 그대로 쓰면 지도가 필요 이상으로 어두워져, 강조 대상만
     밝게 떠오르는 대비가 약해진다.

     색은 같은 `#0E0E0E`라 농도만 다르다.
     */
    static let scrim = Color(red: 14.0 / 255, green: 14.0 / 255, blue: 14.0 / 255, opacity: 0.4)
}
