package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.theme.RunvealTheme
import kotlin.math.roundToInt

/** 꼬리 끝과 가리키는 대상 사이 간격(시안 — 말풍선 아래 18 = 꼬리 9 + 틈 9). */
private val TAIL_GAP = 9.dp

/**
 * [target](강조한 대상의 화면 위 사각형) 바로 위에 말풍선을 놓고 **꼬리가 그 대상 가운데를 가리키게**
 * 한다.
 *
 * 꼬리 위치를 시안 비율로 박지 않고 **잰 너비로 계산한다** — 글꼴·기기에 따라 말풍선 너비가 달라지면
 * 고정 비율은 꼬리를 대상에서 벗어나게 한다. [TutorialBubble]의 `tailPosition`(0 왼쪽 ~ 1 오른쪽)은
 * 그대로 쓰고, 여기서 그 값을 만들어 넣을 뿐이다.
 *
 * 말풍선은 화면 좌우 여백([RunvealTheme.layout] `marginScreen`) 안에 머문다.
 */
@Composable
fun TutorialAnchoredBubble(text: String, target: Rect, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    var widthPx by remember { mutableIntStateOf(0) }
    var heightPx by remember { mutableIntStateOf(0) }

    val marginPx = with(density) { RunvealTheme.layout.marginScreen.toPx() }
    val tailWidthPx = with(density) { TUTORIAL_BUBBLE_TAIL_WIDTH.toPx() }
    val gapPx = with(density) { (TAIL_GAP + TUTORIAL_BUBBLE_TAIL_HEIGHT).toPx() }

    // 대상 왼쪽에 맞춰 세우되(시안), 꼬리가 대상 가운데를 못 가리킬 만큼 좁으면 그만큼 민다.
    val rawLeft = target.left
    val tailCenter = target.center.x
    val minLeft = marginPx
    val left = rawLeft.coerceAtLeast(minLeft)

    val span = (widthPx - tailWidthPx).coerceAtLeast(1f)
    val tailPosition = ((tailCenter - left - tailWidthPx / 2f) / span).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    x = left.roundToInt(),
                    y = (target.top - gapPx - heightPx).roundToInt(),
                )
            }
            .onSizeChanged {
                widthPx = it.width
                heightPx = it.height
            },
    ) {
        TutorialBubble(
            text = text,
            tailEdge = TutorialBubbleTailEdge.Bottom,
            tailPosition = tailPosition,
        )
    }
}
