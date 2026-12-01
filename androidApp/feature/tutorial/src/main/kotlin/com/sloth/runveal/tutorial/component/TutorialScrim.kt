package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * 화면을 어둡게 덮는다. 농도는 [TutorialStyle.scrim] — **토큰(60%)이 아니라 40%다.**
 *
 * [alpha]는 입장 디졸브용이다(0이면 아예 안 덮는다). 말풍선·링과 **같은 값**을 받아 셋이 한 몸으로
 * 떠오른다. 레이어를 만들지 않으려고 색 알파에 바로 곱한다.
 */
@Composable
fun TutorialScrim(modifier: Modifier = Modifier, alpha: Float = 1f) {
    Box(modifier = modifier.fillMaxSize().background(TutorialStyle.scrim.copy(alpha = TutorialStyle.scrim.alpha * alpha)))
}

/**
 * [rects] 안쪽만 남기고 잘라낸다. 스크림 **위에 같은 화면을 한 번 더 그릴 때** 쓴다 — 자른 copy가
 * 아래 copy와 **같은 컴포저블·같은 수식어**라 두 그림의 픽셀이 정확히 겹치고, 그 영역만 어두워지지
 * 않은 것처럼 보인다. 스크림에 구멍을 뚫는 방식이 아니라 **다시 그리기**이며(시안도 그렇다),
 * 그래서 다시 그린 쪽이 탭도 받는다.
 *
 * 사각형이 여럿인 단계가 있다 — TU_05는 요약 줄과 "동네 단위" 세그먼트를 **둘 다** 밝힌다.
 */
fun Modifier.clipToHighlights(rects: List<Rect>): Modifier =
    if (rects.isEmpty()) this else graphicsLayer { clip = true; shape = RectsShape(rects) }

private class RectsShape(private val rects: List<Rect>) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply { rects.forEach { addRect(it) } })
}
