package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.designsystem.theme.runvealDropShadow

/**
 * 강조 링 — 스크림 위로 다시 그린 대상 둘레에 얹는 금색 원.
 *
 * 시안: 외경 52(지름 50 + 선 2), 선 2dp `accent/glow`(gold200 — **`accent/default`는 gold100이라
 * 다르다**), 빛은 `effect/glow-gold-strong` 그대로.
 *
 * **탭을 먹지 않는다.** 아래에 다시 그린 대상이 탭을 받아야 하는데, 링이 그 위를 덮고 있어서다.
 */
@Composable
fun TutorialHighlightRing(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(RING_SIZE)
            .runvealDropShadow(RunvealTheme.shapes.full, RunvealTheme.effects.glowGoldStrong)
            .border(RING_STROKE, RunvealTheme.colors.accent.glow, RunvealTheme.shapes.full),
    )
}

/** 시안 값 — 토큰에 없는 치수라 여기 둔다(튜토리얼에서만 쓴다). */
private val RING_SIZE = 52.dp
private val RING_STROKE = 2.dp
