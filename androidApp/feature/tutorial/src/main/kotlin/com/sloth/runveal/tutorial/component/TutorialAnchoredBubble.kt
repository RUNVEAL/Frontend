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

/** 꼬리 끝과 가리키는 대상 사이 간격(시안 — 말풍선과 대상 사이 18 = 꼬리 9 + 틈 9). */
private val TAIL_GAP = 9.dp

/**
 * [target](강조한 대상의 화면 위 사각형) 옆에 말풍선을 놓고 **꼬리가 그 대상 가운데를 가리키게**
 한다.
 *
 * **배치 규칙은 하나다: 대상 가운데에 말풍선 가운데를 맞추고, 화면 밖으로 나가면 여백까지만 민다.**
 * 시안 세 자리가 전부 이 규칙으로 재현된다 — TU_06은 대상이 화면 가운데라 그대로 가운데, TU_05는
 * 대상이 토글이라 왼쪽 29쯤, TU_01은 대상이 왼쪽 끝이라 여백에 걸려 29다. 여백 값은
 * `marginMapControls`(28)인데, 시안의 세 말풍선이 모두 그 자리에 서 있다.
 *
 * 꼬리 위치는 **잰 너비로 계산한다** — 글꼴·기기에 따라 너비가 달라지면 고정 비율은 꼬리를 대상에서
 * 벗어나게 한다. [TutorialBubble]의 `tailPosition`(0 왼쪽 ~ 1 오른쪽) API는 그대로 쓰고, 여기서 그
 * 값을 만들어 넣을 뿐이다.
 *
 * @param containerWidthPx 말풍선이 놓이는 면의 너비(화면 너비). 여백 안에 가두는 데 쓴다.
 */
@Composable
fun TutorialAnchoredBubble(
    text: String,
    target: Rect,
    containerWidthPx: Int,
    tailEdge: TutorialBubbleTailEdge,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var widthPx by remember { mutableIntStateOf(0) }
    var heightPx by remember { mutableIntStateOf(0) }

    val sideMarginPx = with(density) { RunvealTheme.layout.marginMapControls.toPx() }
    val tailWidthPx = with(density) { TUTORIAL_BUBBLE_TAIL_WIDTH.toPx() }
    val gapPx = with(density) { (TAIL_GAP + TUTORIAL_BUBBLE_TAIL_HEIGHT).toPx() }

    val maxLeft = (containerWidthPx - widthPx - sideMarginPx).coerceAtLeast(sideMarginPx)
    val left = (target.center.x - widthPx / 2f).coerceIn(sideMarginPx, maxLeft)

    val span = (widthPx - tailWidthPx).coerceAtLeast(1f)
    val tailPosition = ((target.center.x - left - tailWidthPx / 2f) / span).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    x = left.roundToInt(),
                    y = when (tailEdge) {
                        // 꼬리가 아래 = 말풍선이 대상 위에 선다.
                        TutorialBubbleTailEdge.Bottom -> (target.top - gapPx - heightPx).roundToInt()
                        TutorialBubbleTailEdge.Top -> (target.bottom + gapPx).roundToInt()
                    },
                )
            }
            .onSizeChanged {
                widthPx = it.width
                heightPx = it.height
            },
    ) {
        TutorialBubble(text = text, tailEdge = tailEdge, tailPosition = tailPosition)
    }
}
