package com.sloth.runveal.designsystem.component.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroup
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupSingle
import com.sloth.runveal.designsystem.theme.RunvealTheme

/** 보이는 손잡이 막대 — 시안 수치다. */
private val HANDLE_WIDTH = 36.dp
private val HANDLE_HEIGHT = 4.dp

/**
 * 하단 시트 내용(손잡이 → 머리 → 내용 → 버튼). 뒤 bg/scrim과 보이기/숨기기, 드래그 닫기는
 * 호출하는 쪽의 시트 호스트(Dialog/ModalBottomSheet 등)가 맡는다 — 이 컴포저블은 시트 모양만 그린다.
 * 내용이 길면 [content]를 스크롤 가능한 컨테이너로 감싸서 전달한다.
 */
@Composable
fun RunvealBottomSheet(
    content: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    /**
     * [content]가 **남는 높이를 모두 차지**하게 할지. 시트에 높이를 고정해 두고 내용이 넘치면 안에서
     * 스크롤되게 하려면 true로 둔다 — 그러지 않으면 content가 자기 크기를 요구해서 [footer]가 밀려
     * 찌그러진다(Column이 weight 없이 순서대로 공간을 나눠 가지기 때문).
     *
     * 기본값 false면 예전처럼 header와 content가 내용 크기만큼만 차지한다.
     */
    contentFillsHeight: Boolean = false,
) {
    val colors = RunvealTheme.colors
    val shape = RoundedCornerShape(topStart = RunvealTheme.radius.radius24, topEnd = RunvealTheme.radius.radius24)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface.raised, shape)
            // 시트 표면에서 **아무도 처리하지 않은 터치를 삼킨다.** 배경을 칠하는 것만으로는 터치가
            // 막히지 않아서, 시트가 지도처럼 조작 가능한 화면 위에 얹히면 통계·그래프·여백을 눌러 끌
            // 때 그 아래가 따라 움직인다(지도가 팬됐다). 바텀시트는 뒤를 못 만지게 막는 UI라 모든
            // 시트에 맞는 동작이다. `clickable`로는 탭만 막혀 드래그가 새어 나간다.
            //
            // **[PointerEventPass.Final]에서 받는 게 핵심이다.** 기본 pass(Main)에서 삼키면 시트 안의
            // 드래그·스크롤이 죽는다 — 자식이 터치 슬롭을 재는 동안 부모가 이미 소비한 변경을 보고
            // 제스처를 취소해 버린다(실제로 그래서 본문 리사이즈가 먹지 않았다). Final은 자식·형제가
            // 다 처리한 **뒤**에 흐르므로, 남은 것만 가져가면서 아래로 새는 것도 막는다.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Final).changes.forEach {
                            if (!it.isConsumed) it.consume()
                        }
                    }
                }
            }
            .padding(top = RunvealTheme.spacing.space12),
    ) {
        // 손잡이는 **모양만** 그린다. 끌어서 높이를 조절하는 시트는 이 줄 위에 투명한 띠를 직접
        // 얹는다 — 그 띠는 레이아웃 크기에 영향이 없어서 시트가 높아지지 않고, 막대도 제자리에
        // 남는다(위쪽 끝에서 12dp 아래, 중심 14dp). 그래서 이 컴포저블은 제스처를 전혀 모른다.
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = HANDLE_WIDTH, height = HANDLE_HEIGHT)
                .clip(RunvealTheme.shapes.full)
                .background(colors.border.default, RunvealTheme.shapes.full),
        )
        if (contentFillsHeight) {
            // header는 내용 크기만, content가 남는 높이를 받는다 — 그래야 footer가 자기 높이를
            // 지키고 content 안에서 스크롤이 생긴다.
            val innerHorizontal = Modifier.padding(horizontal = RunvealTheme.layout.marginScreen)
            if (header != null) {
                Box(modifier = innerHorizontal.padding(top = RunvealTheme.spacing.space20)) { header() }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(innerHorizontal)
                    .padding(top = RunvealTheme.spacing.space20),
            ) {
                content()
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = RunvealTheme.layout.marginScreen).padding(top = RunvealTheme.spacing.space20),
                verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space20),
            ) {
                if (header != null) header()
                content()
            }
        }
        if (footer != null) {
            Spacer(Modifier.height(RunvealTheme.spacing.space20))
            footer()
        } else {
            Spacer(Modifier.height(RunvealTheme.spacing.space32))
        }
    }
}

@Preview
@Composable
private fun RunvealBottomSheetPreview() {
    RunvealTheme {
        RunvealBottomSheet(
            header = {
                RunvealBottomSheetHeader(type = RunvealBottomSheetHeaderType.Title, title = "코스 정렬")
            },
            footer = {
                RunvealButtonGroup {
                    RunvealButtonGroupSingle(label = "적용", onClick = {})
                }
            },
            content = {
                Column {
                    Text("거리순")
                    Text("최신순")
                }
            },
        )
    }
}
