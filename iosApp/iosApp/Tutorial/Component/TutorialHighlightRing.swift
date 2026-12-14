import SwiftUI

/**
 튜토리얼이 가리키는 대상을 감싸는 금색 테두리 — 시안 TU_01 `3072:34472`, TU_05 `3072:34282`.

 **강조 방식은 "구멍 뚫기"가 아니라 "다시 그리기"다.** 시안은 화면 전체를 어둡게 덮은 뒤
 (`TutorialStyle.scrim`, **40%**), 강조할 것을 **그 위에 같은 좌표로 한 번 더** 올리고 이 테두리를
 얹는다. 마스크로 구멍을 내면 아래 깔린 컴포넌트가 눌린 상태·그림자까지 비쳐 보이는데, 다시
 그리면 강조 대상만 온전히 밝다.

 **원이 아니라 알약이다 — 크기를 대상에 맞춘다.**

 | 대상 | 크기 |
 |---|---|
 | 코스 만들기 버튼(TU_01) | 52 x 52 → 정원 |
 | `동네 단위` 세그먼트(TU_05) | 84 x 40 → 알약 |

 시안 둘 다 모서리가 `radius/full`이라 `Capsule` **하나로 양쪽이 나온다** — 정사각형이면 원이 된다.
 그래서 호출하는 쪽은 **잰 대상 사각형**만 넘기면 되고 모양을 고르지 않는다.
 */
struct TutorialHighlightRing: View {
    /// 강조할 대상의 크기 — 레이아웃에서 **재서** 넘긴다. 시안 비율을 박지 않는다.
    let size: CGSize

    /**
     모서리 반경 — `nil`이면 알약이다(위 표의 TU_01·TU_05).

     **TU_03은 알약이 아니다**: 강조 대상이 코스 카드라 시안도 카드와 같은 라운드 사각으로
     그렸다. 그래서 모양을 고르는 대신 반경만 받는다 — `Capsule`과 `RoundedRectangle`은 타입이
     달라 하나의 `some InsettableShape`로 돌려줄 수 없고, 반경을 **짧은 변의 절반**으로 두면
     `RoundedRectangle` 하나로 알약(정사각형이면 원)이 그대로 나온다.
     */
    var cornerRadius: CGFloat?

    /// 대상 **바깥으로** 더 벌릴 양. 시안이 대상 사각형보다 크게 그린 자리에 쓴다(TU_03은 1 —
    /// 카드가 이미 자기 테두리를 갖고 있어서 링이 그 위에 겹치면 두 겹으로 보인다).
    ///
    /// ⚠ **이 값이 Android와 다르다 — 그대로 둔다**(2026-12-01 양쪽 확인). iOS는 네 단계 모두 **1**,
    /// Android는 모두 **0**(잰 사각형 그대로)이다. 1dp 차이라 눈에 띄지 않고, 시안 자체도 일관되지
    /// 않다(TU_03 링은 카드보다 크고 TU_05 링은 셀과 정확히 같다). **각 플랫폼 안에서는 일관되니
    /// 한쪽만 "고치지" 말 것** — 그러면 네 단계가 서로 어긋난다.
    var outset: CGFloat = 0

    /// 선 두께. 시안 `border-2`.
    private static let lineWidth: CGFloat = 2

    var body: some View {
        RoundedRectangle(cornerRadius: cornerRadius ?? min(size.width, size.height) / 2)
            // `stroke`는 경로 **가운데**를 기준으로 그려서 절반이 밖으로 나간다 — `inset`으로
            // 들여놓아야 시안의 바깥 치수(52, 84x40)가 맞는다. [outset]은 그 기준을 바깥으로 민다.
            .inset(by: Self.lineWidth / 2 - outset)
            .stroke(RunvealTheme.colors.accent.glow, lineWidth: Self.lineWidth)
            .frame(width: size.width, height: size.height)
            .runvealDropShadow(RunvealEffects.glowGoldStrong)
            // 강조 표시일 뿐이라 탭을 먹지 않는다 — 아래 깔린 "다시 그린 대상"이 받아야 한다.
            .allowsHitTesting(false)
    }
}

/*
 색·빛 메모

 **선 색은 `accent/glow`다.** 시안이 `var(--accent/glow, #f2e096)`로 그 토큰을 직접 가리킨다.
 값이 같다고 원시 토큰(`RunvealPalette.gold200`)을 쓸 이유가 없다 — 처음엔 "의미가 맞는 시맨틱
 토큰이 없다"고 보고 원시 토큰을 썼는데, 시안을 열어 보니 디자인 쪽이 바로 이 토큰을 쓰고 있었다.

 **빛이 대상을 덮지 않는다 — iOS는 Android가 밟은 함정이 없다.** Android `Modifier.shadow`는
 **모양을 통째로 칠해 블러**해서, 다시 그린 대상을 금색 판으로 덮었다(52x52 버튼에서는 안 보이다
 240x108 카드에서 드러났고, 그쪽은 흐린 테두리 두 겹으로 바꿨다). SwiftUI `.shadow`는 뷰의
 **알파 마스크**에서 그림자를 만들기 때문에, 선만 칠해진 이 링에서는 **그 선이 번진 모양**이
 나온다 — 면이 생기지 않는다. `glowGoldStrong`이 blur 16·4 두 겹이라 결과도 Android의 새 방식과
 같다. TU_03 카드(240x108)에서 확인한 사실이다.

 **빛은 TU_01과 TU_05가 같다.** TU_05 쪽이 CSS로 `0 0 2px #f2e096, 0 0 8px rgba(242,224,150,.8)`로
 적혀 있어 달라 보이는데, **CSS drop-shadow의 반지름은 Figma blur의 절반**이라 각각 blur 4·16이다 —
 `effect/glow-gold-strong`(= `RunvealEffects.glowGoldStrong`, blur 16 @80% + blur 4 @100%)와 같은
 값이고, 시안 응답도 그 토큰을 함께 내려 준다. **두 자리에 다른 빛을 만들 필요가 없다.**
 */

#Preview {
    ZStack {
        RunvealTheme.colors.bg.canvas.ignoresSafeArea()
        VStack(spacing: 40) {
            TutorialHighlightRing(size: CGSize(width: 52, height: 52))
            TutorialHighlightRing(size: CGSize(width: 84, height: 40))
            TutorialHighlightRing(size: CGSize(width: 240, height: 108), cornerRadius: 16, outset: 1)
        }
    }
}
