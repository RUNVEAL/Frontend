package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.theme.RunvealTheme

/**
 * TU_07 마무리 카드. **말풍선이 아니다** — 꼬리가 없고 가리키는 대상도 없다. 화면 가운데에 선다.
 *
 * 시안이 `Overlay/Dialog`를 버튼 없이 글자만 넣어 쓴 것이라 모양을 그대로 따른다
 * (`surface/default` + `border/default` 1dp + `radius/24`, 안쪽 여백 16, 글자 블록이 다시 8).
 * [com.sloth.runveal.designsystem.component.overlay.RunvealDialog]를 쓰지 않는 건 그쪽이 확인·취소
 * 버튼을 **반드시** 받기 때문이다 — 이 카드엔 버튼이 없다(하단 "시작하기"는 화면 버튼 묶음이다).
 *
 * 설명 글자색은 시안이 토큰이 아니라 생색 `#9E9E99`를 쓰는데, `text/tertiary`(#A79C98)와 거의 같은
 * 회색이다(`text/secondary` #D8CFCB와는 10배 멀다). 눈에 구별되지 않는 차이에 원시 색을 박지 않는다.
 */
@Composable
fun TutorialFinishCard(title: String, description: String, modifier: Modifier = Modifier) {
    val colors = RunvealTheme.colors
    val shape = RunvealTheme.shapes.radius24

    Column(
        modifier = modifier
            // 떠 있는 면이라 `surface/floating-aos`를 쓴다 — GNB·지도 버튼·토글·칩·배너·다이얼로그와
            // 같은 계열이고, 디자인시스템 다이얼로그(`RunvealDialog`)가 쓰는 색과 같다. 이 카드만
            // `surface/default`로 남아 있었다(2026-12-02 사용자 지적).
            .background(colors.surface.floatingAos, shape)
            .border(1.dp, colors.border.default, shape)
            .padding(RunvealTheme.spacing.space16),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(RunvealTheme.spacing.space8),
            verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
        ) {
            Text(title, style = RunvealTheme.typography.heading3, color = colors.text.primary)
            Text(description, style = RunvealTheme.typography.bodyMRegular, color = colors.text.tertiary)
        }
    }
}
