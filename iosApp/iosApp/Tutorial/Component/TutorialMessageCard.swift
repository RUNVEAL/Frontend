import SwiftUI

/**
 마지막 단계(TU_07)가 화면 가운데에 띄우는 안내 카드 — 시안 `3072:34619`.

 **말풍선이 아니다.** 꼬리가 없고 가리키는 대상도 없다. 시안이 쓰는 컴포넌트도
 `Overlay/Dialog`(296x100, `RunvealLayout.sizeDialogWidth`와 같은 값)여서, 말풍선이 아니라
 **다이얼로그 카드**의 모양이다.

 **`RunvealDialog`를 그대로 쓰지 못하는 이유**: 그쪽은 확인/취소 버튼 줄이 필수다. 이 카드는
 **버튼이 없다**(진행은 화면 탭과 하단 `시작하기`가 맡는다). 버튼 없는 변형을 디자인시스템에
 추가하는 건 호출부가 여기 하나뿐이라 과하다 — 대신 **같은 토큰을 같은 순서로** 쓴다
 (`runvealGlass` + 여백 16/8 + heading3 + bodyMRegular). 카드 모양이 바뀌면 둘 다 고쳐야 한다.
 */
struct TutorialMessageCard: View {
    let title: String
    let description: String

    var body: some View {
        let colors = RunvealTheme.colors
        return VStack(alignment: .leading, spacing: RunvealSpacing.space8) {
            // 글상자 높이는 폴더 규칙으로 시안에 맞춘다(`TutorialTextMetrics`) — 제목 24,
            // 설명 20이 되어 카드 전체가 100이다.
            Text(title)
                .runvealTextStyle(RunvealTheme.typography.heading3)
                .foregroundStyle(colors.text.primary)
                .tutorialLineHeight(TutorialTextMetrics.heading3)
            Text(description)
                .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                // 시안 생색은 `#9E9E99`인데 **`text/tertiary`(neutral400 `#A79C98`)와 거의 같다** —
                // RGB 거리 9.3이다. `secondary`(neutral200 `#D8CFCB`)는 90.9로 열 배 멀어 눈에
                // 띄게 밝다. 처음에 `secondary`로 뒀다가 Android가 재서 잡았다.
                .foregroundStyle(colors.text.tertiary)
                // 줄바꿈이 생겨도 세로로 늘어나게 — 없으면 한 줄로 밀어 넣고 잘린다.
                .fixedSize(horizontal: false, vertical: true)
                .tutorialLineHeight(TutorialTextMetrics.bodyMRegular)
        }
        // 안쪽 8 + 바깥 16 — `RunvealDialog`와 같은 두 겹이다(시안에서 내용 상자가 8만큼 더 들어가 있다).
        .padding(RunvealSpacing.space8)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(RunvealSpacing.space16)
        .frame(width: RunvealLayout.sizeDialogWidth)
        // `effect/glass` — 다이얼로그도 유리 면이다(토큰 설명에 "다이얼로그"가 들어 있다).
        //
        // ⚠ **Android와 색이 다른 건 의도다.** Android는 2026-12-02에 이 카드를
        // `surface/floating-aos`(neutral850 `#202020`, 불투명)로 바꿨지만 **iOS는 `effect/glass`
        // (진짜 배경 블러)를 그대로 쓴다**(사용자 결정). 그 토큰은 **블러를 못 하는 Android가 유리
        // 면을 대체하려고 만든 색**이라(이름의 `-aos`) iOS 디자인시스템에는 **존재하지도 않는다** —
        // iOS `Surface`는 `default`(#272626 50%)·`raised`·`inverse`·`tag` 넷뿐이다.
        //
        // 즉 양쪽은 "떠 있는 면"이라는 **같은 뜻**을 각자 방식으로 구현한 것이다. 두 플랫폼 색을
        // 나란히 보고 "iOS가 안 맞춰졌다"고 불투명 색으로 바꾸지 말 것 — 그건 블러를 버리는 일이고,
        // 다른 유리 면(다이얼로그·GNB·지도 버튼)과도 어긋난다.
        .runvealGlass(RunvealShapes.radius24)
        .clipShape(RunvealShapes.radius24)
    }
}

#Preview {
    ZStack {
        RunvealTheme.colors.bg.canvas.ignoresSafeArea()
        TutorialMessageCard(
            title: "이제 0%에서 시작해요",
            description: "첫 러닝으로 우리 동네를 밝혀보세요"
        )
    }
}
