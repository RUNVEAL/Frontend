package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size

/**
 * 튜토리얼이 화면을 어둡게 덮는 농도. **`bg/scrim`(60%)이 아니라 40%**다 — 시안의 레이어 이름은
 * `bg/scrim`이지만 값이 `rgba(14,14,14,0.4)`이고, 아래 화면이 "지금 쓰는 앱"으로 읽혀야 해서
 * 다이얼로그만큼 어둡게 덮지 않는다.
 */
private val SCRIM_COLOR = Color(0xFF0E0E0E).copy(alpha = 0.4f)

@Composable
fun TutorialScrim(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().background(SCRIM_COLOR))
}

/**
 * [rect] 안쪽만 남기고 잘라낸다. 스크림 **위에 같은 화면을 한 번 더 그릴 때** 쓴다 — 자른 copy가
 * 아래 copy와 **같은 컴포저블·같은 수식어**라 두 그림의 픽셀이 정확히 겹치고, 그 영역만 어두워지지
 * 않은 것처럼 보인다. 스크림에 구멍을 뚫는 방식이 아니라 **다시 그리기**이며(시안도 그렇다),
 * 그래서 다시 그린 쪽이 탭도 받는다.
 */
fun Modifier.clipToHighlight(rect: Rect?): Modifier =
    if (rect == null) this else graphicsLayer { clip = true; shape = RectShape(rect) }

private class RectShape(private val rect: Rect) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(rect)
}
