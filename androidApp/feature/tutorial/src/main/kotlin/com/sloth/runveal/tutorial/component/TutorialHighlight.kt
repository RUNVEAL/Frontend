package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.designsystem.theme.runvealDropShadow

/**
 * 강조 링 — 스크림 위로 다시 그린 대상 둘레에 얹는 금색 테두리.
 *
 * 시안: 선 **2dp**, 색 `accent/glow`(gold200 — **`accent/default`는 gold100이라 다르다**), 빛은
 * `effect/glow-gold-strong` 그대로. 모양은 `radius/full`이라 원(코스 만들기 52×52)이든
 * 알약(동네 단위 세그먼트 84×40)이든 같은 컴포저블이다.
 *
 * **크기는 호출부가 정한다** — 강조할 대상을 화면에서 잰 사각형에 맞춰야 해서다.
 *
 * **탭을 먹지 않는다.** 아래에 다시 그린 대상이 탭을 받아야 하는데, 링이 그 위를 덮고 있어서다.
 */
@Composable
fun TutorialHighlightRing(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .runvealDropShadow(RunvealTheme.shapes.full, RunvealTheme.effects.glowGoldStrong)
            .border(RING_STROKE, RunvealTheme.colors.accent.glow, RunvealTheme.shapes.full),
    )
}

/** 시안 값 — 토큰에 없는 치수라 여기 둔다(튜토리얼에서만 쓴다). */
private val RING_STROKE = 2.dp
