package com.sloth.runveal.designsystem.component.overlay

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroup
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupSingle
import com.sloth.runveal.designsystem.theme.RunvealTheme
import kotlin.math.roundToInt

/**
 * **뒤로가기가 있는** 하단 시트 — 머리 줄이 `← 제목 … 동작`인 시트 전용이다([RunvealBottomSheet]를
 * 그 머리 줄로 채운 것).
 *
 * ### 왜 따로 있나
 *
 * 뒤로가기는 누르기 쉬워야 해서 아이콘(24)을 `sizeTouchTargetMin`(48) Box에 담는데, 그 Box가 머리
 * 줄 높이를 정하면서 **제목 글자 상자 위아래로 각 12씩 눈에 안 보이는 여백**이 생긴다. 시트는 핸들과
 * 머리 줄 사이를 20으로 두므로([RunvealBottomSheet]) 그 여백이 더해져 **보이는 간격이 32**가 된다.
 * 시안은 상자(프레임) 경계 기준 **20**이다.
 *
 * 그 상쇄를 [RunvealBottomSheetHeader]의 Toolbar 가지에 넣으면 **그 가지를 쓰는 모든 시트**가
 * 끌려간다 — 지금은 한 곳뿐이어도 구조가 그렇다. 그래서 상쇄를 **이 컴포넌트 안에서 끝내고**,
 * `RunvealBottomSheet`·`RunvealBottomSheetHeader`는 한 글자도 고치지 않았다. 다른 시트는 이 간격
 * 조정에 영향받지 않는다.
 *
 * 머리 줄 자체는 [RunvealBottomSheetHeader]를 그대로 쓴다 — 레이아웃을 베껴 두면 디자인시스템
 * 머리 줄이 바뀔 때 여기만 뒤처진다. **바뀌는 건 간격뿐이고 모양은 공용 그대로**다.
 */
@Composable
fun RunvealBackBottomSheet(
    title: String,
    onBackClick: () -> Unit,
    content: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** 머리 줄 오른쪽 글자 동작(예: "초기화"). 없으면 뒤로가기와 제목만 둔다. */
    actionLabel: String? = null,
    onActionClick: () -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
) {
    RunvealBottomSheet(
        modifier = modifier,
        header = {
            RunvealBottomSheetHeader(
                type = RunvealBottomSheetHeaderType.Toolbar,
                title = title,
                showBack = true,
                onBackClick = onBackClick,
                actionLabel = actionLabel,
                onActionClick = onActionClick,
                modifier = Modifier.trimBackButtonTouchSlack(),
            )
        },
        content = content,
        footer = footer,
    )
}

/**
 * 머리 줄이 **보이는 높이**(제목 글자 상자)만 차지하게 한다 — 뒤로가기 터치 영역이 위아래로 더하는
 * 투명 여백을 레이아웃에서 빼낸다.
 *
 * **터치 영역은 그대로 48이다.** 줄을 작게 **보고**하고 그만큼 위로 **올려 놓을** 뿐이라 뒤로가기
 * Box는 여전히 48로 그려지고 눌린다. 부모 경계를 위아래로 12씩 넘어가지만, Compose는 잘리지 않은
 * 부모의 자식을 경계 밖에서도 히트 테스트한다 — 같은 방식이 이미 쓰이고 있다(코스 만들기 패널의
 * "내 위치" 버튼이 `offset`으로 패널 **밖**에 떠 있는데 정상적으로 눌린다). 시트 루트에 `clip(shape)`이
 * 있지만 12는 그 안쪽이라 닿지 않는다.
 *
 * 값은 토큰에서 나온다 — 줄의 **실제 측정 높이**와 제목 글자 상자(`heading3`의 `lineHeight`) 차이의
 * 절반이고, 터치 영역이 더할 수 있는 최대치로 자른다. 그래서 제목이 두 줄로 넘어가 줄이 저절로
 * 커졌을 때는 **아무것도 빼지 않는다**(그때는 투명 여백이 없다).
 */
@Composable
private fun Modifier.trimBackButtonTouchSlack(): Modifier {
    val density = LocalDensity.current
    val titleFrameHeightPx = with(density) { RunvealTheme.typography.heading3.lineHeight.toPx() }
    val maxSlackPx = with(density) {
        (RunvealTheme.layout.sizeTouchTargetMin.toPx() - titleFrameHeightPx) / 2
    }
    if (maxSlackPx <= 0f) return this
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val slack = ((placeable.height - titleFrameHeightPx) / 2).coerceIn(0f, maxSlackPx).roundToInt()
        layout(placeable.width, placeable.height - slack * 2) {
            placeable.place(x = 0, y = -slack)
        }
    }
}

@Preview
@Composable
private fun RunvealBackBottomSheetPreview() {
    RunvealTheme {
        RunvealBackBottomSheet(
            title = "코스 조건 설정하기",
            onBackClick = {},
            actionLabel = "초기화",
            onActionClick = {},
            footer = {
                RunvealButtonGroup {
                    RunvealButtonGroupSingle(label = "적용", onClick = {})
                }
            },
            content = {},
        )
    }
}
