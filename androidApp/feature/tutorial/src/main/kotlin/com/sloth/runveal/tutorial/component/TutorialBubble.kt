package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.theme.RunvealTheme

/** 꼬리가 붙는 변. 시안은 아래로 그려 두고 위쪽일 때 세로로 뒤집는다. */
enum class TutorialBubbleTailEdge { Top, Bottom }

/**
 * 튜토리얼 안내 말풍선.
 *
 * **디자인시스템이 아니라 여기 둔다** — 튜토리얼 7단계 밖에서 안 쓰이고, 꼬리 방향·위치가 단계마다
 * 달라 각 단계의 레이아웃과 한 몸이다. iOS도 같은 판단으로 튜토리얼 안에 뒀다.
 *
 * **꼬리는 레이아웃 크기에 안 들어간다.** [BubbleShape]가 본체 사각형 **바깥**까지 뻗는 path를 주고,
 * 배경·테두리·그림자가 전부 그 path 하나를 쓴다. 그래서 부모는 말풍선을 본체 크기로만 배치하면
 * 되고(꼬리를 고려할 필요가 없다), 꼬리가 본체와 **합쳐진 윤곽**이라 둘 사이에 이음선이 생기지
 * 않으며, 그림자도 꼬리까지 같이 받는다(본체에만 걸면 꼬리가 종이처럼 떠 보인다).
 *
 * **문구는 [AnnotatedString]이다** — 시안이 한 단계(TU_04의 "**새로운 길**")에서 일부만 굵게 쓴다.
 * 평문이면 [AnnotatedString]으로 감싸 넘기면 되고, 굵은 토막이 필요하면 [tutorialBoldedText]를
 * 쓴다. iOS도 같은 이유로 `AttributedString`을 받는다 — 한쪽만 평문이면 두 플랫폼이 어긋난다.
 *
 * 꼬리를 벡터 에셋으로 두지 않은 이유는 좌표가 셋뿐이라서다 — 에셋을 더하면 양 플랫폼 생성
 * 파이프라인에 파일이 하나씩 늘지만 모양이 어긋날 여지는 오히려 커진다.
 *
 * @param tailPosition 꼬리의 가로 위치 비율. `0f` 왼쪽 끝 · `0.5f` 가운데 · `1f` 오른쪽 끝.
 */
@Composable
fun TutorialBubble(
    text: AnnotatedString,
    tailEdge: TutorialBubbleTailEdge,
    tailPosition: Float,
    modifier: Modifier = Modifier,
) {
    val colors = RunvealTheme.colors
    val shape = remember(tailEdge, tailPosition) { BubbleShape(tailEdge, tailPosition) }
    Box(
        modifier = modifier
            .dropShadow(shape, BUBBLE_SHADOW)
            .background(colors.surface.inverse, shape)
            .border(1.dp, colors.border.subtle, shape)
            .padding(horizontal = RunvealTheme.spacing.space16, vertical = RunvealTheme.spacing.space12),
    ) {
        Text(
            text = text,
            style = RunvealTheme.typography.bodyMRegular,
            color = colors.text.onInverse,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * [text] 안의 [boldPart]만 굵게. 문구를 조각으로 쪼개 두면 번역·줄바꿈이 흩어지므로 문구는 통째로
 * 두고 굵게 할 토막만 따로 받는다 — 못 찾으면 그냥 전부 보통 굵기다.
 */
fun tutorialBoldedText(text: String, boldPart: String): AnnotatedString = buildAnnotatedString {
    append(text)
    val start = text.indexOf(boldPart)
    if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, start + boldPart.length)
}

/** 시안 `drop-shadow 0 4px 5px rgba(0,0,0,0.3)` — 토큰이 없어 여기 둔다(말풍선에서만 쓴다). */
private val BUBBLE_SHADOW = Shadow(
    radius = 5.dp,
    color = Color.Black.copy(alpha = 0.3f),
    offset = DpOffset(0.dp, 4.dp),
)

/** 본체 둥근 사각형 + 꼬리 삼각형을 **합집합**으로 묶은 윤곽. 꼬리는 본체 밖으로 나간다. */
private class BubbleShape(
    private val tailEdge: TutorialBubbleTailEdge,
    private val tailPosition: Float,
) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { TutorialStyle.bubbleRadius.toPx() }
        val tailWidth = with(density) { TutorialStyle.bubbleTailWidth.toPx() }
        val tailHeight = with(density) { TutorialStyle.bubbleTailHeight.toPx() }

        val body = Path().apply {
            addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(radius)))
        }
        val left = ((size.width - tailWidth) * tailPosition.coerceIn(0f, 1f))
            .coerceIn(0f, (size.width - tailWidth).coerceAtLeast(0f))
        val base = if (tailEdge == TutorialBubbleTailEdge.Bottom) size.height else 0f
        val tip = if (tailEdge == TutorialBubbleTailEdge.Bottom) size.height + tailHeight else -tailHeight
        val tail = Path().apply {
            moveTo(left, base)
            lineTo(left + tailWidth, base)
            lineTo(left + tailWidth / 2f, tip)
            close()
        }
        // 합집합이라 본체와 꼬리 사이에 테두리 이음선이 남지 않는다.
        return Outline.Generic(Path().apply { op(body, tail, PathOperation.Union) })
    }
}
