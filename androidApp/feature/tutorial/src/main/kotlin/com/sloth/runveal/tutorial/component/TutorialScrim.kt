package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * 튜토리얼이 화면을 어둡게 덮는 농도.
 *
 * **`bg/scrim` 토큰(60%)을 쓰면 안 된다 — 40%다.** 시안의 레이어 이름이 `bg/scrim`이라 헷갈리기
 * 쉬운데 값은 `rgba(14,14,14,0.4)`이고(`3072:34470`에서 재확인), 아래 화면이 "지금 쓰는 앱"으로
 * 읽혀야 해서 다이얼로그만큼 어둡게 덮지 않는다.
 */
private val TUTORIAL_SCRIM = Color(0xFF0E0E0E).copy(alpha = 0.4f)

@Composable
fun TutorialScrim(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().background(TUTORIAL_SCRIM))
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
