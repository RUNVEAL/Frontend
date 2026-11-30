import SwiftUI

/**
 튜토리얼이 가리키는 원형 버튼을 감싸는 금색 링 — 시안 `Ellipse 1627`(TU_01 `3072:34472`).

 **강조 방식은 "구멍 뚫기"가 아니라 "다시 그리기"다.** 시안은 화면 전체를 `bg/scrim`으로 덮은 뒤,
 강조할 컴포넌트를 **스크림 위에 같은 좌표로 한 번 더** 올리고 그 위에 이 링을 얹는다. 마스크로
 구멍을 내면 스크림 아래 컴포넌트가 그대로 비쳐 눌린 상태·그림자까지 같이 보이는데, 다시 그리면
 강조 대상만 온전히 밝다.

 수치는 시안 SVG 그대로다 — 원 지름 50에 선 2라 외경이 52이고, 빛은 `effect/glow-gold-strong`
 (= [RunvealEffects.glowGoldStrong], `#F2E096CC` blur 16 + `#F2E096` blur 4)이다.
 */
struct TutorialHighlightRing: View {
    /// 링 **외경**. 시안의 원형 버튼(52)에 맞춘 기본값이다.
    var diameter: CGFloat = 52

    /// 선 두께. 외경 안쪽으로 그려지므로 원의 지름은 `diameter - lineWidth`다.
    private static let lineWidth: CGFloat = 2

    var body: some View {
        Circle()
            // `stroke`는 경로 **가운데**를 기준으로 그려서 절반이 밖으로 나간다 — `inset`으로
            // 들여놓아야 시안의 외경 52가 맞는다.
            .inset(by: Self.lineWidth / 2)
            .stroke(ringColor, lineWidth: Self.lineWidth)
            .frame(width: diameter, height: diameter)
            .runvealDropShadow(RunvealEffects.glowGoldStrong)
            // 강조 표시일 뿐이라 탭을 먹지 않는다 — 아래 깔린 "다시 그린 버튼"이 받아야 한다.
            .allowsHitTesting(false)
    }

    /// `#F2E096`. **의미가 맞는 시맨틱 토큰이 없어** 원시 토큰을 직접 쓴다 — `accent/default`는
    /// `gold100`이라 값이 다르고, 값이 같은 `accent/glow`는 "빛 번짐 색"이라 선 색으로 쓰기엔
    /// 의미가 어긋난다(`MakeCoursePanel`의 출발 점과 같은 판단).
    private var ringColor: Color { RunvealPalette.gold200 }
}

#Preview {
    ZStack {
        RunvealTheme.colors.bg.canvas.ignoresSafeArea()
        TutorialHighlightRing()
    }
}
