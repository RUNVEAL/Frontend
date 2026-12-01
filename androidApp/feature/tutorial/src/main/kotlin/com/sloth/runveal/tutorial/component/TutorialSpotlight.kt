package com.sloth.runveal.tutorial.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import com.sloth.runveal.designsystem.theme.RunvealTheme
import kotlin.math.roundToInt

/** 강조 대상 이름 — [TutorialBoundsScope.measure]와 [TutorialSpotlight]가 같은 문자열을 써야 한다. */
object TutorialAnchors {
    const val CREATE_COURSE = "createCourse"

    /** "코스 만들기"의 **아이콘 원**만(52x52). 밝아지는 범위는 버튼+라벨([CREATE_COURSE])인데
     * 링은 원에만 두른다 — 시안이 그 둘을 따로 그려 뒀다. */
    const val CREATE_COURSE_ICON = "createCourseIcon"
    const val SUMMARY = "summary"
    const val DONG_SEGMENT = "dongSegment"
    const val RECOMMEND = "recommend"
    const val COURSE_CARD = "courseCard"
}

/**
 * 강조할 요소가 **화면 어디에 있는지**를 모으는 그릇.
 *
 * 좌표를 **루트 기준**으로 재고([boundsInRoot]) 무대의 루트 위 위치를 빼서 무대 기준으로 옮긴다.
 * `boundsInParent`를 쓰면 **바로 위 부모 기준**이라, 하단 버튼 줄 안의 버튼처럼 깊이 박힌 요소에서
 * 좌표가 통째로 어긋난다.
 */
class TutorialBoundsScope internal constructor(boxScope: BoxScope) : BoxScope by boxScope {

    internal var origin by mutableStateOf(Offset.Zero)
    private val bounds = mutableStateMapOf<String, Rect>()

    /** [key] 요소의 위치를 재는 수식어. [measure]가 false면 아무것도 안 한다(두 번째 copy). */
    fun measure(key: String, measure: Boolean): Modifier =
        if (measure) Modifier.onGloballyPositioned { bounds[key] = it.boundsInRoot() } else Modifier

    /** 잰 사각형(무대 기준). 아직 못 쟀으면 null. */
    operator fun get(key: String): Rect? = bounds[key]?.translate(-origin.x, -origin.y)
}

/**
 * 튜토리얼이 화면 하나를 "가리키는" 방식 — 단계마다 같은 틀이다.
 *
 * 1. [content]를 그린다. 이때 강조할 요소의 사각형을 **잰다**(`measure(key, it)`).
 * 2. 스크림 40%를 덮는다([scrim]).
 * 3. **[content]를 한 번 더 그리고** [highlightKeys]의 사각형들만 남기고 잘라 낸다 — 두 copy가 같은
 *    컴포저블·같은 수식어라 픽셀이 정확히 겹친다. 구멍 뚫기가 아니라 다시 그리기이고(시안도
 *    그렇다), 그래서 밝아진 요소가 탭도 받는다.
 * 4. [ringKey]가 있으면 그 둘레에 금색 링, [bubbleText]가 있으면 말풍선.
 *
 * 스크림만 깔고 아무것도 다시 그리지 않는 단계(TU_07)가 있어서 [scrim]과 [highlightKeys]가 따로다 —
 * **다시 그릴 게 없는데 두 번째 copy를 올리면 화면 전체가 스크림 위로 올라와 어두워진 효과가
 * 사라진다.**
 *
 * [content]가 받는 `measure`는 **"지금이 첫 copy인지"**다. 재는 것 말고도, **한 번만 해야 하는
 * 선언**(지도 레이어·점 마커, 지도 위 한 자리에만 있는 현위치 점)을 그 안에 둔다 — 두 번째 copy가
 * 같은 레이어를 또 등록했다 지우면 선이 사라진다. 예전에는 "지도를 여기서만 그린다"는 뜻도 겸했는데,
 * 지도가 화면 하나짜리로 올라간 뒤로는([TutorialMapConfig]) 그 몫이 없어졌다.
 *
 * 맨 위에 **투명한 탭 판**이 한 장 덮인다. 지도(MapLibre는 `AndroidView`다)가 터치를 통째로 먹어서
 * 그냥 두면 지도 자리를 눌러도 아무 일이 없고 끌면 카메라가 움직이는데, 그걸 막는다. 동시에
 * **"어디를 눌러야 넘어가는가"를 한 자리에서 정한다** — [ringKey]가 가리키는 사각형 안쪽만 받고,
 * 링이 없는 단계는 화면 전체가 받는다.
 *
 * @param ringShape 링 모양. 주지 않으면 `radius/full`(원·알약)이다 — 대상이 라운드 사각이면
 *   (TU_03의 코스 카드) 그 모양을 그대로 넘긴다.
 * @param bubbleTarget 말풍선이 가리킬 자리를 좌표로 직접 줄 때(TU_06처럼 대상이 UI 요소가 아니라
 *   지도 위 한 점일 때). 주지 않으면 [bubbleKey]로 잰 사각형을 쓴다.
 */
