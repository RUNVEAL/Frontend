package com.sloth.runveal.designsystem.component.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
    /** 머리 아래 본문. 버튼만 있는 시트는 넘기지 않는다 — 넘기면 그만큼 간격이 생긴다. */
    content: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    /**
     * [content]가 **남는 높이를 모두 차지**하게 할지. 시트에 높이를 고정해 두고 내용이 넘치면 안에서
     * 스크롤되게 하려면 true로 둔다 — 그러지 않으면 content가 자기 크기를 요구해서 [footer]가 밀려
     * 찌그러진다(Column이 weight 없이 순서대로 공간을 나눠 가지기 때문).
     *
     * 기본값 false면 예전처럼 header와 content가 내용 크기만큼만 차지한다.
     *
     * **이 값이 바뀌어도 레이아웃 구조는 그대로다** — 달라지는 건 [Modifier.weight]뿐이다. 구조를
     * `if`로 갈라 두면 값이 뒤집히는 순간 header·content의 서브트리가 **새 노드로 교체되어** 진행
     * 중인 제스처가 취소된다(끌어서 높이를 조절하는 시트에서 첫 드래그가 몇 px만 먹고 죽었다).
     */
    contentFillsHeight: Boolean = false,
) {
    val colors = RunvealTheme.colors
    val shape = RoundedCornerShape(topStart = RunvealTheme.radius.radius24, topEnd = RunvealTheme.radius.radius24)

    Box(modifier = modifier.fillMaxWidth().clip(shape).background(colors.surface.raised, shape)) {
        // 시트 표면에서 **아무도 처리하지 않은 터치를 삼킨다.** 배경을 칠하는 것만으로는 터치가 막히지
        // 않아서, 시트가 지도처럼 조작 가능한 화면 위에 얹히면 눌러 끌 때 그 아래가 따라 움직인다
        // (지도가 팬됐다). 바텀시트는 뒤를 못 만지게 막는 UI라 모든 시트에 맞는 동작이다.
        //
        // **내용의 조상이 아니라 형제로 두는 게 핵심이다.** 조상으로 두면 pass를 무엇으로 바꿔도 시트
        // 안의 드래그·스크롤이 죽는다 — 제스처는 터치 슬롭을 넘기기 **전에는 포인터를 소비하지 않아서**,
        // "아직 아무도 안 쓴 이벤트"를 부모가 가져가 버리면 자식이 슬롭을 넘길 수 없다. 형제면 히트
        // 테스트가 위에 그려진 것부터 보므로 **내용이 먼저 잡히고**, 아무도 처리하지 않은 터치만 여기로
        // 내려온다. `matchParentSize`라 시트 크기 계산에도 끼어들지 않는다.
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 호출부가 시트에 높이를 고정했을 때만 꽉 채운다 — 그래야 아래 content의 weight가
                // 먹는다. 기본(wrap)일 때 채우면 부모·자식이 서로 크기를 묻는 꼴이 된다.
                .then(if (contentFillsHeight) Modifier.fillMaxHeight() else Modifier)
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
            // [contentFillsHeight]로 **구조가 갈리지 않게** 한 가지 모양만 쓴다 — 달라지는 건
            // weight를 주느냐뿐이다. header는 내용 크기만 갖고 content가 남는 높이를 받으므로
            // footer가 자기 높이를 지키고 content 안에서 스크롤이 생긴다.
            Column(
                modifier = Modifier
                    .then(if (contentFillsHeight) Modifier.weight(1f) else Modifier)
                    .padding(horizontal = RunvealTheme.layout.marginScreen)
                    .padding(top = RunvealTheme.spacing.space20),
                verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space20),
            ) {
                if (header != null) header()
                // content를 안 넘긴 시트에서 빈 칸이 생기지 않게 **없으면 아예 자리를 만들지 않는다**
                // (Arrangement.spacedBy가 자식 사이 간격을 크기와 무관하게 넣기 때문).
                if (content != null) {
                    Box(modifier = if (contentFillsHeight) Modifier.weight(1f) else Modifier) { content() }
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