@Composable
fun TutorialSpotlight(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    scrim: Boolean = true,
    highlightKeys: List<String> = emptyList(),
    ringKey: String? = null,
    ringShape: Shape? = null,
    bubbleText: AnnotatedString? = null,
    bubbleKey: String? = null,
    bubbleTailEdge: TutorialBubbleTailEdge = TutorialBubbleTailEdge.Bottom,
    bubbleTarget: Rect? = null,
    content: @Composable TutorialBoundsScope.(measure: Boolean) -> Unit,
) {
    var containerWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Box(modifier = modifier.fillMaxSize()) {
        // 무대 안에서 BoxScope를 쓸 수 있게 감싼다 — 단계 화면이 `Modifier.align`으로 요소를
        // 세우기 때문이다.
        val scope = remember { TutorialBoundsScope(this) }
        Box(
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned {
                    scope.origin = it.positionInRoot()
                    containerWidthPx = it.size.width
                },
        )
        scope.content(true)

        // 딤·말풍선·링이 **함께** 떠오르는 정도. 화면이 입장 연출의 시계를 쥔다
        // ([com.sloth.runveal.tutorial.TutorialScreen]) — 여기서 각자 재면 셋이 따로 논다.
        val accentAlpha = LocalTutorialAccentAlpha.current

        val highlights = highlightKeys.mapNotNull { scope[it] }
        if (scrim) {
            TutorialScrim(alpha = accentAlpha)
            if (highlights.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxSize().clipToHighlights(highlights)) { scope.content(false) }
            }
        }

        ringKey?.let { scope[it] }?.let { target ->
            // 링은 대상 크기 그대로다 — 코스 만들기는 원(52x52), 토글 세그먼트는 알약(84x40),
            // 코스 카드는 라운드 사각(240x108).
            val ringSize = with(density) { target.size.toDpSize() }
            TutorialHighlightRing(
                shape = ringShape ?: RunvealTheme.shapes.full,
                modifier = Modifier
                    .offset { IntOffset(target.left.roundToInt(), target.top.roundToInt()) }
                    .size(ringSize.width, ringSize.height)
                    .alpha(accentAlpha),
            )
        }

        // 탭 판은 **맨 위**다. 지도(`AndroidView`)가 터치를 통째로 먹는 걸 막고, 동시에 "어디를
        // 눌러야 넘어가는지"를 한 자리에서 정한다 — 다시 그린 강조 대상이 자기 clickable로 탭을
        // 받으면 그 규칙이 두 군데로 갈라진다(TU_05의 요약 줄처럼 링 밖인데 밝은 영역이 있다).
        //
        // **받는 자리는 링이 걸린 사각형**이다(= 금색이 걸린 그 대상). 링이 없는 단계(TU_04·TU_06·
        // TU_07)는 가리킬 대상이 없으니 화면 전체가 받는다.
        val tapTarget = ringKey?.let { scope[it] }
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(onTap, tapTarget) {
                    detectTapGestures { offset -> if (tapTarget?.contains(offset) != false) onTap() }
                },
        )

        val anchor = bubbleTarget ?: bubbleKey?.let { scope[it] }
        if (anchor != null && containerWidthPx > 0) {
            // 한 무대 안에서 문구가 갈릴 때(TU_04 ①→②)는 그 자리에서 크로스페이드한다 — 무대가
            // 안 바뀌었으니 위 등장 페이드는 다시 돌지 않는다.
            Crossfade(
                targetState = bubbleText,
                animationSpec = tween(TutorialStyle.BUBBLE_SWAP_MILLIS),
                label = "tutorialBubble",
                modifier = Modifier.alpha(accentAlpha),
            ) { text ->
                if (text != null) {
                    TutorialAnchoredBubble(
                        text = text,
                        target = anchor,
                        containerWidthPx = containerWidthPx,
                        tailEdge = bubbleTailEdge,
                    )
                }
            }
        }
    }
}

/**
 * [measure]일 때만 위치를 재는 수식어. [TutorialSpotlight]가 같은 내용을 두 번 그리므로, 두 번째
 * copy가 같은 값을 덮어쓰지 않게 첫 copy에서만 잰다([TutorialBoundsScope.measure]와 같은 규칙).
 * 사각형이 아니라 **한 변의 좌표만** 필요한 자리에서 쓴다(카메라 여백 계산 등).
 */
fun Modifier.measureBounds(measure: Boolean, onPositioned: (LayoutCoordinates) -> Unit): Modifier =
    if (measure) this.onGloballyPositioned(onPositioned) else this
